package com.example.kairos.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// ---- Kairos brand colors ----
val Violet = Color(0xFF8B7CF6)
val VioletDeep = Color(0xFF6C5CE7)
val Coral = Color(0xFFFF7A6B)
val Teal = Color(0xFF3DD6C0)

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

/**
 * Meaning colors: "good" (below your average) and "over" (above it).
 * Each mode has its own shade, checked for color-blind safety and contrast
 * against the card color (dark #161824, light #FFFFFF).
 * Always show them with an arrow or words too, never color alone.
 */
object StatusColors {
    val GoodDark = Color(0xFF26B39E)
    val OverDark = Color(0xFFF26A5B)
    val GoodLight = Color(0xFF0E8F7E)
    val OverLight = Color(0xFFD9483A)

    val good: Color @Composable get() = if (isSystemInDarkTheme()) GoodDark else GoodLight
    val over: Color @Composable get() = if (isSystemInDarkTheme()) OverDark else OverLight
}

/** The Kairos signature gradient: violet into coral. Used for rings and bars. */
val BrandGradient = listOf(Violet, Coral)
fun brandBrush(): Brush = Brush.horizontalGradient(BrandGradient)
