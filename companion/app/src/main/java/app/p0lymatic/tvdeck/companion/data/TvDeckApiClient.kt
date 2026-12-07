package app.p0lymatic.tvdeck.companion.data

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.BufferedSink
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class TvDeckApiClient {
    private val http = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build()

    @Volatile
    var device: TvDevice? = null

    private fun baseUrl(): String {
        val d = device ?: throw IllegalStateException("No TV selected")
        return "http://${d.host}:${d.port}"
    }

    private fun reqBuilder(path: String): Request.Builder {
        val d = device ?: throw IllegalStateException("No TV selected")
        val b = Request.Builder().url("${baseUrl()}$path")
        if (d.token.isNotEmpty()) {
            b.header("Authorization", "Bearer ${d.token}")
        }
        return b
    }

    private suspend fun getJson(path: String): JSONObject = withContext(Dispatchers.IO) {
        http.newCall(reqBuilder(path).get().build()).execute().use { resp ->
            if (resp.code == 401) throw SecurityException("UNAUTHORIZED")
            val body = resp.body?.string() ?: "{}"
            JSONObject(body)
        }
    }

    private suspend fun postJson(path: String, payload: JSONObject = JSONObject()): Pair<Boolean, String> =
        withContext(Dispatchers.IO) {
            try {
                val body = payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
                http.newCall(reqBuilder(path).post(body).build()).execute().use { resp ->
                    if (resp.code == 401) return@withContext false to "UNAUTHORIZED"
                    val text = resp.body?.string() ?: "{}"
                    val obj = try { JSONObject(text) } catch (_: Exception) { JSONObject() }
                    val ok = obj.optBoolean("ok", resp.isSuccessful)
                    val msg = obj.optString("message", obj.optString("error", if (ok) "OK" else "Error"))
                    ok to msg
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                false to (t.message ?: "Network error")
            }
        }

    suspend fun getStatus(): SystemStatus {
        val o = getJson("/api/v1/status")
        return SystemStatus(
            model = o.optString("model", "Android TV"),
            androidVersion = o.optString("androidVersion", ""),
            sdk = o.optInt("sdk", 30),
            abi = o.optString("abi", ""),
            ipAddress = o.optString("ipAddress", ""),
            webPort = o.optInt("webPort", 8888),
            adbState = o.optString("adbState", "DISCONNECTED"),
            adbError = o.optString("adbError", "").takeIf { it.isNotEmpty() && it != "null" },
            ramUsedMb = o.optLong("ramUsedMb", 0),
            ramTotalMb = o.optLong("ramTotalMb", 1),
            storageUsedMb = o.optLong("storageUsedMb", 0),
            storageTotalMb = o.optLong("storageTotalMb", 1),
            storageFreeMb = o.optLong("storageFreeMb", 0)
        )
    }

    suspend fun getWeather(force: Boolean = false): WeatherInfo {
        val o = getJson("/api/v1/weather${if (force) "?force=1" else ""}")
        return WeatherInfo(
            location = o.optString("location", ""),
            tempC = o.optInt("tempC", 0),
            feelsLikeC = o.optInt("feelsLikeC", 0),
            description = o.optString("description", ""),
            iconEmoji = o.optString("iconEmoji", "🌤️"),
            enabled = o.optBoolean("enabled", false),
            error = o.optString("error", "").takeIf { it.isNotEmpty() && it != "null" }
        )
    }

    suspend fun getPreferences(): UserPreferences {
        val o = getJson("/api/v1/preferences")
        return UserPreferences(
            language = o.optString("language", "ru"),
            showGreeting = o.optBoolean("showGreeting", true),
            showWeather = o.optBoolean("showWeather", true),
            weatherCity = o.optString("weatherCity", ""),
            authRequired = o.optBoolean("authRequired", false),
            webServerPort = o.optInt("webServerPort", 8888),
            autostartOnBoot = o.optBoolean("autostartOnBoot", true)
        )
    }

    suspend fun updatePreferences(patch: JSONObject): UserPreferences {
        val body = patch.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
        return withContext(Dispatchers.IO) {
            http.newCall(reqBuilder("/api/v1/preferences").post(body).build()).execute().use { resp ->
                val o = JSONObject(resp.body?.string() ?: "{}")
                UserPreferences(
                    language = o.optString("language", "ru"),
                    showGreeting = o.optBoolean("showGreeting", true),
                    showWeather = o.optBoolean("showWeather", true),
                    weatherCity = o.optString("weatherCity", ""),
                    authRequired = o.optBoolean("authRequired", false),
                    webServerPort = o.optInt("webServerPort", 8888),
                    autostartOnBoot = o.optBoolean("autostartOnBoot", true)
                )
            }
        }
    }

    suspend fun getPinnedApps(): List<PinnedAppItem> {
        val arr = getJson("/api/v1/pinned-apps").optJSONArray("items") ?: return emptyList()
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            PinnedAppItem(
                packageName = o.getString("packageName"),
                label = o.getString("label"),
                installed = o.optBoolean("installed", true),
                running = o.optBoolean("running", false)
            )
        }
    }

    suspend fun togglePinnedApp(pkg: String): Boolean =
        postJson("/api/v1/pinned-apps/toggle", JSONObject().put("packageName", pkg)).first

    suspend fun getLaunchers(): List<LauncherInfo> {
        val arr = getJson("/api/v1/launchers").optJSONArray("items") ?: return emptyList()
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            LauncherInfo(
                id = o.getString("id"),
                label = o.getString("label"),
                packageName = o.getString("packageName"),
                installed = o.optBoolean("installed", false),
                active = o.optBoolean("active", false)
            )
        }
    }

    suspend fun selectLauncher(id: String) = postJson("/api/v1/launchers/select", JSONObject().put("id", id))

    suspend fun getServices(): List<ServiceItem> {
        val arr = getJson("/api/v1/services").optJSONArray("items") ?: return emptyList()
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            ServiceItem(
                packageName = o.getString("packageName"),
                label = o.getString("label"),
                category = o.getString("category"),
                description = o.optString("description", ""),
                enabled = o.optBoolean("enabled", false),
                installed = o.optBoolean("installed", false)
            )
        }
    }

    suspend fun toggleService(pkg: String, enable: Boolean) =
        postJson("/api/v1/services/toggle", JSONObject().put("packageName", pkg).put("enable", enable))

    suspend fun applyPreset(preset: String) =
        postJson("/api/v1/services/preset", JSONObject().put("preset", preset))

    suspend fun getNetwork(): NetworkStatus {
        val o = getJson("/api/v1/network")
        return NetworkStatus(
            privateDnsMode = o.optString("privateDnsMode", "off"),
            privateDnsHost = o.optString("privateDnsHost", ""),
            flclashInstalled = o.optBoolean("flclashInstalled", false),
            flclashRunning = o.optBoolean("flclashRunning", false),
            vpnTunnelActive = o.optBoolean("vpnTunnelActive", false),
            localSendInstalled = o.optBoolean("localSendInstalled", false),
            localSendRunning = o.optBoolean("localSendRunning", false),
            localSendPortOpen = o.optBoolean("localSendPortOpen", false),
            localSendWhitelisted = o.optBoolean("localSendWhitelisted", false)
        )
    }

    suspend fun setDns(mode: String, hostname: String = "") =
        postJson("/api/v1/network/dns", JSONObject().put("mode", mode).put("hostname", hostname))

    suspend fun networkAppAction(target: String, action: String) =
        postJson("/api/v1/network/app-action", JSONObject().put("target", target).put("action", action))

    suspend fun getApps(): List<AppInfo> {
        val arr = getJson("/api/v1/apps").optJSONArray("items") ?: return emptyList()
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            AppInfo(
                packageName = o.getString("packageName"),
                label = o.getString("label"),
                versionName = o.optString("versionName", ""),
                isSystem = o.optBoolean("isSystem", false),
                enabled = o.optBoolean("enabled", true)
            )
        }
    }

    suspend fun appAction(pkg: String, action: String) =
        postJson("/api/v1/apps/action", JSONObject().put("packageName", pkg).put("action", action))

    suspend fun getFoss(): List<FossAppStatus> {
        val arr = getJson("/api/v1/foss").optJSONArray("items") ?: return emptyList()
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            FossAppStatus(
                id = o.getString("id"),
                name = o.getString("name"),
                packageName = o.getString("packageName"),
                installedVersion = o.optString("installedVersion", "").takeIf { it.isNotEmpty() && it != "null" },
                latestVersion = o.optString("latestVersion", "").takeIf { it.isNotEmpty() && it != "null" },
                downloadUrl = o.optString("downloadUrl", "").takeIf { it.isNotEmpty() && it != "null" },
                updateAvailable = o.optBoolean("updateAvailable", false),
                error = o.optString("error", "").takeIf { it.isNotEmpty() && it != "null" }
            )
        }
    }

    suspend fun updateFoss(id: String) = postJson("/api/v1/foss/update", JSONObject().put("id", id))

    suspend fun getQol(): QolSettings {
        val o = getJson("/api/v1/qol")
        return QolSettings(
            animationScale = o.optDouble("animationScale", 1.0).toFloat(),
            webServerPort = o.optInt("webServerPort", 8888),
            autostartOnBoot = o.optBoolean("autostartOnBoot", true)
        )
    }

    suspend fun setAnimations(scale: Float) =
        postJson("/api/v1/qol/animations", JSONObject().put("scale", scale.toDouble()))

    suspend fun trimCache() = postJson("/api/v1/qol/trim-cache")
    suspend fun reconnectAdb() = postJson("/api/v1/adb/reconnect")
    suspend fun sendKey(keyCode: String) = postJson("/api/v1/remote/key", JSONObject().put("keyCode", keyCode))
    suspend fun sendText(text: String) = postJson("/api/v1/remote/text", JSONObject().put("text", text))
    suspend fun power(action: String) = postJson("/api/v1/remote/power", JSONObject().put("action", action))

    suspend fun fetchScreenshot(): Bitmap? = withContext(Dispatchers.IO) {
        try {
            http.newCall(reqBuilder("/api/v1/screen.png?t=${System.currentTimeMillis()}").get().build()).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val bytes = resp.body?.bytes() ?: return@withContext null
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun uploadApk(
        resolver: ContentResolver,
        uri: Uri,
        onProgress: (Float) -> Unit
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        try {
            var totalSize = -1L
            resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) totalSize = c.getLong(0)
            }
            val body = object : RequestBody() {
                override fun contentType() = "application/octet-stream".toMediaType()
                override fun contentLength(): Long = totalSize
                override fun writeTo(sink: BufferedSink) {
                    resolver.openInputStream(uri)?.use { inp ->
                        val buf = ByteArray(65536)
                        var sent = 0L
                        while (true) {
                            val n = inp.read(buf)
                            if (n <= 0) break
                            sink.write(buf, 0, n)
                            sent += n
                            if (totalSize > 0) {
                                onProgress((sent.toFloat() / totalSize).coerceIn(0f, 1f))
                            }
                        }
                    }
                }
            }
            http.newCall(reqBuilder("/api/v1/apps/install").post(body).build()).execute().use { resp ->
                val obj = try { JSONObject(resp.body?.string() ?: "{}") } catch (_: Exception) { JSONObject() }
                val ok = obj.optBoolean("ok", resp.isSuccessful)
                val msg = obj.optString("message", if (ok) "Installed" else "Install failed")
                ok to msg
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            false to (t.message ?: "Upload failed")
        }
    }

    fun openRemoteWebSocket(): RemoteWebSocketClient = RemoteWebSocketClient(http) { device }
}

