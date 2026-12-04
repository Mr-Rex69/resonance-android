package app.resonance.data

import okhttp3.MediaType.Companion.toMediaType
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder

/** Native Resonance REST API client. */
class ResonanceApi(
    private val baseUrl: String = "https://resonance.env.pm",
    private val client: OkHttpClient = sharedClient
) {
    data class Session(val token: String, val username: String, val displayName: String?, val avatar: String? = null)

    data class Profile(
        val username: String,
        val displayName: String?,
        val avatar: String?,
        val createdAt: Long?,
        val isAdmin: Boolean,
        val scrobbleCount: Long?,
        val privacyProfile: String?,
        val privacyHistory: String?,
        val privacyNowPlaying: String?
    )

    fun login(username: String, password: String): Session {
        val json = JSONObject().put("username", username).put("password", password)
        val request = Request.Builder()
            .url(endpoint("/api/v1/session/login"))
            .post(json.toString().toRequestBody(JSON))
            .build()
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw ApiException(response.code, problemMessage(body))
            val obj = JSONObject(body)
            val user = obj.getJSONObject("user")
            return Session(
                token = obj.getString("token"),
                username = user.getString("username"),
                displayName = user.optString("display_name").takeIf { it.isNotBlank() },
                avatar = user.optString("avatar").takeIf { it.startsWith("data:image/") || it.startsWith("http", true) }
            )
        }
    }

    /** Current playback visible to this authenticated profile viewer. */
    fun nowPlaying(token: String, username: String): JSONObject? {
        return try {
            getJson(token, "/api/v1/users/${username.encodePathSegment()}/nowplaying")
        } catch (error: ApiException) {
            if (error.statusCode == 404) null else throw error
        }
    }

    fun searchUsers(token: String, query: String, limit: Int = 10): JSONObject =
        getJson(
            token,
            "/api/v1/users/search?q=${query.encodeQuery()}&limit=${limit.coerceIn(1, 20)}"
        )

    fun followers(token: String, username: String): JSONObject =
        getJson(token, "/api/v1/users/${username.encodePathSegment()}/followers")

    fun friends(token: String, username: String): JSONObject =
        getJson(token, "/api/v1/users/${username.encodePathSegment()}/friends")

    fun friendFeed(token: String, username: String, limit: Int = 50): JSONObject =
        getJson(
            token,
            "/api/v1/users/${username.encodePathSegment()}/feed?limit=${limit.coerceIn(1, 200)}"
        )

    fun compareTaste(token: String, username: String, otherUsername: String): JSONObject =
        getJson(
            token,
            "/api/v1/users/${username.encodePathSegment()}/compare?with=${otherUsername.encodeQuery()}"
        )

    fun follow(token: String, username: String) {
        postJson(token, "/api/v1/follow", JSONObject().put("username", username))
    }

    fun unfollow(token: String, username: String) {
        postJson(token, "/api/v1/unfollow", JSONObject().put("username", username))
    }

    fun logout(token: String, username: String) {
        val request = Request.Builder()
            .url(endpoint("/api/v1/session/logout"))
            .header("Authorization", "Bearer $token")
            .post("{}".toRequestBody(JSON))
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful && response.code != 401) {
                throw ApiException(response.code, "Could not revoke session")
            }
        }
    }

    private fun postJson(token: String, path: String, json: JSONObject) {
        val request = Request.Builder()
            .url(endpoint(path))
            .header("Authorization", "Bearer $token")
            .post(json.toString().toRequestBody(JSON))
            .build()
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw ApiException(response.code, problemMessage(body))
        }
    }

    fun scrobble(
        token: String, username: String, artist: String, track: String,
        album: String?, listenedAt: String, durationMs: Long? = null
    ) {
        val json = JSONObject()
            .put("artist", artist)
            .put("track", track)
            .put("listened_at", listenedAt)
        if (!album.isNullOrBlank()) json.put("album", album)
        if (durationMs != null && durationMs > 0) json.put("duration_ms", durationMs)
        val request = Request.Builder()
            .url(endpoint("/api/v1/users/${username.encodePathSegment()}/listens"))
            .header("Authorization", "Bearer $token")
            .post(json.toString().toRequestBody(JSON))
            .build()
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw ApiException(response.code, problemMessage(body))
        }
    }

    fun recentListens(token: String, username: String, limit: Int = 30): JSONObject {
        val request = Request.Builder()
            .url(endpoint("/api/v1/users/${username.encodePathSegment()}/listens?limit=${limit.coerceIn(1, 200)}"))
            .header("Authorization", "Bearer $token")
            .get().build()
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw ApiException(response.code, problemMessage(body))
            return JSONObject(body)
        }
    }

    /** Full profile model used by the native Profile screen. */
    fun profile(token: String, username: String): Profile {
        val json = getJson(token, "/api/v1/users/${username.encodePathSegment()}/profile")
        return Profile(
            username = json.optString("username").ifBlank { username },
            displayName = json.optString("display_name").takeIf { it.isNotBlank() && it != "null" },
            avatar = json.optString("avatar").takeIf { it.startsWith("data:image/") || it.startsWith("http", true) },
            createdAt = json.optLong("created_at", 0L).takeIf { it > 0L },
            isAdmin = json.optBoolean("is_admin", false),
            scrobbleCount = if (json.has("scrobble_count")) json.optLong("scrobble_count", 0L) else null,
            privacyProfile = json.optString("privacy_profile").takeIf { it.isNotBlank() && it != "null" },
            privacyHistory = json.optString("privacy_history").takeIf { it.isNotBlank() && it != "null" },
            privacyNowPlaying = json.optString("privacy_nowplaying").takeIf { it.isNotBlank() && it != "null" }
        )
    }

    /** Fetches only public history by intentionally omitting caller credentials. */
    fun publicRecentListens(username: String, limit: Int = 30): JSONObject {
        val request = Request.Builder()
            .url(endpoint("/api/v1/users/${username.encodePathSegment()}/listens?limit=${limit.coerceIn(1, 200)}"))
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw ApiException(response.code, problemMessage(body))
            return JSONObject(body)
        }
    }

    /** Raw profile response retained for compatibility with existing screens. */
    fun userProfile(token: String, username: String): JSONObject =
        getJson(token, "/api/v1/users/${username.encodePathSegment()}/profile")

    /** Period recap with totals, top artists/tracks/albums and listening activity. */
    fun wrapped(token: String, username: String, period: String = "month"): JSONObject {
        val safePeriod = period.takeIf { it in setOf("day", "week", "month", "year", "all") } ?: "month"
        return getJson(token, "/api/v1/users/${username.encodePathSegment()}/wrapped?period=$safePeriod")
    }

    /** Top artists, tracks, albums, or daily activity from the native stats API. */
    fun userStats(token: String, username: String, kind: String): JSONObject {
        require(kind in setOf("artists", "tracks", "albums", "activity")) { "Unsupported stats category" }
        return getJson(token, "/api/v1/users/${username.encodePathSegment()}/stats/$kind")
    }

    /** Audra v2 track recommendations. */
    fun recommendations(token: String, username: String, limit: Int = 30, refresh: Boolean = false): JSONObject {
        val query = "limit=${limit.coerceIn(1, 100)}&refresh=$refresh"
        return getJson(token, "/api/v1/users/${username.encodePathSegment()}/recommendations?$query")
    }

    /** Publishes live playback presence to the account's website/profile. */
    fun setNowPlaying(
        token: String, username: String, artist: String, track: String,
        album: String?, expiresIn: Int = 180
    ) {
        val json = JSONObject()
            .put("artist", artist)
            .put("track", track)
            .put("expires_in", expiresIn.coerceIn(1, 86_400))
        if (!album.isNullOrBlank()) json.put("album", album)
        val request = Request.Builder()
            .url(endpoint("/api/v1/users/${username.encodePathSegment()}/nowplaying"))
            .header("Authorization", "Bearer $token")
            .post(json.toString().toRequestBody(JSON))
            .build()
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw ApiException(response.code, problemMessage(body))
        }
    }

    /** Resolves cover art from Resonance metadata, then falls back to the public iTunes catalogue. */
    fun artwork(token: String, artist: String, track: String?, album: String?): String? {
        val query = buildList {
            add("artist=" + artist.encodeQuery())
            if (!track.isNullOrBlank()) add("track=" + track.encodeQuery())
            if (!album.isNullOrBlank()) add("album=" + album.encodeQuery())
        }.joinToString("&")
        val fromResonance = runCatching {
            val result = getJson(token, "/api/v1/metadata/artwork?$query")
            fun artworkUrl(value: Any?): String? = when (value) {
                is JSONObject -> value.optString("url").takeIf { it.startsWith("http", true) && it != "null" }
                is String -> value.takeIf { it.startsWith("http", true) && it != "null" }
                else -> null
            }
            val cover = artworkUrl(result.opt("cover"))
                ?: artworkUrl(result.opt("cover_url"))
                ?: artworkUrl(result.opt("coverUrl"))
            val artistImage = artworkUrl(result.opt("artist_image"))
                ?: artworkUrl(result.opt("artistImage"))
            // Artist-only queries are used by Stats and need the artist portrait.
            // Track/album queries should prefer the actual cover art.
            if (track.isNullOrBlank() && album.isNullOrBlank()) artistImage ?: cover
            else cover ?: artistImage
        }.getOrNull()
        if (!fromResonance.isNullOrBlank()) return fromResonance
        return runCatching {
            if (track.isNullOrBlank()) return@runCatching null
            val term = (artist + " " + track).encodeQuery()
            val request = Request.Builder()
                .url("https://itunes.apple.com/search?term=$term&entity=song&limit=8")
                .get().build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val results = JSONObject(response.body?.string().orEmpty()).optJSONArray("results") ?: return@use null
                val wantedArtist = artist.normalizedForMatch()
                val wantedTrack = track.normalizedForMatch()
                var best: String? = null
                for (i in 0 until results.length()) {
                    val item = results.optJSONObject(i) ?: continue
                    val foundArtist = item.optString("artistName").normalizedForMatch()
                    val foundTrack = item.optString("trackName").normalizedForMatch()
                    if (foundArtist != wantedArtist || foundTrack != wantedTrack) continue
                    val image = item.optString("artworkUrl100").takeIf { it.startsWith("http") } ?: continue
                    best = image.replace(Regex("/\\d+x\\d+bb"), "/600x600bb")
                    break
                }
                best
            }
        }.getOrNull()
    }

    private fun String.normalizedForMatch(): String =
        lowercase().replace(Regex("[^\\p{L}\\p{N}]"), "")

    private fun getJson(token: String, path: String): JSONObject {
        val request = Request.Builder()
            .url(endpoint(path))
            .header("Authorization", "Bearer $token")
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw ApiException(response.code, problemMessage(body))
            return JSONObject(body)
        }
    }

    private fun endpoint(path: String) = baseUrl.trimEnd('/') + path
    private fun String.encodeQuery(): String = URLEncoder.encode(this, Charsets.UTF_8.name())
    private fun String.encodePathSegment(): String =
        URLEncoder.encode(this, Charsets.UTF_8.name()).replace("+", "%20")

    private fun problemMessage(body: String): String = runCatching {
        val json = JSONObject(body)
        json.optString("detail").ifBlank { json.optString("title") }.ifBlank { body }
    }.getOrDefault(body).take(240)

    class ApiException(val statusCode: Int, message: String) : Exception(message)

    companion object {
        // Reuse the connection pool across API calls so TLS and TCP connections stay warm.
        private val sharedClient: OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(7, TimeUnit.SECONDS)
            .readTimeout(9, TimeUnit.SECONDS)
            .writeTimeout(9, TimeUnit.SECONDS)
            .callTimeout(14, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()

        private val JSON = "application/json; charset=utf-8".toMediaType()
    }
}
