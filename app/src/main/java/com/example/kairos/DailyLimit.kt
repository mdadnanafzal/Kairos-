package com.example.kairos

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.LocalDate

/** The user's limit for all apps together, in minutes. Null = not set. */
object DailyLimit {
    private fun prefs(context: Context) =
        context.getSharedPreferences("daily_limit", Context.MODE_PRIVATE)

    fun get(context: Context): Int? = prefs(context).getInt("minutes", 0).takeIf { it > 0 }

    fun set(context: Context, minutes: Int?) {
        prefs(context).edit().putInt("minutes", minutes ?: 0).apply()
    }
}

/**
 * Today's total compared with the daily limit. It only says how much is left close to the
 * limit, as a warning. Earlier it would sound like time that's still there to be used.
 */
class DailyLimitStatus(usedMs: Long, limitMinutes: Int) {
    private val used = (usedMs / 60_000).toInt() // whole minutes, like the times on screen
    private val left = limitMinutes - used

    val reached = left <= 0
    val near = !reached && isNearLimit(used, limitMinutes)
    val fraction = (used.toFloat() / limitMinutes).coerceAtMost(1f)

    val arrow = if (left < 0) "↑" else if (reached || near) "!" else null

    val text = when {
        left < 0 -> "${formatLimit(-left)} over your daily limit"
        reached -> "Daily limit reached"
        near -> "Close to your limit: ${formatLimit(left)} left"
        else -> "${formatLimit(used)} of your ${formatLimit(limitMinutes)} limit"
    }

    /** For the widget, right below today's total. */
    val shortText = when {
        left < 0 -> "↑ ${formatLimit(-left)} over limit"
        reached -> "Limit reached"
        near -> "Near limit: ${formatLimit(left)} left"
        else -> "of ${formatLimit(limitMinutes)} limit"
    }
}

/** The daily limit warns twice: at 80% and when it's reached. Null = too early. */
fun dailyWarningLevel(usedMs: Long, limitMinutes: Int): Int? =
    listOf(100, 80).firstOrNull { usedMs * 100 >= limitMinutes * 60_000L * it }

/** The next moment to warn, as used time, or null if the limit is already reached. */
fun nextDailyMarkMs(usedMs: Long, limitMinutes: Int): Long? =
    listOf(80, 100).map { limitMinutes * 60_000L * it / 100 }.firstOrNull { it > usedMs }

fun dailyWarningText(usedMs: Long, limitMinutes: Int): WarningText {
    val used = (usedMs / 60_000).toInt()
    val left = limitMinutes - used
    return if (left > 0) WarningText(
        "Close to your daily limit",
        "You've used ${formatLimit(used)} of ${formatLimit(limitMinutes)} today, ${formatLimit(left)} left."
    ) else WarningText(
        "Daily limit reached",
        "You've used your phone for ${formatLimit(used)} today. A good moment to put it away."
    )
}

/**
 * What days are compared with on the Analytics page: the daily limit if there is one,
 * otherwise the average. [name] is used in texts like "20m above avg".
 */
class Yardstick(val ms: Long, val name: String) {
    /** Above by at least a whole minute, so "3h 0m" with a limit of 3h isn't above. */
    fun isAbove(totalMs: Long) = minutesAbove(totalMs) > 0

    fun minutesAbove(totalMs: Long): Int = (totalMs / 60_000 - ms / 60_000).toInt()
}

/** On how many of the last [days] finished days the limit was kept, and how many of them are saved. */
fun daysWithinLimit(history: List<DaySummary>, limitMinutes: Int, days: Int, today: LocalDate): Pair<Int, Int> {
    val from = today.minusDays(days.toLong()).toString()
    val finished = history.filter { it.day >= from && it.day < today.toString() } // text sorts like dates
    return finished.count { it.totalMs / 60_000 <= limitMinutes } to finished.size
}

/** A first limit to try: about 10% below the average, in steps of 15 minutes. */
fun suggestedLimit(averageMs: Long): Int? {
    val minutes = (averageMs / 60_000 * 9 / 10).toInt() / 15 * 15
    return minutes.takeIf { it >= 30 } // with so little use, a limit isn't needed
}

/** Bottom panel to set, change or remove the daily limit. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailyLimitSheet(current: Int?, averageMs: Long?, onPick: (Int?) -> Unit, onDismiss: () -> Unit) {
    val suggestion = averageMs?.let { suggestedLimit(it) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp)
        ) {
            Text(
                "Daily screen time limit",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "For all your apps together." + when {
                    averageMs == null -> ""
                    suggestion == null -> " Your average is ${formatDuration(averageMs)} a day."
                    else -> " Your average is ${formatDuration(averageMs)} a day, so " +
                        "${formatLimit(suggestion)} is a good first step."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))
            LimitPicker(
                current, onPick,
                presets = (listOf(120, 180, 240) + listOfNotNull(suggestion)).distinct().sorted(),
                customStart = suggestion ?: 180
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Kairos doesn't block anything at this limit. It warns you at 80% and when you reach it.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
