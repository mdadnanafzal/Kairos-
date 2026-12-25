package com.example.kairos

import android.content.Context
import java.time.LocalDate

/**
 * The "5 more minutes" button on the "Time's up" page: once per app per day.
 * Saved per app as "day|used time at which the extra minutes end". A new day starts fresh.
 */
object ExtraTime {
    const val MINUTES = 5

    /** Gives the app 5 more minutes on top of what was used until now. */
    fun grant(context: Context, packageName: String, usedMs: Long) {
        val endsAt = usedMs + MINUTES * 60_000L
        prefs(context).edit().putString(packageName, "${LocalDate.now()}|$endsAt").apply()
    }

    /** Today's use of the app at which its extra minutes end, or null if they weren't taken today. */
    fun endsAtMs(context: Context, packageName: String): Long? {
        val saved = prefs(context).getString(packageName, null) ?: return null
        val (day, endsAt) = saved.split("|")
        return if (day == LocalDate.now().toString()) endsAt.toLong() else null
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences("extra_time", Context.MODE_PRIVATE)
}
