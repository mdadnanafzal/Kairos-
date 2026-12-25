package com.example.kairos

import android.content.Context
import android.util.Log
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Compares today with the usual use *at this time of day*. We never say how much is "left":
 * that would make a usual day sound like an allowance to use up.
 */
class UsualComparison(todayMs: Long, usualMs: Long) {
    // In whole minutes, like the times on screen
    private val diff = (todayMs / 60_000 - usualMs / 60_000).toInt()

    val above = diff >= SAME_MINUTES
    val below = diff <= -SAME_MINUTES

    /** How full the ring or bar is: full = as much as usual by now, or more. */
    val fraction = if (usualMs > 0) (todayMs.toFloat() / usualMs).coerceAtMost(1f) else if (above) 1f else 0f

    val arrow = if (above) "↑" else if (below) "↓" else "≈"

    val text = when {
        above -> "${formatLimit(diff)} more than usual by now"
        below -> "${formatLimit(-diff)} less than usual by now"
        else -> "About the same as usual by now"
    }

    /** For the widget, where there's little room. */
    val shortText = when {
        above -> "$arrow ${formatLimit(diff)} above usual"
        below -> "$arrow ${formatLimit(-diff)} below usual"
        else -> "$arrow Same as usual"
    }

    private companion object {
        const val SAME_MINUTES = 5 // smaller differences don't mean anything
    }
}

/** Works out how much the phone is usually used by this time of day. */
object UsualPace {
    private const val DAYS = 7L
    private const val MIN_DAYS = 3 // fewer days don't make a "usual"
    private const val KEEP_MS = 5 * 60_000L

    /** An answer, the day it's for and when it was made. Replaying 7 days takes a moment, so we reuse it. */
    private class Saved(val day: LocalDate, val at: Long, val usualMs: Long?)

    @Volatile
    private var saved: Saved? = null

    /**
     * The average use between midnight and the current time of day over the last 7 days, or
     * null if Android has too few days left to look at. Call it off the main thread.
     */
    fun byNow(context: Context): Long? {
        val now = LocalDateTime.now()
        val nowMs = System.currentTimeMillis()
        saved?.let { if (it.day == now.toLocalDate() && nowMs - it.at in 0 until KEEP_MS) return it.usualMs }

        val zone = ZoneId.systemDefault()
        val oldest = UsageRepository.oldestEventTime(context, DAYS.toInt() + 2)
        val totals = (1..DAYS).mapNotNull { daysAgo ->
            val sameTime = now.minusDays(daysAgo)
            val from = sameTime.toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli()
            // Android already deleted part of that day: skip it
            if (oldest == null || oldest > from) return@mapNotNull null
            val to = sameTime.atZone(zone).toInstant().toEpochMilli()
            UsageRepository.calculateUsage(context, from, to).values.sumOf { it.timeMs }
        }
        val usual = if (totals.size >= MIN_DAYS) totals.sum() / totals.size else null
        saved = Saved(now.toLocalDate(), nowMs, usual)
        Log.d("Kairos", "usual by now: ${usual?.div(60_000)}m from ${totals.map { it / 60_000 }}, took ${System.currentTimeMillis() - nowMs} ms")
        return usual
    }
}
