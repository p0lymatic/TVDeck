package app.p0lymatic.tvdeck.companion.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.p0lymatic.tvdeck.companion.data.PinnedAppItem
import app.p0lymatic.tvdeck.companion.data.SelfUpdateInfo
import app.p0lymatic.tvdeck.companion.data.SelfUpdater
import app.p0lymatic.tvdeck.companion.data.SystemStatus
import app.p0lymatic.tvdeck.companion.data.TvDeckApiClient
import app.p0lymatic.tvdeck.companion.data.UserPreferences
import app.p0lymatic.tvdeck.companion.data.WeatherInfo
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OverviewScreen(
    api: TvDeckApiClient,
    hasDevice: Boolean,
    status: SystemStatus?,
    prefs: UserPreferences?,
    weather: WeatherInfo?,
    pinned: List<PinnedAppItem>,
    selfUpdate: SelfUpdateInfo?,
    s: CompanionStrings,
    lang: String,
    onOpenConnect: () -> Unit,
    onRefresh: () -> Unit,
    onToast: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var dlProgress by remember { mutableStateOf<Float?>(null) }

    if (!hasDevice) {
        Box(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.Rounded.Tv, contentDescription = null, modifier = Modifier.size(44.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(s.noTvTitle, style = MaterialTheme.typography.titleLarge)
                    Text(s.noTvHint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(onClick = onOpenConnect, shape = CircleShape) {
                        Text(s.connectTv)
                    }
                }
            }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (selfUpdate?.updateAvailable == true && selfUpdate.downloadUrl != null) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(s.appUpdateTitle, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "v${selfUpdate.currentVersion} → ${selfUpdate.latestVersion ?: ""}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                            )
                        }
                        FilledTonalButton(
                            enabled = dlProgress == null,
                            onClick = {
                                scope.launch {
                                    dlProgress = 0f
                                    val (ok, msg) = SelfUpdater.downloadAndInstall(context, selfUpdate.downloadUrl) {
                                        dlProgress = it
                                    }
                                    dlProgress = null
                                    if (!ok) onToast(msg)
                                }
                            }
                        ) {
                            Text(if (dlProgress != null) "..." else s.update)
                        }
                    }
                    if (dlProgress != null) {
                        LinearProgressIndicator(
                            progress = { dlProgress ?: 0f },
                            modifier = Modifier.fillMaxWidth().height(6.dp),
                            strokeCap = StrokeCap.Round
                        )
                    }
                }
            }
        }
        // Hero Greeting + Weather Card
        if (prefs == null || prefs.showGreeting || prefs.showWeather) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (prefs?.showGreeting != false) {
                        Text(
                            text = getGreeting(lang),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    if (prefs?.showWeather != false && weather != null && weather.error == null) {
                        Text(
                            text = "${weather.iconEmoji}  ${weather.tempC}°C · ${weather.description} · ${s.feelsLike} ${weather.feelsLikeC}°C · ${weather.location}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        )
                    }
                }
            }
        }

        // Pinned Apps 2-col Grid
        if (pinned.isNotEmpty()) {
            Text(s.quickLaunch, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                pinned.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        row.forEach { app ->
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(MaterialTheme.shapes.medium)
                                    .clickable(enabled = app.installed) {
                                        scope.launch {
                                            api.appAction(app.packageName, "launch")
                                            onToast(app.label)
                                        }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Apps,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = app.label,
                                        style = MaterialTheme.typography.titleMedium,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (app.running) Color(0xFF22C55E)
                                                else MaterialTheme.colorScheme.outlineVariant
                                            )
                                    )
                                }
                            }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }

        // Storage & RAM Expressive Progress Cards
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            val storagePct = status?.let { it.storageUsedMb.toFloat() / it.storageTotalMb.coerceAtLeast(1L) } ?: 0f
            val ramPct = status?.let { it.ramUsedMb.toFloat() / it.ramTotalMb.coerceAtLeast(1L) } ?: 0f

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.weight(1f)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.Storage, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(s.storage, style = MaterialTheme.typography.labelLarge)
                    }
                    Text(
                        status?.let { "${it.storageFreeMb} MB ${s.free}" } ?: "—",
                        style = MaterialTheme.typography.titleMedium
                    )
                    LinearProgressIndicator(
                        progress = { storagePct.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(8.dp),
                        strokeCap = StrokeCap.Round
                    )
                }
            }

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.weight(1f)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.Memory, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(s.ram, style = MaterialTheme.typography.labelLarge)
                    }
                    Text(
                        status?.let { "${it.ramUsedMb} / ${it.ramTotalMb} MB" } ?: "—",
                        style = MaterialTheme.typography.titleMedium
                    )
                    LinearProgressIndicator(
                        progress = { ramPct.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(8.dp),
                        strokeCap = StrokeCap.Round
                    )
                }
            }
        }

        // Quick Actions
        Text(s.quickActions, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalButton(onClick = {
                scope.launch {
                    val (_, msg) = api.trimCache()
                    onRefresh()
                    onToast(msg)
                }
            }) {
                Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(6.dp))
                Text(s.trimCache)
            }
            FilledTonalButton(onClick = {
                scope.launch {
                    val (ok, msg) = api.networkAppAction("localsend", "launch_bg")
                    onRefresh()
                    onToast(if (ok) s.localsendBg else msg)
                }
            }) {
                Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(6.dp))
                Text(s.localsendBg)
            }
            FilledTonalButton(onClick = {
                scope.launch {
                    val (_, msg) = api.reconnectAdb()
                    onRefresh()
                    onToast(msg)
                }
            }) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(6.dp))
                Text(s.reconnectAdb)
            }
            FilledTonalButton(onClick = {
                scope.launch {
                    api.power("reboot")
                    onToast("Rebooting...")
                }
            }) {
                Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                Spacer(Modifier.size(6.dp))
                Text(s.rebootTv, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}
