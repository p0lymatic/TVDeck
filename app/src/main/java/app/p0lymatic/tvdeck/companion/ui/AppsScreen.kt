package app.p0lymatic.tvdeck.companion.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.p0lymatic.tvdeck.companion.data.AppInfo
import app.p0lymatic.tvdeck.companion.data.FossAppStatus
import app.p0lymatic.tvdeck.companion.data.PinnedAppItem
import app.p0lymatic.tvdeck.companion.data.TvDeckApiClient
import kotlinx.coroutines.launch

@Composable
fun AppsScreen(
    api: TvDeckApiClient,
    pinnedApps: List<PinnedAppItem>,
    onRefreshPinned: () -> Unit,
    s: CompanionStrings,
    onToast: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var sub by remember { mutableStateOf(0) } // 0=Installed, 1=FOSS
    var apps by remember { mutableStateOf<List<AppInfo>>(emptyList()) }
    var foss by remember { mutableStateOf<List<FossAppStatus>>(emptyList()) }
    var filter by remember { mutableStateOf("user") }
    var query by remember { mutableStateOf("") }
    var uploadProgress by remember { mutableStateOf<Float?>(null) }
    var updatingId by remember { mutableStateOf<String?>(null) }

    val pinnedSet = remember(pinnedApps) { pinnedApps.map { it.packageName }.toSet() }

    val apkPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                uploadProgress = 0f
                val (ok, msg) = api.uploadApk(context.contentResolver, uri) { pct ->
                    uploadProgress = pct
                }
                uploadProgress = null
                runCatching { apps = api.getApps() }
                onToast(if (ok) "APK installed" else msg)
            }
        }
    }

    LaunchedEffect(Unit) {
        runCatching { apps = api.getApps() }
        runCatching { foss = api.getFoss() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Sideload APK Expressive Card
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
                        Text(s.sideloadApk, style = MaterialTheme.typography.titleMedium)
                        Text(s.sideloadHint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f))
                    }
                    FilledTonalButton(
                        enabled = uploadProgress == null,
                        onClick = { apkPicker.launch(arrayOf("application/vnd.android.package-archive", "*/*")) },
                        shape = CircleShape
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("APK")
                    }
                }
                if (uploadProgress != null) {
                    LinearProgressIndicator(
                        progress = { uploadProgress ?: 0f },
                        modifier = Modifier.fillMaxWidth().height(6.dp),
                        strokeCap = StrokeCap.Round
                    )
                }
            }
        }

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = sub == 0,
                onClick = { sub = 0 },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
            ) { Text("${s.installed} (${apps.size})") }
            SegmentedButton(
                selected = sub == 1,
                onClick = { sub = 1 },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
            ) { Text(s.fossUpdates) }
        }

        if (sub == 0) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("user" to "User", "system" to "System", "disabled" to "Disabled").forEach { (k, lbl) ->
                    FilledTonalButton(onClick = { filter = k }, shape = CircleShape) {
                        Text(lbl)
                    }
                }
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                placeholder = { Text("Search...") },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            )
            val filtered = apps.filter { a ->
                val okFilter = when (filter) {
                    "user" -> !a.isSystem
                    "system" -> a.isSystem
                    else -> !a.enabled
                }
                val okQuery = query.isBlank() || a.label.contains(query, true) || a.packageName.contains(query, true)
                okFilter && okQuery
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filtered) { a ->
                    val isPinned = a.packageName in pinnedSet
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(a.label, style = MaterialTheme.typography.titleMedium)
                                Text("${a.packageName} · v${a.versionName}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = {
                                scope.launch {
                                    api.togglePinnedApp(a.packageName)
                                    onRefreshPinned()
                                }
                            }) {
                                Icon(
                                    Icons.Rounded.PushPin,
                                    contentDescription = "Pin",
                                    tint = if (isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = {
                                scope.launch { api.appAction(a.packageName, "launch") }
                            }) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = "Launch")
                            }
                            IconButton(onClick = {
                                scope.launch {
                                    api.appAction(a.packageName, if (a.enabled) "disable" else "enable")
                                    runCatching { apps = api.getApps() }
                                }
                            }) {
                                Icon(Icons.Rounded.PowerSettingsNew, contentDescription = "Toggle")
                            }
                            if (!a.isSystem) {
                                IconButton(onClick = {
                                    scope.launch {
                                        api.appAction(a.packageName, "uninstall")
                                        runCatching { apps = api.getApps() }
                                        onToast("Uninstalled ${a.label}")
                                    }
                                }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Uninstall", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(foss) { f ->
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(f.name, style = MaterialTheme.typography.titleMedium)
                                Text("${f.installedVersion ?: "—"} → ${f.latestVersion ?: f.error ?: "—"}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            FilledTonalButton(
                                enabled = f.downloadUrl != null && updatingId != f.id,
                                onClick = {
                                    scope.launch {
                                        updatingId = f.id
                                        val (ok, msg) = api.updateFoss(f.id)
                                        updatingId = null
                                        runCatching { foss = api.getFoss() }
                                        onToast(if (ok) "${f.name} OK" else msg)
                                    }
                                }
                            ) {
                                Text(if (updatingId == f.id) "..." else if (f.updateAvailable) s.update else s.reinstall)
                            }
                        }
                    }
                }
            }
        }
    }
}
