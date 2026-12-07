package app.p0lymatic.tvdeck.companion

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.p0lymatic.tvdeck.companion.data.AppInfo
import app.p0lymatic.tvdeck.companion.data.DeviceRepository
import app.p0lymatic.tvdeck.companion.data.FossAppStatus
import app.p0lymatic.tvdeck.companion.data.LauncherInfo
import app.p0lymatic.tvdeck.companion.data.MdnsBrowser
import app.p0lymatic.tvdeck.companion.data.NetworkStatus
import app.p0lymatic.tvdeck.companion.data.PinnedAppItem
import app.p0lymatic.tvdeck.companion.data.QolSettings
import app.p0lymatic.tvdeck.companion.data.SelfUpdateInfo
import app.p0lymatic.tvdeck.companion.data.SelfUpdater
import app.p0lymatic.tvdeck.companion.data.ServiceItem
import app.p0lymatic.tvdeck.companion.data.SystemStatus
import app.p0lymatic.tvdeck.companion.data.ThemeMode
import app.p0lymatic.tvdeck.companion.data.TvDeckApiClient
import app.p0lymatic.tvdeck.companion.data.TvDevice
import app.p0lymatic.tvdeck.companion.data.UserPreferences
import app.p0lymatic.tvdeck.companion.data.WeatherInfo
import app.p0lymatic.tvdeck.companion.ui.AppsScreen
import app.p0lymatic.tvdeck.companion.ui.ConnectSheet
import app.p0lymatic.tvdeck.companion.ui.OverviewScreen
import app.p0lymatic.tvdeck.companion.ui.RemoteScreen
import app.p0lymatic.tvdeck.companion.ui.SystemScreen
import app.p0lymatic.tvdeck.companion.ui.getStrings
import app.p0lymatic.tvdeck.companion.ui.theme.TVDeckCompanionTheme
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.launch

enum class CompanionTab { OVERVIEW, REMOTE, SYSTEM, APPS }

