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

/**
 * Plus Jakarta Sans, bundled in res/font (license in assets/licenses).
 * It's one "variable" font file, so we pick each weight (thickness) from the same file.
 */
@OptIn(ExperimentalTextApi::class) // picking a weight from a variable font is still "experimental"
private fun jakarta(weight: Int) = Font(
    R.font.plus_jakarta_sans,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight))
)

val JakartaSans = FontFamily(
    jakarta(400), jakarta(500), jakarta(600), jakarta(700), jakarta(800)
)

/**
 * Material's standard text sizes in our font. Material's letter spacing is made for another font
 * and looks loose in ours, so we set our own: the bigger the text, the tighter.
 */
val Typography = Typography().run {
    fun TextStyle.jakarta(): TextStyle {
        val spacing = when {
            fontSize.value >= 36 -> -0.04
            fontSize.value >= 22 -> -0.02
            fontSize.value >= 16 -> 0.0
            else -> 0.01
        }
        return copy(fontFamily = JakartaSans, letterSpacing = spacing.em)
    }
    copy(
        displayLarge = displayLarge.jakarta(),
        displayMedium = displayMedium.jakarta(),
        displaySmall = displaySmall.jakarta(),
        headlineLarge = headlineLarge.jakarta(),
        headlineMedium = headlineMedium.jakarta(),
        headlineSmall = headlineSmall.jakarta(),
        titleLarge = titleLarge.jakarta(),
        titleMedium = titleMedium.jakarta(),
        titleSmall = titleSmall.jakarta(),
        bodyLarge = bodyLarge.jakarta(),
        bodyMedium = bodyMedium.jakarta(),
        bodySmall = bodySmall.jakarta(),
        labelLarge = labelLarge.jakarta(),
        labelMedium = labelMedium.jakarta(),
        labelSmall = labelSmall.jakarta()
    )
}
