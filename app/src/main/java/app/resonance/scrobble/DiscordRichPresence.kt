package app.resonance.scrobble

import android.app.Activity
import android.os.Handler
import android.os.Looper
import com.discord.socialsdk.DiscordSocialSdkInit

/** Discord Social SDK's unauthenticated Android RPC Rich Presence bridge. */
object DiscordRichPresence {
    private const val HEARTBEAT_MS = 20 * 1000L
    @Volatile private var initialized = false
    private var lastKey = ""
    private var lastSentAt = 0L
    private val callbackHandler = Handler(Looper.getMainLooper())
    private var callbackPumpCycles = 0
    private val callbackPump = object : Runnable {
        override fun run() {
            if (!initialized || callbackPumpCycles <= 0) return
            runCatching { nativeRunCallbacks() }
            callbackPumpCycles--
            if (callbackPumpCycles > 0) callbackHandler.postDelayed(this, 100L)
        }
    }

    @Synchronized
    private fun scheduleCallbackPump() {
        callbackPumpCycles = 20
        callbackHandler.removeCallbacks(callbackPump)
        callbackHandler.post(callbackPump)
    }

    private external fun nativeInitialize()
    private external fun nativeUpdate(title: String, artist: String, album: String, artworkUrl: String, playing: Boolean, positionMs: Long, durationMs: Long)
    private external fun nativeClear()
    private external fun nativeRunCallbacks()

    init { System.loadLibrary("resonance_discord") }

    @Synchronized
    fun initialize(activity: Activity) {
        runCatching {
            DiscordSocialSdkInit.setEngineActivity(activity)
            nativeInitialize()
            initialized = true
            android.util.Log.i("ResonanceDiscord", "Discord Rich Presence bridge initialized")
        }.onFailure {
            initialized = false
            android.util.Log.e("ResonanceDiscord", "Discord Rich Presence initialization failed", it)
        }
    }

    @Synchronized
    fun update(title: String, artist: String, album: String?, artworkUrl: String?, playing: Boolean, positionMs: Long, durationMs: Long?) {
        if (!initialized || title.isBlank() || artist.isBlank()) return
        val safeAlbum = album.orEmpty()
        val safeArtwork = artworkUrl.orEmpty()
        val key = "$title|$artist|$safeAlbum|$safeArtwork|$playing"
        val now = System.currentTimeMillis()
        if (key == lastKey && now - lastSentAt < HEARTBEAT_MS) return
        runCatching {
            nativeUpdate(title, artist, safeAlbum, safeArtwork, playing, positionMs.coerceAtLeast(0L), durationMs ?: 0L)
            scheduleCallbackPump()
            lastKey = key
            lastSentAt = now
        }.onFailure {
            lastKey = ""
            android.util.Log.e("ResonanceDiscord", "Discord Rich Presence update call failed", it)
        }
    }

    @Synchronized
    fun clear() {
        if (initialized) runCatching { nativeClear(); scheduleCallbackPump() }
        lastKey = ""
        lastSentAt = 0L
    }

    fun pumpCallbacks() {
        if (initialized) runCatching { nativeRunCallbacks() }
    }
}
