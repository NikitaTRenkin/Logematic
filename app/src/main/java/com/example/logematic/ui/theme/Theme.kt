package com.example.logematic.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF3B5BDB),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE3FF),
    onPrimaryContainer = Color(0xFF001551),

    secondary = Color(0xFF0CA678),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD3F9E9),
    onSecondaryContainer = Color(0xFF003525),

    tertiary = Color(0xFFE67700),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE0B2),
    onTertiaryContainer = Color(0xFF4A2800),

    background = Color(0xFFF8F9FB),
    onBackground = Color(0xFF1A1C1E),

    surface = Color.White,
    onSurface = Color(0xFF1A1C1E),
    surfaceVariant = Color(0xFFEEF1F6),
    onSurfaceVariant = Color(0xFF44474E),

    outline = Color(0xFF74777F),
    outlineVariant = Color(0xFFC9CCD4),

    error = Color(0xFFBA1A1A),
    onError = Color.White,
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFB4C5FF),
    onPrimary = Color(0xFF002A7A),
    primaryContainer = Color(0xFF1D3E9B),
    onPrimaryContainer = Color(0xFFDCE3FF),

    secondary = Color(0xFF6BD8B0),
    onSecondary = Color(0xFF003826),
    secondaryContainer = Color(0xFF005138),
    onSecondaryContainer = Color(0xFFD3F9E9),

    tertiary = Color(0xFFFFB951),
    onTertiary = Color(0xFF4A2800),
    tertiaryContainer = Color(0xFF6E4200),
    onTertiaryContainer = Color(0xFFFFE0B2),

    background = Color(0xFF0D1015),
    onBackground = Color(0xFFE2E3E8),

    surface = Color(0xFF242830),
    onSurface = Color(0xFFE2E3E8),
    surfaceVariant = Color(0xFF161A20),
    onSurfaceVariant = Color(0xFFC4C6CF),

    outline = Color(0xFF8E9099),
    outlineVariant = Color(0xFF3C4149),

    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
)

@Composable
fun LogematicTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColors else LightColors
    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}