package com.example.kairos

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/** One bar in the chart. [totalMs] is null when we have no data for that day. */
data class ChartDay(val date: LocalDate, val totalMs: Long?, val isToday: Boolean)

/**
 * Builds the last [count] days for the chart, oldest first: saved days + today (live).
 */
fun lastDays(history: List<DaySummary>, todayTotalMs: Long, count: Int): List<ChartDay> {
    val today = LocalDate.now()
    val byDay = history.associateBy { it.day }
    return (count - 1 downTo 0).map { daysAgo ->
        val date = today.minusDays(daysAgo.toLong())
        if (daysAgo == 0) ChartDay(date, todayTotalMs, isToday = true)
        else ChartDay(date, byDay[date.toString()]?.totalMs, isToday = false)
    }
}

/**
 * A bar chart of daily screen time (works for a week or a month), built from small squares.
 * Tap a bar to see its numbers in the readout at the top.
 * The dashed line is the [yardstick]: your daily limit, or your average without one.
 * White = up to it, checkered = above it, orange = today.
 */
@Composable
fun UsageBarChart(days: List<ChartDay>, yardstick: Yardstick, modifier: Modifier = Modifier) {
    // Which bar is selected: start on today (the last bar). Reset when the range changes.
    var selected by remember(days.size) { mutableIntStateOf(days.lastIndex) }
    val sel = days[selected.coerceIn(0, days.lastIndex)]
    val manyDays = days.size > 7

    val tick = rememberTick()
    val accent = MaterialTheme.colorScheme.primary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val strong = MaterialTheme.colorScheme.onSurface
    val dayLabel = MaterialTheme.typography.labelMedium
    val textMeasurer = rememberTextMeasurer()

    val maxValue = maxOf(days.maxOf { it.totalMs ?: 0L }, yardstick.ms, 1L)
    // Bars grow up from the bottom when the chart appears
    val grow = animatedFraction(1f, durationMs = 800)

    KairosCard(modifier) {
        // ---- Readout for the selected bar (this is the chart's "tooltip") ----
        TileTitle(
            if (sel.isToday) "Today so far"
            else sel.date.format(DateTimeFormatter.ofPattern("EEEE, d MMM"))
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                if (sel.totalMs != null) DotNumber(formatDuration(sel.totalMs), 48.sp)
                else Text("No data", style = MaterialTheme.typography.headlineLarge)
            }
            // Only finished days get an above/below verdict
            if (sel.totalMs != null && !sel.isToday && yardstick.ms > 0) ComparisonText(sel.totalMs, yardstick)
        }
        Spacer(Modifier.height(16.dp))

        // ---- The bars and the day labels under them ----
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(200.dp)
                // Tapping anywhere in a day's column selects it (bigger target than the bar)
                .pointerInput(days.size) {
                    detectTapGestures { pos ->
                        val slot = (pos.x / (size.width.toFloat() / days.size)).toInt()
                        val tapped = slot.coerceIn(0, days.lastIndex)
                        if (tapped != selected) tick()
                        selected = tapped
                    }
                }
        ) {
            val chartHeight = size.height - 28.dp.toPx() // the labels go below
            val slotWidth = size.width / days.size
            // A week: bars five squares wide. A month: two small ones, or checkered can't be seen
            val barColumns = if (manyDays) 2 else 5
            val step = slotWidth * (if (manyDays) 0.74f else 0.8f) / barColumns
            val barWidth = step * (barColumns - 1 + SQUARE_FILL)
            val maxRows = (chartHeight / step).toInt()
            val limitRows = (yardstick.ms.toFloat() / maxValue * maxRows).roundToInt().coerceIn(1, maxRows - 1)

            // Soft light behind the selected column
            drawRoundRect(
                color = strong.copy(alpha = 0.09f),
                topLeft = Offset(slotWidth * selected, 0f),
                size = Size(slotWidth, size.height),
                cornerRadius = CornerRadius(minOf(8.dp.toPx(), slotWidth * 0.3f))
            )

            days.forEachIndexed { i, day ->
                val centerX = slotWidth * i + slotWidth / 2
                val left = centerX - barWidth / 2
                val value = day.totalMs
                if (value == null || value == 0L) {
                    // No data: a small dash on the baseline
                    drawLine(
                        muted.copy(alpha = 0.6f),
                        Offset(centerX - barWidth / 3, chartHeight - step / 2),
                        Offset(centerX + barWidth / 3, chartHeight - step / 2),
                        strokeWidth = 2.dp.toPx()
                    )
                } else {
                    val rows = if (yardstick.ms > 0) rowsFor(value, yardstick, limitRows)
                    else (value.toFloat() / maxValue * maxRows).roundToInt().coerceAtLeast(1)
                    val above = yardstick.ms > 0 && yardstick.isAbove(value)
                    val color = if (day.isToday) accent else strong
                    for (y in 0 until (rows.coerceAtMost(maxRows) * grow).roundToInt()) for (x in 0 until barColumns) {
                        // Row 0 stands on the baseline, the next ones go up from there
                        if (!above || isCheckered(x, y)) square(color, x, -y - 1, step, Offset(left, chartHeight))
                    }
                }

                // Day label: every day in week view; every 7th day (counting back
                // from today) in month view, so labels don't crowd each other
                val showLabel = !manyDays || (days.lastIndex - i) % 7 == 0
                if (showLabel) {
                    val text = when {
                        day.isToday -> "Today"
                        manyDays -> day.date.format(DateTimeFormatter.ofPattern("d MMM"))
                        else -> day.date.format(DateTimeFormatter.ofPattern("EEE"))
                    }
                    val isSel = i == selected
                    val style = dayLabel.copy(
                        color = if (isSel) strong else muted,
                        fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium
                    )
                    val measured = textMeasurer.measure(text, style)
                    // Centre under the bar, but keep it inside the chart's edges
                    val x = (centerX - measured.size.width / 2f)
                        .coerceIn(0f, size.width - measured.size.width)
                    drawText(measured, topLeft = Offset(x, chartHeight + 8.dp.toPx()))
                }
            }

            // Dashed line at the limit or average, right between two rows of squares
            if (yardstick.ms > 0) {
                val y = chartHeight - limitRows * step - step * (1 - SQUARE_FILL) / 2
                drawLine(
                    strong, Offset(0f, y), Offset(size.width, y),
                    strokeWidth = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))
                )
            }
        }
        if (yardstick.ms > 0) {
            Spacer(Modifier.height(12.dp))
            val time = formatLimit((yardstick.ms / 60_000).toInt())
            Text(
                (if (yardstick.name == "limit") "Dashed line: your $time limit." else "Dashed line: your average, $time.") +
                    " Checkered: above it.",
                style = MaterialTheme.typography.bodySmall,
                color = muted
            )
        }
    }
}
