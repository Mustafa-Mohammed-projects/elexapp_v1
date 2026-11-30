package com.kam3ikaze.electronics.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Dark = darkColorScheme(
    primary = Color(0xFF8BD450),
    onPrimary = Color(0xFF0F2A00),
    primaryContainer = Color(0xFF1F3D12),
    onPrimaryContainer = Color(0xFFC8F2A5),
    secondary = Color(0xFFF2A33A),
    tertiary = Color(0xFF5CB3FF),
    background = Color(0xFF0F1B14),
    onBackground = Color(0xFFE6EFE8),
    surface = Color(0xFF14241A),
    onSurface = Color(0xFFE6EFE8),
    surfaceVariant = Color(0xFF1E3326),
    onSurfaceVariant = Color(0xFFB7C7BB),
    outline = Color(0xFF51675A),
    error = Color(0xFFFF6B5E),
)

private val Light = lightColorScheme(
    primary = Color(0xFF3B7A12),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD5F2BC),
    onPrimaryContainer = Color(0xFF0F2A00),
    secondary = Color(0xFFB36B00),
    tertiary = Color(0xFF1565C0),
    background = Color(0xFFF6FAF4),
    onBackground = Color(0xFF14201A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF14201A),
    surfaceVariant = Color(0xFFE5EEDF),
    onSurfaceVariant = Color(0xFF445048),
    outline = Color(0xFF8A988E),
    error = Color(0xFFB3261E),
)

@Composable
fun isDark(): Boolean = isSystemInDarkTheme()

@Composable
fun KazeTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
