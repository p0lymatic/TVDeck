package app.p0lymatic.tvdeck.companion.data

data class TvDevice(
    val id: String,
    val name: String,
    val host: String,
    val port: Int = 8888,
    val token: String = "",
    val authRequired: Boolean = false
)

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
    val storageFreeMb: Long
)

data class WeatherInfo(
    val location: String,
    val tempC: Int,
    val feelsLikeC: Int,
    val description: String,
    val iconEmoji: String,
    val enabled: Boolean,
    val error: String?
)

data class UserPreferences(
    val language: String,
    val showGreeting: Boolean,
    val showWeather: Boolean,
    val weatherCity: String,
    val authRequired: Boolean,
    val webServerPort: Int,
    val autostartOnBoot: Boolean
)

data class PinnedAppItem(
    val packageName: String,
    val label: String,
    val installed: Boolean,
    val running: Boolean
)

data class LauncherInfo(
    val id: String,
    val label: String,
    val packageName: String,
    val installed: Boolean,
    val active: Boolean
)

data class ServiceItem(
    val packageName: String,
    val label: String,
    val category: String,
    val description: String,
    val enabled: Boolean,
    val installed: Boolean
)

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
)

data class AppInfo(
    val packageName: String,
    val label: String,
    val versionName: String,
    val isSystem: Boolean,
    val enabled: Boolean
)

data class FossAppStatus(
    val id: String,
    val name: String,
    val packageName: String,
    val installedVersion: String?,
    val latestVersion: String?,
    val downloadUrl: String?,
    val updateAvailable: Boolean,
    val error: String?
)

data class QolSettings(
    val animationScale: Float,
    val webServerPort: Int,
    val autostartOnBoot: Boolean
)

enum class ThemeMode { SYSTEM, DARK, LIGHT }
