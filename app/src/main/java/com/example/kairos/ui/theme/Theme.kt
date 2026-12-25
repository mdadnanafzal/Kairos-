package com.example.kairos.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val DarkColors = darkColorScheme(
    primary = Violet,
    onPrimary = NightBackground,
    secondary = Coral,
    tertiary = Teal,
    background = NightBackground,
    onBackground = NightText,
    surface = NightBackground,
    onSurface = NightText,
    onSurfaceVariant = NightTextMuted,
    surfaceContainer = NightSurface,       // cards
    surfaceContainerHigh = NightSurfaceHigh, // bar tracks, chips
    secondaryContainer = NightSurfaceHigh, // selected tab bubble
    outlineVariant = NightSurfaceHigh
)

private val LightColors = lightColorScheme(
    primary = VioletDeep,
    secondary = Coral,
    tertiary = Teal,
    background = DayBackground,
    onBackground = DayText,
    surface = DayBackground,
    onSurface = DayText,
    onSurfaceVariant = DayTextMuted,
    surfaceContainer = DaySurface,
    surfaceContainerHigh = DaySurfaceHigh,
    secondaryContainer = DaySurfaceHigh,
    outlineVariant = DaySurfaceHigh
)

/**
 * The Kairos look: our own colors and font, so the app looks the same on every phone
 * (we no longer take colors from the wallpaper). Follows the phone's dark/light mode.
 */
@Composable
fun KairosTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = Typography,
        content = content
    )
}
