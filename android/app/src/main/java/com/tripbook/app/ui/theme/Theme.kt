package com.tripbook.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// design-notes 的 token 落地：青蓝主色 + 中性底，深浅双主题
private val LightColors = lightColorScheme(
    primary = Color(0xFF0B6B8A),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE1EFF4),
    onPrimaryContainer = Color(0xFF0B4A60),
    secondary = Color(0xFF4A6359),
    tertiary = Color(0xFFA63D2A),
    background = Color(0xFFFAFAF8),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFF1F0EC),
    outline = Color(0xFFE4E2DC),
    outlineVariant = Color(0xFFE4E2DC),
    onSurface = Color(0xFF1C1B18),
    onSurfaceVariant = Color(0xFF57544D),
)
private val DarkColors = darkColorScheme(
    primary = Color(0xFF8ACDE8),
    onPrimary = Color(0xFF003544),
    primaryContainer = Color(0xFF114E63),
    onPrimaryContainer = Color(0xFFC4E7F4),
    secondary = Color(0xFFB1CCBD),
    tertiary = Color(0xFFFFB59B),
    background = Color(0xFF141412),
    surface = Color(0xFF1C1C1A),
    surfaceVariant = Color(0xFF2A2926),
    outline = Color(0xFF3A3833),
    outlineVariant = Color(0xFF3A3833),
    onSurface = Color(0xFFEDEBE6),
    onSurfaceVariant = Color(0xFFBDB9AF),
)

@Composable
fun TripBookTheme(dark: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        content = content
    )
}
