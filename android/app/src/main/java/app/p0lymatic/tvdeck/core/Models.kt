package app.p0lymatic.tvdeck.core

import org.json.JSONArray
import org.json.JSONObject

data class SystemStatus(
    val model: String,
    val androidVersion: String,
    val sdk: Int,
    val abi: String,
    val ipAddress: String,
    val webPort: Int,
    val adbState: String,
    val adbError: String?,
    val ramUsedMb: Long,
    val ramTotalMb: Long,
    val storageUsedMb: Long,
    val storageTotalMb: Long,
    val storageFreeMb: Long,
    val tempCelsius: Int?,
    val uptimeSeconds: Long
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("model", model)
        put("androidVersion", androidVersion)
        put("sdk", sdk)
        put("abi", abi)
        put("ipAddress", ipAddress)
        put("webPort", webPort)
        put("adbState", adbState)
        put("adbError", adbError ?: JSONObject.NULL)
        put("ramUsedMb", ramUsedMb)
        put("ramTotalMb", ramTotalMb)
        put("storageUsedMb", storageUsedMb)
        put("storageTotalMb", storageTotalMb)
        put("storageFreeMb", storageFreeMb)
        put("tempCelsius", tempCelsius ?: JSONObject.NULL)
        put("uptimeSeconds", uptimeSeconds)
    }
}

data class LauncherInfo(
    val id: String,
    val label: String,
    val packageName: String,
    val activityName: String,
    val installed: Boolean,
    val active: Boolean
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("label", label)
        put("packageName", packageName)
        put("activityName", activityName)
        put("installed", installed)
        put("active", active)
    }
}

data class ServiceItem(
    val packageName: String,
    val label: String,
    val category: String,
    val description: String,
    val enabled: Boolean,
    val installed: Boolean
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("packageName", packageName)
        put("label", label)
        put("category", category)
        put("description", description)
        put("enabled", enabled)
        put("installed", installed)
    }
}

data class NetworkStatus(
    val privateDnsMode: String,
    val privateDnsHost: String,
    val flclashInstalled: Boolean,
    val flclashRunning: Boolean,
    val vpnTunnelActive: Boolean,
    val localSendInstalled: Boolean,
    val localSendRunning: Boolean,
    val localSendPortOpen: Boolean,
    val localSendWhitelisted: Boolean
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("privateDnsMode", privateDnsMode)
        put("privateDnsHost", privateDnsHost)
        put("flclashInstalled", flclashInstalled)
        put("flclashRunning", flclashRunning)
        put("vpnTunnelActive", vpnTunnelActive)
        put("localSendInstalled", localSendInstalled)
        put("localSendRunning", localSendRunning)
        put("localSendPortOpen", localSendPortOpen)
        put("localSendWhitelisted", localSendWhitelisted)
    }
}

data class AppInfo(
    val packageName: String,
    val label: String,
    val versionName: String,
    val isSystem: Boolean,
    val enabled: Boolean
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("packageName", packageName)
        put("label", label)
        put("versionName", versionName)
        put("isSystem", isSystem)
        put("enabled", enabled)
    }
}

data class FossAppStatus(
    val id: String,
    val name: String,
    val packageName: String,
    val installedVersion: String?,
    val latestVersion: String?,
    val downloadUrl: String?,
    val updateAvailable: Boolean,
    val error: String? = null
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("packageName", packageName)
        put("installedVersion", installedVersion ?: JSONObject.NULL)
        put("latestVersion", latestVersion ?: JSONObject.NULL)
        put("downloadUrl", downloadUrl ?: JSONObject.NULL)
        put("updateAvailable", updateAvailable)
        put("error", error ?: JSONObject.NULL)
    }
}

data class QolSettings(
    val animationScale: Float,
    val webServerPort: Int,
    val autostartOnBoot: Boolean
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("animationScale", animationScale.toDouble())
        put("webServerPort", webServerPort)
        put("autostartOnBoot", autostartOnBoot)
    }
}

fun List<JSONObject>.toJsonArray(): JSONArray = JSONArray().apply {
    forEach { put(it) }
}
