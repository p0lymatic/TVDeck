package app.p0lymatic.tvdeck.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import app.p0lymatic.tvdeck.BuildConfig
import app.p0lymatic.tvdeck.adb.AdbState
import app.p0lymatic.tvdeck.core.AppContainer
import app.p0lymatic.tvdeck.core.AppInfo
import app.p0lymatic.tvdeck.core.DeviceManager
import app.p0lymatic.tvdeck.core.FossAppStatus
import app.p0lymatic.tvdeck.core.LauncherInfo
import app.p0lymatic.tvdeck.core.NetworkStatus
import app.p0lymatic.tvdeck.core.PinnedAppItem
import app.p0lymatic.tvdeck.core.QolSettings
import app.p0lymatic.tvdeck.core.ServiceItem
import app.p0lymatic.tvdeck.core.SystemStatus
import app.p0lymatic.tvdeck.core.UserPreferences
import app.p0lymatic.tvdeck.core.WeatherInfo
import app.p0lymatic.tvdeck.server.WebServerService
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WebServerService.start(this)
        val dm = AppContainer.getDeviceManager(this)
        setContent {
            TVDeckTheme {
                TvDeckApp(dm)
            }
        }
    }
}

private enum class TvSection(val icon: ImageVector) {
    OVERVIEW(Icons.Rounded.Dashboard),
    SYSTEM(Icons.Rounded.Tune),
    APPS(Icons.Rounded.Apps),
    SETTINGS(Icons.Rounded.Settings)
}

