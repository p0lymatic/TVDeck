package app.p0lymatic.tvdeck.companion.data

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import app.p0lymatic.tvdeck.companion.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class SelfUpdateInfo(
    val currentVersion: String,
    val latestVersion: String?,
    val downloadUrl: String?,
    val updateAvailable: Boolean,
    val error: String? = null
)

object SelfUpdater {
    private val http = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun checkForUpdate(): SelfUpdateInfo = withContext(Dispatchers.IO) {
        val current = BuildConfig.VERSION_NAME
        try {
            val req = Request.Builder()
                .url("https://api.github.com/repos/p0lymatic/TVDeck/releases/latest")
                .header("User-Agent", "TVDeckCompanion/$current")
                .get()
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext SelfUpdateInfo(current, null, null, false, "HTTP ${resp.code}")
                }
                val obj = JSONObject(resp.body?.string() ?: "{}")
                val tag = obj.optString("tag_name", "")
                val assets = obj.optJSONArray("assets") ?: JSONArray()
                var url: String? = null
                for (i in 0 until assets.length()) {
                    val a = assets.getJSONObject(i)
                    val name = a.optString("name", "")
                    if (name.startsWith("tvdeck-companion-") && name.endsWith(".apk")) {
                        url = a.optString("browser_download_url")
                        break
                    }
                }
                val avail = tag.isNotEmpty() && url != null && isNewerVersion(tag, current)
                SelfUpdateInfo(current, tag.ifEmpty { null }, url, avail)
            }
        } catch (t: Throwable) {
            SelfUpdateInfo(current, null, null, false, t.message ?: "Check failed")
        }
    }

    suspend fun downloadAndInstall(
        context: Context,
        url: String,
        onProgress: (Float) -> Unit
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        try {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val apkFile = File(dir, "tvdeck-companion-update.apk")
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "TVDeckCompanion/${BuildConfig.VERSION_NAME}")
                .get()
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext false to "Download failed (${resp.code})"
                val body = resp.body ?: return@withContext false to "Empty response"
                val total = body.contentLength()
                body.byteStream().use { inp ->
                    FileOutputStream(apkFile).use { out ->
                        val buf = ByteArray(32768)
                        var read = 0L
                        while (true) {
                            val n = inp.read(buf)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                            read += n
                            if (total > 0) onProgress((read.toFloat() / total).coerceIn(0f, 1f))
                        }
                    }
                }
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true to "Installing..."
        } catch (t: Throwable) {
            false to (t.message ?: "Update failed")
        }
    }

    private fun isNewerVersion(latestRaw: String, installedRaw: String): Boolean {
        val latest = latestRaw.trim().removePrefix("v").split(".", "-", "_").mapNotNull { it.toIntOrNull() }
        val installed = installedRaw.trim().removePrefix("v").split(".", "-", "_").mapNotNull { it.toIntOrNull() }
        if (latest.isEmpty() || installed.isEmpty()) return false
        val maxLen = maxOf(latest.size, installed.size)
        for (i in 0 until maxLen) {
            val l = latest.getOrElse(i) { 0 }
            val c = installed.getOrElse(i) { 0 }
            if (l > c) return true
            if (l < c) return false
        }
        return false
    }
}
