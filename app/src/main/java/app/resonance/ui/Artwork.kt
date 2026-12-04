package app.resonance.ui

import app.resonance.data.ResonanceApi
import app.resonance.data.SecureStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** A track identity used by the persisted artwork URL index. */
data class ArtworkTarget(
    val artist: String,
    val track: String,
    val album: String?
) {
    val key: String get() = artworkKey(artist, track)
}

fun artworkKey(artist: String, track: String): String = "$artist|||$track"

fun JSONObject.toArtworkTarget(): ArtworkTarget? {
    val artist = optString("artist").takeIf { it.isNotBlank() } ?: return null
    val track = optString("track").takeIf { it.isNotBlank() } ?: return null
    val album = optString("album").takeIf { it.isNotBlank() && it != "null" }
    return ArtworkTarget(artist, track, album)
}

/**
 * Resolves missing cover URLs for a list of listens, sharing the per-account
 * URL cache with the rest of the app. Network work is bounded and concurrent.
 */
suspend fun resolveArtwork(
    store: SecureStore,
    account: String,
    targets: List<ArtworkTarget>,
    maxFetches: Int = 24
): Map<String, String> = withContext(Dispatchers.IO) {
    val token = store.token() ?: return@withContext emptyMap()
    val cached = store.cachedArtworkUrls(account)
    val missing = targets
        .distinctBy { it.key }
        .filterNot { cached.containsKey(it.key) }
        .take(maxFetches.coerceAtLeast(0))
    if (missing.isEmpty()) return@withContext emptyMap()

    val loaded = coroutineScope {
        val semaphore = Semaphore(4)
        missing.map { target ->
            async {
                semaphore.withPermit {
                    runCatching {
                        ResonanceApi().artwork(token, target.artist, target.track, target.album)
                    }.getOrNull()
                        ?.takeIf { it.startsWith("http", ignoreCase = true) }
                        ?.let { target.key to it }
                }
            }
        }.awaitAll().filterNotNull().toMap()
    }
    if (loaded.isNotEmpty()) store.saveArtworkUrls(account, loaded)
    loaded
}
