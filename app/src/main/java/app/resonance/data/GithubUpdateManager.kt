package app.resonance.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

object GithubUpdateManager {
    private const val RELEASE_API = "https://api.github.com/repos/Mr-Rex69/resonance-android/releases/latest"
    private const val APK_ASSET_NAME = "resonance-release.apk"
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .callTimeout(90, TimeUnit.SECONDS)
        .build()

    data class Release(
        val version: String,
        val notes: String,
        val apkUrl: String,
        val pageUrl: String,
        val sha256Url: String?
    )

    suspend fun checkForUpdate(currentVersion: String): Release? = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(RELEASE_API)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("GitHub returned HTTP ${response.code}")
            val json = JSONObject(response.body?.string().orEmpty())
            if (json.optBoolean("draft", false) || json.optBoolean("prerelease", false)) return@withContext null
            val version = json.optString("tag_name").removePrefix("v").removePrefix("V")
            if (version.isBlank() || compareVersions(version, currentVersion) <= 0) return@withContext null
            val assets = json.optJSONArray("assets") ?: error("The latest release has no APK assets")
            var apkUrl: String? = null
            var shaUrl: String? = null
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                when (asset.optString("name")) {
                    APK_ASSET_NAME -> apkUrl = asset.optString("browser_download_url")
                    "$APK_ASSET_NAME.sha256" -> shaUrl = asset.optString("browser_download_url")
                }
            }
            Release(
                version = version,
                notes = json.optString("body").take(1200),
                apkUrl = apkUrl?.takeIf { it.startsWith("https://") }
                    ?: error("The latest release does not contain $APK_ASSET_NAME"),
                pageUrl = json.optString("html_url"),
                sha256Url = shaUrl?.takeIf { it.startsWith("https://") }
                    ?: error("The latest release is missing its APK checksum")
            )
        }
    }

    suspend fun download(context: Context, release: Release): File = withContext(Dispatchers.IO) {
        val directory = File(context.cacheDir, "updates").apply { mkdirs() }
        val temporary = File(directory, "resonance-update.apk.part")
        val apk = File(directory, APK_ASSET_NAME)
        val request = Request.Builder().url(release.apkUrl).get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("Download failed with HTTP ${response.code}")
            val body = response.body ?: error("GitHub returned an empty APK")
            body.byteStream().use { input ->
                temporary.outputStream().buffered().use { output -> input.copyTo(output) }
            }
        }
        check(temporary.length() > 1_000_000L) { "The downloaded APK is unexpectedly small" }

        val checksumUrl = release.sha256Url ?: error("The release checksum is missing")
        val checksumRequest = Request.Builder().url(checksumUrl).get().build()
        val expectedSha = client.newCall(checksumRequest).execute().use { response ->
            if (!response.isSuccessful) error("Could not verify the APK checksum")
            Regex("[a-fA-F0-9]{64}").find(response.body?.string().orEmpty())?.value
                ?: error("The release checksum file is invalid")
        }
        val digest = MessageDigest.getInstance("SHA-256")
        temporary.inputStream().buffered().use { input ->
            val buffer = ByteArray(32 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
        check(actualSha.equals(expectedSha, ignoreCase = true)) { "APK checksum verification failed" }
        if (apk.exists()) apk.delete()
        check(temporary.renameTo(apk)) { "Could not save the downloaded APK" }
        apk
    }

    /** Returns false after opening Android's per-app unknown-source permission screen. */
    fun installOrRequestPermission(context: Context, apk: File): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            val settings = Intent(
                android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(settings)
            return false
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        val install = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(install)
        return true
    }

    private fun compareVersions(left: String, right: String): Int {
        val a = left.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val b = right.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(a.size, b.size)) {
            val comparison = (a.getOrElse(i) { 0 }).compareTo(b.getOrElse(i) { 0 })
            if (comparison != 0) return comparison
        }
        return 0
    }
}