@Composable
private fun TvDeckApp(dm: DeviceManager) {
    val scope = rememberCoroutineScope()
    var section by remember { mutableStateOf(TvSection.OVERVIEW) }
    var status by remember { mutableStateOf<SystemStatus?>(null) }
    var prefs by remember { mutableStateOf(dm.getPreferences()) }
    var weather by remember { mutableStateOf<WeatherInfo?>(null) }
    var pinned by remember { mutableStateOf<List<PinnedAppItem>>(emptyList()) }
    var selfUpdate by remember { mutableStateOf<FossAppStatus?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val adbState by dm.adb.state.collectAsState()

    val s = remember(prefs.language) { getTvStrings(prefs.language) }

    fun showMsg(text: String) {
        message = text
    }

    suspend fun refreshAll() {
        prefs = dm.getPreferences()
        status = dm.getSystemStatus()
        pinned = dm.getPinnedApps()
        weather = if (prefs.showWeather) dm.getWeather() else null
    }

    LaunchedEffect(Unit) {
        selfUpdate = dm.fossUpdater.getSpecById("tvdeck")
    }

    LaunchedEffect(adbState) {
        refreshAll()
    }

    LaunchedEffect(Unit) {
        dm.events.collect {
            refreshAll()
        }
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(TvColors.Bg)
            .padding(24.dp),
        horizontalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        // Left Compact Navigation Rail (4 sections)
        Column(
            modifier = Modifier
                .width(205.dp)
                .fillMaxHeight()
                .background(TvColors.Card, RoundedCornerShape(10.dp))
                .border(1.dp, TvColors.Border, RoundedCornerShape(10.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("TVDeck", color = TvColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(
                            when (adbState) {
                                AdbState.CONNECTED -> TvColors.Green
                                AdbState.AWAITING_AUTH -> TvColors.Amber
                                else -> TvColors.Red
                            }
                        )
                )
            }

            Spacer(Modifier.height(6.dp))

            val labels = mapOf(
                TvSection.OVERVIEW to s.overview,
                TvSection.SYSTEM to s.system,
                TvSection.APPS to s.apps,
                TvSection.SETTINGS to s.settings
            )

            TvSection.entries.forEach { item ->
                TvNavButton(
                    label = labels[item] ?: item.name,
                    icon = item.icon,
                    selected = section == item,
                    onClick = { section = item }
                )
            }

            Spacer(Modifier.weight(1f))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = when (adbState) {
                        AdbState.CONNECTED -> s.adbConnected
                        AdbState.AWAITING_AUTH -> s.adbAuth
                        else -> s.adbDisconnected
                    },
                    color = TvColors.TextSecondary,
                    fontSize = 11.sp
                )
                status?.let {
                    Text(
                        text = "${it.ipAddress}:${it.webPort}",
                        color = TvColors.TextMuted,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        // Right Content Area
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        ) {
            if (message != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                        .background(TvColors.Elevated, RoundedCornerShape(8.dp))
                        .border(1.dp, TvColors.Border, RoundedCornerShape(8.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(message ?: "", color = TvColors.TextPrimary, fontSize = 13.sp)
                }
            }

            when (section) {
                TvSection.OVERVIEW -> OverviewScreen(
                    dm = dm,
                    s = s,
                    prefs = prefs,
                    status = status,
                    weather = weather,
                    pinned = pinned,
                    selfUpdate = selfUpdate,
                    adbState = adbState,
                    onRefresh = { scope.launch { refreshAll() } },
                    onMsg = ::showMsg
                )
                TvSection.SYSTEM -> SystemScreen(dm, s, ::showMsg)
                TvSection.APPS -> AppsScreen(dm, s, pinned, ::showMsg)
                TvSection.SETTINGS -> SettingsScreen(dm, s, prefs, adbState, { scope.launch { refreshAll() } }, { selfUpdate = it }, ::showMsg)
            }
        }
    }
}

@Composable
private fun OverviewScreen(
    dm: DeviceManager,
    s: TvStrings,
    prefs: UserPreferences,
    status: SystemStatus?,
    weather: WeatherInfo?,
    pinned: List<PinnedAppItem>,
    selfUpdate: FossAppStatus?,
    adbState: AdbState,
    onRefresh: () -> Unit,
    onMsg: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var showPairingQr by remember { mutableStateOf(false) }

    val webUrl = status?.let { "http://${it.ipAddress}:${it.webPort}" } ?: "http://127.0.0.1:8888"
    val pairUrl = status?.let { "tvdeck://pair?host=${it.ipAddress}&port=${it.webPort}&token=${prefs.apiToken}" } ?: webUrl
    val qrContent = if (showPairingQr) pairUrl else webUrl
    val qr = remember(qrContent) { generateQrBitmap(qrContent, 200) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (selfUpdate?.updateAvailable == true && selfUpdate.downloadUrl != null) {
            TvRowCard(
                title = "${s.updateAvailableBanner} ${selfUpdate.latestVersion ?: ""}",
                subtitle = "v${BuildConfig.VERSION_NAME} → ${selfUpdate.latestVersion ?: ""}",
                actionLabel = s.update
            ) {
                scope.launch {
                    onMsg("Downloading TVDeck...")
                    val (_, msg) = dm.updateFossApp("tvdeck")
                    onMsg(msg)
                }
            }
        }
        // Greeting + Weather Banner
        if (prefs.showGreeting || prefs.showWeather) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TvColors.Card, RoundedCornerShape(10.dp))
                    .border(1.dp, TvColors.Border, RoundedCornerShape(10.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (prefs.showGreeting) {
                    Text(
                        text = getTvGreeting(prefs.language),
                        color = TvColors.TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (prefs.showWeather && weather != null && weather.error == null) {
                    Text(
                        text = "${weather.iconEmoji}  ${weather.tempC}°C · ${weather.description} · ${s.feelsLike} ${weather.feelsLikeC}°C · ${weather.location}",
                        color = TvColors.TextSecondary,
                        fontSize = 12.sp
                    )
                }
            }
        }

        // Pinned Apps Strip
        if (pinned.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                pinned.take(4).forEach { app ->
                    val iconBmp: ImageBitmap? = remember(app.packageName) {
                        try {
                            context.packageManager.getApplicationIcon(app.packageName)
                                .toBitmap(64, 64)
                                .asImageBitmap()
                        } catch (_: Exception) {
                            null
                        }
                    }
                    PinnedAppCard(
                        app = app,
                        icon = iconBmp,
                        modifier = Modifier.weight(1f)
                    ) {
                        scope.launch {
                            dm.appAction(app.packageName, "launch")
                        }
                    }
                }
            }
        }

        // Storage & RAM Progress Bars
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            val storagePct = status?.let { it.storageUsedMb.toFloat() / it.storageTotalMb.coerceAtLeast(1L) } ?: 0f
            val ramPct = status?.let { it.ramUsedMb.toFloat() / it.ramTotalMb.coerceAtLeast(1L) } ?: 0f

            ProgressMetricTile(
                label = s.storage,
                value = status?.let { "${it.storageFreeMb} MB ${s.free}" } ?: "—",
                progress = storagePct,
                modifier = Modifier.weight(1f)
            )
            ProgressMetricTile(
                label = s.ram,
                value = status?.let { "${it.ramUsedMb} / ${it.ramTotalMb} MB" } ?: "—",
                progress = ramPct,
                modifier = Modifier.weight(1f)
            )
        }

        // Web UI / Companion Pairing QR Card
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(TvColors.Card, RoundedCornerShape(10.dp))
                .border(1.dp, TvColors.Border, RoundedCornerShape(10.dp))
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                Text(
                    if (showPairingQr) s.companionPair else s.webAccess,
                    color = TvColors.TextSecondary,
                    fontSize = 12.sp
                )
                Text(
                    if (showPairingQr) "tvdeck://pair" else webUrl,
                    color = TvColors.TextPrimary,
                    fontSize = 17.sp,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    when {
                        adbState == AdbState.AWAITING_AUTH -> s.qrAuthHint
                        showPairingQr -> s.qrPairHint
                        else -> s.qrWebHint
                    },
                    color = TvColors.TextMuted,
                    fontSize = 11.sp
                )
                Spacer(Modifier.height(4.dp))
                TvButton(
                    label = if (showPairingQr) "QR: ${s.webAccess}" else "QR: ${s.companionPair}",
                    icon = Icons.Rounded.QrCode2
                ) {
                    showPairingQr = !showPairingQr
                }
            }
            if (qr != null) {
                Box(
                    modifier = Modifier
                        .size(104.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.White)
                        .padding(5.dp)
                ) {
                    Image(bitmap = qr, contentDescription = "QR", modifier = Modifier.fillMaxSize())
                }
            }
        }

        // Quick Actions Row
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TvButton(s.trimCache, Icons.Rounded.CleaningServices) {
                scope.launch {
                    val (_, msg) = dm.trimCaches()
                    onRefresh()
                    onMsg(msg)
                }
            }
            TvButton(s.localsendBg, Icons.Rounded.Send) {
                scope.launch {
                    val (ok, _) = dm.networkAppAction("localsend", "launch_bg")
                    onMsg(if (ok) s.localsendBg else "Error")
                }
            }
            TvButton(s.reconnectAdb, Icons.Rounded.Refresh) {
                scope.launch {
                    val ok = dm.adb.reconnect()
                    onRefresh()
                    onMsg(if (ok) s.adbConnected else s.adbDisconnected)
                }
            }
            TvButton(s.rebootTv, Icons.Rounded.PowerSettingsNew) {
                scope.launch { dm.powerAction("reboot") }
            }
        }
    }
}

