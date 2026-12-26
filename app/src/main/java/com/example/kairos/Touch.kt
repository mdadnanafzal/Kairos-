package com.example.kairos

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

// How Kairos feels under your finger: things press in a little, and choices give a light tick.

/** Shrinks a little while the finger is down. */
@Composable
fun Modifier.pressScale(source: InteractionSource, to: Float = 0.96f): Modifier {
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) to else 1f, spring(stiffness = Spring.StiffnessMediumLow), label = "press"
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/** A tappable row or card that presses in. */
@Composable
fun Modifier.pressable(onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    return clickable(source, ripple(), onClick = onClick).pressScale(source, to = 0.98f)
}

/** A light tick for choices (tabs, bars, steppers). Follows the phone's vibration settings. */
@Composable
fun rememberTick(): () -> Unit {
    val haptic = LocalHapticFeedback.current
    return remember(haptic) { { haptic.performHapticFeedback(HapticFeedbackType.SegmentTick) } }
}

/** The main button of a page or panel. */
@Composable
fun KairosButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val source = remember { MutableInteractionSource() }
    val haptic = LocalHapticFeedback.current
    Button(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
            onClick()
        },
        modifier = modifier.fillMaxWidth().heightIn(min = 54.dp).pressScale(source),
        enabled = enabled,
        interactionSource = source
    ) {
        Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }
}

/** A small glass button, for things that shouldn't ask for attention. */
@Composable
fun QuietButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val source = remember { MutableInteractionSource() }
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.pressScale(source),
        border = glassBorder,
        colors = ButtonDefaults.outlinedButtonColors(
            // A touch darker or lighter than the glass, so it also shows on top of a card
            containerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f).compositeOver(glassColor),
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        interactionSource = source
    ) {
        Text(text, fontWeight = FontWeight.SemiBold)
    }
}
