package com.example.obdhanda.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val AutomotiveDarkColorScheme = darkColorScheme(
    primary = ObdCyan,
    onPrimary = ObdBackground,
    primaryContainer = ObdCyanDark,
    onPrimaryContainer = ObdTextPrimary,
    secondary = ObdGreen,
    onSecondary = ObdBackground,
    tertiary = ObdAmber,
    onTertiary = ObdBackground,
    background = ObdBackground,
    onBackground = ObdTextPrimary,
    surface = ObdSurface,
    onSurface = ObdTextPrimary,
    surfaceVariant = ObdSurfaceVariant,
    onSurfaceVariant = ObdTextSecondary,
    error = ObdRed,
    onError = ObdTextPrimary,
    outline = ObdOutline,
)

@Composable
fun OBDHandaTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = AutomotiveDarkColorScheme,
        typography = Typography,
        content = content,
    )
}