class RemoteWebSocketClient(
    private val http: OkHttpClient,
    private val deviceProvider: () -> TvDevice?
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var ws: WebSocket? = null
    private var reconnectJob: Job? = null
    private var retryDelayMs = 2000L

    @Volatile
    private var shouldBeConnected = false

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected

    fun connect() {
        shouldBeConnected = true
        retryDelayMs = 2000L
        reconnectJob?.cancel()
        openSocket()
    }

    fun ensureConnected() {
        if (!_connected.value && deviceProvider() != null) {
            connect()
        }
    }

    private fun openSocket() {
        val d = deviceProvider() ?: return
        ws?.close(1000, "reconnect")
        val tokenQs = if (d.token.isNotEmpty()) "?token=${d.token}" else ""
        val req = Request.Builder().url("ws://${d.host}:${d.port}/ws/remote$tokenQs").build()
        ws = http.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                retryDelayMs = 2000L
                _connected.value = true
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                _connected.value = false
                scheduleReconnect()
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                _connected.value = false
                scheduleReconnect()
            }
        })
    }

    private fun scheduleReconnect() {
        if (!shouldBeConnected || deviceProvider() == null) return
        if (reconnectJob?.isActive == true) return
        reconnectJob = scope.launch {
            delay(retryDelayMs)
            retryDelayMs = (retryDelayMs * 2).coerceAtMost(10000L)
            if (shouldBeConnected && !_connected.value) {
                openSocket()
            }
        }
    }

    fun sendKey(keyCode: String): Boolean {
        val s = ws ?: return false
        return try {
            s.send(JSONObject().put("type", "key").put("keyCode", keyCode).toString())
        } catch (_: Throwable) {
            false
        }
    }

    fun sendText(text: String): Boolean {
        val s = ws ?: return false
        return try {
            s.send(JSONObject().put("type", "text").put("text", text).toString())
        } catch (_: Throwable) {
            false
        }
    }

    fun sendPower(action: String): Boolean {
        val s = ws ?: return false
        return try {
            s.send(JSONObject().put("type", "power").put("action", action).toString())
        } catch (_: Throwable) {
            false
        }
    }

    fun close() {
        shouldBeConnected = false
        reconnectJob?.cancel()
        try { ws?.close(1000, "closed") } catch (_: Throwable) {}
        ws = null
        _connected.value = false
    }
}
