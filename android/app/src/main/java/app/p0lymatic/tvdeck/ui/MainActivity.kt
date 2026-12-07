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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.p0lymatic.tvdeck.adb.AdbState
import app.p0lymatic.tvdeck.core.AppContainer
import app.p0lymatic.tvdeck.core.AppInfo
import app.p0lymatic.tvdeck.core.DeviceManager
import app.p0lymatic.tvdeck.core.FossAppStatus
import app.p0lymatic.tvdeck.core.LauncherInfo
import app.p0lymatic.tvdeck.core.NetworkStatus
import app.p0lymatic.tvdeck.core.QolSettings
import app.p0lymatic.tvdeck.core.ServiceItem
import app.p0lymatic.tvdeck.core.SystemStatus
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

private enum class TvSection(val title: String) {
    OVERVIEW("Обзор"),
    LAUNCHER("Лаунчер"),
    SERVICES("Сервисы"),
    NETWORK("Сеть"),
    APPS("Приложения"),
    SETTINGS("Настройки")
}

@Composable
private fun TvDeckApp(dm: DeviceManager) {
    val scope = rememberCoroutineScope()
    var section by remember { mutableStateOf(TvSection.OVERVIEW) }
    var status by remember { mutableStateOf<SystemStatus?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val adbState by dm.adb.state.collectAsState()

    fun showMsg(text: String) {
        message = text
    }

    suspend fun refreshStatus() {
        status = dm.getSystemStatus()
    }

    LaunchedEffect(adbState) {
        refreshStatus()
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(TvColors.Bg)
            .padding(24.dp),
        horizontalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        // Left Navigation Rail
        Column(
            modifier = Modifier
                .width(210.dp)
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

            TvSection.entries.forEach { item ->
                TvNavButton(
                    label = item.title,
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
                        AdbState.CONNECTED -> "ADB подключён"
                        AdbState.AWAITING_AUTH -> "Подтвердите ADB на ТВ"
                        else -> "ADB отключён"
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
                    status = status,
                    adbState = adbState,
                    onRefresh = { scope.launch { refreshStatus() } },
                    onMsg = ::showMsg
                )
                TvSection.LAUNCHER -> LauncherScreen(dm, ::showMsg)
                TvSection.SERVICES -> ServicesScreen(dm, ::showMsg)
                TvSection.NETWORK -> NetworkScreen(dm, ::showMsg)
                TvSection.APPS -> AppsScreen(dm, ::showMsg)
                TvSection.SETTINGS -> SettingsScreen(dm, adbState, ::showMsg)
            }
        }
    }
}

@Composable
private fun OverviewScreen(
    dm: DeviceManager,
    status: SystemStatus?,
    adbState: AdbState,
    onRefresh: () -> Unit,
    onMsg: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val url = status?.let { "http://${it.ipAddress}:${it.webPort}" } ?: "http://127.0.0.1:8888"
    val qr = remember(url) { generateQrBitmap(url, 220) }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            MetricTile("Память", status?.let { "${it.storageFreeMb} МБ свободно" } ?: "—", Modifier.weight(1f))
            MetricTile("RAM", status?.let { "${it.ramUsedMb} / ${it.ramTotalMb} МБ" } ?: "—", Modifier.weight(1f))
            MetricTile("Температура", status?.tempCelsius?.let { "$it°C" } ?: "—", Modifier.weight(1f))
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(TvColors.Card, RoundedCornerShape(10.dp))
                .border(1.dp, TvColors.Border, RoundedCornerShape(10.dp))
                .padding(18.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                Text("Веб-доступ", color = TvColors.TextSecondary, fontSize = 13.sp)
                Text(url, color = TvColors.TextPrimary, fontSize = 20.sp, fontFamily = FontFamily.Monospace)
                Text(
                    if (adbState == AdbState.AWAITING_AUTH) "Разрешите отладку в окне Android на экране"
                    else "Откройте адрес в браузере на ПК или телефоне",
                    color = TvColors.TextMuted,
                    fontSize = 12.sp
                )
            }
            if (qr != null) {
                Box(
                    modifier = Modifier
                        .size(116.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.White)
                        .padding(6.dp)
                ) {
                    Image(bitmap = qr, contentDescription = "QR", modifier = Modifier.fillMaxSize())
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TvButton("Очистить кэш") {
                scope.launch {
                    val (_, msg) = dm.trimCaches()
                    onRefresh()
                    onMsg(msg)
                }
            }
            TvButton("LocalSend в фон") {
                scope.launch {
                    val (ok, _) = dm.networkAppAction("localsend", "launch_bg")
                    onMsg(if (ok) "LocalSend запущен в фоне" else "Ошибка запуска LocalSend")
                }
            }
            TvButton("Переподключить ADB") {
                scope.launch {
                    val ok = dm.adb.reconnect()
                    onRefresh()
                    onMsg(if (ok) "ADB подключён" else "Ошибка ADB")
                }
            }
            TvButton("Перезагрузка ТВ") {
                scope.launch { dm.powerAction("reboot") }
            }
        }
    }
}

@Composable
private fun LauncherScreen(dm: DeviceManager, onMsg: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<LauncherInfo>>(emptyList()) }

    LaunchedEffect(Unit) { items = dm.getLaunchers() }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(items) { item ->
            TvRowCard(
                title = item.label,
                subtitle = item.packageName,
                badge = if (item.active) "Активен" else if (!item.installed) "Не установлен" else null,
                actionLabel = if (item.active) "Текущий" else "Выбрать",
                enabled = item.installed && !item.active
            ) {
                scope.launch {
                    val (ok, _) = dm.selectLauncher(item.id)
                    items = dm.getLaunchers()
                    onMsg(if (ok) "Лаунчер: ${item.label}" else "Ошибка переключения")
                }
            }
        }
    }
}

