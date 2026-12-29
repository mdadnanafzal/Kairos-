package com.example.kairos

/** 45m / 1h / 1h 30m (shorter than formatDuration, which would say "1h 0m"). */
fun formatLimit(minutes: Int): String {
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h == 0 -> "${m}m"
        m == 0 -> "${h}h"
        else -> "${h}h ${m}m"
    }
}

/**
 * How today's use of an app compares with its daily limit.
 * Counts in whole minutes, like the times on screen, so "25m of 1h" always says "35m left".
 */
class LimitStatus(usedMs: Long, limitMinutes: Int) {
    private val minutesLeft = limitMinutes - (usedMs / 60_000).toInt()

    val reached: Boolean = minutesLeft <= 0

    /** Close enough to warn. Before that we don't say how much is left (it sounds like an allowance). */
    val near: Boolean = !reached && isNearLimit(limitMinutes - minutesLeft, limitMinutes)

    val text: String = when {
        minutesLeft > 0 -> "${formatLimit(minutesLeft)} left"
        minutesLeft == 0 -> "Limit reached"
        else -> "${formatLimit(-minutesLeft)} over"
    }
}

/** True once 80% of a limit is used. */
fun isNearLimit(usedMinutes: Int, limitMinutes: Int) = usedMinutes * 100 >= limitMinutes * 80

/** We warn when this much of a limit is used (in percent), highest first. */
private val WARNING_LEVELS = listOf(95, 80)

/** The highest warning level reached (95 or 80), or null if it's too early to warn. */
fun warningLevel(usedMs: Long, limitMinutes: Int): Int? {
    val limitMs = limitMinutes * 60_000L
    return WARNING_LEVELS.firstOrNull { level -> usedMs * 100 >= limitMs * level }
}

/**
 * The next moment to act, as used time: 80%, 95% or 100% of the limit, or the end of the
 * extra minutes ([extraEndsAtMs]) if the user took them. Null = time is up.
 */
fun nextMarkMs(usedMs: Long, limitMinutes: Int, extraEndsAtMs: Long? = null): Long? {
    val limitMs = limitMinutes * 60_000L
    val marks = listOf(80, 95, 100).map { limitMs * it / 100 }
    // Extra minutes only matter if they end after the limit (it may have been raised since)
    val extra = listOfNotNull(extraEndsAtMs?.takeIf { it > limitMs })
    return (marks + extra).firstOrNull { it > usedMs }
}

/** The title and text of a warning notification. */
data class WarningText(val title: String, val body: String)

fun warningText(appName: String, usedMs: Long, limitMinutes: Int): WarningText {
    val used = (usedMs / 60_000).toInt()
    val left = limitMinutes - used
    val title = when {
        left <= 0 -> "$appName: daily limit reached"
        left == 1 -> "$appName: 1 minute left today"
        else -> "$appName: ${formatLimit(left)} left today"
    }
    return WarningText(title, "You've used ${formatLimit(used)} of your ${formatLimit(limitMinutes)} limit.")
}

/** Once a day, when all social apps together reach the limit the user set for them. */
fun socialLimitText(usedMs: Long, limitMinutes: Int) = WarningText(
    "Social media limit reached",
    "You've spent ${formatLimit((usedMs / 60_000).toInt())} on social apps today. Your limit is ${formatLimit(limitMinutes)}."
)

/** The reminder after a long stretch of social apps. */
fun socialBreakText(usedMs: Long) = WarningText(
    "Time for a break?",
    "You've spent ${formatLimit((usedMs / 60_000).toInt())} on social apps without a real break."
)