@Composable
private fun SystemScreen(dm: DeviceManager, s: TvStrings, onMsg: (String) -> Unit) {
    var sub by remember { mutableStateOf(0) } // 0=Launcher, 1=Services, 2=Network

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TvButton(s.launcher) { sub = 0 }
            TvButton(s.services) { sub = 1 }
            TvButton(s.network) { sub = 2 }
        }
        when (sub) {
            0 -> LauncherSubScreen(dm, s, onMsg)
            1 -> ServicesSubScreen(dm, s, onMsg)
            else -> NetworkSubScreen(dm, s, onMsg)
        }
    }
}

@Composable
private fun LauncherSubScreen(dm: DeviceManager, s: TvStrings, onMsg: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<LauncherInfo>>(emptyList()) }

    LaunchedEffect(Unit) { items = dm.getLaunchers() }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(items) { item ->
            TvRowCard(
                title = item.label,
                subtitle = item.packageName,
                badge = if (item.active) s.active else if (!item.installed) s.notInstalled else null,
                actionLabel = if (item.active) s.current else s.select,
                enabled = item.installed && !item.active
            ) {
                scope.launch {
                    val (ok, _) = dm.selectLauncher(item.id)
                    items = dm.getLaunchers()
                    onMsg(if (ok) item.label else "Error")
                }
            }
        }
    }
}

