package app.resonance.data

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters
import org.json.JSONObject
import java.io.IOException

class ScrobbleWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val store = SecureStore(applicationContext)
        val token = store.token() ?: return Result.failure()
        val username = store.username() ?: return Result.failure()
        val queue = store.pending()
        if (queue.length() == 0) return Result.success()

        val api = ResonanceApi()
        for (i in 0 until queue.length()) {
            val item: JSONObject = queue.getJSONObject(i)
            try {
                api.scrobble(
                    token, username, item.getString("artist"), item.getString("track"),
                    item.optString("album").takeUnless { it.isBlank() || it == "null" },
                    item.getString("listened_at"),
                    item.optLong("duration_ms").takeIf { it > 0L }
                )
                store.remove(item.getString("id"))
            } catch (e: IOException) {
                android.util.Log.w("ResonanceQueue", "Network error uploading queued scrobble; will retry", e)
                return Result.retry()
            } catch (e: ResonanceApi.ApiException) {
                android.util.Log.e("ResonanceQueue", "Scrobble upload rejected (HTTP ${e.statusCode}): ${e.message}")
                // Keep pending listens intact; retry after connectivity or account recovery.
                return Result.retry()
            } catch (e: Exception) {
                android.util.Log.e("ResonanceQueue", "Unexpected queue upload error; will retry", e)
                return Result.retry()
            }
        }
        return Result.success()
    }
}
