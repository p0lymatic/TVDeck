package app.p0lymatic.tvdeck.companion.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.p0lymatic.tvdeck.companion.BuildConfig
import app.p0lymatic.tvdeck.companion.data.LauncherInfo
import app.p0lymatic.tvdeck.companion.data.NetworkStatus
import app.p0lymatic.tvdeck.companion.data.QolSettings
import app.p0lymatic.tvdeck.companion.data.SelfUpdateInfo
import app.p0lymatic.tvdeck.companion.data.SelfUpdater
import app.p0lymatic.tvdeck.companion.data.ServiceItem
import app.p0lymatic.tvdeck.companion.data.ThemeMode
import app.p0lymatic.tvdeck.companion.data.TvDeckApiClient
import app.p0lymatic.tvdeck.companion.data.UserPreferences
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable
fun SystemScreen(
    api: TvDeckApiClient,
    prefs: UserPreferences?,
    launchers: List<LauncherInfo>,
    services: List<ServiceItem>,
    network: NetworkStatus?,
    qol: QolSettings?,
    onRefreshSystem: () -> Unit,
    themeMode: ThemeMode,
    onThemeChange: (ThemeMode) -> Unit,
    remoteBackToTv: Boolean,
    onRemoteBackToTvChange: (Boolean) -> Unit,
    selfUpdate: SelfUpdateInfo?,
    onSelfUpdateChange: (SelfUpdateInfo?) -> Unit,
    onRefreshPrefs: () -> Unit,
    s: CompanionStrings,
    onToast: (String) -> Unit
) {
    var sub by remember { mutableIntStateOf(0) }
    val tabs = listOf(s.launcher, s.services, s.network, s.settings)

    LaunchedEffect(Unit) {
        onRefreshSystem()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            tabs.forEachIndexed { idx, label ->
                SegmentedButton(
                    selected = sub == idx,
                    onClick = { sub = idx },
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = tabs.size)
                ) {
                    Text(label, maxLines = 1)
                }
            }
        }

        when (sub) {
            0 -> LaunchersSub(api, launchers, onRefreshSystem, s, onToast)
            1 -> ServicesSub(api, services, onRefreshSystem, s, onToast)
            2 -> NetworkSub(api, network, onRefreshSystem, onToast)
            else -> SettingsSub(api, prefs, qol, onRefreshSystem, themeMode, onThemeChange, remoteBackToTv, onRemoteBackToTvChange, selfUpdate, onSelfUpdateChange, onRefreshPrefs, s, onToast)
        }
    }
}

@Composable
private fun LaunchersSub(
    api: TvDeckApiClient,
    items: List<LauncherInfo>,
    onRefresh: () -> Unit,
    s: CompanionStrings,
    onToast: (String) -> Unit
) {
    val scope = rememberCoroutineScope()

    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(items) { l ->
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(l.label, style = MaterialTheme.typography.titleMedium)
                        Text(l.packageName, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    FilledTonalButton(
                        enabled = l.installed && !l.active,
                        onClick = {
                            scope.launch {
                                val (ok, msg) = api.selectLauncher(l.id)
                                onRefresh()
                                onToast(if (ok) l.label else msg)
                            }
                        }
                    ) {
                        Text(if (l.active) s.active else s.setDefault)
                    }
                }
            }
        }
    }
}

@Composable
private fun ServicesSub(
    api: TvDeckApiClient,
    allServices: List<ServiceItem>,
    onRefresh: () -> Unit,
    s: CompanionStrings,
    onToast: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val items = remember(allServices) { allServices.filter { it.installed } }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = {
                scope.launch {
                    api.applyPreset("clean")
                    onRefresh()
                    onToast(s.cleanPreset)
                }
            }) { Text(s.cleanPreset) }
            FilledTonalButton(onClick = {
                scope.launch {
                    api.applyPreset("restore_stock")
                    onRefresh()
                    onToast(s.restoreStock)
                }
            }) { Text(s.restoreStock) }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(items) { svc ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("${svc.label} (${svc.category})", style = MaterialTheme.typography.titleMedium)
                            Text(svc.packageName, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = svc.enabled,
                            onCheckedChange = { next ->
                                scope.launch {
                                    api.toggleService(svc.packageName, next)
                                    onRefresh()
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NetworkSub(
    api: TvDeckApiClient,
    net: NetworkStatus?,
    onRefresh: () -> Unit,
    onToast: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var customHost by remember(net?.privateDnsHost) { mutableStateOf(net?.privateDnsHost ?: "") }

    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Private DNS: ${net?.let { if (it.privateDnsMode == "hostname") it.privateDnsHost else it.privateDnsMode } ?: "—"}",
                    style = MaterialTheme.typography.titleMedium
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = {
                        scope.launch {
                            api.setDns("off")
                            onRefresh()
                            onToast("DNS: Off")
                        }
                    }) { Text("Off") }
                    FilledTonalButton(onClick = {
                        scope.launch {
                            api.setDns("hostname", "dns.adguard-dns.com")
                            onRefresh()
                            onToast("DNS: AdGuard")
                        }
                    }) { Text("AdGuard") }
                    FilledTonalButton(onClick = {
                        scope.launch {
                            api.setDns("hostname", "base.dns.mullvad.net")
                            onRefresh()
                            onToast("DNS: Mullvad")
                        }
                    }) { Text("Mullvad") }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = customHost,
                        onValueChange = { customHost = it },
                        label = { Text("Custom DoT hostname") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = {
                        scope.launch {
                            api.setDns("hostname", customHost)
                            onRefresh()
                            onToast("DNS updated")
                        }
                    }) { Text("OK") }
                }
            }
        }

        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(Modifier.weight(1f)) {
                    Text("FlClash VPN", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (net?.vpnTunnelActive == true) "tun0 Active" else if (net?.flclashRunning == true) "Running" else "Stopped",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilledTonalButton(onClick = {
                        scope.launch {
                            api.networkAppAction("flclash", "launch")
                            onRefresh()
                        }
                    }) { Text("Open") }
                    FilledTonalButton(onClick = {
                        scope.launch {
                            api.networkAppAction("flclash", "stop")
                            onRefresh()
                        }
                    }) { Text("Stop") }
                }
            }
        }

        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("LocalSend", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Running: ${net?.localSendRunning == true} · Port 53317: ${net?.localSendPortOpen == true} · Doze: ${net?.localSendWhitelisted == true}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = {
                        scope.launch {
                            api.networkAppAction("localsend", "launch_bg")
                            onRefresh()
                            onToast("LocalSend BG")
                        }
                    }) { Text("Launch BG") }
                    FilledTonalButton(onClick = {
                        scope.launch {
                            val act = if (net?.localSendWhitelisted == true) "whitelist_off" else "whitelist_on"
                            api.networkAppAction("localsend", act)
                            onRefresh()
                        }
                    }) { Text(if (net?.localSendWhitelisted == true) "Doze: ON" else "Doze: OFF") }
                }
            }
        }
    }
}

