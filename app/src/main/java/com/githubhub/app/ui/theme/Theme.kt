package com.githubhub.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Pink = Color(0xFFFF4FA3)
val PinkSoft = Color(0xFFFF8CC6)
val Background = Color(0xFF121214)
val Surface = Color(0xFF1E1E22)
val OnSurface = Color(0xFFEDEDED)
val OnSurfaceMuted = Color(0xFF9A9AA3)

private val DarkColors = darkColorScheme(
    primary = Pink,
    onPrimary = Color.Black,
    secondary = PinkSoft,
    background = Background,
    onBackground = OnSurface,
    surface = Surface,
    onSurface = OnSurface,
    surfaceVariant = Color(0xFF2A2A30),
    onSurfaceVariant = OnSurfaceMuted,
)

@Composable
fun GitHubHubTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColors,
        content = content
    )
}
