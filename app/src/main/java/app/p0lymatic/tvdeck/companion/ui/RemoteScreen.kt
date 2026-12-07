package app.p0lymatic.tvdeck.companion.ui

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ScreenshotMonitor
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.p0lymatic.tvdeck.companion.data.PinnedAppItem
import app.p0lymatic.tvdeck.companion.data.RemoteWebSocketClient
import app.p0lymatic.tvdeck.companion.data.TvDeckApiClient
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemoteScreen(
    api: TvDeckApiClient,
    ws: RemoteWebSocketClient,
    wsConnected: Boolean,
    pinnedApps: List<PinnedAppItem>,
    s: CompanionStrings,
    onToast: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val clipboard = LocalClipboardManager.current

    var useSwipepad by remember { mutableStateOf(true) }
    var showScreenPeek by remember { mutableStateOf(false) }
    var screenBmp by remember { mutableStateOf<Bitmap?>(null) }
    var showKeyboardSheet by remember { mutableStateOf(false) }
    var showPowerMenu by remember { mutableStateOf(false) }
    var liveText by remember { mutableStateOf("") }

    fun sendKey(keyCode: String) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (!ws.sendKey(keyCode)) {
            scope.launch { runCatching { api.sendKey(keyCode) } }
        }
        if (showScreenPeek) {
            scope.launch {
                delay(250)
                runCatching { screenBmp = api.fetchScreenshot() }
            }
        }
    }

    fun sendTextImmediate(text: String) {
        if (text.isEmpty()) return
        if (!ws.sendText(text)) {
            scope.launch { runCatching { api.sendText(text) } }
        }
    }

    LaunchedEffect(showScreenPeek) {
        if (showScreenPeek) {
            runCatching { screenBmp = api.fetchScreenshot() }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top Mode + Peek + Keyboard + Power row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            SingleChoiceSegmentedButtonRow {
                SegmentedButton(
                    selected = useSwipepad,
                    onClick = { useSwipepad = true },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    icon = { Icon(Icons.Rounded.TouchApp, contentDescription = null, modifier = Modifier.size(16.dp)) }
                ) {
                    Text(s.swipepad)
                }
                SegmentedButton(
                    selected = !useSwipepad,
                    onClick = { useSwipepad = false },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    icon = { Icon(Icons.Rounded.Gamepad, contentDescription = null, modifier = Modifier.size(16.dp)) }
                ) {
                    Text(s.dpad)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (wsConnected) Color(0xFF22C55E) else Color(0xFFF59E0B))
                )
                FilledTonalIconButton(
                    onClick = { showScreenPeek = !showScreenPeek },
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = if (showScreenPeek) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                ) {
                    Icon(Icons.Rounded.ScreenshotMonitor, contentDescription = s.tvScreen)
                }
                FilledTonalIconButton(onClick = { showKeyboardSheet = true }) {
                    Icon(Icons.Rounded.Keyboard, contentDescription = s.keyboard)
                }
                Box {
                    FilledTonalIconButton(onClick = { showPowerMenu = true }) {
                        Icon(Icons.Rounded.PowerSettingsNew, contentDescription = "Power")
                    }
                    DropdownMenu(expanded = showPowerMenu, onDismissRequest = { showPowerMenu = false }) {
                        DropdownMenuItem(
                            text = { Text(s.sleep) },
                            onClick = {
                                showPowerMenu = false
                                if (!ws.sendPower("sleep")) scope.launch { runCatching { api.power("sleep") } }
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(s.wake) },
                            onClick = {
                                showPowerMenu = false
                                if (!ws.sendPower("wake")) scope.launch { runCatching { api.power("wake") } }
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(s.reboot, color = MaterialTheme.colorScheme.error) },
                            onClick = {
                                showPowerMenu = false
                                if (!ws.sendPower("reboot")) scope.launch { runCatching { api.power("reboot") } }
                                onToast("Rebooting...")
                            }
                        )
                    }
                }
            }
        }

        // Expandable Live TV Screen Peek
        AnimatedVisibility(visible = showScreenPeek) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                ) {
                    val bmp = screenBmp
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = s.tvScreen,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(s.tvScreen, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    FilledTonalIconButton(
                        onClick = { scope.launch { runCatching { screenBmp = api.fetchScreenshot() } } },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .size(36.dp)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        // Main Google TV-Style Swipepad OR D-Pad — occupies remaining height with zero scroll conflict
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center
        ) {
            if (useSwipepad) {
                GoogleTvSwipepad(
                    hint = s.swipeHint,
                    onDirection = { dir -> sendKey(dir) },
                    onTapCenter = { sendKey("KEYCODE_DPAD_CENTER") },
                    onLongPressMenu = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        sendKey("KEYCODE_MENU")
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                ExpressiveDpad(onKey = ::sendKey)
            }
        }

        // Primary Navigation Row: Back / Home / Mute
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ExpressivePillButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                label = "Back",
                modifier = Modifier.weight(1f),
                onClick = { sendKey("KEYCODE_BACK") }
            )
            ExpressivePillButton(
                icon = Icons.Rounded.Home,
                label = "Home",
                highlighted = true,
                modifier = Modifier.weight(1f),
                onClick = { sendKey("KEYCODE_HOME") }
            )
            ExpressivePillButton(
                icon = Icons.AutoMirrored.Rounded.VolumeOff,
                label = "Mute",
                modifier = Modifier.weight(1f),
                onClick = { sendKey("KEYCODE_VOLUME_MUTE") }
            )
        }

        // Volume & Media Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilledTonalIconButton(
                onClick = { sendKey("KEYCODE_VOLUME_DOWN") },
                modifier = Modifier.weight(1f).height(50.dp),
                shape = CircleShape
            ) {
                Icon(Icons.AutoMirrored.Rounded.VolumeDown, contentDescription = "Vol -")
            }
            FilledTonalIconButton(
                onClick = { sendKey("KEYCODE_MEDIA_REWIND") },
                modifier = Modifier.weight(1f).height(50.dp),
                shape = CircleShape
            ) {
                Icon(Icons.Rounded.FastRewind, contentDescription = "Rewind")
            }
            FilledTonalIconButton(
                onClick = { sendKey("KEYCODE_MEDIA_PLAY_PAUSE") },
                modifier = Modifier.weight(1.2f).height(50.dp),
                shape = CircleShape,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer
                )
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = "Play/Pause")
            }
            FilledTonalIconButton(
                onClick = { sendKey("KEYCODE_MEDIA_FAST_FORWARD") },
                modifier = Modifier.weight(1f).height(50.dp),
                shape = CircleShape
            ) {
                Icon(Icons.Rounded.FastForward, contentDescription = "Forward")
            }
            FilledTonalIconButton(
                onClick = { sendKey("KEYCODE_VOLUME_UP") },
                modifier = Modifier.weight(1f).height(50.dp),
                shape = CircleShape
            ) {
                Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = "Vol +")
            }
        }

        // Quick-Launch Pinned Apps Strip
        if (pinnedApps.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                pinnedApps.filter { it.installed }.forEach { app ->
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable {
                                scope.launch {
                                    val (ok, msg) = api.appAction(app.packageName, "launch")
                                    onToast(if (ok) app.label else msg)
                                }
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Apps,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(app.label, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }

    // Google TV-Style Live Keyboard Sheet
    if (showKeyboardSheet) {
        ModalBottomSheet(onDismissRequest = { showKeyboardSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(s.keyboard, style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    value = liveText,
                    onValueChange = { next ->
                        if (next.length > liveText.length && next.startsWith(liveText)) {
                            val delta = next.substring(liveText.length)
                            sendTextImmediate(delta)
                        } else if (next.length < liveText.length && liveText.startsWith(next)) {
                            val delCount = liveText.length - next.length
                            repeat(delCount) { sendKey("KEYCODE_DEL") }
                        } else if (next.isNotEmpty() && liveText.isEmpty()) {
                            sendTextImmediate(next)
                        }
                        liveText = next
                    },
                    placeholder = { Text(s.typeLiveHint) },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = {
                            val clip = clipboard.getText()?.text ?: ""
                            if (clip.isNotEmpty()) {
                                sendTextImmediate(clip)
                                liveText += clip
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(s.paste)
                    }
                    FilledTonalButton(onClick = { sendKey("KEYCODE_DEL") }) {
                        Icon(Icons.AutoMirrored.Rounded.Backspace, contentDescription = "Backspace")
                    }
                    FilledTonalButton(onClick = {
                        sendKey("KEYCODE_ENTER")
                        liveText = ""
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardReturn, contentDescription = s.enter)
                        Spacer(Modifier.width(4.dp))
                        Text(s.enter)
                    }
                }
                if (liveText.isNotEmpty()) {
                    TextButton(
                        onClick = { liveText = "" },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text(s.clear)
                    }
                }
            }
        }
    }
}

@Composable
private fun GoogleTvSwipepad(
    hint: String,
    onDirection: (String) -> Unit,
    onTapCenter: () -> Unit,
    onLongPressMenu: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val tapSlopPx = with(density) { 14.dp.toPx() }
    val firstThresholdPx = with(density) { 44.dp.toPx() }
    val repeatThresholdPx = with(density) { 52.dp.toPx() }
    val maxPuckOffsetPx = with(density) { 28.dp.toPx() }

    var puckTargetX by remember { mutableFloatStateOf(0f) }
    var puckTargetY by remember { mutableFloatStateOf(0f) }

    val animX by animateFloatAsState(
        targetValue = puckTargetX,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "puckX"
    )
    val animY by animateFloatAsState(
        targetValue = puckTargetY,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "puckY"
    )

    Surface(
        shape = RoundedCornerShape(36.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 2.dp,
        modifier = modifier
            .clip(RoundedCornerShape(36.dp))
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val downTime = System.currentTimeMillis()
                    var totalDx = 0f
                    var totalDy = 0f
                    var stepDx = 0f
                    var stepDy = 0f
                    var isDragging = false
                    var firedCount = 0
                    var lastFireTime = 0L

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull() ?: break
                        if (!change.pressed) {
                            change.consume()
                            val heldMs = System.currentTimeMillis() - downTime
                            if (!isDragging) {
                                if (heldMs >= 420L) onLongPressMenu() else onTapCenter()
                            }
                            puckTargetX = 0f
                            puckTargetY = 0f
                            break
                        }

                        val delta = change.position - change.previousPosition
                        change.consume()
                        totalDx += delta.x
                        totalDy += delta.y
                        stepDx += delta.x
                        stepDy += delta.y

                        if (!isDragging && hypot(totalDx, totalDy) > tapSlopPx) {
                            isDragging = true
                        }

                        if (isDragging) {
                            puckTargetX = (stepDx * 0.45f).coerceIn(-maxPuckOffsetPx, maxPuckOffsetPx)
                            puckTargetY = (stepDy * 0.45f).coerceIn(-maxPuckOffsetPx, maxPuckOffsetPx)

                            val threshold = if (firedCount == 0) firstThresholdPx else repeatThresholdPx
                            val now = System.currentTimeMillis()
                            if ((abs(stepDx) >= threshold || abs(stepDy) >= threshold) && (now - lastFireTime >= 110L)) {
                                if (abs(stepDx) > abs(stepDy)) {
                                    onDirection(if (stepDx > 0) "KEYCODE_DPAD_RIGHT" else "KEYCODE_DPAD_LEFT")
                                } else {
                                    onDirection(if (stepDy > 0) "KEYCODE_DPAD_DOWN" else "KEYCODE_DPAD_UP")
                                }
                                stepDx = 0f
                                stepDy = 0f
                                firedCount++
                                lastFireTime = now
                            }
                        }
                    }
                }
            }
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 18.dp)
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f))
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 18.dp)
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f))
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 18.dp)
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f))
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 18.dp)
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f))
            )

            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .offset { IntOffset(animX.roundToInt(), animY.roundToInt()) }
                    .size(56.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        "OK",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            Text(
                text = hint,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 30.dp)
            )
        }
    }
}

