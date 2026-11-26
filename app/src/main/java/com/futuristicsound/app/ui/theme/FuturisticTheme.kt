package com.futuristicsound.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val CyberBg = Color(0xFF050814)
val CyberSurface = Color(0xFF0B1224)
val CyberCard = Color(0xFF121C35)
val CyberCardAlt = Color(0xFF182545)
val CyberCyan = Color(0xFF00E5FF)
val CyberPurple = Color(0xFFA855F7)
val CyberGreen = Color(0xFF10B981)
val CyberAmber = Color(0xFFF59E0B)
val CyberPink = Color(0xFFF43F5E)
val CyberTextMuted = Color(0xFF94A3B8)

private val DarkCyberScheme = darkColorScheme(
    primary = CyberCyan,
    secondary = CyberPurple,
    tertiary = CyberGreen,
    background = CyberBg,
    surface = CyberSurface,
    surfaceVariant = CyberCard,
    onPrimary = Color(0xFF031018),
    onSecondary = Color.White,
    onBackground = Color(0xFFE2E8F0),
    onSurface = Color(0xFFE2E8F0)
)

@Composable
fun FuturisticTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkCyberScheme,
        content = content
    )
}
