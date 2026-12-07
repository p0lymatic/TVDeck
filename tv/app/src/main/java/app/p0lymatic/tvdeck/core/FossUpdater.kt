package app.p0lymatic.tvdeck.core

import android.content.Context
import android.content.pm.PackageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

class FossUpdater(private val context: Context) {
    @Volatile
    private var cachedList: List<FossAppStatus>? = null
    @Volatile
    private var cachedAt: Long = 0L

    data class FossSpec(
        val id: String,
        val name: String,
        val packageName: String,
        val source: String, // "github" | "gitlab"
        val repo: String,
        val assetMatcher: (String) -> Boolean
    )

    private val specs = listOf(
        FossSpec(
            id = "tvdeck",
            name = "TVDeck",
            packageName = "app.p0lymatic.tvdeck",
            source = "github",
            repo = "p0lymatic/TVDeck",
            assetMatcher = { it.startsWith("tvdeck-tv-") && it.endsWith(".apk") }
        ),
        FossSpec(
            id = "flauncher",
            name = "FLauncher",
            packageName = "me.efesser.flauncher",
            source = "gitlab",
            repo = "26632151",
            assetMatcher = { it.endsWith(".apk") }
        ),
        FossSpec(
            id = "flclash",
            name = "FlClash",
            packageName = "com.follow.clash",
            source = "github",
            repo = "chen08209/FlClash",
            assetMatcher = { it.endsWith("armv7.apk") && !it.contains("-dev-") }
        ),
        FossSpec(
            id = "localsend",
            name = "LocalSend",
            packageName = "org.localsend.localsend_app",
            source = "github",
            repo = "localsend/localsend",
            assetMatcher = { it.endsWith("arm32v7.apk") }
        ),
        FossSpec(
            id = "smarttube",
            name = "SmartTube",
            packageName = "org.smarttube.stable",
            source = "github",
            repo = "yuliskov/SmartTube",
            assetMatcher = { it.endsWith("armeabi-v7a.apk") }
        ),
        FossSpec(
            id = "tvbro",
            name = "TV Bro",
            packageName = "com.phlox.tvwebbrowser",
            source = "github",
            repo = "truefedex/tv-bro",
            assetMatcher = { it.endsWith("geckoExcluded.apk") }
        ),
        FossSpec(
            id = "nova",
            name = "Nova Video Player",
            packageName = "org.courville.nova",
            source = "github",
            repo = "nova-video-player/aos-AVP",
            assetMatcher = { it.endsWith("armeabi-v7a-release.apk") }
        )
    )

    suspend fun checkAll(force: Boolean = false): List<FossAppStatus> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val prev = cachedList
        if (!force && prev != null && (now - cachedAt) < 15 * 60 * 1000L) {
            return@withContext prev
        }
        val res = coroutineScope {
            specs.map { async { checkOne(it) } }.awaitAll()
        }
        cachedList = res
        cachedAt = System.currentTimeMillis()
        res
    }

    fun invalidateCache() {
        cachedList = null
    }

    suspend fun getSpecById(id: String): FossAppStatus? = withContext(Dispatchers.IO) {
        specs.firstOrNull { it.id == id }?.let { checkOne(it) }
    }

    private fun checkOne(spec: FossSpec): FossAppStatus {
        val installedVer = getInstalledVersion(spec.packageName)
        return try {
            val (tag, url) = if (spec.source == "gitlab") {
                fetchGitLabLatest(spec.repo, spec.assetMatcher)
            } else {
                fetchGitHubLatest(spec.repo, spec.assetMatcher)
            }
            val updateAvail = installedVer == null || (tag.isNotEmpty() && isNewerVersion(tag, installedVer))
            FossAppStatus(
                id = spec.id,
                name = spec.name,
                packageName = spec.packageName,
                installedVersion = installedVer,
                latestVersion = tag,
                downloadUrl = url,
                updateAvailable = updateAvail
            )
        } catch (e: Exception) {
            FossAppStatus(
                id = spec.id,
                name = spec.name,
                packageName = spec.packageName,
                installedVersion = installedVer,
                latestVersion = null,
                downloadUrl = null,
                updateAvailable = false,
                error = e.message ?: "Fetch failed"
            )
        }
    }

    suspend fun downloadApk(url: String, destFile: File): Boolean = withContext(Dispatchers.IO) {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 15000
            readTimeout = 60000
            setRequestProperty("User-Agent", "TVDeck/1.0")
        }
        conn.inputStream.use { inp ->
            FileOutputStream(destFile).use { out ->
                inp.copyTo(out)
            }
        }
        destFile.length() > 100_000
    }

    private fun fetchGitHubLatest(repo: String, matcher: (String) -> Boolean): Pair<String, String?> {
        val jsonText = httpGet("https://api.github.com/repos/$repo/releases/latest")
        val obj = JSONObject(jsonText)
        val tag = obj.optString("tag_name", "")
        val assets = obj.optJSONArray("assets") ?: JSONArray()
        var url: String? = null
        for (i in 0 until assets.length()) {
            val asset = assets.getJSONObject(i)
            val name = asset.optString("name", "")
            if (matcher(name)) {
                url = asset.optString("browser_download_url")
                break
            }
        }
        return tag to url
    }

    private fun fetchGitLabLatest(projectId: String, matcher: (String) -> Boolean): Pair<String, String?> {
        val jsonText = httpGet("https://gitlab.com/api/v4/projects/$projectId/releases")
        val arr = JSONArray(jsonText)
        if (arr.length() == 0) return "" to null
        val obj = arr.getJSONObject(0)
        val tag = obj.optString("tag_name", "")
        val links = obj.optJSONObject("assets")?.optJSONArray("links") ?: JSONArray()
        var url: String? = null
        for (i in 0 until links.length()) {
            val link = links.getJSONObject(i)
            val name = link.optString("name", "")
            if (matcher(name)) {
                url = link.optString("url")
                break
            }
        }
        return tag to url
    }

    private fun httpGet(url: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10000
            readTimeout = 15000
            setRequestProperty("User-Agent", "TVDeck/1.0")
        }
        return conn.inputStream.bufferedReader().use { it.readText() }
    }

    private fun getInstalledVersion(pkg: String): String? {
        return try {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(pkg, 0).versionName
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
    }

    private fun normalizeVersion(v: String): String {
        return v.trim().removePrefix("v").removeSuffix("s").trim()
    }

    private fun isNewerVersion(latestRaw: String, installedRaw: String): Boolean {
        val latest = normalizeVersion(latestRaw).split(".", "-", "_").mapNotNull { it.toIntOrNull() }
        val installed = normalizeVersion(installedRaw).split(".", "-", "_").mapNotNull { it.toIntOrNull() }
        if (latest.isEmpty() || installed.isEmpty()) {
            return normalizeVersion(latestRaw) != normalizeVersion(installedRaw)
        }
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