@Composable
private fun ServicesScreen(dm: DeviceManager, onMsg: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<ServiceItem>>(emptyList()) }

    LaunchedEffect(Unit) { items = dm.getServices().filter { it.installed } }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TvButton("Пресет: Чистый ТВ") {
                scope.launch {
                    val (ok, _) = dm.applyServicePreset("clean")
                    items = dm.getServices().filter { it.installed }
                    onMsg(if (ok) "Пресет «Чистый ТВ» применён" else "Ошибка")
                }
            }
            TvButton("Откат к стоку") {
                scope.launch {
                    val (ok, _) = dm.applyServicePreset("restore_stock")
                    items = dm.getServices().filter { it.installed }
                    onMsg(if (ok) "Системные пакеты включены" else "Ошибка")
                }
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(items) { svc ->
                TvRowCard(
                    title = "${svc.label} (${svc.category})",
                    subtitle = svc.packageName,
                    badge = if (svc.enabled) "Вкл" else "Выкл",
                    actionLabel = if (svc.enabled) "Отключить" else "Включить"
                ) {
                    scope.launch {
                        val (ok, _) = dm.toggleService(svc.packageName, !svc.enabled)
                        items = dm.getServices().filter { it.installed }
                        onMsg(if (ok) "${svc.label}: ${if (!svc.enabled) "Вкл" else "Выкл"}" else "Ошибка")
                    }
                }
            }
        }
    }
}

@Composable
private fun NetworkScreen(dm: DeviceManager, onMsg: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var net by remember { mutableStateOf<NetworkStatus?>(null) }

    LaunchedEffect(Unit) { net = dm.getNetworkStatus() }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(
            "Private DNS: ${net?.let { if (it.privateDnsMode == "hostname") it.privateDnsHost else it.privateDnsMode } ?: "—"}",
            color = TvColors.TextPrimary,
            fontSize = 15.sp
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TvButton("DNS: Выкл") {
                scope.launch {
                    dm.setPrivateDns("off", null)
                    net = dm.getNetworkStatus()
                    onMsg("Private DNS выключен")
                }
            }
            TvButton("DNS: AdGuard") {
                scope.launch {
                    dm.setPrivateDns("hostname", "dns.adguard-dns.com")
                    net = dm.getNetworkStatus()
                    onMsg("Private DNS: AdGuard")
                }
            }
            TvButton("DNS: Mullvad") {
                scope.launch {
                    dm.setPrivateDns("hostname", "base.dns.mullvad.net")
                    net = dm.getNetworkStatus()
                    onMsg("Private DNS: Mullvad")
                }
            }
        }

        TvRowCard(
            title = "FlClash VPN",
            subtitle = if (net?.vpnTunnelActive == true) "tun0 активен" else if (net?.flclashRunning == true) "Запущен" else "Остановлен",
            actionLabel = "Открыть"
        ) {
            scope.launch {
                dm.networkAppAction("flclash", "launch")
                net = dm.getNetworkStatus()
            }
        }

        TvRowCard(
            title = "LocalSend",
            subtitle = "Фон: ${if (net?.localSendRunning == true) "Работает" else "Нет"} · Doze: ${if (net?.localSendWhitelisted == true) "В списке" else "Нет"}",
            actionLabel = "В фон"
        ) {
            scope.launch {
                dm.networkAppAction("localsend", "whitelist_on")
                dm.networkAppAction("localsend", "launch_bg")
                net = dm.getNetworkStatus()
                onMsg("LocalSend запущен в фоне")
            }
        }
    }
}

