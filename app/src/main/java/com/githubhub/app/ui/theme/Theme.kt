package com.githubhub.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/**
 * Mode tema yang aktif. Ditulis oleh AppSettings saat start dan saat pengguna mengganti tema.
 * Dibaca saat komposisi, jadi layar yang memakai warna di bawah ikut berubah otomatis.
 */
object AppTheme {
    var isDark by mutableStateOf(true)
}

private val PinkDark = Color(0xFFFF4FA3)
private val PinkLight = Color(0xFFD6246F) // Sedikit lebih gelap agar teks pink terbaca di latar putih.
val PinkSoft = Color(0xFFFF8CC6)

private val BackgroundDark = Color(0xFF121214)
private val SurfaceDark = Color(0xFF1E1E22)
private val OnSurfaceDark = Color(0xFFEDEDED)
private val OnSurfaceMutedDark = Color(0xFF9A9AA3)
private val SurfaceVariantDark = Color(0xFF2A2A30)

private val BackgroundLight = Color(0xFFF6F6F8)
private val SurfaceLight = Color(0xFFFFFFFF)
private val OnSurfaceLight = Color(0xFF1B1B1F)
private val OnSurfaceMutedLight = Color(0xFF5F5F68)
private val SurfaceVariantLight = Color(0xFFE8E8EE)

val Pink: Color get() = if (AppTheme.isDark) PinkDark else PinkLight
val Background: Color get() = if (AppTheme.isDark) BackgroundDark else BackgroundLight
val Surface: Color get() = if (AppTheme.isDark) SurfaceDark else SurfaceLight
val OnSurface: Color get() = if (AppTheme.isDark) OnSurfaceDark else OnSurfaceLight
val OnSurfaceMuted: Color get() = if (AppTheme.isDark) OnSurfaceMutedDark else OnSurfaceMutedLight

private val DarkScheme = darkColorScheme(
    primary = PinkDark,
    onPrimary = Color.Black,
    secondary = PinkSoft,
    background = BackgroundDark,
    onBackground = OnSurfaceDark,
    surface = SurfaceDark,
    onSurface = OnSurfaceDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = OnSurfaceMutedDark,
)

private val LightScheme = lightColorScheme(
    primary = PinkLight,
    onPrimary = Color.White,
    secondary = PinkLight,
    background = BackgroundLight,
    onBackground = OnSurfaceLight,
    surface = SurfaceLight,
    onSurface = OnSurfaceLight,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = OnSurfaceMutedLight,
)

@Composable
fun GitHubHubTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (AppTheme.isDark) DarkScheme else LightScheme,
        content = content,
    )
}
