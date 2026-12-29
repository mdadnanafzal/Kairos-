package com.example.kairos

import android.content.Context
import java.time.LocalDate

/** Finished days in a row within the daily limit: up to yesterday, and the most ever. */
data class Streak(val current: Int, val longest: Int)

/** The daily limit that counted on [day], or null if there was none (or Kairos doesn't know). */
fun limitOn(day: String, changes: List<DailyLimitChange>): Int? =
    changes.filter { it.day <= day } // "yyyy-MM-dd" text sorts like dates
        .maxByOrNull { it.day }?.minutes?.takeIf { it > 0 }

/**
 * Works out the streak. Each day is judged by the limit it had, so changing the limit later
 * doesn't rewrite the past. Today doesn't count yet: it isn't over. A day Kairos couldn't
 * save is skipped, because we don't know how it went.
 */
fun calculateStreak(
    savedDays: List<String>,
    totals: Map<String, Long>, // day -> screen time in ms; a saved day without one had no use
    changes: List<DailyLimitChange>,
    today: LocalDate
): Streak {
    var current = 0
    var longest = 0
    for (day in savedDays.filter { it < today.toString() }.sorted()) {
        val limit = limitOn(day, changes)
        val kept = limit != null && (totals[day] ?: 0L) / 60_000 <= limit // whole minutes, like the screens
        current = if (kept) current + 1 else 0
        longest = maxOf(longest, current)
    }
    return Streak(current, longest)
}

/** Reads what the streak needs from the database. */
suspend fun loadStreak(context: Context, dao: UsageDao, summaries: List<DaySummary>): Streak {
    val today = LocalDate.now()
    var changes = dao.getDailyLimitChanges()
    val limit = DailyLimit.get(context)
    if (changes.isEmpty() && limit != null) {
        // The limit is from before Kairos kept track. We don't know since when, so count from today
        dao.saveDailyLimitChange(DailyLimitChange(today.toString(), limit))
        changes = dao.getDailyLimitChanges()
    }
    return calculateStreak(dao.getSavedDays(), summaries.associate { it.day to it.totalMs }, changes, today)
}

// The texts stay calm on purpose: a streak that ended isn't pointed out.

fun streakTitle(streak: Streak): String = when (streak.current) {
    0 -> "Days in a row"
    1 -> "1 day within your limit"
    else -> "${streak.current} days in a row"
}

fun streakDetail(streak: Streak): String = when {
    streak.longest == 0 -> "Counts each finished day within your limit"
    streak.current == streak.longest && streak.current > 1 -> "Your longest so far, by the limit each day had"
    else -> "Your longest: ${streak.longest} ${if (streak.longest == 1) "day" else "days"}, by the limit each day had"
}
