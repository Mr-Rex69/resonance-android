package app.resonance.scrobble

import android.app.Activity
import com.discord.socialsdk.DiscordSocialSdkInit

/** Discord Social SDK's unauthenticated Android RPC Rich Presence bridge. */
object DiscordRichPresence {
    private const val HEARTBEAT_MS = 3 * 60 * 1000L
    @Volatile private var initialized = false
    private var lastKey = ""
    private var lastSentAt = 0L

    private external fun nativeInitialize()
    private external fun nativeUpdate(title: String, artist: String, album: String, playing: Boolean, positionMs: Long, durationMs: Long)
    private external fun nativeClear()
    private external fun nativeRunCallbacks()

    init { System.loadLibrary("resonance_discord") }

    @Synchronized
    fun initialize(activity: Activity) {
        runCatching {
            DiscordSocialSdkInit.setEngineActivity(activity)
            nativeInitialize()
            initialized = true
        }
    }

    @Synchronized
    fun update(title: String, artist: String, album: String?, playing: Boolean, positionMs: Long, durationMs: Long?) {
        if (!initialized || title.isBlank() || artist.isBlank()) return
        val safeAlbum = album.orEmpty()
        val key = "$title|$artist|$safeAlbum|$playing"
        val now = System.currentTimeMillis()
        if (key == lastKey && now - lastSentAt < HEARTBEAT_MS) return
        runCatching {
            nativeUpdate(title, artist, safeAlbum, playing, positionMs.coerceAtLeast(0L), durationMs ?: 0L)
            lastKey = key
            lastSentAt = now
        }
    }

    @Synchronized
    fun clear() {
        if (initialized) runCatching { nativeClear(); nativeRunCallbacks() }
        lastKey = ""
        lastSentAt = 0L
    }

    fun pumpCallbacks() {
        if (initialized) runCatching { nativeRunCallbacks() }
    }
}
