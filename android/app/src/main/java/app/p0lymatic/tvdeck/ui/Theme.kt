package app.p0lymatic.tvdeck.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object TvColors {
    val Bg = Color(0xFF09090B)
    val Card = Color(0xFF111114)
    val Elevated = Color(0xFF18181B)
    val Border = Color(0xFF222228)
    val FocusBorder = Color(0xFFF4F4F5)
    val TextPrimary = Color(0xFFF4F4F5)
    val TextSecondary = Color(0xFFA1A1AA)
    val TextMuted = Color(0xFF71717A)
    val Green = Color(0xFF22C55E)
    val Amber = Color(0xFFF59E0B)
    val Red = Color(0xFFEF4444)
}

private val TvDarkScheme = darkColorScheme(
    background = TvColors.Bg,
    surface = TvColors.Card,
    onBackground = TvColors.TextPrimary,
    onSurface = TvColors.TextPrimary,
    primary = TvColors.TextPrimary,
    onPrimary = TvColors.Bg
)

@Composable
fun TVDeckTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = TvDarkScheme,
        content = content
    )
}
