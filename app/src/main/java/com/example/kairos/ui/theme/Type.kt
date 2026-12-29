package com.example.kairos.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import com.example.kairos.R

// Two fonts, both bundled in res/font (licenses in assets/licenses). Each is one "variable" font
// file, so we pick each weight (thickness) from the same file.

/** Geist: plain and clear, for all normal text. */
@OptIn(ExperimentalTextApi::class) // picking a weight from a variable font is still "experimental"
private fun geist(weight: Int) = Font(
    R.font.geist,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight))
)

val Geist = FontFamily(geist(400), geist(500), geist(600), geist(700))

/** Doto: letters made of small squares. Only for big numbers and page titles; it's hard to read small. */
@OptIn(ExperimentalTextApi::class)
val Doto = FontFamily(
    Font(
        R.font.doto,
        weight = FontWeight.Black,
        variationSettings = FontVariation.Settings(FontVariation.weight(900))
    )
)

/** Material's standard text sizes in our font, with the letters of big text a bit closer together. */
val Typography = Typography().run {
    fun TextStyle.geist(): TextStyle {
        val spacing = when {
            fontSize.value >= 36 -> -0.03
            fontSize.value >= 22 -> -0.02
            else -> 0.0
        }
        return copy(fontFamily = Geist, letterSpacing = spacing.em)
    }
    copy(
        displayLarge = displayLarge.geist(),
        displayMedium = displayMedium.geist(),
        displaySmall = displaySmall.geist(),
        headlineLarge = headlineLarge.geist(),
        headlineMedium = headlineMedium.geist(),
        headlineSmall = headlineSmall.geist(),
        titleLarge = titleLarge.geist(),
        titleMedium = titleMedium.geist(),
        titleSmall = titleSmall.geist(),
        bodyLarge = bodyLarge.geist(),
        bodyMedium = bodyMedium.geist(),
        bodySmall = bodySmall.geist(),
        labelLarge = labelLarge.geist(),
        labelMedium = labelMedium.geist(),
        labelSmall = labelSmall.geist()
    )
}
