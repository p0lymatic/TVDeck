package app.p0lymatic.tvdeck.server

import android.content.Context
import app.p0lymatic.tvdeck.core.DeviceManager
import app.p0lymatic.tvdeck.core.toJsonArray
import fi.iki.elonen.NanoHTTPD
import fi.iki.elonen.NanoWSD
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.PipedInputStream
import java.io.PipedOutputStream

class WebServer(
    private val context: Context,
    private val dm: DeviceManager,
    port: Int
) : NanoWSD("0.0.0.0", port) {

    private val sseScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun openWebSocket(handshake: IHTTPSession): WebSocket {
        val authorized = isAuthorized(handshake)
        return RemoteWebSocket(handshake, authorized)
    }

    private inner class RemoteWebSocket(
        handshake: IHTTPSession,
        private val authorized: Boolean
    ) : WebSocket(handshake) {

        override fun onOpen() {
            if (!authorized) {
                try {
                    send("""{"ok":false,"error":"Unauthorized"}""")
                    close(WebSocketFrame.CloseCode.PolicyViolation, "Unauthorized", false)
                } catch (_: Exception) {}
            } else {
                try {
                    send("""{"ok":true,"type":"ready"}""")
                } catch (_: Exception) {}
            }
        }

        override fun onClose(code: WebSocketFrame.CloseCode?, reason: String?, initiatedByRemote: Boolean) {}

        override fun onMessage(message: WebSocketFrame) {
            if (!authorized) return
            try {
                val json = JSONObject(message.textPayload)
                val (ok, msg) = when (json.optString("type")) {
                    "key" -> runBlocking { dm.sendKey(json.optString("keyCode")) }
                    "text" -> runBlocking { dm.sendText(json.optString("text")) }
                    "power" -> runBlocking { dm.powerAction(json.optString("action")) }
                    "ping" -> true to "pong"
                    else -> false to "Unknown command"
                }
                send(JSONObject().put("ok", ok).put("type", "ack").put("message", msg).toString())
            } catch (e: Exception) {
                try {
                    send(JSONObject().put("ok", false).put("error", e.message ?: "Error").toString())
                } catch (_: Exception) {}
            }
        }

        override fun onPong(pong: WebSocketFrame?) {}
        override fun onException(exception: IOException?) {}
    }

    override fun serveHttp(session: IHTTPSession): Response {
        if (session.method == Method.OPTIONS) {
            return withCors(newFixedLengthResponse(Response.Status.OK, "text/plain", ""))
        }

        val rawUri = session.uri ?: "/"
        if (rawUri.startsWith("/api/")) {
            val normUri = if (rawUri.startsWith("/api/v1/")) {
                "/api/" + rawUri.removePrefix("/api/v1/")
            } else {
                rawUri
            }
            if (normUri != "/api/discovery" && !isAuthorized(session)) {
                return withCors(
                    newFixedLengthResponse(
                        Response.Status.UNAUTHORIZED,
                        "application/json; charset=utf-8",
                        """{"ok":false,"error":"Unauthorized"}"""
                    )
                )
            }
            return withCors(handleApi(session, normUri))
        }
        return serveStaticAsset(rawUri)
    }

    private fun isAuthorized(session: IHTTPSession): Boolean {
        val p = dm.getPreferences()
        if (!p.authRequired) return true
        val authHeader = session.headers["authorization"] ?: ""
        val bearer = if (authHeader.startsWith("Bearer ", ignoreCase = true)) {
            authHeader.substring(7).trim()
        } else ""
        val queryToken = session.parms["token"] ?: ""
        return bearer == p.apiToken || queryToken == p.apiToken
    }

    private fun handleApi(session: IHTTPSession, uri: String): Response {
        return try {
            when {
                uri == "/api/discovery" && session.method == Method.GET -> {
                    jsonOk(dm.getDiscoveryInfo().toJson())
                }
                uri == "/api/status" && session.method == Method.GET -> {
                    val status = runBlocking { dm.getSystemStatus() }
                    jsonOk(status.toJson())
                }
                uri == "/api/weather" && session.method == Method.GET -> {
                    val force = session.parms["force"] == "1"
                    val weather = runBlocking { dm.getWeather(force) }
                    jsonOk(weather.toJson())
                }
                uri == "/api/preferences" && session.method == Method.GET -> {
                    jsonOk(dm.getPreferences().toJson(includeToken = isAuthorized(session)))
                }
                uri == "/api/preferences" && session.method == Method.POST -> {
                    val body = readJsonBody(session)
                    val updated = dm.updatePreferences(
                        language = if (body.has("language")) body.optString("language") else null,
                        showGreeting = if (body.has("showGreeting")) body.optBoolean("showGreeting") else null,
                        showWeather = if (body.has("showWeather")) body.optBoolean("showWeather") else null,
                        weatherCity = if (body.has("weatherCity")) body.optString("weatherCity") else null,
                        authRequired = if (body.has("authRequired")) body.optBoolean("authRequired") else null,
                        autostartOnBoot = if (body.has("autostartOnBoot")) body.optBoolean("autostartOnBoot") else null,
                        keepWifiAwake = if (body.has("keepWifiAwake")) body.optBoolean("keepWifiAwake") else null,
                        watchdogLocalSend = if (body.has("watchdogLocalSend")) body.optBoolean("watchdogLocalSend") else null
                    )
                    jsonOk(updated.toJson())
                }
                uri == "/api/auth/regenerate" && session.method == Method.POST -> {
                    val token = dm.regenerateApiToken()
                    jsonOk(JSONObject().put("ok", true).put("apiToken", token))
                }
                uri == "/api/pinned-apps" && session.method == Method.GET -> {
                    val list = runBlocking { dm.getPinnedApps() }.map { it.toJson() }.toJsonArray()
                    jsonOk(JSONObject().put("items", list))
                }
                uri == "/api/pinned-apps/toggle" && session.method == Method.POST -> {
                    val body = readJsonBody(session)
                    val list = runBlocking { dm.togglePinnedApp(body.optString("packageName")) }
                        .map { it.toJson() }.toJsonArray()
                    jsonOk(JSONObject().put("ok", true).put("items", list))
                }
                uri == "/api/events" && session.method == Method.GET -> {
                    handleSse()
                }
                uri == "/api/adb/reconnect" && session.method == Method.POST -> {
                    val ok = runBlocking { dm.adb.reconnect() }
                    dm.notifyRefresh("adb")
                    jsonResult(ok, if (ok) "Connected" else (dm.adb.lastError.value ?: "Failed"))
                }
                uri == "/api/launchers" && session.method == Method.GET -> {
                    val list = runBlocking { dm.getLaunchers() }.map { it.toJson() }.toJsonArray()
                    jsonOk(JSONObject().put("items", list))
                }
                uri == "/api/launchers/select" && session.method == Method.POST -> {
                    val body = readJsonBody(session)
                    val (ok, msg) = runBlocking { dm.selectLauncher(body.optString("id")) }
                    jsonResult(ok, msg)
                }
                uri == "/api/services" && session.method == Method.GET -> {
                    val list = runBlocking { dm.getServices() }.map { it.toJson() }.toJsonArray()
                    jsonOk(JSONObject().put("items", list))
                }
                uri == "/api/services/toggle" && session.method == Method.POST -> {
                    val body = readJsonBody(session)
                    val (ok, msg) = runBlocking {
                        dm.toggleService(body.optString("packageName"), body.optBoolean("enable"))
                    }
                    jsonResult(ok, msg)
                }
                uri == "/api/services/preset" && session.method == Method.POST -> {
                    val body = readJsonBody(session)
                    val (ok, msg) = runBlocking { dm.applyServicePreset(body.optString("preset")) }
                    jsonResult(ok, msg)
                }
                uri == "/api/network" && session.method == Method.GET -> {
                    val net = runBlocking { dm.getNetworkStatus() }
                    jsonOk(net.toJson())
                }
                uri == "/api/network/dns" && session.method == Method.POST -> {
                    val body = readJsonBody(session)
                    val (ok, msg) = runBlocking {
                        dm.setPrivateDns(body.optString("mode"), body.optString("hostname"))
                    }
                    jsonResult(ok, msg)
                }
                uri == "/api/network/app-action" && session.method == Method.POST -> {
                    val body = readJsonBody(session)
                    val (ok, msg) = runBlocking {
                        dm.networkAppAction(body.optString("target"), body.optString("action"))
                    }
                    jsonResult(ok, msg)
                }
                uri == "/api/apps" && session.method == Method.GET -> {
                    val list = runBlocking { dm.getInstalledApps() }.map { it.toJson() }.toJsonArray()
                    jsonOk(JSONObject().put("items", list))
                }
                uri == "/api/apps/action" && session.method == Method.POST -> {
                    val body = readJsonBody(session)
                    val (ok, msg) = runBlocking {
                        dm.appAction(body.optString("packageName"), body.optString("action"))
                    }
                    jsonResult(ok, msg)
                }
                uri == "/api/apps/install" && session.method == Method.POST -> {
                    handleApkUpload(session)
                }
                uri == "/api/foss" && session.method == Method.GET -> {
                    val list = runBlocking { dm.fossUpdater.checkAll() }.map { it.toJson() }.toJsonArray()
                    jsonOk(JSONObject().put("items", list))
                }
                uri == "/api/foss/update" && session.method == Method.POST -> {
                    val body = readJsonBody(session)
                    val (ok, msg) = runBlocking { dm.updateFossApp(body.optString("id")) }
                    jsonResult(ok, msg)
                }
                uri == "/api/remote/key" && session.method == Method.POST -> {
                    val body = readJsonBody(session)
                    val (ok, msg) = runBlocking { dm.sendKey(body.optString("keyCode")) }
                    jsonResult(ok, msg)
                }
                uri == "/api/remote/text" && session.method == Method.POST -> {
                    val body = readJsonBody(session)
                    val (ok, msg) = runBlocking { dm.sendText(body.optString("text")) }
                    jsonResult(ok, msg)
                }
                uri == "/api/remote/power" && session.method == Method.POST -> {
                    val body = readJsonBody(session)
                    val (ok, msg) = runBlocking { dm.powerAction(body.optString("action")) }
                    jsonResult(ok, msg)
                }
                uri == "/api/screen.png" && session.method == Method.GET -> {
                    val png = runBlocking { dm.captureScreenshotPng() }
                    if (png == null || png.isEmpty()) {
                        newFixedLengthResponse(Response.Status.SERVICE_UNAVAILABLE, "text/plain", "Screenshot unavailable")
                    } else {
                        newFixedLengthResponse(Response.Status.OK, "image/png", ByteArrayInputStream(png), png.size.toLong()).apply {
                            addHeader("Cache-Control", "no-store")
                        }
                    }
                }
                uri == "/api/qol" && session.method == Method.GET -> {
                    val qol = runBlocking { dm.getQolSettings() }
                    jsonOk(qol.toJson())
                }
                uri == "/api/qol/animations" && session.method == Method.POST -> {
                    val body = readJsonBody(session)
                    val (ok, msg) = runBlocking { dm.setAnimationScale(body.optDouble("scale", 0.5).toFloat()) }
                    jsonResult(ok, msg)
                }
                uri == "/api/qol/trim-cache" && session.method == Method.POST -> {
                    val (ok, msg) = runBlocking { dm.trimCaches() }
                    jsonResult(ok, msg)
                }
                uri == "/api/config/export" && session.method == Method.GET -> {
                    val profile = runBlocking { dm.exportProfile() }
                    jsonOk(profile)
                }
                uri == "/api/config/import" && session.method == Method.POST -> {
                    val body = readJsonBody(session)
                    val (ok, msg) = runBlocking { dm.importProfile(body) }
                    jsonResult(ok, msg)
                }
                else -> newFixedLengthResponse(Response.Status.NOT_FOUND, "application/json", """{"ok":false,"error":"Not found"}""")
            }
        } catch (e: Exception) {
            newFixedLengthResponse(
                Response.Status.INTERNAL_ERROR,
                "application/json",
                JSONObject().put("ok", false).put("error", e.message ?: "Internal error").toString()
            )
        }
    }

    private fun handleSse(): Response {
        val pipedOut = PipedOutputStream()
        val pipedIn = PipedInputStream(pipedOut, 16384)

        val job = sseScope.launch {
            try {
                pipedOut.write("event: status\ndata: {\"type\":\"connected\"}\n\n".toByteArray())
                pipedOut.flush()
                dm.events.collect { reason ->
                    val payload = JSONObject().put("type", reason).toString()
                    pipedOut.write("event: status\ndata: $payload\n\n".toByteArray())
                    pipedOut.flush()
                }
            } catch (_: Exception) {
                try { pipedOut.close() } catch (_: Exception) {}
            }
        }

        sseScope.launch {
            try {
                while (job.isActive) {
                    delay(15000)
                    pipedOut.write(": ping\n\n".toByteArray())
                    pipedOut.flush()
                }
            } catch (_: Exception) {
                job.cancel()
                try { pipedOut.close() } catch (_: Exception) {}
            }
        }

        return newChunkedResponse(Response.Status.OK, "text/event-stream; charset=utf-8", pipedIn).apply {
            addHeader("Cache-Control", "no-cache")
            addHeader("Connection", "keep-alive")
            addHeader("X-Accel-Buffering", "no")
        }
    }

    private fun handleApkUpload(session: IHTTPSession): Response {
        val lenStr = session.headers["content-length"]
        val contentLength = lenStr?.toLongOrNull() ?: -1L
        if (contentLength <= 0) {
            return jsonResult(false, "Missing Content-Length for APK upload")
        }
        val tempFile = File(context.cacheDir, "sideload_${System.currentTimeMillis()}.apk")
        return try {
            val inp = session.inputStream
            val buf = ByteArray(65536)
            var remaining = contentLength
            FileOutputStream(tempFile).use { out ->
                while (remaining > 0) {
                    val toRead = minOf(buf.size.toLong(), remaining).toInt()
                    val n = inp.read(buf, 0, toRead)
                    if (n <= 0) break
                    out.write(buf, 0, n)
                    remaining -= n
                }
            }
            val (ok, msg) = runBlocking { dm.installApkFile(tempFile) }
            jsonResult(ok, msg)
        } finally {
            tempFile.delete()
        }
    }

    private fun readJsonBody(session: IHTTPSession): JSONObject {
        val len = session.headers["content-length"]?.toIntOrNull() ?: 0
        if (len <= 0) return JSONObject()
        val buf = ByteArray(len)
        var read = 0
        val inp = session.inputStream
        while (read < len) {
            val n = inp.read(buf, read, len - read)
            if (n <= 0) break
            read += n
        }
        val text = String(buf, 0, read, Charsets.UTF_8)
        return if (text.isBlank()) JSONObject() else JSONObject(text)
    }

    private fun serveStaticAsset(rawUri: String): Response {
        val clean = rawUri.trimStart('/').ifEmpty { "index.html" }
        val assetPath = "web/$clean"
        val stream = try {
            context.assets.open(assetPath)
        } catch (_: Exception) {
            try {
                context.assets.open("web/index.html")
            } catch (_: Exception) {
                return newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain", "Web UI not bundled")
            }
        }
        val mime = when {
            clean.endsWith(".html") || !clean.contains(".") -> "text/html; charset=utf-8"
            clean.endsWith(".js") -> "application/javascript; charset=utf-8"
            clean.endsWith(".css") -> "text/css; charset=utf-8"
            clean.endsWith(".svg") -> "image/svg+xml"
            clean.endsWith(".png") -> "image/png"
            clean.endsWith(".json") -> "application/json"
            else -> "application/octet-stream"
        }
        return newChunkedResponse(Response.Status.OK, mime, stream)
    }

    private fun jsonOk(obj: JSONObject): Response {
        return newFixedLengthResponse(Response.Status.OK, "application/json; charset=utf-8", obj.toString())
    }

    private fun jsonResult(ok: Boolean, message: String): Response {
        val obj = JSONObject().put("ok", ok).put("message", message)
        val status = if (ok) Response.Status.OK else Response.Status.BAD_REQUEST
        return newFixedLengthResponse(status, "application/json; charset=utf-8", obj.toString())
    }

    private fun withCors(resp: Response): Response {
        resp.addHeader("Access-Control-Allow-Origin", "*")
        resp.addHeader("Access-Control-Allow-Methods", "GET, POST, OPTIONS")
        resp.addHeader("Access-Control-Allow-Headers", "Content-Type, Authorization")
        return resp
    }
}
