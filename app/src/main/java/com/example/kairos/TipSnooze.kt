package com.example.kairos

import android.content.Context

/** Remembers "Not now" on a tip, and hides that tip for 7 days. [name] is the file it's kept in. */
class TipSnooze(private val name: String) {
    fun isActive(context: Context): Boolean =
        System.currentTimeMillis() - prefs(context).getLong("snoozed_at", 0L) < SNOOZE_MS

    fun start(context: Context) {
        prefs(context).edit().putLong("snoozed_at", System.currentTimeMillis()).apply()
    }

    fun clear(context: Context) {
        prefs(context).edit().remove("snoozed_at").apply()
    }

    private fun prefs(context: Context) = context.getSharedPreferences(name, Context.MODE_PRIVATE)

    private companion object {
        const val SNOOZE_MS = 7 * 24 * 60 * 60 * 1000L
    }
}
