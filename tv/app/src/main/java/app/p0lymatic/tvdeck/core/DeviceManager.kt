package app.p0lymatic.tvdeck.core

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.util.Base64
import android.view.KeyEvent
import app.p0lymatic.tvdeck.BuildConfig
import app.p0lymatic.tvdeck.adb.LocalAdbClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.security.SecureRandom
import java.util.UUID

class DeviceManager(
    private val context: Context,
    val adb: LocalAdbClient
) {
    val fossUpdater = FossUpdater(context)
    val weatherClient = WeatherClient()
    val events = MutableSharedFlow<String>(extraBufferCapacity = 32)
    private val prefs = context.getSharedPreferences("tvdeck_prefs", Context.MODE_PRIVATE)
    @Volatile
    private var cachedApps: List<AppInfo>? = null
    @Volatile
    private var cachedAppsAt: Long = 0L

    data class CuratedServiceSpec(
        val packageName: String,
        val label: String,
        val category: String,
        val description: String
    )

    private val curatedServices = listOf(
        CuratedServiceSpec("com.mitv.tvhome.atv", "Mi TV Home", "Xiaomi", "Xiaomi Android TV home overlay"),
        CuratedServiceSpec("com.mitv.tvhome.mitvplus", "Mi TV+", "Xiaomi", "Xiaomi ad-supported channels"),
        CuratedServiceSpec("com.mitv.tvhome.oemtab", "Xiaomi OEM Tab", "Xiaomi", "Sponsored launcher tab"),
        CuratedServiceSpec("com.mitv.tvhome.michannel", "Mi Channel", "Xiaomi", "Xiaomi recommendation channel"),
        CuratedServiceSpec("com.xiaomi.mitv.updateservice", "Xiaomi Update Service", "Xiaomi", "Xiaomi background app updater"),
        CuratedServiceSpec("com.xiaomi.mitv.smartshare", "Mi SmartShare", "Xiaomi", "Xiaomi multi-cast helper"),
        CuratedServiceSpec("com.xm.webcontent", "Xiaomi WebContent", "Xiaomi", "Xiaomi promo web container"),
        CuratedServiceSpec("com.miui.tv.analytics", "MiTV BiAnalytics", "Telemetry", "Xiaomi TV analytics"),
        CuratedServiceSpec("com.xiaomi.statistic", "Xiaomi Statistic", "Telemetry", "Xiaomi usage telemetry"),
        CuratedServiceSpec("com.xiaomo.tv.milegal", "Mi Legal", "Telemetry", "Xiaomi legal notices"),
        CuratedServiceSpec("android.autoinstalls.config.xioami.mibox3", "Play Auto Installs", "Telemetry", "OEM auto-install config"),
        CuratedServiceSpec("com.google.android.feedback", "Google Feedback", "Telemetry", "Google crash/feedback reporter"),
        CuratedServiceSpec("com.google.android.videos", "Google TV Movies", "Google", "Google Play Movies & TV"),
        CuratedServiceSpec("com.google.android.play.games", "Google Play Games", "Google", "Play Games services"),
        CuratedServiceSpec("com.google.android.marvin.talkback", "TalkBack", "Google", "Android accessibility suite"),
        CuratedServiceSpec("com.google.android.youtube.tvmusic", "YouTube Music", "Google", "YouTube Music TV stub"),
        CuratedServiceSpec("com.amazon.amazonvideo.livingroom", "Prime Video", "Streaming", "Preinstalled Amazon Prime Video"),
        CuratedServiceSpec("com.netflix.ninja", "Netflix", "Streaming", "Preinstalled Netflix client"),
        CuratedServiceSpec("com.google.android.youtube.tv", "YouTube (Stock)", "Streaming", "Official YouTube TV app")
    )

    private val cleanPresetExcluded = setOf("com.google.android.youtube.tv")

    private val defaultPinnedPackages = listOf(
        "org.smarttube.stable",
        "com.vk.tv",
        "com.follow.clash",
        "org.localsend.localsend_app"
    )

    fun notifyRefresh(reason: String = "refresh") {
        events.tryEmit(reason)
    }

    fun getDeviceId(): String {
        val existing = prefs.getString("device_id", null)
        if (!existing.isNullOrEmpty()) return existing
        val created = UUID.randomUUID().toString()
        prefs.edit().putString("device_id", created).apply()
        return created
    }

    fun getApiToken(): String {
        val existing = prefs.getString("api_token", null)
        if (!existing.isNullOrEmpty()) return existing
        return regenerateApiToken()
    }

    fun regenerateApiToken(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        val token = bytes.joinToString("") { "%02x".format(it) }
        prefs.edit().putString("api_token", token).apply()
        notifyRefresh("preferences")
        return token
    }

    fun getWebPort(): Int = prefs.getInt("web_port", 8888)
    fun setWebPort(port: Int) {
        prefs.edit().putInt("web_port", port).apply()
        notifyRefresh("preferences")
    }

    fun isAutostartOnBoot(): Boolean = prefs.getBoolean("autostart_boot", true)
    fun setAutostartOnBoot(enabled: Boolean) {
        prefs.edit().putBoolean("autostart_boot", enabled).apply()
        notifyRefresh("preferences")
    }

    fun getPreferences(): UserPreferences {
        return UserPreferences(
            language = prefs.getString("language", "ru") ?: "ru",
            showGreeting = prefs.getBoolean("show_greeting", true),
            showWeather = prefs.getBoolean("show_weather", true),
            weatherCity = prefs.getString("weather_city", "") ?: "",
            authRequired = prefs.getBoolean("auth_required", false),
            apiToken = getApiToken(),
            webServerPort = getWebPort(),
            autostartOnBoot = isAutostartOnBoot(),
            keepWifiAwake = prefs.getBoolean("keep_wifi_awake", true),
            watchdogLocalSend = prefs.getBoolean("watchdog_localsend", true)
        )
    }

    fun updatePreferences(
        language: String? = null,
        showGreeting: Boolean? = null,
        showWeather: Boolean? = null,
        weatherCity: String? = null,
        authRequired: Boolean? = null,
        autostartOnBoot: Boolean? = null,
        keepWifiAwake: Boolean? = null,
        watchdogLocalSend: Boolean? = null
    ): UserPreferences {
        val ed = prefs.edit()
        var invalidateWeather = false
        if (language != null && (language == "ru" || language == "en")) {
            ed.putString("language", language)
            invalidateWeather = true
        }
        if (showGreeting != null) ed.putBoolean("show_greeting", showGreeting)
        if (showWeather != null) ed.putBoolean("show_weather", showWeather)
        if (weatherCity != null) {
            ed.putString("weather_city", weatherCity.trim())
            invalidateWeather = true
        }
        if (authRequired != null) ed.putBoolean("auth_required", authRequired)
        if (autostartOnBoot != null) ed.putBoolean("autostart_boot", autostartOnBoot)
        if (keepWifiAwake != null) ed.putBoolean("keep_wifi_awake", keepWifiAwake)
        if (watchdogLocalSend != null) ed.putBoolean("watchdog_localsend", watchdogLocalSend)
        ed.apply()
        if (invalidateWeather) weatherClient.invalidate()
        notifyRefresh("preferences")
        return getPreferences()
    }

    suspend fun ensureBackgroundPersistence() {
        val pkgs = listOf("app.p0lymatic.tvdeck", "org.localsend.localsend_app", "com.follow.clash")
        val cmd = pkgs.joinToString("; ") { pkg ->
            "dumpsys deviceidle whitelist +$pkg; cmd appops set $pkg RUN_IN_BACKGROUND allow; cmd appops set $pkg RUN_ANY_IN_BACKGROUND allow; am set-standby-bucket $pkg active"
        }
        adb.shell(cmd)
    }

    suspend fun checkAndReviveLocalSend(isStartup: Boolean) {
        val installed = getAllInstalledPackagesMap().containsKey("org.localsend.localsend_app")
        if (!installed) return
        val pid = adb.shell("pidof org.localsend.localsend_app").output.trim()
        if (pid.isNotEmpty()) return

        if (!isStartup) {
            val state = adb.shell("dumpsys activity activities | grep mResumedActivity; echo '---'; dumpsys power | grep mWakefulness=").output
            val parts = state.split("---")
            val resumed = parts.getOrNull(0) ?: ""
            val wake = parts.getOrNull(1) ?: ""
            val screenAsleep = !wake.contains("mWakefulness=Awake")
            val onLauncher = resumed.contains("me.efesser.flauncher") ||
                resumed.contains("com.google.android.apps.tv.launcherx") ||
                resumed.contains("app.p0lymatic.tvdeck")
            if (!screenAsleep && !onLauncher) {
                return
            }
        }
        adb.shell("monkey -p org.localsend.localsend_app -c android.intent.category.LAUNCHER 1; sleep 2; input keyevent KEYCODE_HOME")
        notifyRefresh("network")
    }

    fun getDiscoveryInfo(): DiscoveryInfo {
        val p = getPreferences()
        return DiscoveryInfo(
            deviceId = getDeviceId(),
            model = Build.MODEL,
            appVersion = BuildConfig.VERSION_NAME,
            apiVersion = 1,
            webPort = p.webServerPort,
            authRequired = p.authRequired,
            language = p.language,
            capabilities = listOf("adb", "sideload", "foss", "remote_ws", "sse", "weather", "pinned_apps")
        )
    }

    suspend fun getWeather(force: Boolean = false): WeatherInfo {
        val p = getPreferences()
        return weatherClient.getWeather(p.weatherCity, p.language, p.showWeather, force)
    }

    fun getPinnedPackageNames(): List<String> {
        val raw = prefs.getString("pinned_apps", null) ?: return defaultPinnedPackages
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { arr.getString(it) }
        } catch (_: Exception) {
            defaultPinnedPackages
        }
    }

    suspend fun getPinnedApps(): List<PinnedAppItem> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val installedPkgs = getAllInstalledPackagesMap()
        val pinned = getPinnedPackageNames()
        val pidOut = if (pinned.isNotEmpty()) {
            adb.shell(pinned.joinToString("; ") { "echo \"$it:\$(pidof $it)\"" }).output
        } else ""
        val runningSet = pidOut.lines().mapNotNull { line ->
            val parts = line.split(":", limit = 2)
            if (parts.size == 2 && parts[1].trim().isNotEmpty()) parts[0].trim() else null
        }.toSet()

        pinned.map { pkg ->
            val ai = installedPkgs[pkg]
            val label = if (ai != null) {
                try { ai.loadLabel(pm).toString() } catch (_: Exception) { pkg }
            } else pkg
            PinnedAppItem(
                packageName = pkg,
                label = label,
                installed = ai != null,
                running = pkg in runningSet
            )
        }
    }

    suspend fun togglePinnedApp(packageName: String): List<PinnedAppItem> {
        val current = getPinnedPackageNames().toMutableList()
        if (packageName in current) {
            current.remove(packageName)
        } else {
            current.add(packageName)
        }
        prefs.edit().putString("pinned_apps", JSONArray(current).toString()).apply()
        notifyRefresh("pinned_apps")
        return getPinnedApps()
    }

    fun getLocalIpAddress(): String {
        return try {
            val interfaces = NetworkInterface.getNetworkInterfaces()
            while (interfaces.hasMoreElements()) {
                val nif = interfaces.nextElement()
                if (!nif.isUp || nif.isLoopback) continue
                val addrs = nif.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        return addr.hostAddress ?: "127.0.0.1"
                    }
                }
            }
            "127.0.0.1"
        } catch (_: Exception) {
            "127.0.0.1"
        }
    }

    suspend fun getSystemStatus(): SystemStatus = withContext(Dispatchers.IO) {
        var memTotalKb = 0L
        var memAvailKb = 0L
        try {
            File("/proc/meminfo").forEachLine { line ->
                when {
                    line.startsWith("MemTotal:") -> memTotalKb = parseKb(line)
                    line.startsWith("MemAvailable:") -> memAvailKb = parseKb(line)
                }
            }
        } catch (_: Exception) {}

        val stat = StatFs(Environment.getDataDirectory().path)
        val totalMb = (stat.totalBytes / (1024L * 1024L))
        val freeMb = (stat.availableBytes / (1024L * 1024L))
        val usedMb = (totalMb - freeMb).coerceAtLeast(0L)

        val ramTotalMb = memTotalKb / 1024L
        val ramUsedMb = ((memTotalKb - memAvailKb).coerceAtLeast(0L)) / 1024L

        SystemStatus(
            model = Build.MODEL,
            androidVersion = Build.VERSION.RELEASE,
            sdk = Build.VERSION.SDK_INT,
            abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "armeabi-v7a",
            ipAddress = getLocalIpAddress(),
            webPort = getWebPort(),
            adbState = adb.state.value.name,
            adbError = adb.lastError.value,
            ramUsedMb = ramUsedMb,
            ramTotalMb = ramTotalMb,
            storageUsedMb = usedMb,
            storageTotalMb = totalMb,
            storageFreeMb = freeMb
        )
    }

    private fun parseKb(line: String): Long {
        return line.replace(Regex("[^0-9]"), "").toLongOrNull() ?: 0L
    }

    suspend fun getLaunchers(): List<LauncherInfo> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        @Suppress("DEPRECATION")
        val resolvedCurrent = pm.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName

        val installedPkgs = getAllInstalledPackagesMap()
        val items = mutableListOf<LauncherInfo>()

        val gtvPkg = "com.google.android.apps.tv.launcherx"
        val gtvInfo = installedPkgs[gtvPkg]
        items.add(
            LauncherInfo(
                id = "google_tv",
                label = "Google TV (Stock)",
                packageName = gtvPkg,
                activityName = "com.google.android.apps.tv.launcherx/.home.HomeActivity",
                installed = gtvInfo != null,
                active = resolvedCurrent == gtvPkg && gtvInfo?.enabled == true
            )
        )

        val flPkg = "me.efesser.flauncher"
        val flInfo = installedPkgs[flPkg]
        items.add(
            LauncherInfo(
                id = "flauncher",
                label = "FLauncher (FOSS)",
                packageName = flPkg,
                activityName = "me.efesser.flauncher/.MainActivity",
                installed = flInfo != null,
                active = resolvedCurrent == flPkg
            )
        )

        val projPkg = "com.spocky.projengmenu"
        installedPkgs[projPkg]?.let {
            items.add(
                LauncherInfo(
                    id = "projectivy",
                    label = "Projectivy Launcher",
                    packageName = projPkg,
                    activityName = "$projPkg/.MainActivity",
                    installed = true,
                    active = resolvedCurrent == projPkg
                )
            )
        }

        items
    }

    suspend fun selectLauncher(id: String): Pair<Boolean, String> {
        val res = when (id) {
            "flauncher" -> adb.shell(
                "pm enable me.efesser.flauncher; " +
                    "pm disable-user --user 0 com.google.android.apps.tv.launcherx; " +
                    "pm disable-user --user 0 com.google.android.tungsten.setupwraith; " +
                    "input keyevent KEYCODE_HOME"
            )
            "google_tv" -> adb.shell(
                "pm enable com.google.android.tungsten.setupwraith; " +
                    "pm enable com.google.android.apps.tv.launcherx; " +
                    "input keyevent KEYCODE_HOME"
            )
            "projectivy" -> adb.shell(
                "pm enable com.spocky.projengmenu; " +
                    "pm disable-user --user 0 com.google.android.apps.tv.launcherx; " +
                    "pm disable-user --user 0 com.google.android.tungsten.setupwraith; " +
                    "input keyevent KEYCODE_HOME"
            )
            else -> return false to "Unknown launcher id: $id"
        }
        if (res.ok) notifyRefresh("launchers")
        return res.ok to res.output
    }

    suspend fun getServices(): List<ServiceItem> = withContext(Dispatchers.IO) {
        val installedPkgs = getAllInstalledPackagesMap()
        curatedServices.map { spec ->
            val info = installedPkgs[spec.packageName]
            ServiceItem(
                packageName = spec.packageName,
                label = spec.label,
                category = spec.category,
                description = spec.description,
                enabled = info?.enabled ?: false,
                installed = info != null
            )
        }
    }

    suspend fun toggleService(packageName: String, enable: Boolean): Pair<Boolean, String> {
        val cmd = if (enable) "pm enable $packageName" else "pm disable-user --user 0 $packageName"
        val res = adb.shell(cmd)
        if (res.ok) notifyRefresh("services")
        return res.ok to res.output
    }

    suspend fun applyServicePreset(preset: String): Pair<Boolean, String> {
        val pkgs = curatedServices.map { it.packageName }
        val cmd = when (preset) {
            "clean" -> pkgs.filterNot { it in cleanPresetExcluded }.joinToString("; ") { "pm disable-user --user 0 $it" }
            "restore_stock" -> (pkgs + listOf(
                "com.google.android.tungsten.setupwraith",
                "com.google.android.apps.tv.launcherx"
            )).joinToString("; ") { "pm enable $it" }
            else -> return false to "Unknown preset: $preset"
        }
        val res = adb.shell(cmd)
        if (res.ok) notifyRefresh("services")
        return res.ok to res.output
    }

    suspend fun getNetworkStatus(): NetworkStatus = withContext(Dispatchers.IO) {
        val dnsModeRes = adb.shell("settings get global private_dns_mode")
        val dnsHostRes = adb.shell("settings get global private_dns_specifier")
        val mode = dnsModeRes.output.trim().let { if (it == "null" || it.isEmpty()) "off" else it }
        val host = dnsHostRes.output.trim().let { if (it == "null") "" else it }

        val installed = getAllInstalledPackagesMap()
        val flInstalled = installed.containsKey("com.follow.clash")
        val lsInstalled = installed.containsKey("org.localsend.localsend_app")

        val psOut = adb.shell("pidof com.follow.clash; echo '---'; pidof org.localsend.localsend_app; echo '---'; ip link show tun0 2>/dev/null; echo '---'; dumpsys deviceidle whitelist | grep org.localsend.localsend_app; echo '---'; cat /proc/net/tcp /proc/net/tcp6 2>/dev/null | grep -i D045").output
        val parts = psOut.split("---")
        val flRunning = parts.getOrNull(0)?.trim()?.isNotEmpty() == true
        val lsRunning = parts.getOrNull(1)?.trim()?.isNotEmpty() == true
        val tunActive = parts.getOrNull(2)?.contains("tun0") == true
        val lsWhitelisted = parts.getOrNull(3)?.contains("org.localsend.localsend_app") == true
        val lsPortOpen = parts.getOrNull(4)?.trim()?.isNotEmpty() == true

        NetworkStatus(
            privateDnsMode = mode,
            privateDnsHost = host,
            flclashInstalled = flInstalled,
            flclashRunning = flRunning,
            vpnTunnelActive = tunActive,
            localSendInstalled = lsInstalled,
            localSendRunning = lsRunning,
            localSendPortOpen = lsPortOpen,
            localSendWhitelisted = lsWhitelisted
        )
    }

    suspend fun setPrivateDns(mode: String, hostname: String?): Pair<Boolean, String> {
        val cmd = when (mode) {
            "off", "opportunistic" -> "settings put global private_dns_mode $mode"
            "hostname" -> {
                val cleanHost = (hostname ?: "").replace(Regex("[^a-zA-Z0-9.-]"), "")
                if (cleanHost.isEmpty()) return false to "Hostname required"
                "settings put global private_dns_mode hostname; settings put global private_dns_specifier $cleanHost"
            }
            else -> return false to "Invalid DNS mode"
        }
        val res = adb.shell(cmd)
        if (res.ok) notifyRefresh("network")
        return res.ok to res.output
    }

    suspend fun networkAppAction(target: String, action: String): Pair<Boolean, String> {
        val pkg = when (target) {
            "flclash" -> "com.follow.clash"
            "localsend" -> "org.localsend.localsend_app"
            else -> return false to "Unknown target"
        }
        val cmd = when (action) {
            "launch" -> "monkey -p $pkg -c android.intent.category.LAUNCHER 1"
            "launch_bg" -> "monkey -p $pkg -c android.intent.category.LAUNCHER 1; sleep 2; input keyevent KEYCODE_HOME"
            "stop" -> "am force-stop $pkg"
            "whitelist_on" -> "dumpsys deviceidle whitelist +$pkg; cmd appops set $pkg RUN_IN_BACKGROUND allow; cmd appops set $pkg RUN_ANY_IN_BACKGROUND allow; cmd appops set $pkg START_FOREGROUND allow"
            "whitelist_off" -> "dumpsys deviceidle whitelist -$pkg"
            else -> return false to "Unknown action"
        }
        val res = adb.shell(cmd)
        if (res.ok) notifyRefresh("network")
        return res.ok to res.output
    }

    suspend fun getInstalledApps(force: Boolean = false): List<AppInfo> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val prev = cachedApps
        if (!force && prev != null && (now - cachedAppsAt) < 30_000L) {
            return@withContext prev
        }
        val pm = context.packageManager
        @Suppress("DEPRECATION")
        val packages = pm.getInstalledPackages(PackageManager.MATCH_DISABLED_COMPONENTS)
        val res = packages.mapNotNull { pi ->
            val ai = pi.applicationInfo ?: return@mapNotNull null
            val isSystem = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            val label = try {
                ai.loadLabel(pm).toString()
            } catch (_: Exception) {
                pi.packageName
            }
            AppInfo(
                packageName = pi.packageName,
                label = label,
                versionName = pi.versionName ?: "",
                isSystem = isSystem,
                enabled = ai.enabled
            )
        }.sortedWith(compareBy<AppInfo> { it.isSystem }.thenBy { it.label.lowercase() })
        cachedApps = res
        cachedAppsAt = System.currentTimeMillis()
        res
    }

    suspend fun appAction(packageName: String, action: String): Pair<Boolean, String> {
        val safePkg = packageName.replace(Regex("[^a-zA-Z0-9._]"), "")
        if (safePkg.isEmpty()) return false to "Invalid package name"
        val cmd = when (action) {
            "launch" -> "monkey -p $safePkg -c android.intent.category.LAUNCHER 1"
            "enable" -> "pm enable $safePkg"
            "disable" -> "pm disable-user --user 0 $safePkg"
            "force_stop" -> "am force-stop $safePkg"
            "clear_data" -> "pm clear $safePkg"
            "uninstall" -> "pm uninstall $safePkg"
            else -> return false to "Unknown action: $action"
        }
        val res = adb.shell(cmd)
        if (res.ok) {
            cachedApps = null
            notifyRefresh("apps")
        }
        return res.ok to res.output
    }

    suspend fun installApkFile(apkFile: File): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val remote = "/data/local/tmp/tvdeck_install.apk"
        val pushed = FileInputStream(apkFile).use { inp ->
            adb.pushFile(inp, remote)
        }
        if (!pushed) {
            return@withContext false to "Failed to push APK to $remote"
        }
        var res = adb.shell("pm install -r -g $remote")
        if (!res.ok || !res.output.contains("Success")) {
            res = adb.shell("pm install -r $remote")
        }
        adb.shell("rm -f $remote")
        val ok = res.ok && res.output.contains("Success")
        if (ok) {
            cachedApps = null
            fossUpdater.invalidateCache()
            notifyRefresh("apps")
        }
        ok to res.output.trim()
    }

    suspend fun updateFossApp(id: String): Pair<Boolean, String> {
        val spec = fossUpdater.getSpecById(id) ?: return false to "Unknown FOSS app: $id"
        val url = spec.downloadUrl ?: return false to "No compatible APK URL found for ${spec.name}"
        val tempFile = File(context.cacheDir, "foss_$id.apk")
        return try {
            val downloaded = fossUpdater.downloadApk(url, tempFile)
            if (!downloaded) {
                false to "Downloaded APK is invalid"
            } else if (id == "tvdeck") {
                val remote = "/data/local/tmp/tvdeck_self.apk"
                val pushed = FileInputStream(tempFile).use { inp -> adb.pushFile(inp, remote) }
                if (!pushed) {
                    false to "Failed to push self-update APK"
                } else {
                    adb.shell(
                        "nohup sh -c 'sleep 1; pm install -r $remote && am start -n app.p0lymatic.tvdeck/.ui.MainActivity; rm -f $remote' >/dev/null 2>&1 &"
                    )
                    true to "Updating TVDeck..."
                }
            } else {
                installApkFile(tempFile)
            }
        } catch (e: Exception) {
            false to (e.message ?: "Download/install failed")
        } finally {
            tempFile.delete()
        }
    }

    suspend fun sendKey(keyCode: String): Pair<Boolean, String> {
        val safeKey = keyCode.replace(Regex("[^A-Z0-9_]"), "")
        if (safeKey.isEmpty()) return false to "Invalid keycode"
        val code = KeyEvent.keyCodeFromString(safeKey)
        if (code != KeyEvent.KEYCODE_UNKNOWN) {
            if (adb.sendFastInputLine("k $code")) return true to "fast"
        }
        val res = adb.shell("input keyevent $safeKey")
        return res.ok to res.output
    }

    suspend fun sendText(text: String): Pair<Boolean, String> {
        if (text.isEmpty()) return true to ""
        val b64 = Base64.encodeToString(text.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        if (adb.sendFastInputLine("t $b64")) return true to "fast"
        val escaped = text
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("'", "\\'")
            .replace(" ", "%s")
            .replace("&", "\\&")
            .replace("<", "\\<")
            .replace(">", "\\>")
            .replace("|", "\\|")
            .replace(";", "\\;")
            .replace("(", "\\(")
            .replace(")", "\\)")
        val res = adb.shell("input text \"$escaped\"")
        return res.ok to res.output
    }

    suspend fun powerAction(action: String): Pair<Boolean, String> {
        val cmd = when (action) {
            "sleep" -> "input keyevent KEYCODE_SLEEP"
            "wake" -> "input keyevent KEYCODE_WAKEUP"
            "reboot" -> "reboot"
            else -> return false to "Unknown power action"
        }
        val res = adb.shell(cmd)
        return res.ok to res.output
    }

    suspend fun captureScreenshotPng(): ByteArray? {
        return adb.shellBytes("screencap -p")
    }

    suspend fun getQolSettings(): QolSettings = withContext(Dispatchers.IO) {
        val scaleStr = adb.shell("settings get global window_animation_scale").output.trim()
        val scale = scaleStr.toFloatOrNull() ?: 1.0f
        QolSettings(
            animationScale = scale,
            webServerPort = getWebPort(),
            autostartOnBoot = isAutostartOnBoot()
        )
    }

    suspend fun setAnimationScale(scale: Float): Pair<Boolean, String> {
        val s = when {
            scale <= 0f -> "0"
            scale <= 0.5f -> "0.5"
            else -> "1.0"
        }
        val res = adb.shell(
            "settings put global window_animation_scale $s; " +
                "settings put global transition_animation_scale $s; " +
                "settings put global animator_duration_scale $s"
        )
        if (res.ok) notifyRefresh("qol")
        return res.ok to res.output
    }

    suspend fun trimCaches(): Pair<Boolean, String> {
        val res = adb.shell("pm trim-caches 999G")
        if (res.ok) notifyRefresh("status")
        return res.ok to "Caches trimmed"
    }

    suspend fun exportProfile(): JSONObject {
        val qol = getQolSettings()
        val net = getNetworkStatus()
        val p = getPreferences()
        val disabledServices = getServices().filter { it.installed && !it.enabled }.map { it.packageName }
        val activeLauncher = getLaunchers().firstOrNull { it.active }?.id ?: "flauncher"
        return JSONObject().apply {
            put("app", "TVDeck")
            put("version", 2)
            put("language", p.language)
            put("showGreeting", p.showGreeting)
            put("showWeather", p.showWeather)
            put("weatherCity", p.weatherCity)
            put("animationScale", qol.animationScale.toDouble())
            put("privateDnsMode", net.privateDnsMode)
            put("privateDnsHost", net.privateDnsHost)
            put("activeLauncher", activeLauncher)
            put("pinnedPackages", JSONArray(getPinnedPackageNames()))
            put("disabledPackages", JSONArray(disabledServices))
        }
    }

    suspend fun importProfile(json: JSONObject): Pair<Boolean, String> {
        val scale = json.optDouble("animationScale", 0.5).toFloat()
        setAnimationScale(scale)

        if (json.has("language") || json.has("weatherCity")) {
            updatePreferences(
                language = json.optString("language", "ru"),
                showGreeting = json.optBoolean("showGreeting", true),
                showWeather = json.optBoolean("showWeather", true),
                weatherCity = json.optString("weatherCity", "")
            )
        }

        json.optJSONArray("pinnedPackages")?.let { arr ->
            prefs.edit().putString("pinned_apps", arr.toString()).apply()
        }

        val dnsMode = json.optString("privateDnsMode", "off")
        val dnsHost = json.optString("privateDnsHost", "")
        setPrivateDns(dnsMode, dnsHost)

        val launcher = json.optString("activeLauncher", "")
        if (launcher.isNotEmpty()) {
            selectLauncher(launcher)
        }

        val disabledArr = json.optJSONArray("disabledPackages")
        if (disabledArr != null) {
            val disabledSet = (0 until disabledArr.length()).map { disabledArr.getString(it) }.toSet()
            val cmds = curatedServices.map { spec ->
                if (spec.packageName in disabledSet) {
                    "pm disable-user --user 0 ${spec.packageName}"
                } else {
                    "pm enable ${spec.packageName}"
                }
            }
            adb.shell(cmds.joinToString("; "))
        }
        notifyRefresh("all")
        return true to "Profile imported"
    }

    private fun getAllInstalledPackagesMap(): Map<String, ApplicationInfo> {
        val pm = context.packageManager
        @Suppress("DEPRECATION")
        val list = pm.getInstalledApplications(PackageManager.MATCH_DISABLED_COMPONENTS)
        return list.associateBy { it.packageName }
    }
}
