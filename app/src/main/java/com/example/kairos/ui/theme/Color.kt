package com.example.kairos.ui.theme

import androidx.compose.ui.graphics.Color

// ---- The app: matte black tiles on a plaster wall, one accent ----

/** The only accent: what's selected, today, and the one orange tile. Use it sparingly. */
val Orange = Color(0xFFF26B21)
val Ink = Color(0xFF161615)        // text on orange
val Chalk = Color(0xFFF4F3F1)      // text on tiles
val ChalkMuted = Color(0xFFAEACA8)
val WallDay = Color(0xFFF1F0ED)
val InkOnWall = Color(0xFF141413)  // text on the white wall
val WallNight = Color(0xFF1C1B1A)
val TileDay = Color(0xFF161615)
val TileNight = Color(0xFF2C2B29)  // lighter than the night wall, so tiles stand out

// ---- The home screen widget still has the earlier colors ----
val Violet = Color(0xFF8B7CF6)
val VioletDeep = Color(0xFF6C5CE7)

// Dark theme ("night sky")
val NightBackground = Color(0xFF0D0E15)
val NightSurface = Color(0xFF161824)
val NightSurfaceHigh = Color(0xFF1F2231)
val NightText = Color(0xFFEDEEF6)
val NightTextMuted = Color(0xFF9497AD)

// Light theme
val DayBackground = Color(0xFFF5F5FA)
val DaySurface = Color(0xFFFFFFFF)
val DaySurfaceHigh = Color(0xFFECECF4)
val DayText = Color(0xFF151622)
val DayTextMuted = Color(0xFF6A6D82)

/** Below usual ("good") and over a limit, each with a shade for light and dark mode. */
object StatusColors {
    val GoodDark = Color(0xFF26B39E)
    val OverDark = Color(0xFFF26A5B)
    val GoodLight = Color(0xFF0E8F7E)
    val OverLight = Color(0xFFD9483A)
}
