package com.example.kairos

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.example.kairos.ui.theme.Coral
import com.example.kairos.ui.theme.StatusColors
import com.example.kairos.ui.theme.Violet

/** A glass panel without inner padding, for lists: put rows in it with [RowDivider] between them. */
@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = glassColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = glassBorder
    ) {
        Column(content = content)
    }
}

/** A glass panel for text and charts, with the same space on every side. */
@Composable
fun KairosCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Panel(modifier) { Column(Modifier.padding(20.dp), content = content) }
}

/** The thin line between two rows of a [Panel]. [start] leaves out e.g. the icons. */
@Composable
fun RowDivider(start: Dp = 20.dp) {
    Box(
        Modifier
            .padding(start = start, end = 20.dp)
            .fillMaxWidth()
            .height(1.dp)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f))
    )
}

/** Heading above a section. More space above than below, so it belongs to what follows. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.padding(start = 4.dp, top = 16.dp),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold
    )
}

/** "1h 52m" with smaller, softer letters, so the digits stand out. Small text needs a bigger [unitSize]. */
@Composable
fun styledDuration(text: String, unitSize: Float = 0.62f): AnnotatedString {
    val unit = SpanStyle(
        fontSize = unitSize.em,
        fontWeight = FontWeight.Medium,
        color = LocalContentColor.current.copy(alpha = 0.75f)
    )
    return buildAnnotatedString {
        text.forEach { if (it.isLetter()) withStyle(unit) { append(it) } else append(it) }
    }
}

/** A time in the given text style. */
@Composable
fun DurationText(ms: Long, style: TextStyle, modifier: Modifier = Modifier) {
    Text(
        styledDuration(formatDuration(ms), unitSize = if (style.fontSize.value < 20) 0.84f else 0.68f),
        modifier = modifier,
        style = style.copy(fontWeight = FontWeight.SemiBold),
        maxLines = 1
    )
}

/** Draws the arrow of a comparison or limit text as one of our icons. The words next to it say the same. */
@Composable
fun StatusIcon(arrow: String, color: Color, size: Dp = 14.dp) {
    val icon = when (arrow) {
        "↑" -> R.drawable.ic_arrow_up
        "↓" -> R.drawable.ic_arrow_down
        "!" -> R.drawable.ic_alert
        else -> R.drawable.ic_equal
    }
    Icon(painterResource(icon), contentDescription = null, Modifier.size(size), tint = color)
}

/** One number of a [StatsPanel]. */
class Stat(val value: String, val label: String, val detail: String? = null)

/** A few numbers side by side in one panel. */
@Composable
fun StatsPanel(stats: List<Stat>) {
    Panel {
        Row(Modifier.padding(vertical = 18.dp).height(IntrinsicSize.Min)) {
            stats.forEachIndexed { i, stat ->
                if (i > 0) {
                    Box(
                        Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f))
                    )
                }
                Column(
                    Modifier.weight(1f).padding(horizontal = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        styledDuration(stat.value, unitSize = 0.72f),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        stat.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    if (stat.detail != null) {
                        Text(
                            stat.detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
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

/** A thin horizontal bar filled [fraction] (0..1) of the way, in the Kairos gradient unless [brush] says otherwise.
 * Use the gradient sparingly: it should stay special. */
@Composable
fun GradientBar(
    fraction: Float,
    modifier: Modifier = Modifier,
    brush: Brush = Brush.horizontalGradient(listOf(Violet, Coral)),
    height: Dp = 6.dp
) {
    val shown = animatedFraction(fraction.coerceIn(0f, 1f))
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))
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
            StatusIcon(arrow, color, 16.dp)
            Spacer(Modifier.width(6.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
    }
}

/** "↓ 12m below avg" or "↑ 20m above limit", with only the arrow colored. */
@Composable
fun ComparisonText(totalMs: Long, yardstick: Yardstick, modifier: Modifier = Modifier) {
    val diff = yardstick.minutesAbove(totalMs)
    val below = diff <= 0
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        StatusIcon(if (below) "↓" else "↑", if (below) StatusColors.good else StatusColors.over)
        Spacer(Modifier.width(4.dp))
        Text(
            if (diff == 0) "exactly your ${yardstick.name}"
            else "${formatLimit(kotlin.math.abs(diff))} ${if (below) "below" else "above"} ${yardstick.name}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
