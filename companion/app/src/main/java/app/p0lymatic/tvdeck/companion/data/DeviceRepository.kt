package app.p0lymatic.tvdeck.companion.data

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

class DeviceRepository(context: Context) {
    private val prefs = context.getSharedPreferences("tvdeck_companion", Context.MODE_PRIVATE)

    fun getThemeMode(): ThemeMode {
        val raw = prefs.getString("theme_mode", ThemeMode.SYSTEM.name) ?: ThemeMode.SYSTEM.name
        return try {
            ThemeMode.valueOf(raw)
        } catch (_: Exception) {
            ThemeMode.SYSTEM
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString("theme_mode", mode.name).apply()
    }

    fun isRemoteBackToTv(): Boolean = prefs.getBoolean("remote_back_to_tv", true)

    fun setRemoteBackToTv(enabled: Boolean) {
        prefs.edit().putBoolean("remote_back_to_tv", enabled).apply()
    }

    fun getSavedDevices(): List<TvDevice> {
        val raw = prefs.getString("devices", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                TvDevice(
                    id = o.getString("id"),
                    name = o.getString("name"),
                    host = o.getString("host"),
                    port = o.optInt("port", 8888),
                    token = o.optString("token", ""),
                    authRequired = o.optBoolean("authRequired", false)
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveDevice(device: TvDevice): List<TvDevice> {
        val list = getSavedDevices().toMutableList()
        val idx = list.indexOfFirst { it.id == device.id || (it.host == device.host && it.port == device.port) }
        val merged = if (idx >= 0) {
            val prev = list[idx]
            device.copy(
                token = device.token.ifEmpty { prev.token },
                name = device.name.ifEmpty { prev.name }
            ).also { list[idx] = it }
        } else {
            device.also { list.add(0, it) }
        }
        val arr = JSONArray()
        list.forEach { d ->
            arr.put(JSONObject().apply {
                put("id", d.id)
                put("name", d.name)
                put("host", d.host)
                put("port", d.port)
                put("token", d.token)
                put("authRequired", d.authRequired)
            })
        }
        prefs.edit().putString("devices", arr.toString()).putString("active_id", merged.id).apply()
        return list
    }

    fun removeDevice(id: String): List<TvDevice> {
        val list = getSavedDevices().filterNot { it.id == id }
        val arr = JSONArray()
        list.forEach { d ->
            arr.put(JSONObject().apply {
                put("id", d.id)
                put("name", d.name)
                put("host", d.host)
                put("port", d.port)
                put("token", d.token)
                put("authRequired", d.authRequired)
            })
        }
        val ed = prefs.edit().putString("devices", arr.toString())
        if (getActiveDeviceId() == id) {
            ed.putString("active_id", list.firstOrNull()?.id ?: "")
        }
        ed.apply()
        return list
    }

    fun getActiveDeviceId(): String? = prefs.getString("active_id", null)?.takeIf { it.isNotEmpty() }

    fun setActiveDevice(id: String) {
        prefs.edit().putString("active_id", id).apply()
    }

    fun getActiveDevice(): TvDevice? {
        val list = getSavedDevices()
        val activeId = getActiveDeviceId()
        return list.firstOrNull { it.id == activeId } ?: list.firstOrNull()
    }

    fun parseQrOrUrl(raw: String): TvDevice? {
        val trimmed = raw.trim()
        return try {
            val uri = Uri.parse(trimmed)
            if (uri.scheme == "tvdeck" && uri.host == "pair") {
                val host = uri.getQueryParameter("host") ?: return null
                val port = uri.getQueryParameter("port")?.toIntOrNull() ?: 8888
                val token = uri.getQueryParameter("token") ?: ""
                TvDevice(
                    id = "$host:$port",
                    name = "TVDeck ($host)",
                    host = host,
                    port = port,
                    token = token,
                    authRequired = token.isNotEmpty()
                )
            } else if (uri.scheme == "http" || uri.scheme == "https") {
                val host = uri.host ?: return null
                val port = if (uri.port > 0) uri.port else 8888
                TvDevice(
                    id = "$host:$port",
                    name = "TVDeck ($host)",
                    host = host,
                    port = port
                )
            } else {
                val parts = trimmed.split(":")
                val host = parts[0].trim()
                if (host.isEmpty()) return null
                val port = parts.getOrNull(1)?.toIntOrNull() ?: 8888
                TvDevice(id = "$host:$port", name = "TVDeck ($host)", host = host, port = port)
            }
        } catch (_: Exception) {
            null
        }
    }
}