@Composable
private fun ServicesSubScreen(dm: DeviceManager, s: TvStrings, onMsg: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<ServiceItem>>(emptyList()) }

    LaunchedEffect(Unit) { items = dm.getServices().filter { it.installed } }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TvButton(s.cleanPreset) {
                scope.launch {
                    val (ok, _) = dm.applyServicePreset("clean")
                    items = dm.getServices().filter { it.installed }
                    onMsg(if (ok) s.cleanPreset else "Error")
                }
            }
            TvButton(s.restoreStock) {
                scope.launch {
                    val (ok, _) = dm.applyServicePreset("restore_stock")
                    items = dm.getServices().filter { it.installed }
                    onMsg(if (ok) s.restoreStock else "Error")
                }
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(items) { svc ->
                TvRowCard(
                    title = "${svc.label} (${svc.category})",
                    subtitle = svc.packageName,
                    badge = if (svc.enabled) s.enabled else s.disabled,
                    actionLabel = if (svc.enabled) s.disabled else s.enabled
                ) {
                    scope.launch {
                        val (ok, _) = dm.toggleService(svc.packageName, !svc.enabled)
                        items = dm.getServices().filter { it.installed }
                        onMsg(if (ok) "${svc.label}: ${if (!svc.enabled) s.enabled else s.disabled}" else "Error")
                    }
                }
            }
        }
    }
}

@Composable
private fun NetworkSubScreen(dm: DeviceManager, s: TvStrings, onMsg: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var net by remember { mutableStateOf<NetworkStatus?>(null) }

    LaunchedEffect(Unit) { net = dm.getNetworkStatus() }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            "Private DNS: ${net?.let { if (it.privateDnsMode == "hostname") it.privateDnsHost else it.privateDnsMode } ?: "—"}",
            color = TvColors.TextPrimary,
            fontSize = 14.sp
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TvButton("DNS: Off") {
                scope.launch {
                    dm.setPrivateDns("off", null)
                    net = dm.getNetworkStatus()
                    onMsg("DNS: Off")
                }
            }
            TvButton("DNS: AdGuard") {
                scope.launch {
                    dm.setPrivateDns("hostname", "dns.adguard-dns.com")
                    net = dm.getNetworkStatus()
                    onMsg("DNS: AdGuard")
                }
            }
            TvButton("DNS: Mullvad") {
                scope.launch {
                    dm.setPrivateDns("hostname", "base.dns.mullvad.net")
                    net = dm.getNetworkStatus()
                    onMsg("DNS: Mullvad")
                }
            }
        }

        TvRowCard(
            title = "FlClash VPN",
            subtitle = if (net?.vpnTunnelActive == true) "tun0" else if (net?.flclashRunning == true) s.enabled else s.disabled,
            actionLabel = s.open
        ) {
            scope.launch {
                dm.networkAppAction("flclash", "launch")
                net = dm.getNetworkStatus()
            }
        }

        TvRowCard(
            title = "LocalSend",
            subtitle = "${if (net?.localSendRunning == true) s.enabled else s.disabled} · Doze: ${if (net?.localSendWhitelisted == true) s.enabled else s.disabled}",
            actionLabel = s.localsendBg
        ) {
            scope.launch {
                dm.networkAppAction("localsend", "whitelist_on")
                dm.networkAppAction("localsend", "launch_bg")
                net = dm.getNetworkStatus()
                onMsg(s.localsendBg)
            }
        }
    }
}

