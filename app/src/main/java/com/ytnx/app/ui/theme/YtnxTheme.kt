package com.ytnx.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BgBase = Color(0xFF0A0A0E)
val BgSurface = Color(0xFF14141B)
val BgElevated = Color(0xFF1E1E28)
val AccentRed = Color(0xFFFF3B5C)
val TextPrimary = Color(0xFFF5F5F7)
val TextSecondary = Color(0xFF9A9AA6)
val BorderSubtle = Color(0x14FFFFFF)

private val DarkTheaterColors = darkColorScheme(
    primary = AccentRed,
    onPrimary = TextPrimary,
    background = BgBase,
    onBackground = TextPrimary,
    surface = BgSurface,
    onSurface = TextPrimary,
    surfaceVariant = BgElevated,
    onSurfaceVariant = TextSecondary,
    outline = BorderSubtle,
)

@Composable
fun YtnxTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkTheaterColors,
        content = content,
    )
}