@Composable
private fun AppsScreen(dm: DeviceManager, onMsg: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var foss by remember { mutableStateOf<List<FossAppStatus>>(emptyList()) }
    var apps by remember { mutableStateOf<List<AppInfo>>(emptyList()) }
    var showFoss by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        apps = dm.getInstalledApps().filter { !it.isSystem }
        foss = dm.fossUpdater.checkAll()
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TvButton("FOSS-обновления") { showFoss = true }
            TvButton("Пользовательские (${apps.size})") { showFoss = false }
        }

        if (showFoss) {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(foss) { f ->
                    TvRowCard(
                        title = f.name,
                        subtitle = "${f.installedVersion ?: "—"} → ${f.latestVersion ?: "—"}",
                        badge = if (f.updateAvailable) "Доступно" else "Актуально",
                        actionLabel = if (f.updateAvailable) "Обновить" else "Переустановить",
                        enabled = f.downloadUrl != null
                    ) {
                        scope.launch {
                            onMsg("Скачивание ${f.name}...")
                            val (ok, msg) = dm.updateFossApp(f.id)
                            foss = dm.fossUpdater.checkAll()
                            onMsg(if (ok) "${f.name} обновлён" else msg)
                        }
                    }
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(apps) { app ->
                    TvRowCard(
                        title = app.label,
                        subtitle = "${app.packageName} · v${app.versionName}",
                        badge = if (app.enabled) null else "Откл",
                        actionLabel = "Открыть"
                    ) {
                        scope.launch { dm.appAction(app.packageName, "launch") }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen(dm: DeviceManager, adbState: AdbState, onMsg: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var qol by remember { mutableStateOf<QolSettings?>(null) }
    var serverRunning by remember { mutableStateOf(WebServerService.isRunning) }

    LaunchedEffect(Unit) { qol = dm.getQolSettings() }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Скорость анимаций: ${qol?.animationScale ?: "—"}x", color = TvColors.TextPrimary, fontSize = 15.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(0f to "0x", 0.5f to "0.5x", 1.0f to "1.0x").forEach { (s, label) ->
                TvButton(label) {
                    scope.launch {
                        dm.setAnimationScale(s)
                        qol = dm.getQolSettings()
                        onMsg("Анимации: $label")
                    }
                }
            }
        }

        TvRowCard(
            title = "Веб-сервер (:${dm.getWebPort()})",
            subtitle = if (serverRunning) "Запущен" else "Остановлен",
            actionLabel = if (serverRunning) "Остановить" else "Запустить"
        ) {
            if (serverRunning) WebServerService.stop(context) else WebServerService.start(context)
            serverRunning = !serverRunning
        }

        TvRowCard(
            title = "Автозапуск веб-сервера",
            subtitle = if (dm.isAutostartOnBoot()) "Включён" else "Выключен",
            actionLabel = "Переключить"
        ) {
            val next = !dm.isAutostartOnBoot()
            dm.setAutostartOnBoot(next)
            scope.launch { qol = dm.getQolSettings() }
            onMsg(if (next) "Автозапуск включён" else "Автозапуск выключен")
        }

        TvRowCard(
            title = "Local ADB (127.0.0.1:5555)",
            subtitle = adbState.name,
            actionLabel = "Переподключить"
        ) {
            scope.launch {
                val ok = dm.adb.reconnect()
                onMsg(if (ok) "ADB подключён" else "Ошибка ADB")
            }
        }
    }
}

@Composable
private fun TvNavButton(label: String, selected: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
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
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(
            text = label,
            color = if (selected || focused) TvColors.TextPrimary else TvColors.TextSecondary,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal
        )
    }
}

@Composable
private fun TvButton(label: String, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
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
            .padding(horizontal = 14.dp, vertical = 9.dp)
    ) {
        Text(label, color = TvColors.TextPrimary, fontSize = 13.sp)
    }
}

@Composable
private fun MetricTile(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(TvColors.Card, RoundedCornerShape(10.dp))
            .border(1.dp, TvColors.Border, RoundedCornerShape(10.dp))
            .padding(16.dp)
    ) {
        Text(label, color = TvColors.TextMuted, fontSize = 12.sp)
        Spacer(Modifier.height(4.dp))
        Text(value, color = TvColors.TextPrimary, fontSize = 17.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold)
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
            TvButton(actionLabel, onAction)
        }
    }
}
