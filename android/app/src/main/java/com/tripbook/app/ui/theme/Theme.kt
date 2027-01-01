package com.tripbook.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// design/tokens.md 的落地：现代感主色（青蓝），深浅色自适应（R3）
private val LightColors = lightColorScheme(
    primary = Color(0xFF1C6B88),
    secondary = Color(0xFF4A6359),
    tertiary = Color(0xFFB0452E),
    background = Color(0xFFF7F5F1),
    surface = Color(0xFFFFFFFF),
)
private val DarkColors = darkColorScheme(
    primary = Color(0xFF8ACDE8),
    secondary = Color(0xFFB1CCBD),
    tertiary = Color(0xFFFFB59B),
    background = Color(0xFF141412),
    surface = Color(0xFF1C1C1A),
)

@Composable
fun TripBookTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        content = content
    )
}
