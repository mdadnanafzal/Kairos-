package com.example.kairos

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.TextAutoSize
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.example.kairos.ui.theme.Doto
import com.example.kairos.ui.theme.Geist

/** A tile without inner padding, for lists: put rows in it with [RowDivider] between them. */
@Composable
fun Panel(modifier: Modifier = Modifier, orange: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = TileShape,
        color = if (orange) colors.primary else colors.surfaceContainer,
        contentColor = if (orange) colors.onPrimary else colors.onSurface,
        shadowElevation = 5.dp // the soft shadow on the wall
    ) {
        Column(Modifier.matte(), content = content)
    }
}

/** A tile for text and charts, with the same space on every side. At most one per page is [orange]. */
@Composable
fun KairosCard(
    modifier: Modifier = Modifier,
    orange: Boolean = false,
    padding: Dp = 20.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    Panel(modifier, orange) { Column(Modifier.padding(padding), content = content) }
}

/** Softer text on a tile. On the orange tile it stays black, because grey is hard to read there. */
val quietColor: Color
    @Composable get() = if (LocalContentColor.current == MaterialTheme.colorScheme.onPrimary) LocalContentColor.current
    else MaterialTheme.colorScheme.onSurfaceVariant

/** The small heading inside a tile. */
@Composable
fun TileTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = quietColor)
}

/** A short action in the corner of a tile. Easy to hit, without making the tile higher. */
@Composable
fun TileLink(text: String, onClick: () -> Unit) {
    Text(
        text,
        modifier = Modifier.clip(InnerShape).pressable(onClick).padding(start = 10.dp, top = 8.dp, bottom = 8.dp),
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold
    )
}

/** The big title of a page, in dots. */
@Composable
fun PageTitle(text: String) {
    Text(text, style = MaterialTheme.typography.headlineLarge.copy(fontFamily = Doto, fontWeight = FontWeight.Black))
}

/** "1h 52m" with the digits in dots and small, softer letters. */
@Composable
fun dotDuration(text: String): AnnotatedString {
    val unit = SpanStyle(fontFamily = Geist, fontSize = 0.44.em, fontWeight = FontWeight.Medium, color = quietColor)
    val digit = SpanStyle(fontFamily = Doto, fontWeight = FontWeight.Black, letterSpacing = (-0.06).em)
    return buildAnnotatedString {
        text.forEach { c ->
            if (c.isLetter()) withStyle(unit) { append(c) }
            else if (c == ' ') withStyle(SpanStyle(fontFamily = Geist, fontSize = 0.8.em)) { append(c) }
            else withStyle(digit) { append(c) }
        }
    }
}

/** A big number or time in dots. */
@Composable
fun DotNumber(text: String, size: TextUnit, modifier: Modifier = Modifier) {
    Text(
        dotDuration(text), modifier, maxLines = 1,
        autoSize = TextAutoSize.StepBased(minFontSize = 16.sp, maxFontSize = size), // smaller if it doesn't fit
        style = MaterialTheme.typography.headlineMedium.copy(fontSize = size, lineHeight = 1.15.em)
    )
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

/** Heading inside the panels that slide up. More space above than below, so it belongs to what follows. */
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
fun StatusIcon(arrow: String, size: Dp = 14.dp) {
    val icon = when (arrow) {
        "↑" -> R.drawable.ic_arrow_up
        "↓" -> R.drawable.ic_arrow_down
        "!" -> R.drawable.ic_alert
        else -> R.drawable.ic_equal
    }
    Icon(painterResource(icon), contentDescription = null, Modifier.size(size), tint = LocalContentColor.current)
}

/** One small tile of a [StatsRow]. */
class Stat(val value: String, val label: String, val detail: String? = null)

/** A few numbers side by side, each on its own tile. */
@Composable
fun StatsRow(stats: List<Stat>, numberSize: TextUnit = 32.sp) {
    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        stats.forEach { stat ->
            KairosCard(Modifier.weight(1f).fillMaxHeight(), padding = 16.dp) {
                DotNumber(stat.value, numberSize)
                Text(stat.label, style = MaterialTheme.typography.bodySmall, color = quietColor)
                if (stat.detail != null) {
                    Text(stat.detail, style = MaterialTheme.typography.bodySmall, color = quietColor)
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

/** A big circular ring in our orange, with [content] (e.g. an icon) in the middle. */
@Composable
fun ProgressRing(
    fraction: Float,
    modifier: Modifier = Modifier,
    size: Dp = 220.dp,
    strokeWidth: Dp = 18.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val shown = animatedFraction(fraction.coerceIn(0f, 1f), durationMs = 1200)
    val color = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.12f)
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
                    drawArc(
                        color, capDeg, sweep, false, topLeft, arcSize,
                        style = Stroke(stroke, cap = StrokeCap.Round)
                    )
                }
            }
        }
        content()
    }
}

/** "↓ 12m below avg" or "↑ 20m above limit", with our own arrow icon. */
@Composable
fun ComparisonText(totalMs: Long, yardstick: Yardstick, modifier: Modifier = Modifier) {
    val diff = yardstick.minutesAbove(totalMs)
    val below = diff <= 0
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        StatusIcon(if (below) "↓" else "↑")
        Spacer(Modifier.width(4.dp))
        Text(
            if (diff == 0) "exactly your ${yardstick.name}"
            else "${formatLimit(kotlin.math.abs(diff))} ${if (below) "below" else "above"} ${yardstick.name}",
            style = MaterialTheme.typography.labelMedium,
            color = quietColor
        )
    }
}
