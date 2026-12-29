package com.example.kairos

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** The two time ranges the Analytics tab can show. */
enum class Range(val label: String, val days: Int) {
    WEEK("Week", 7),
    MONTH("Month", 30)
}

/**
 * The "Analytics" tab. A Week / Month switch at the top controls the chart, the
 * category breakdown, the trend and the list of days. Your average, lightest and heaviest day
 * are over everything saved. Days are compared with your daily limit, or with your average if
 * there's no limit.
 */
@Composable
fun AnalyticsScreen(
    history: List<DaySummary>,
    streak: Streak, // days in a row within the daily limit
    todayTotalMs: Long,
    dailyLimit: Int?, // for all apps together, in minutes; null = not set
    averageMs: Long?, // the last 7 days, for suggesting a limit
    onSetDailyLimit: (minutes: Int?) -> Unit,
    weekCategories: List<CategoryUsage>,
    monthCategories: List<CategoryUsage>,
    saveFailed: Boolean,
    modifier: Modifier = Modifier,
    bottomSpace: Dp = 0.dp // room for the floating tab bar
) {
    val average = if (history.isEmpty()) 0L else history.sumOf { it.totalMs } / history.size
    val yardstick = if (dailyLimit != null) Yardstick(dailyLimit * 60_000L, "limit") else Yardstick(average, "avg")
    // rememberSaveable keeps the choice when switching tabs or rotating the phone
    var range by rememberSaveable { mutableStateOf(Range.WEEK) }

    var editingLimit by remember { mutableStateOf(false) }
    if (editingLimit) {
        DailyLimitSheet(
            current = dailyLimit,
            averageMs = averageMs,
            onPick = {
                onSetDailyLimit(it)
                editingLimit = false
            },
            onDismiss = { editingLimit = false }
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize().fadingEdges(bottomSpace),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp + bottomSpace),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(Modifier.padding(start = 4.dp, bottom = 4.dp)) {
                Text(
                    if (history.size == 1) "Your last day" else "Your last ${history.size} days",
                    style = MaterialTheme.typography.bodyMedium,
                    color = onWallColor
                )
                PageTitle("Analytics")
            }
        }
        if (saveFailed) {
            item {
                Text(
                    "Couldn't save your history this time. Kairos will try again next time you open it.",
                    modifier = Modifier.padding(horizontal = 6.dp),
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        if (history.isEmpty()) {
            item {
                KairosCard {
                    Text(
                        "No history yet. Each finished day shows up here, starting tomorrow.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            item { RangeToggle(range, onChange = { range = it }) }
            item { UsageBarChart(lastDays(history, todayTotalMs, range.days), yardstick) }
            item { LimitCard(history, streak, dailyLimit, range, onEdit = { editingLimit = true }) }
            item { TrendCard(history, range) }
            item { ExtremesRow(history) }
            val categories = if (range == Range.WEEK) weekCategories else monthCategories
            if (categories.isNotEmpty()) {
                item { CategoryBreakdown(categories) }
            }
            val firstDay = LocalDate.now().minusDays(range.days.toLong()).toString()
            val days = history.filter { it.day >= firstDay } // "yyyy-MM-dd" text sorts like dates
            if (days.isNotEmpty()) {
                item {
                    Panel {
                        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 6.dp)) {
                            TileTitle("Day by day")
                            Text(
                                "${formatDuration(average)} a day on average, over all saved days",
                                style = MaterialTheme.typography.bodySmall,
                                color = quietColor
                            )
                        }
                        days.forEachIndexed { i, day ->
                            if (i > 0) RowDivider()
                            DayRow(day, yardstick)
                        }
                    }
                }
            }
        }
    }
}

/** A two-option switch: Week | Month. */
@Composable
private fun RangeToggle(selected: Range, onChange: (Range) -> Unit) {
    Panel {
        SlidingSwitch(
            labels = Range.entries.map { it.label },
            selected = selected.ordinal,
            onSelect = { onChange(Range.entries[it]) },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/** How often you stayed under your daily limit (the orange tile), or a button to set one. */
@Composable
private fun LimitCard(
    history: List<DaySummary>, streak: Streak, dailyLimit: Int?, range: Range, onEdit: () -> Unit
) {
    if (dailyLimit == null) {
        KairosCard {
            TileTitle("Daily limit")
            Spacer(Modifier.height(6.dp))
            Text(
                "Set a limit for all your apps together, and see here how often you stay under it.",
                style = MaterialTheme.typography.bodyLarge
            )
            Spacer(Modifier.height(14.dp))
            QuietButton("Set a daily limit", onEdit)
        }
        return
    }
    val (kept, total) = daysWithinLimit(history, dailyLimit, range.days, LocalDate.now())
    KairosCard(orange = true) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TileTitle("Within your limit", Modifier.weight(1f))
            QuietButton("Change", onEdit)
        }
        if (total == 0) {
            Text("No finished days yet", style = MaterialTheme.typography.titleLarge)
        } else {
            DotNumber("$kept of $total ${if (total == 1) "day" else "days"}", 52.sp)
            Spacer(Modifier.height(10.dp))
            DayMarks(history, dailyLimit, range.days)
        }
        Spacer(Modifier.height(14.dp))
        Text(streakTitle(streak), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(streakDetail(streak), style = MaterialTheme.typography.bodySmall)
        // Past days are judged by today's limit here, like the chart. The streak uses the limit each day had
        Text("Days above go by your current limit of ${formatLimit(dailyLimit)}", style = MaterialTheme.typography.bodySmall)
    }
}

/** One mark per day, oldest first: filled = within the limit, outlined = above it, a dot = not saved. */
@Composable
private fun DayMarks(history: List<DaySummary>, limitMinutes: Int, days: Int) {
    val ink = LocalContentColor.current
    val totals = history.associate { it.day to it.totalMs }
    val today = LocalDate.now()
    Row(horizontalArrangement = Arrangement.spacedBy(if (days > 7) 3.dp else 8.dp)) {
        for (daysAgo in days downTo 1) {
            val total = totals[today.minusDays(daysAgo.toLong()).toString()]
            Box(
                Modifier.weight(1f).height(if (days > 7) 14.dp else 18.dp).drawBehind {
                    val line = 2.dp.toPx()
                    when {
                        total == null -> drawCircle(ink, radius = 1.5.dp.toPx())
                        total / 60_000 <= limitMinutes -> drawRect(ink)
                        else -> drawRect(
                            ink, Offset(line / 2, line / 2),
                            Size(size.width - line, size.height - line), style = Stroke(line)
                        )
                    }
                }
            )
        }
    }
}

/**
 * Trend: your average per day over the last [Range.days] finished days, compared with
 * the same number of days before that. Needs at least half of each period saved;
 * until then it shows how much history it's still waiting for.
 */
@Composable
private fun TrendCard(history: List<DaySummary>, range: Range) {
    val today = LocalDate.now()
    val n = range.days.toLong()
    fun avgBetween(fromDaysAgo: Long, toDaysAgo: Long): Pair<Long, Int> {
        val from = today.minusDays(fromDaysAgo).toString()
        val to = today.minusDays(toDaysAgo).toString()
        val days = history.filter { it.day in from..to } // "yyyy-MM-dd" text sorts like dates
        return (if (days.isEmpty()) 0L else days.sumOf { it.totalMs } / days.size) to days.size
    }
    val (current, currentDays) = avgBetween(n, 1)          // last n finished days
    val (previous, previousDays) = avgBetween(2 * n, n + 1) // the n days before
    val needed = (range.days + 1) / 2                       // at least half of each period
    val title = if (range == Range.WEEK) "This week vs last week" else "This month vs last month"

    KairosCard {
        TileTitle(title)
        if (currentDays >= needed && previousDays >= needed && previous > 0) {
            Row(verticalAlignment = Alignment.Bottom) {
                DotNumber(formatDuration(current), 36.sp, Modifier.alignByBaseline())
                Text(
                    " a day",
                    modifier = Modifier.alignByBaseline(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(4.dp))
            val diff = current - previous
            val percent = kotlin.math.abs(diff * 100 / previous)
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusIcon(if (diff <= 0) "↓" else "↑", 16.dp)
                Spacer(Modifier.width(6.dp))
                Text(
                    if (diff <= 0) "${formatDuration(-diff)} less than before (−$percent%)"
                    else "${formatDuration(diff)} more than before (+$percent%)",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
            }
        } else {
            // Not enough history yet: show progress towards the first trend
            val have = minOf(currentDays, needed) + minOf(previousDays, needed)
            Text(
                "Your first trend is on its way",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                "Kairos compares your last ${range.days} days with the ${range.days} before. " +
                    "It needs $needed saved days in each.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))
            SquareBar(have.toFloat() / (2 * needed))
            Spacer(Modifier.height(6.dp))
            Text(
                "$have of ${2 * needed} days",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Your lightest and heaviest day of all saved days. */
@Composable
private fun ExtremesRow(history: List<DaySummary>) {
    val best = history.minBy { it.totalMs }
    val worst = history.maxBy { it.totalMs }
    StatsRow(
        listOf(
            Stat(formatDuration(best.totalMs), "Lightest day", formatDay(best.day)),
            Stat(formatDuration(worst.totalMs), "Heaviest day", formatDay(worst.day))
        ),
        numberSize = 36.sp
    )
}

/** One saved day: date, total, and how it compares with your limit or average. */
@Composable
private fun DayRow(day: DaySummary, yardstick: Yardstick) {
    Row(
        Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                formatDay(day.day),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                "${day.opens} opens · ${day.apps} apps",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            DurationText(day.totalMs, MaterialTheme.typography.titleMedium)
            ComparisonText(day.totalMs, yardstick)
        }
    }
}

/** "2026-12-21" -> "Mon, 21 Dec" */
private fun formatDay(day: String): String =
    LocalDate.parse(day).format(DateTimeFormatter.ofPattern("EEE, d MMM"))