@Composable
private fun ExpressiveDpad(onKey: (String) -> Unit) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.size(260.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize().padding(14.dp)) {
            FilledTonalIconButton(
                onClick = { onKey("KEYCODE_DPAD_UP") },
                modifier = Modifier.align(Alignment.TopCenter).size(64.dp),
                shape = RoundedCornerShape(20.dp)
            ) {
                Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Up", modifier = Modifier.size(30.dp))
            }
            FilledTonalIconButton(
                onClick = { onKey("KEYCODE_DPAD_DOWN") },
                modifier = Modifier.align(Alignment.BottomCenter).size(64.dp),
                shape = RoundedCornerShape(20.dp)
            ) {
                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Down", modifier = Modifier.size(30.dp))
            }
            FilledTonalIconButton(
                onClick = { onKey("KEYCODE_DPAD_LEFT") },
                modifier = Modifier.align(Alignment.CenterStart).size(64.dp),
                shape = RoundedCornerShape(20.dp)
            ) {
                Icon(Icons.Rounded.KeyboardArrowLeft, contentDescription = "Left", modifier = Modifier.size(30.dp))
            }
            FilledTonalIconButton(
                onClick = { onKey("KEYCODE_DPAD_RIGHT") },
                modifier = Modifier.align(Alignment.CenterEnd).size(64.dp),
                shape = RoundedCornerShape(20.dp)
            ) {
                Icon(Icons.Rounded.KeyboardArrowRight, contentDescription = "Right", modifier = Modifier.size(30.dp))
            }
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(76.dp)
                    .clip(CircleShape)
                    .clickable { onKey("KEYCODE_DPAD_CENTER") }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("OK", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
        }
    }
}

@Composable
private fun ExpressivePillButton(
    icon: ImageVector,
    label: String,
    highlighted: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = if (highlighted) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
            .height(52.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                icon,
                contentDescription = label,
                modifier = Modifier.size(20.dp),
                tint = if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.width(6.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                color = if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
