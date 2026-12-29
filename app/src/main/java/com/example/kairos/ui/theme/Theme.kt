package com.example.kairos.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * Tiles are dark by day and by night, so everything ON a tile (surface...) is light text on dark
 * in both. Only the wall (background) and the text on it (onBackground) switch.
 */
private fun colors(wall: Color, onWall: Color, tile: Color, tileHigh: Color) = darkColorScheme(
    primary = Orange,
    onPrimary = Ink,
    secondary = Orange,
    tertiary = Orange,
    background = wall,
    onBackground = onWall,
    surface = tile,
    onSurface = Chalk,
    onSurfaceVariant = ChalkMuted,
    surfaceContainer = tile,           // tiles and panels
    surfaceContainerHigh = tileHigh,   // bar tracks, chips
    secondaryContainer = tileHigh,
    onSecondaryContainer = Chalk,
    outline = ChalkMuted,
    outlineVariant = tileHigh
)

private val DayColors = colors(WallDay, InkOnWall, TileDay, Color(0xFF2B2A28))
private val NightColors = colors(WallNight, Chalk, TileNight, Color(0xFF403E3B))

/**
 * The Kairos look: our own colors and fonts, so the app looks the same on every phone
 * (we don't take colors from the wallpaper). Follows the phone's dark/light mode.
 */
@Composable
fun KairosTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) NightColors else DayColors,
        typography = Typography,
        content = content
    )
}
