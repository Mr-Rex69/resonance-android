package app.resonance.data

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import org.json.JSONArray
import org.json.JSONObject

/** Encrypted local storage for the session and pending scrobbles. */
class SecureStore(context: Context) {
    private val prefs = EncryptedSharedPreferences.create(
        context,
        "resonance_secure",
        MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    fun saveSession(token: String, username: String, displayName: String? = null, avatar: String? = null) {
        prefs.edit().putString("token", token).putString("username", username)
            .putString("display_name", displayName).putString("avatar", avatar).apply()
    }
    fun token(): String? = prefs.getString("token", null)
    fun username(): String? = prefs.getString("username", null)
    fun displayName(): String? = prefs.getString("display_name", null)
    fun avatar(): String? = prefs.getString("avatar", null)
    fun updateIdentity(displayName: String?, avatar: String?) {
        prefs.edit().putString("display_name", displayName).putString("avatar", avatar).apply()
    }
    fun accentKey(): String? = prefs.getString("accent_key", "emerald")
    fun setAccentKey(key: String) { prefs.edit().putString("accent_key", key).apply() }
    fun themeModeKey(): String? = prefs.getString("theme_mode", "dark")
    fun setThemeModeKey(key: String) { prefs.edit().putString("theme_mode", key).apply() }
    fun floatingNavigationBarEnabled(): Boolean = prefs.getBoolean("floating_nav_enabled", true)
    fun setFloatingNavigationBarEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("floating_nav_enabled", enabled).apply()
    }
    fun floatingNavigationBarBlurEnabled(): Boolean = prefs.getBoolean("floating_nav_blur_enabled", true)
    fun setFloatingNavigationBarBlurEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("floating_nav_blur_enabled", enabled).apply()
    }
    fun clearSession() {
        prefs.edit().remove("token").remove("username").remove("display_name").remove("avatar").apply()
    }

    /** Live listening presence is opt-in and scoped to the signed-in account. */
    fun shareNowPlaying(): Boolean {
        val user = username() ?: return false
        return prefs.getBoolean("share_now_playing_$user", false)
    }

    fun setShareNowPlaying(enabled: Boolean) {
        val user = username() ?: return
        prefs.edit().putBoolean("share_now_playing_$user", enabled).apply()
    }

    /** Discord Rich Presence is opt-in and independent of the Resonance account. */
    fun shareDiscordRichPresence(): Boolean = prefs.getBoolean("share_discord_rich_presence", false)

    fun setShareDiscordRichPresence(enabled: Boolean) {
        prefs.edit().putBoolean("share_discord_rich_presence", enabled).apply()
    }

    /** Playback percentage required before a detected track is scrobbled. */
    fun scrobbleThresholdPercent(): Int =
        prefs.getInt("scrobble_threshold_percent", 50).coerceIn(10, 100)

    fun setScrobbleThresholdPercent(percent: Int) {
        prefs.edit().putInt("scrobble_threshold_percent", percent.coerceIn(10, 100)).apply()
    }

    fun pendingCount(): Int = pending().length()

    /** Null means the user has not configured a source filter yet (allow all apps). */
    fun selectedMediaPackages(): Set<String>? {
        if (!prefs.getBoolean("media_sources_configured", false)) return null
        return prefs.getStringSet("selected_media_packages", emptySet())?.toSet() ?: emptySet()
    }

    fun setSelectedMediaPackages(packages: Set<String>) {
        prefs.edit()
            .putStringSet("selected_media_packages", packages.toSet())
            .putBoolean("media_sources_configured", true)
            .apply()
    }

    fun resetMediaPackages() {
        prefs.edit().remove("selected_media_packages")
            .putBoolean("media_sources_configured", false).apply()
    }

    fun isMediaSourceAllowed(packageName: String): Boolean =
        selectedMediaPackages()?.contains(packageName) ?: true

    /** Small persistent artwork URL index; image bytes themselves are cached by Coil on disk. */
    fun cachedArtworkUrls(username: String): Map<String, String> {
        val json = prefs.getString("artwork_urls_$username", null)?.let {
            runCatching { JSONObject(it) }.getOrNull()
        } ?: return emptyMap()
        return buildMap {
            val keys = json.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                json.optString(key).takeIf { it.startsWith("http", true) }?.let { put(key, it) }
            }
        }
    }

    fun saveArtworkUrls(username: String, values: Map<String, String>) {
        if (values.isEmpty()) return
        val merged = JSONObject(prefs.getString("artwork_urls_$username", "{}") ?: "{}")
        values.forEach { (key, url) -> if (url.startsWith("http", true)) merged.put(key, url) }
        // Keep the index bounded; Coil owns the larger image-byte cache.
        val keys = merged.keys().asSequence().toList()
        if (keys.size > 300) keys.take(keys.size - 300).forEach(merged::remove)
        prefs.edit().putString("artwork_urls_$username", merged.toString()).apply()
    }

    /** Wrapped statistics are displayed from cache first, then refreshed in the background. */
    fun cachedWrapped(username: String, period: String): JSONObject? =
        prefs.getString("wrapped_${username}_$period", null)?.let {
            runCatching { JSONObject(it) }.getOrNull()
        }

    fun saveWrapped(username: String, period: String, value: JSONObject) {
        prefs.edit().putString("wrapped_${username}_$period", value.toString()).apply()
    }

    /** Cached recommendation snapshot; shown immediately while the network refreshes. */
    fun cachedRecommendations(username: String): JSONObject? =
        prefs.getString("recommendations_$username", null)?.let { runCatching { JSONObject(it) }.getOrNull() }

    fun saveRecommendations(username: String, value: JSONObject) {
        prefs.edit()
            .putString("recommendations_$username", value.toString())
            .putLong("recommendations_time_$username", System.currentTimeMillis())
            .apply()
    }

    fun recommendationsCacheAgeMs(username: String): Long {
        val savedAt = prefs.getLong("recommendations_time_$username", 0L)
        return if (savedAt <= 0L) Long.MAX_VALUE else (System.currentTimeMillis() - savedAt).coerceAtLeast(0L)
    }

    /** Last successfully fetched history page, scoped per account. */
    fun cachedHistory(username: String): JSONArray? =
        prefs.getString("history_$username", null)?.let { runCatching { JSONArray(it) }.getOrNull() }

    fun saveHistory(username: String, items: JSONArray) {
        prefs.edit()
            .putString("history_$username", items.toString())
            .putLong("history_time_$username", System.currentTimeMillis())
            .apply()
    }

    fun historyCacheAgeMs(username: String): Long {
        val savedAt = prefs.getLong("history_time_$username", 0L)
        return if (savedAt <= 0L) Long.MAX_VALUE else (System.currentTimeMillis() - savedAt).coerceAtLeast(0L)
    }

    @Synchronized fun enqueue(
        artist: String, track: String, album: String?, listenedAt: String,
        source: String, durationMs: Long? = null
    ) {
        val queue = JSONArray(prefs.getString("queue", "[]"))
        val id = "$source|$artist|$track|$listenedAt"
        for (i in 0 until queue.length()) if (queue.getJSONObject(i).optString("id") == id) return
        val item = JSONObject()
            .put("id", id)
            .put("artist", artist)
            .put("track", track)
            .put("album", album ?: JSONObject.NULL)
            .put("listened_at", listenedAt)
        if (durationMs != null && durationMs > 0L) item.put("duration_ms", durationMs)
        queue.put(item)
        prefs.edit().putString("queue", queue.toString()).apply()
    }

    @Synchronized fun pending(): JSONArray = JSONArray(prefs.getString("queue", "[]"))
    @Synchronized fun remove(id: String) {
        val old = pending()
        val next = JSONArray()
        for (i in 0 until old.length()) {
            val item = old.getJSONObject(i)
            if (item.optString("id") != id) next.put(item)
        }
        prefs.edit().putString("queue", next.toString()).apply()
    }
}