@Composable
private fun SettingsSub(
    api: TvDeckApiClient,
    prefs: UserPreferences?,
    qol: QolSettings?,
    onRefreshSystem: () -> Unit,
    themeMode: ThemeMode,
    onThemeChange: (ThemeMode) -> Unit,
    remoteBackToTv: Boolean,
    onRemoteBackToTvChange: (Boolean) -> Unit,
    selfUpdate: SelfUpdateInfo?,
    onSelfUpdateChange: (SelfUpdateInfo?) -> Unit,
    onRefreshPrefs: () -> Unit,
    s: CompanionStrings,
    onToast: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var city by remember(prefs?.weatherCity) { mutableStateOf(prefs?.weatherCity ?: "") }

    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(s.themeLabel, style = MaterialTheme.typography.titleMedium)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    ThemeMode.entries.forEachIndexed { i, m ->
                        SegmentedButton(
                            selected = themeMode == m,
                            onClick = { onThemeChange(m) },
                            shape = SegmentedButtonDefaults.itemShape(index = i, count = 3)
                        ) {
                            Text(m.name.lowercase().replaceFirstChar { it.uppercase() })
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(s.remoteBackToTv, style = MaterialTheme.typography.bodyLarge)
                    Switch(
                        checked = remoteBackToTv,
                        onCheckedChange = onRemoteBackToTvChange
                    )
                }
            }
        }

        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(s.languageLabel, style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("ru", "en").forEach { l ->
                        FilledTonalButton(
                            onClick = {
                                scope.launch {
                                    runCatching { api.updatePreferences(JSONObject().put("language", l)) }
                                    onRefreshPrefs()
                                }
                            },
                            shape = CircleShape
                        ) { Text(l.uppercase()) }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Greeting", style = MaterialTheme.typography.bodyLarge)
                    Switch(
                        checked = prefs?.showGreeting ?: true,
                        onCheckedChange = { v ->
                            scope.launch {
                                runCatching { api.updatePreferences(JSONObject().put("showGreeting", v)) }
                                onRefreshPrefs()
                            }
                        }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Weather (wttr.in)", style = MaterialTheme.typography.bodyLarge)
                    Switch(
                        checked = prefs?.showWeather ?: true,
                        onCheckedChange = { v ->
                            scope.launch {
                                runCatching { api.updatePreferences(JSONObject().put("showWeather", v)) }
                                onRefreshPrefs()
                            }
                        }
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = city,
                        onValueChange = { city = it },
                        label = { Text("Weather city (empty = auto)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = {
                        scope.launch {
                            runCatching { api.updatePreferences(JSONObject().put("weatherCity", city)) }
                            onRefreshPrefs()
                            onToast("City saved")
                        }
                    }) { Text("OK") }
                }
            }
        }

        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Animations: ${qol?.animationScale ?: "—"}x", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0f, 0.5f, 1.0f).forEach { scale ->
                        FilledTonalButton(onClick = {
                            scope.launch {
                                api.setAnimations(scale)
                                onRefreshSystem()
                                onToast("${scale}x")
                            }
                        }) { Text("${scale}x") }
                    }
                }
            }
        }

        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(Modifier.weight(1f)) {
                    Text("${s.appUpdateTitle} (v${BuildConfig.VERSION_NAME})", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (selfUpdate?.updateAvailable == true) "Latest: ${selfUpdate.latestVersion}" else "github.com/p0lymatic/TVDeck",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalButton(onClick = {
                    scope.launch {
                        if (selfUpdate?.updateAvailable == true && selfUpdate.downloadUrl != null) {
                            onToast("Downloading...")
                            val (ok, msg) = SelfUpdater.downloadAndInstall(context, selfUpdate.downloadUrl) {}
                            if (!ok) onToast(msg)
                        } else {
                            val info = SelfUpdater.checkForUpdate()
                            onSelfUpdateChange(info)
                            onToast(
                                if (info.updateAvailable) "${s.appUpdateTitle}: ${info.latestVersion}"
                                else "v${BuildConfig.VERSION_NAME} (latest)"
                            )
                        }
                    }
                }) {
                    Text(if (selfUpdate?.updateAvailable == true) s.update else s.checkUpdates)
                }
            }
        }
    }
}
