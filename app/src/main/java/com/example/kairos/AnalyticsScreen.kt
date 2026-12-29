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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.kairos.ui.theme.StatusColors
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
 * are over everything saved. Teal = below your daily limit (or your average, if
 * there's no limit), coral = above.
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
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 16.dp + bottomSpace),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(Modifier.padding(start = 4.dp, bottom = 4.dp)) {
                Text(
                    if (history.size == 1) "Your last day" else "Your last ${history.size} days",
                    style = MaterialTheme.typography.bodyMedium,
                    color = onGlowColor
                )
                Text(
                    "Analytics",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        if (saveFailed) {
            item {
                Text(
                    "Couldn't save your history this time. Kairos will try again next time you open it.",
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
        if (history.isEmpty()) {
            item {
                KairosCard(Modifier.fillMaxWidth()) {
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
            val categories = if (range == Range.WEEK) weekCategories else monthCategories
            if (categories.isNotEmpty()) {
                item { SectionTitle("Where your time goes") }
                item { CategoryBreakdown(categories) }
            }
            item { SectionTitle("All saved days") }
            item { AverageCard(history, average) }
            val firstDay = LocalDate.now().minusDays(range.days.toLong()).toString()
            val days = history.filter { it.day >= firstDay } // "yyyy-MM-dd" text sorts like dates
            if (days.isNotEmpty()) {
                item { SectionTitle("Day by day") }
                item {
                    Panel {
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

/** How often you stayed under your daily limit, or a button to set one. */
@Composable
private fun LimitCard(
    history: List<DaySummary>, streak: Streak, dailyLimit: Int?, range: Range, onEdit: () -> Unit
) {
    KairosCard(Modifier.fillMaxWidth()) {
        if (dailyLimit == null) {
            Text(
                "Daily limit",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                "Set a limit for all your apps together, and see here how often you stay under it.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(14.dp))
            QuietButton("Set a daily limit", onEdit)
            return@KairosCard
        }
        val (kept, total) = daysWithinLimit(history, dailyLimit, range.days, LocalDate.now())
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "Within your limit",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    if (total == 0) "No finished days yet" else "$kept of $total ${if (total == 1) "day" else "days"}",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold
                )
                // Past days are judged by today's limit: Kairos doesn't keep old limits
                Text(
                    "Going by your current limit of ${formatLimit(dailyLimit)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(12.dp))
            QuietButton("Change", onEdit)
        }
        Spacer(Modifier.height(14.dp))
        Text(
            streakTitle(streak),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            streakDetail(streak),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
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

    KairosCard(Modifier.fillMaxWidth()) {
        Text(
            title,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (currentDays >= needed && previousDays >= needed && previous > 0) {
            Row(verticalAlignment = Alignment.Bottom) {
                DurationText(current, MaterialTheme.typography.headlineMedium, Modifier.alignByBaseline())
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
                StatusIcon(if (diff <= 0) "↓" else "↑", if (diff <= 0) StatusColors.good else StatusColors.over, 16.dp)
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
            GradientBar(have.toFloat() / (2 * needed), brush = SolidColor(MaterialTheme.colorScheme.primary), height = 4.dp)
            Spacer(Modifier.height(6.dp))
            Text(
                "$have of ${2 * needed} days",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Your daily average, plus your lightest and heaviest day. */
@Composable
private fun AverageCard(history: List<DaySummary>, average: Long) {
    val best = history.minBy { it.totalMs }
    val worst = history.maxBy { it.totalMs }
    StatsPanel(
        listOf(
            Stat(formatDuration(best.totalMs), "lightest", formatDay(best.day)),
            Stat(formatDuration(average), "average", "per day"),
            Stat(formatDuration(worst.totalMs), "heaviest", formatDay(worst.day))
        )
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
