package com.example.kairos

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.kairos.ui.theme.Coral
import com.example.kairos.ui.theme.StatusColors
import com.example.kairos.ui.theme.Violet

/** A rounded glass card: the basic "box" most things on screen sit in. */
@Composable
fun KairosCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(26.dp),
        color = glassColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = glassBorder
    ) {
        Column(Modifier.padding(16.dp), content = content)
    }
}

/** Small grey heading above a section, like "MOST USED". */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        modifier = modifier.padding(start = 4.dp, top = 8.dp, bottom = 8.dp),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = onGlowColor,
        letterSpacing = MaterialTheme.typography.labelMedium.letterSpacing * 1.5f
    )
}

/**
 * Animates from 0 up to [target] when it first appears (and to any new value later),
 * so rings and bars "grow" into place.
 */
@Composable
fun animatedFraction(target: Float, durationMs: Int = 900): Float {
    val anim = remember { Animatable(0f) }
    LaunchedEffect(target) {
        anim.animateTo(target, tween(durationMs, easing = FastOutSlowInEasing))
    }
    return anim.value
}

/** A thick horizontal bar filled [fraction] (0..1) of the way, with a gradient fill. */
@Composable
fun GradientBar(
    fraction: Float,
    modifier: Modifier = Modifier,
    brush: Brush = Brush.horizontalGradient(listOf(Violet, Coral)),
    height: Dp = 8.dp
) {
    val shown = animatedFraction(fraction.coerceIn(0f, 1f))
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
    ) {
        // Always show a tiny dot, even for apps used only a few seconds
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(maxOf(shown, 0.02f))
                .clip(RoundedCornerShape(50))
                .background(brush)
        )
    }
}

/**
 * A big circular progress ring with a violet-to-coral gradient, with [content]
 * (e.g. the total time) drawn in the middle. With a [color] the ring is that color instead.
 */
@Composable
fun ProgressRing(
    fraction: Float,
    modifier: Modifier = Modifier,
    size: Dp = 220.dp,
    strokeWidth: Dp = 18.dp,
    color: Color? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val shown = animatedFraction(fraction.coerceIn(0f, 1f), durationMs = 1200)
    val track = MaterialTheme.colorScheme.surfaceContainerHigh
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = strokeWidth.toPx()
            val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
            val topLeft = Offset(stroke / 2, stroke / 2)
            // Grey track (the full circle)
            drawArc(track, 0f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
            // The rounded end caps stick out past the arc by half the stroke width.
            // capDeg is that overhang as an angle, so the caps don't overlap each other.
            val radius = arcSize.width / 2
            val capDeg = Math.toDegrees((stroke / 2 / radius).toDouble()).toFloat()
            // Leave a small gap when (nearly) full so the two caps never touch
            val sweep = minOf(360f * shown, 360f - 2 * capDeg - 2f)
            if (shown > 0f) {
                // Sweep gradients start at "3 o'clock", so turn the canvas a quarter
                // to the left (minus the cap) so the ring starts at the top.
                rotate(-90f - capDeg) {
                    val brush = if (color != null) SolidColor(color) else Brush.sweepGradient(
                        0f to Violet,
                        ((sweep + 2 * capDeg) / 360f).coerceIn(0.01f, 1f) to Coral,
                        1f to Coral
                    )
                    drawArc(
                        brush, capDeg, sweep, false, topLeft, arcSize,
                        style = Stroke(stroke, cap = StrokeCap.Round)
                    )
                }
            }
        }
        content()
    }
}

/**
 * A small rounded label, e.g. "↓ 25m less than usual by now". The arrow carries the color;
 * the words stay in normal text color so they're easy to read for everyone.
 */
@Composable
fun Pill(arrow: String?, text: String, color: Color, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(glassColor) // keeps the words readable on the glowing background
            .background(color.copy(alpha = 0.18f))
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (arrow != null) {
            Text(arrow, color = color, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.width(6.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    }
}

/** "↓ 12m below avg" or "↑ 20m above limit", with only the arrow colored. */
@Composable
fun ComparisonText(totalMs: Long, yardstick: Yardstick, modifier: Modifier = Modifier) {
    val diff = yardstick.minutesAbove(totalMs)
    val below = diff <= 0
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (below) "↓" else "↑",
            color = if (below) StatusColors.good else StatusColors.over,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.ExtraBold
        )
        Spacer(Modifier.width(4.dp))
        Text(
            if (diff == 0) "exactly your ${yardstick.name}"
            else "${formatLimit(kotlin.math.abs(diff))} ${if (below) "below" else "above"} ${yardstick.name}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** A small card with a big number and a label under it, for the stats row. */
@Composable
fun StatCard(value: String, label: String, modifier: Modifier = Modifier) {
    KairosCard(modifier) {
        Text(
            value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1
        )
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
