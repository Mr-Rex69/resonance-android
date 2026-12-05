package app.resonance.scrobble

import android.content.ComponentName
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.media.session.MediaSessionManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import app.resonance.data.ScrobbleWorker
import app.resonance.data.ResonanceApi
import app.resonance.data.SecureStore
import app.resonance.scrobble.DiscordRichPresence
import org.json.JSONObject
import java.time.Instant
import java.util.concurrent.TimeUnit
import java.util.concurrent.Executors

/**
 * Observes Android media sessions exposed by other apps. Does not control playback.
 * Polls estimated media position while playing so repeat-one and single-item queue
 * loops can be detected even when the player reuses the same metadata/session.
 */
class MediaSessionListener : NotificationListenerService() {
    private val handler = Handler(Looper.getMainLooper())
    private var controller: MediaController? = null
    private var currentKey: String? = null
    private var accumulatedPlayingMs = 0L
    private var playingSinceElapsedMs: Long? = null
    private var thresholdMs = TimeUnit.MINUTES.toMillis(4)
    private var queued = false
    private var firstSeenWallTimeMs = 0L
    private var currentArtist = ""
    private var currentTitle = ""
    private var currentAlbum: String? = null
    private var currentDurationMs: Long? = null
    private var currentSource = ""
    private var lastPlaybackPositionMs = -1L
    private var currentArtwork = ""
    private var currentDiscordArtworkUrl = ""
    private var lastPublishedKey: String? = null
    private var lastPublishedAtMs = 0L
    private var remotePresenceActive = false
    private val presenceExecutor = Executors.newSingleThreadExecutor()
    private val discordArtworkExecutor = Executors.newSingleThreadExecutor()
    private var discordPumpRunning = false
    private var discordHeartbeatRunning = false
    private val discordCallbackPump = object : Runnable {
        override fun run() {
            if (!SecureStore(applicationContext).shareDiscordRichPresence()) {
                discordPumpRunning = false
                return
            }
            DiscordRichPresence.pumpCallbacks()
            handler.postDelayed(this, 1_000L)
        }
    }

    private fun ensureDiscordCallbackPump() {
        if (!discordPumpRunning) {
            discordPumpRunning = true
            handler.post(discordCallbackPump)
        }
    }

    private val discordHeartbeat = object : Runnable {
        override fun run() {
            if (!SecureStore(applicationContext).shareDiscordRichPresence()) {
                discordHeartbeatRunning = false
                return
            }
            val active = controller
            val state = active?.playbackState
            if (active == null || state == null) {
                discordHeartbeatRunning = false
                return
            }
            DiscordRichPresence.update(
                currentTitle,
                currentArtist,
                currentAlbum,
                currentDiscordArtworkUrl,
                state.state == PlaybackState.STATE_PLAYING,
                estimatedPosition(state),
                currentDurationMs
            )
            handler.postDelayed(this, TimeUnit.SECONDS.toMillis(20))
        }
    }

