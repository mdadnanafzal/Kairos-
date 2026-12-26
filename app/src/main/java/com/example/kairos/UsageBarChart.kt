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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.example.kairos.ui.theme.StatusColors
import com.example.kairos.ui.theme.Violet
import java.time.LocalDate
import java.time.format.DateTimeFormatter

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
 * A bar chart of daily screen time (works for a week or a month).
 * Tap a bar to see its numbers in the readout at the top.
 * The dashed line is the [yardstick]: your daily limit, or your average without one.
 * Bar colors: below it = good (teal), above = over (coral), today = violet (today isn't
 * finished, so it's not judged yet).
 */
@Composable
fun UsageBarChart(days: List<ChartDay>, yardstick: Yardstick, modifier: Modifier = Modifier) {
    // Which bar is selected: start on today (the last bar). Reset when the range changes.
    var selected by remember(days.size) { mutableIntStateOf(days.lastIndex) }
    val sel = days[selected.coerceIn(0, days.lastIndex)]
    val manyDays = days.size > 7

    val good = StatusColors.good
    val over = StatusColors.over
    val tick = rememberTick()
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val strong = MaterialTheme.colorScheme.onSurface
    val cardColor = MaterialTheme.colorScheme.surfaceContainer
    val smallLabel = MaterialTheme.typography.labelSmall.copy(color = muted)
    val dayLabel = MaterialTheme.typography.labelMedium
    val textMeasurer = rememberTextMeasurer()

    // Top of the chart: a bit above the tallest bar or the dashed line
    val maxValue = maxOf(days.maxOf { it.totalMs ?: 0L }, yardstick.ms, 1L) * 1.15f
    // Bars grow up from the bottom when the chart appears
    val grow = animatedFraction(1f, durationMs = 800)

    KairosCard(modifier.fillMaxWidth()) {
        // ---- Readout for the selected bar (this is the chart's "tooltip") ----
        Text(
            if (sel.isToday) "Today so far"
            else sel.date.format(DateTimeFormatter.ofPattern("EEEE, d MMM")),
            style = MaterialTheme.typography.bodyMedium,
            color = muted
        )
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                if (sel.totalMs != null) styledDuration(formatDuration(sel.totalMs), unitSize = 0.68f) else AnnotatedString("No data"),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.width(12.dp))
            // Only finished days get an above/below verdict
            if (sel.totalMs != null && !sel.isToday && yardstick.ms > 0) {
                ComparisonText(sel.totalMs, yardstick, Modifier.padding(bottom = 6.dp))
            }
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
                        val slot = (pos.x / (size.width / days.size)).toInt()
                        val tapped = slot.coerceIn(0, days.lastIndex)
                        if (tapped != selected) tick()
                        selected = tapped
                    }
                }
        ) {
            val labelArea = 28.dp.toPx()
            val chartHeight = size.height - labelArea
            val slotWidth = size.width / days.size
            val barWidth = minOf(slotWidth * (if (manyDays) 0.6f else 0.45f), 28.dp.toPx())
            val radius = minOf(7.dp.toPx(), barWidth / 2)

            // Soft light behind the selected column
            drawRoundRect(
                color = strong.copy(alpha = 0.07f),
                topLeft = Offset(slotWidth * selected + slotWidth * 0.1f, 0f),
                size = Size(slotWidth * 0.8f, size.height),
                cornerRadius = CornerRadius(minOf(14.dp.toPx(), slotWidth * 0.4f))
            )

            days.forEachIndexed { i, day ->
                val centerX = slotWidth * i + slotWidth / 2
                val value = day.totalMs
                if (value == null || value == 0L) {
                    // No data: a small dash on the baseline
                    drawLine(
                        muted.copy(alpha = 0.5f),
                        Offset(centerX - barWidth / 3, chartHeight - 1.dp.toPx()),
                        Offset(centerX + barWidth / 3, chartHeight - 1.dp.toPx()),
                        strokeWidth = 2.dp.toPx()
                    )
                } else {
                    val barHeight = (value / maxValue) * chartHeight * grow
                    val color = when {
                        day.isToday -> Violet
                        yardstick.ms > 0 && yardstick.isAbove(value) -> over
                        else -> good
                    }
                    // Rounded on all corners, like the rest of the app
                    val path = Path().apply {
                        addRoundRect(
                            RoundRect(
                                rect = Rect(
                                    left = centerX - barWidth / 2,
                                    top = chartHeight - barHeight,
                                    right = centerX + barWidth / 2,
                                    bottom = chartHeight - 2.dp.toPx()
                                ),
                                topLeft = CornerRadius(radius),
                                topRight = CornerRadius(radius),
                                bottomLeft = CornerRadius(radius),
                                bottomRight = CornerRadius(radius)
                            )
                        )
                    }
                    drawPath(path, color)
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

            // Dashed line at the limit or average, labelled on the right
            if (yardstick.ms > 0) {
                val y = chartHeight - (yardstick.ms / maxValue) * chartHeight
                drawLine(
                    muted.copy(alpha = 0.7f),
                    Offset(0f, y),
                    Offset(size.width, y),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx()))
                )
                val label = textMeasurer.measure("${yardstick.name} ${formatLimit((yardstick.ms / 60_000).toInt())}", smallLabel)
                val pad = 4.dp.toPx()
                val labelAt = Offset(size.width - label.size.width - pad, y - label.size.height - 4.dp.toPx())
                // Card color behind the label, so it stays readable on top of a bar
                drawRoundRect(
                    cardColor,
                    topLeft = Offset(labelAt.x - pad, labelAt.y),
                    size = Size(label.size.width + 2 * pad, label.size.height.toFloat()),
                    cornerRadius = CornerRadius(pad)
                )
                drawText(label, topLeft = labelAt)
            }
        }
    }
}