@Composable
private fun AppsScreen(
    dm: DeviceManager,
    s: TvStrings,
    pinned: List<PinnedAppItem>,
    onMsg: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var foss by remember { mutableStateOf<List<FossAppStatus>>(emptyList()) }
    var apps by remember { mutableStateOf<List<AppInfo>>(emptyList()) }
    var showFoss by remember { mutableStateOf(true) }
    val pinnedSet = remember(pinned) { pinned.map { it.packageName }.toSet() }

    LaunchedEffect(Unit) {
        apps = dm.getInstalledApps().filter { !it.isSystem }
        foss = dm.fossUpdater.checkAll()
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TvButton(s.fossUpdates) { showFoss = true }
            TvButton("${s.userApps} (${apps.size})") { showFoss = false }
        }

        if (showFoss) {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(foss) { f ->
                    TvRowCard(
                        title = f.name,
                        subtitle = "${f.installedVersion ?: "—"} → ${f.latestVersion ?: "—"}",
                        badge = if (f.updateAvailable) s.update else null,
                        actionLabel = if (f.updateAvailable) s.update else s.reinstall,
                        enabled = f.downloadUrl != null
                    ) {
                        scope.launch {
                            onMsg("${f.name}...")
                            val (ok, msg) = dm.updateFossApp(f.id)
                            foss = dm.fossUpdater.checkAll()
                            onMsg(if (ok) "${f.name} OK" else msg)
                        }
                    }
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(apps) { app ->
                    val isPinned = app.packageName in pinnedSet
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(TvColors.Card, RoundedCornerShape(8.dp))
                            .border(1.dp, TvColors.Border, RoundedCornerShape(8.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(app.label, color = TvColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Text("${app.packageName} · v${app.versionName}", color = TvColors.TextMuted, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TvButton(if (isPinned) s.unpin else s.pin) {
                                scope.launch { dm.togglePinnedApp(app.packageName) }
                            }
                            TvButton(s.open) {
                                scope.launch { dm.appAction(app.packageName, "launch") }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen(
    dm: DeviceManager,
    s: TvStrings,
    prefs: UserPreferences,
    adbState: AdbState,
    onRefresh: () -> Unit,
    onSelfUpdateFound: (FossAppStatus?) -> Unit,
    onMsg: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var qol by remember { mutableStateOf<QolSettings?>(null) }
    var serverRunning by remember { mutableStateOf(WebServerService.isRunning) }

    LaunchedEffect(Unit) { qol = dm.getQolSettings() }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            TvRowCard(
                title = s.language,
                subtitle = prefs.language.uppercase(),
                actionLabel = if (prefs.language == "ru") "EN" else "RU"
            ) {
                val next = if (prefs.language == "ru") "en" else "ru"
                dm.updatePreferences(language = next)
                onRefresh()
            }
        }
        item {
            TvRowCard(
                title = s.greeting,
                subtitle = if (prefs.showGreeting) s.enabled else s.disabled,
                actionLabel = if (prefs.showGreeting) s.disabled else s.enabled
            ) {
                dm.updatePreferences(showGreeting = !prefs.showGreeting)
                onRefresh()
            }
        }
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TvColors.Card, RoundedCornerShape(8.dp))
                    .border(1.dp, TvColors.Border, RoundedCornerShape(8.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(s.weather, color = TvColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text(prefs.weatherCity.ifEmpty { s.cityAuto }, color = TvColors.TextMuted, fontSize = 12.sp)
                    }
                    TvButton(if (prefs.showWeather) s.disabled else s.enabled) {
                        dm.updatePreferences(showWeather = !prefs.showWeather)
                        onRefresh()
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("" to s.cityAuto, "Moscow" to "Moscow", "Kyiv" to "Kyiv", "London" to "London").forEach { (c, label) ->
                        TvButton(label) {
                            dm.updatePreferences(weatherCity = c)
                            onRefresh()
                        }
                    }
                }
            }
        }
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TvColors.Card, RoundedCornerShape(8.dp))
                    .border(1.dp, TvColors.Border, RoundedCornerShape(8.dp))
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("${s.animations}: ${qol?.animationScale ?: "—"}x", color = TvColors.TextPrimary, fontSize = 14.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0f to "0x", 0.5f to "0.5x", 1.0f to "1.0x").forEach { (scale, lbl) ->
                        TvButton(lbl) {
                            scope.launch {
                                dm.setAnimationScale(scale)
                                qol = dm.getQolSettings()
                                onMsg("${s.animations}: $lbl")
                            }
                        }
                    }
                }
            }
        }
        item {
            TvRowCard(
                title = s.companionAuth,
                subtitle = if (prefs.authRequired) "${s.enabled} · ${prefs.apiToken.take(8)}..." else s.disabled,
                actionLabel = if (prefs.authRequired) s.disabled else s.enabled
            ) {
                dm.updatePreferences(authRequired = !prefs.authRequired)
                onRefresh()
            }
        }
        item {
            TvRowCard(
                title = "${s.webServer} (:${dm.getWebPort()})",
                subtitle = if (serverRunning) s.enabled else s.disabled,
                actionLabel = if (serverRunning) s.disabled else s.enabled
            ) {
                if (serverRunning) WebServerService.stop(context) else WebServerService.start(context)
                serverRunning = !serverRunning
            }
        }
        item {
            TvRowCard(
                title = s.autostart,
                subtitle = if (prefs.autostartOnBoot) s.enabled else s.disabled,
                actionLabel = if (prefs.autostartOnBoot) s.disabled else s.enabled
            ) {
                dm.updatePreferences(autostartOnBoot = !prefs.autostartOnBoot)
                onRefresh()
            }
        }
        item {
            TvRowCard(
                title = s.keepWifiAwake,
                subtitle = if (prefs.keepWifiAwake) s.enabled else s.disabled,
                actionLabel = if (prefs.keepWifiAwake) s.disabled else s.enabled
            ) {
                dm.updatePreferences(keepWifiAwake = !prefs.keepWifiAwake)
                onRefresh()
            }
        }
        item {
            TvRowCard(
                title = s.watchdogLocalSend,
                subtitle = if (prefs.watchdogLocalSend) s.enabled else s.disabled,
                actionLabel = if (prefs.watchdogLocalSend) s.disabled else s.enabled
            ) {
                dm.updatePreferences(watchdogLocalSend = !prefs.watchdogLocalSend)
                onRefresh()
            }
        }
        item {
            TvRowCard(
                title = "TVDeck v${BuildConfig.VERSION_NAME}",
                subtitle = "github.com/p0lymatic/TVDeck",
                actionLabel = s.checkUpdates
            ) {
                scope.launch {
                    val info = dm.fossUpdater.getSpecById("tvdeck")
                    onSelfUpdateFound(info)
                    if (info?.updateAvailable == true) {
                        onMsg("${s.updateAvailableBanner} ${info.latestVersion}")
                    } else {
                        onMsg("TVDeck v${BuildConfig.VERSION_NAME} (latest)")
                    }
                }
            }
        }
        item {
            TvRowCard(
                title = "Local ADB (127.0.0.1:5555)",
                subtitle = adbState.name,
                actionLabel = s.reconnectAdb
            ) {
                scope.launch {
                    val ok = dm.adb.reconnect()
                    onMsg(if (ok) s.adbConnected else s.adbDisconnected)
                }
            }
        }
    }
}

@Composable
private fun TvNavButton(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected || focused) TvColors.Elevated else Color.Transparent)
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) TvColors.FocusBorder else if (selected) TvColors.Border else Color.Transparent,
                shape = RoundedCornerShape(6.dp)
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected || focused) TvColors.TextPrimary else TvColors.TextSecondary,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = label,
            color = if (selected || focused) TvColors.TextPrimary else TvColors.TextSecondary,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal
        )
    }
}