class MainActivity : ComponentActivity() {
    private var interceptVolumeKeys = false
    private var volumeHandler: ((String) -> Unit)? = null
    private var initialTabState by mutableStateOf(CompanionTab.OVERVIEW)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (intent?.getStringExtra("open_tab") == "remote") {
            initialTabState = CompanionTab.REMOTE
        }
        setContent {
            val repo = remember { DeviceRepository(applicationContext) }
            val mdns = remember { MdnsBrowser(applicationContext) }
            val api = remember { TvDeckApiClient() }
            val ws = remember { api.openRemoteWebSocket() }
            var themeMode by remember { mutableStateOf(repo.getThemeMode()) }

            TVDeckCompanionTheme(themeMode = themeMode) {
                CompanionApp(
                    repo = repo,
                    mdns = mdns,
                    api = api,
                    ws = ws,
                    initialTab = initialTabState,
                    themeMode = themeMode,
                    onThemeChange = {
                        themeMode = it
                        repo.setThemeMode(it)
                    },
                    onVolumeHook = { enabled, handler ->
                        interceptVolumeKeys = enabled
                        volumeHandler = handler
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getStringExtra("open_tab") == "remote") {
            initialTabState = CompanionTab.REMOTE
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (interceptVolumeKeys) {
            if (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP || event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
                if (event.action == KeyEvent.ACTION_DOWN) {
                    val key = if (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP) "KEYCODE_VOLUME_UP" else "KEYCODE_VOLUME_DOWN"
                    volumeHandler?.invoke(key)
                }
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CompanionApp(
    repo: DeviceRepository,
    mdns: MdnsBrowser,
    api: TvDeckApiClient,
    ws: app.p0lymatic.tvdeck.companion.data.RemoteWebSocketClient,
    initialTab: CompanionTab,
    themeMode: ThemeMode,
    onThemeChange: (ThemeMode) -> Unit,
    onVolumeHook: (Boolean, ((String) -> Unit)?) -> Unit
) {
    val snackbar = remember { SnackbarHostState() }
    val baseScope = rememberCoroutineScope()
    val safeHandler = remember {
        CoroutineExceptionHandler { _, throwable ->
            baseScope.launch {
                runCatching { snackbar.showSnackbar(throwable.message ?: "Network error") }
            }
        }
    }
    val lifecycleOwner = LocalLifecycleOwner.current

    var tab by remember { mutableStateOf(initialTab) }
    LaunchedEffect(initialTab) { tab = initialTab }

    var savedDevices by remember { mutableStateOf(repo.getSavedDevices()) }
    var activeDevice by remember { mutableStateOf<TvDevice?>(repo.getActiveDevice()) }
    val discovered by mdns.discovered.collectAsState()
    val wsConnected by ws.connected.collectAsState()

    // Hoisted state cache for instant tab switching
    var status by remember { mutableStateOf<SystemStatus?>(null) }
    var prefs by remember { mutableStateOf<UserPreferences?>(null) }
    var weather by remember { mutableStateOf<WeatherInfo?>(null) }
    var pinned by remember { mutableStateOf<List<PinnedAppItem>>(emptyList()) }
    var launchers by remember { mutableStateOf<List<LauncherInfo>>(emptyList()) }
    var services by remember { mutableStateOf<List<ServiceItem>>(emptyList()) }
    var network by remember { mutableStateOf<NetworkStatus?>(null) }
    var qol by remember { mutableStateOf<QolSettings?>(null) }
    var apps by remember { mutableStateOf<List<AppInfo>>(emptyList()) }
    var foss by remember { mutableStateOf<List<FossAppStatus>>(emptyList()) }

    var showConnectSheet by remember { mutableStateOf(false) }
    var remoteBackToTv by remember { mutableStateOf(repo.isRemoteBackToTv()) }
    var selfUpdate by remember { mutableStateOf<SelfUpdateInfo?>(null) }
    val haptics = LocalHapticFeedback.current

    LaunchedEffect(Unit) {
        selfUpdate = SelfUpdater.checkForUpdate()
    }

    BackHandler(enabled = tab != CompanionTab.OVERVIEW) {
        if (tab == CompanionTab.REMOTE && remoteBackToTv && activeDevice != null) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            if (!ws.sendKey("KEYCODE_BACK")) {
                baseScope.launch(safeHandler) { runCatching { api.sendKey("KEYCODE_BACK") } }
            }
        } else {
            tab = CompanionTab.OVERVIEW
        }
    }

    val lang = prefs?.language ?: "ru"
    val s = remember(lang) { getStrings(lang) }

    fun toast(msg: String) {
        baseScope.launch(safeHandler) { snackbar.showSnackbar(msg) }
    }

    fun refreshCore() {
        val dev = activeDevice ?: return
        api.device = dev
        baseScope.launch(safeHandler) {
            runCatching { status = api.getStatus() }
            runCatching {
                val p = api.getPreferences()
                prefs = p
                weather = if (p.showWeather) api.getWeather() else null
            }
            runCatching { pinned = api.getPinnedApps() }
        }
    }

    fun refreshSystem() {
        if (activeDevice == null) return
        baseScope.launch(safeHandler) {
            runCatching { launchers = api.getLaunchers() }
            runCatching { services = api.getServices() }
            runCatching { network = api.getNetwork() }
            runCatching { qol = api.getQol() }
        }
    }

    fun refreshApps() {
        if (activeDevice == null) return
        baseScope.launch(safeHandler) {
            runCatching { apps = api.getApps() }
            runCatching { foss = api.getFoss() }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                ws.ensureConnected()
                refreshCore()
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(obs)
        }
    }

    DisposableEffect(Unit) {
        mdns.start()
        onDispose {
            mdns.stop()
            ws.close()
        }
    }

    LaunchedEffect(discovered) {
        if (activeDevice == null && discovered.isNotEmpty()) {
            val first = discovered.first()
            savedDevices = repo.saveDevice(first)
            activeDevice = first
        }
    }

    LaunchedEffect(activeDevice) {
        api.device = activeDevice
        if (activeDevice != null) {
            ws.connect()
            refreshCore()
            refreshSystem()
            refreshApps()
        } else {
            ws.close()
            status = null
        }
    }

    LaunchedEffect(tab, activeDevice) {
        onVolumeHook(tab == CompanionTab.REMOTE && activeDevice != null) { keyCode ->
            if (!ws.sendKey(keyCode)) {
                baseScope.launch(safeHandler) { runCatching { api.sendKey(keyCode) } }
            }
        }
    }

    val qrLauncher = rememberLauncherForActivityResult(ScanContract()) { res ->
        val raw = res.contents ?: return@rememberLauncherForActivityResult
        val parsed = repo.parseQrOrUrl(raw)
        if (parsed != null) {
            savedDevices = repo.saveDevice(parsed)
            activeDevice = parsed
            showConnectSheet = false
            toast("${parsed.host}:${parsed.port}")
        } else {
            toast("Invalid QR")
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { showConnectSheet = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            activeDevice == null -> MaterialTheme.colorScheme.outlineVariant
                                            status?.adbState == "CONNECTED" -> Color(0xFF22C55E)
                                            else -> Color(0xFFF59E0B)
                                        }
                                    )
                            )
                            Spacer(Modifier.width(8.dp))
                            Icon(Icons.Rounded.Tv, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = activeDevice?.name ?: s.connectTv,
                                style = MaterialTheme.typography.labelLarge
                            )
                            Spacer(Modifier.width(4.dp))
                            Icon(Icons.Rounded.ExpandMore, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }
                },
                actions = {
                    IconButton(onClick = {
                        ws.ensureConnected()
                        refreshCore()
                        refreshSystem()
                        refreshApps()
                    }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh")
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tab == CompanionTab.OVERVIEW,
                    onClick = { tab = CompanionTab.OVERVIEW },
                    icon = { Icon(Icons.Rounded.Dashboard, contentDescription = s.overview) },
                    label = { Text(s.overview) }
                )
                NavigationBarItem(
                    selected = tab == CompanionTab.REMOTE,
                    onClick = { tab = CompanionTab.REMOTE },
                    icon = { Icon(Icons.Rounded.Gamepad, contentDescription = s.remote) },
                    label = { Text(s.remote) }
                )
                NavigationBarItem(
                    selected = tab == CompanionTab.SYSTEM,
                    onClick = { tab = CompanionTab.SYSTEM },
                    icon = { Icon(Icons.Rounded.Tune, contentDescription = s.system) },
                    label = { Text(s.system) }
                )
                NavigationBarItem(
                    selected = tab == CompanionTab.APPS,
                    onClick = { tab = CompanionTab.APPS },
                    icon = { Icon(Icons.Rounded.Apps, contentDescription = s.apps) },
                    label = { Text(s.apps) }
                )
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            when (tab) {
                CompanionTab.OVERVIEW -> OverviewScreen(
                    api = api,
                    hasDevice = activeDevice != null,
                    status = status,
                    prefs = prefs,
                    weather = weather,
                    pinned = pinned,
                    selfUpdate = selfUpdate,
                    s = s,
                    lang = lang,
                    onOpenConnect = { showConnectSheet = true },
                    onRefresh = ::refreshCore,
                    onToast = ::toast
                )
                CompanionTab.REMOTE -> RemoteScreen(
                    api = api,
                    ws = ws,
                    wsConnected = wsConnected,
                    pinnedApps = pinned,
                    s = s,
                    onToast = ::toast
                )
                CompanionTab.SYSTEM -> SystemScreen(
                    api = api,
                    prefs = prefs,
                    launchers = launchers,
                    services = services,
                    network = network,
                    qol = qol,
                    onRefreshSystem = ::refreshSystem,
                    themeMode = themeMode,
                    onThemeChange = onThemeChange,
                    remoteBackToTv = remoteBackToTv,
                    onRemoteBackToTvChange = {
                        remoteBackToTv = it
                        repo.setRemoteBackToTv(it)
                    },
                    selfUpdate = selfUpdate,
                    onSelfUpdateChange = { selfUpdate = it },
                    onRefreshPrefs = ::refreshCore,
                    s = s,
                    onToast = ::toast
                )
                CompanionTab.APPS -> AppsScreen(
                    api = api,
                    apps = apps,
                    foss = foss,
                    pinnedApps = pinned,
                    onRefreshApps = ::refreshApps,
                    onRefreshPinned = ::refreshCore,
                    s = s,
                    onToast = ::toast
                )
            }
        }
    }

    if (showConnectSheet) {
        ConnectSheet(
            discovered = discovered,
            saved = savedDevices,
            activeId = activeDevice?.id,
            s = s,
            onSelect = { dev ->
                savedDevices = repo.saveDevice(dev)
                activeDevice = dev
                showConnectSheet = false
            },
            onRemove = { id ->
                savedDevices = repo.removeDevice(id)
                if (activeDevice?.id == id) activeDevice = repo.getActiveDevice()
            },
            onManualConnect = { hostPort, token ->
                val parsed = repo.parseQrOrUrl(hostPort)?.copy(
                    token = token.trim(),
                    authRequired = token.isNotBlank()
                )
                if (parsed != null) {
                    savedDevices = repo.saveDevice(parsed)
                    activeDevice = parsed
                    showConnectSheet = false
                } else {
                    toast("Invalid host")
                }
            },
            onScanQr = {
                val opts = ScanOptions().apply {
                    setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                    setPrompt(s.scanQr)
                    setBeepEnabled(false)
                }
                qrLauncher.launch(opts)
            },
            onDismiss = { showConnectSheet = false }
        )
    }
}