    private fun ensureDiscordHeartbeat() {
        if (!discordHeartbeatRunning) {
            discordHeartbeatRunning = true
            handler.postDelayed(discordHeartbeat, TimeUnit.SECONDS.toMillis(20))
        }
    }

    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) { observe(controller) }
        override fun onPlaybackStateChanged(state: PlaybackState?) { observe(controller) }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        schedulePendingQueue()
        refreshSessions()
    }

    private fun schedulePendingQueue() {
        val store = SecureStore(applicationContext)
        if (store.pendingCount() == 0 || store.token().isNullOrBlank() || store.username().isNullOrBlank()) return
        val request = OneTimeWorkRequestBuilder<ScrobbleWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .setBackoffCriteria(androidx.work.BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(applicationContext)
            .enqueueUniqueWork("resonance-scrobble-queue", ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        android.util.Log.i("ResonanceQueue", "Scheduled pending scrobbles: ${store.pendingCount()}")
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) { refreshSessions() }
    override fun onNotificationRemoved(sbn: StatusBarNotification?) { refreshSessions() }

    private fun refreshSessions() {
        val manager = getSystemService(MEDIA_SESSION_SERVICE) as MediaSessionManager
        val component = ComponentName(this, MediaSessionListener::class.java)
        val sessions = try { manager.getActiveSessions(component) } catch (_: SecurityException) { emptyList() }
        val store = SecureStore(applicationContext)
        val allowedSessions = sessions.filter { store.isMediaSourceAllowed(it.packageName) }
        val active = allowedSessions.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: allowedSessions.firstOrNull { it.sessionToken == controller?.sessionToken }
        if (active?.sessionToken != controller?.sessionToken) {
            controller?.unregisterCallback(callback)
            controller = active
            controller?.registerCallback(callback)
            if (active == null) {
                handler.removeCallbacks(positionPoll)
                clearNowPlaying()
                accumulateAndPause()
            } else {
                observe(active)
            }
        } else if (active != null) {
            observe(active)
        }
    }

    private fun estimatedPosition(state: PlaybackState): Long {
        val base = state.position.coerceAtLeast(0L)
        if (state.state != PlaybackState.STATE_PLAYING || state.lastPositionUpdateTime <= 0L) return base
        val elapsed = (SystemClock.elapsedRealtime() - state.lastPositionUpdateTime).coerceAtLeast(0L)
        return (base + (elapsed * state.playbackSpeed).toLong()).coerceAtLeast(0L)
    }

    private fun observe(active: MediaController?) {
        if (active == null) return
        val metadata = active.metadata ?: return
        val state = active.playbackState ?: return
        val title = metadata.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
        val artist = metadata.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: metadata.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST).orEmpty()
        if (title.isBlank() || artist.isBlank()) return

        val duration = metadata.getLong(MediaMetadata.METADATA_KEY_DURATION).takeIf { it > 0L }
        val key = "${active.packageName}|$artist|$title|$duration"
        if (key != currentKey) {
            android.util.Log.i("ResonanceDiscord", "Media session track changed: $title — $artist (${active.packageName})")
            currentKey = key
            accumulatedPlayingMs = 0L
            playingSinceElapsedMs = null
            queued = false
            lastPlaybackPositionMs = -1L
            firstSeenWallTimeMs = System.currentTimeMillis()
            currentArtist = artist
            currentTitle = title
            currentAlbum = metadata.getString(MediaMetadata.METADATA_KEY_ALBUM)
            currentDurationMs = duration
            currentSource = active.packageName
            currentArtwork = resolveArtwork(metadata)
            currentDiscordArtworkUrl = ""
            if (SecureStore(applicationContext).shareDiscordRichPresence()) {
                resolveDiscordArtworkAsync(artist, title, currentAlbum, key)
            }
            val thresholdPercent = SecureStore(applicationContext).scrobbleThresholdPercent()
            thresholdMs = duration?.let {
                minOf(TimeUnit.MINUTES.toMillis(4), (it * thresholdPercent / 100L).coerceAtLeast(1_000L))
            } ?: TimeUnit.MINUTES.toMillis(4)
        }

        if (state.state == PlaybackState.STATE_STOPPED ||
            state.state == PlaybackState.STATE_NONE ||
            state.state == PlaybackState.STATE_ERROR) {
            accumulateAndPause()
            handler.removeCallbacks(positionPoll)
            clearNowPlaying()
            return
        }

        val position = estimatedPosition(state)
        detectPlaybackWrap(position, duration)
        if (position >= 0L) lastPlaybackPositionMs = position
        writeNowPlaying(active, metadata, position, state.state == PlaybackState.STATE_PLAYING)

        if (state.state == PlaybackState.STATE_PLAYING) {
            if (playingSinceElapsedMs == null && !queued) playingSinceElapsedMs = SystemClock.elapsedRealtime()
            scheduleThresholdCheck()
            schedulePositionPoll()
        } else {
            accumulateAndPause()
            handler.removeCallbacks(positionPoll)
            if (state.state == PlaybackState.STATE_PAUSED) {
                handler.postDelayed(positionPoll, TimeUnit.SECONDS.toMillis(20))
            }
        }
    }

    private fun detectPlaybackWrap(position: Long, duration: Long?) {
        val previous = lastPlaybackPositionMs
        val nearTrackEnd = duration != null && previous >= (duration - 12_000L).coerceAtLeast(0L)
        val wrappedToStart = previous >= 0L && position <= 5_000L && nearTrackEnd
        if (!wrappedToStart) return

        // The same song began another playback cycle. Do not key this cycle by metadata;
        // listened_at differentiates it in the pending queue.
        accumulatedPlayingMs = 0L
        playingSinceElapsedMs = if (controller?.playbackState?.state == PlaybackState.STATE_PLAYING)
            SystemClock.elapsedRealtime() else null
        queued = false
        firstSeenWallTimeMs = System.currentTimeMillis()
        scheduleThresholdCheck()
    }

    private fun schedulePositionPoll() {
        handler.removeCallbacks(positionPoll)
        handler.postDelayed(positionPoll, 2_000L)
    }

    private val positionPoll = Runnable {
        val active = controller ?: return@Runnable
        val state = active.playbackState
        if (state?.state == PlaybackState.STATE_PLAYING || state?.state == PlaybackState.STATE_PAUSED) observe(active)
    }

    private fun resolveArtwork(metadata: MediaMetadata): String {
        val bitmap = metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        if (bitmap != null) {
            return runCatching {
                val file = java.io.File(cacheDir, "now-playing-artwork.jpg")
                file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 88, it) }
                file.absolutePath
            }.getOrDefault("")
        }
        return metadata.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI)
            ?: metadata.getString(MediaMetadata.METADATA_KEY_ART_URI)
            ?: metadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI)
            ?: ""
    }

    private fun resolveDiscordArtworkAsync(artist: String, title: String, album: String?, trackKey: String) {
        discordArtworkExecutor.execute {
            val url = runCatching {
                ResonanceApi().artwork(
                    SecureStore(applicationContext).token().orEmpty(),
                    artist,
                    title,
                    album
                )
            }.getOrNull().orEmpty()
            if (url.isBlank()) return@execute
            handler.post {
                if (currentKey != trackKey) return@post
                currentDiscordArtworkUrl = url
                getSharedPreferences(NOW_PLAYING_PREFS, MODE_PRIVATE).edit()
                    .putString("snapshot", getSharedPreferences(NOW_PLAYING_PREFS, MODE_PRIVATE)
                        .getString("snapshot", null)?.let { raw ->
                            runCatching { JSONObject(raw).put("discord_artwork", url).toString() }.getOrNull()
                        })
                    .apply()
                val active = controller ?: return@post
                val state = active.playbackState ?: return@post
                if (SecureStore(applicationContext).shareDiscordRichPresence()) {
                    DiscordRichPresence.update(
                        currentTitle,
                        currentArtist,
                        currentAlbum,
                        currentDiscordArtworkUrl,
                        state.state == PlaybackState.STATE_PLAYING,
                        estimatedPosition(state),
                        currentDurationMs
                    )
                }
            }
        }
    }

    private fun publishPresence(isPlaying: Boolean) {
        val store = SecureStore(applicationContext)
        val enabled = store.shareNowPlaying()
        val token = store.token()
        val username = store.username()
        if (!enabled || !isPlaying || token.isNullOrBlank() || username.isNullOrBlank()) {
            if (remotePresenceActive && !token.isNullOrBlank() && !username.isNullOrBlank()) {
                val oldArtist = currentArtist
                val oldTrack = currentTitle
                val oldAlbum = currentAlbum
                remotePresenceActive = false
                presenceExecutor.execute {
                    runCatching { ResonanceApi().setNowPlaying(token, username, oldArtist, oldTrack, oldAlbum, 1) }
                }
            }
            return
        }
        val key = "$username|$currentArtist|$currentTitle"
        val now = System.currentTimeMillis()
        if (key == lastPublishedKey && now - lastPublishedAtMs < 60_000L) return
        lastPublishedKey = key
        lastPublishedAtMs = now
        remotePresenceActive = true
        val artist = currentArtist
        val track = currentTitle
        val album = currentAlbum
        presenceExecutor.execute {
            runCatching { ResonanceApi().setNowPlaying(token, username, artist, track, album, 180) }
        }
    }

    private fun writeNowPlaying(
        active: MediaController,
        metadata: MediaMetadata,
        position: Long,
        isPlaying: Boolean
    ) {
        val prefs = getSharedPreferences(NOW_PLAYING_PREFS, MODE_PRIVATE)
        prefs.edit().putString("snapshot", JSONObject()
            .put("artist", currentArtist)
            .put("track", currentTitle)
            .put("album", currentAlbum ?: JSONObject.NULL)
            .put("artwork", currentArtwork)
            .put("discord_artwork", currentDiscordArtworkUrl)
            .put("duration_ms", currentDurationMs ?: JSONObject.NULL)
            .put("position_ms", position)
            .put("is_playing", isPlaying)
            .put("source", active.packageName)
            .put("updated_at", System.currentTimeMillis())
            .toString()).apply()
        publishPresence(isPlaying)
        val store = SecureStore(applicationContext)
        if (store.shareDiscordRichPresence()) {
            DiscordRichPresence.update(currentTitle, currentArtist, currentAlbum, currentDiscordArtworkUrl, isPlaying, position, currentDurationMs)
            ensureDiscordCallbackPump()
            ensureDiscordHeartbeat()
        }
    }

    private fun clearNowPlaying() {
        publishPresence(false)
        if (SecureStore(applicationContext).shareDiscordRichPresence()) {
            DiscordRichPresence.clear()
        }
        handler.removeCallbacks(discordCallbackPump)
        handler.removeCallbacks(discordHeartbeat)
        discordPumpRunning = false
        discordHeartbeatRunning = false
        getSharedPreferences(NOW_PLAYING_PREFS, MODE_PRIVATE).edit().remove("snapshot").apply()
    }

    private fun accumulateAndPause() {
        playingSinceElapsedMs?.let { started ->
            accumulatedPlayingMs += (SystemClock.elapsedRealtime() - started).coerceAtLeast(0L)
        }
        playingSinceElapsedMs = null
        handler.removeCallbacks(thresholdCheck)
    }

    private fun scheduleThresholdCheck() {
        handler.removeCallbacks(thresholdCheck)
        val currentSegment = playingSinceElapsedMs?.let { SystemClock.elapsedRealtime() - it } ?: 0L
        val remaining = (thresholdMs - accumulatedPlayingMs - currentSegment).coerceAtLeast(0L)
        handler.postDelayed(thresholdCheck, remaining)
    }

    private val thresholdCheck = Runnable {
        val active = controller
        if (queued || active?.playbackState?.state != PlaybackState.STATE_PLAYING) return@Runnable
        val playingSince = playingSinceElapsedMs ?: return@Runnable
        val total = accumulatedPlayingMs + (SystemClock.elapsedRealtime() - playingSince)
        if (total < thresholdMs) {
            scheduleThresholdCheck()
            return@Runnable
        }
        val store = SecureStore(applicationContext)
        if (store.token().isNullOrBlank() || store.username().isNullOrBlank()) return@Runnable
        val listenedAt = Instant.ofEpochMilli(firstSeenWallTimeMs).toString()
        store.enqueue(currentArtist, currentTitle, currentAlbum, listenedAt, currentSource, currentDurationMs)
        queued = true
        schedulePendingQueue()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        discordArtworkExecutor.shutdownNow()
        discordPumpRunning = false
        discordHeartbeatRunning = false
        presenceExecutor.shutdownNow()
        controller?.unregisterCallback(callback)
        super.onDestroy()
    }

    companion object {
        const val NOW_PLAYING_PREFS = "resonance_now_playing"
    }
}