@Composable
private fun TvButton(label: String, icon: ImageVector? = null, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (focused) TvColors.Elevated else TvColors.Card)
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) TvColors.FocusBorder else TvColors.Border,
                shape = RoundedCornerShape(6.dp)
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = TvColors.TextPrimary, modifier = Modifier.size(15.dp))
        }
        Text(label, color = TvColors.TextPrimary, fontSize = 13.sp)
    }
}

@Composable
private fun PinnedAppCard(
    app: PinnedAppItem,
    icon: ImageBitmap?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (focused) TvColors.Elevated else TvColors.Card)
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) TvColors.FocusBorder else TvColors.Border,
                shape = RoundedCornerShape(8.dp)
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(enabled = app.installed, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (icon != null) {
            Image(bitmap = icon, contentDescription = null, modifier = Modifier.size(26.dp).clip(RoundedCornerShape(6.dp)))
        }
        Text(
            text = app.label,
            color = if (app.installed) TvColors.TextPrimary else TvColors.TextMuted,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(if (app.running) TvColors.Green else TvColors.Border)
        )
    }
}

@Composable
private fun ProgressMetricTile(label: String, value: String, progress: Float, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(TvColors.Card, RoundedCornerShape(10.dp))
            .border(1.dp, TvColors.Border, RoundedCornerShape(10.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(label, color = TvColors.TextMuted, fontSize = 12.sp)
        Text(value, color = TvColors.TextPrimary, fontSize = 16.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(CircleShape)
                .background(TvColors.Border)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress.coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .background(TvColors.TextPrimary)
            )
        }
    }
}

@Composable
private fun TvRowCard(
    title: String,
    subtitle: String,
    badge: String? = null,
    actionLabel: String,
    enabled: Boolean = true,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(TvColors.Card, RoundedCornerShape(8.dp))
            .border(1.dp, TvColors.Border, RoundedCornerShape(8.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(title, color = TvColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                if (badge != null) {
                    Text(
                        badge,
                        color = TvColors.TextSecondary,
                        fontSize = 11.sp,
                        modifier = Modifier
                            .background(TvColors.Elevated, RoundedCornerShape(4.dp))
                            .border(1.dp, TvColors.Border, RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Text(subtitle, color = TvColors.TextMuted, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
        }
        if (enabled) {
            TvButton(actionLabel, onClick = onAction)
        }
    }
}
