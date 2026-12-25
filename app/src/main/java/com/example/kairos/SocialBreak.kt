package com.example.kairos

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context

/** One stretch of time (in milliseconds) that an app was on screen. */
data class AppSpan(val start: Long, val end: Long)

/**
 * One stretch of social media: from [startedAt], with [usedMs] spent in social apps.
 * [ongoing] = a social app is on screen right now.
 */
data class SocialSession(val startedAt: Long, val usedMs: Long, val ongoing: Boolean)

/**
 * Joins the times that social apps were on screen into the current stretch, or null if
 * there is none. Being away for [breakMs] or longer is a real break and ends the stretch;
 * a quick look at another app doesn't (but that time isn't counted either).
 */
fun currentSocialSession(socialSpans: List<AppSpan>, now: Long, breakMs: Long): SocialSession? {
    var startedAt = 0L
    var usedMs = 0L
    var lastEnd: Long? = null
    for (span in socialSpans) {
        if (lastEnd == null || span.start - lastEnd >= breakMs) { // a new stretch starts here
            startedAt = span.start
            usedMs = 0L
        }
        usedMs += span.end - span.start
        lastEnd = span.end
    }
    if (lastEnd == null || now - lastEnd >= breakMs) return null
    return SocialSession(startedAt, usedMs, ongoing = lastEnd == now)
}

/** Reminds the user to take a break after every 20 minutes of social apps in one stretch. */
object SocialBreak {
    const val REMIND_EVERY_MS = 20 * 60_000L
    private const val BREAK_MS = 5 * 60_000L
    private const val LOOK_BACK_MS = 6 * 60 * 60_000L // far enough to see where a stretch began

    /** The stretch of social media the user is in now, or null. Call it off the main thread. */
    suspend fun current(context: Context): SocialSession? {
        // The user's own category choices decide which apps are social
        Categories.setOverrides(UsageDatabase.get(context).usageDao().getCategoryOverrides())
        val now = System.currentTimeMillis()
        return currentSocialSession(socialSpans(context, now), now, BREAK_MS)
    }

    /** Shows the reminder if one is due. Each one (20m, 40m, ...) comes once per stretch. */
    fun remindIfNeeded(context: Context, session: SocialSession): Boolean {
        val level = session.usedMs / REMIND_EVERY_MS
        if (!session.ongoing || level == 0L || !LimitNotifications.canNotifySocial(context)) return false

        // Saved as "start of the stretch|last reminder", so a new stretch starts fresh
        val prefs = context.getSharedPreferences("social_break", Context.MODE_PRIVATE)
        val key = "${session.startedAt}|"
        val last = prefs.getString("last", null)
        if (last != null && last.startsWith(key) && last.removePrefix(key).toLong() >= level) return false

        LimitNotifications.showSocialBreak(context, session.usedMs)
        prefs.edit().putString("last", key + level).apply()
        return true
    }

    /** When social apps were on screen in the last hours, oldest first. */
    @Suppress("DEPRECATION") // MOVE_TO_FOREGROUND/BACKGROUND work on every Android version we support
    private fun socialSpans(context: Context, now: Long): List<AppSpan> {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val spans = mutableListOf<AppSpan>()
        var currentApp: String? = null // app on screen while replaying the events
        var start = 0L

        fun close(at: Long) {
            val app = currentApp ?: return
            if (Categories.categoryFor(context, app) == Category.SOCIAL) spans += AppSpan(start, at)
            currentApp = null
        }

        val events = usm.queryEvents(now - LOOK_BACK_MS, now)
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            when (event.eventType) {
                UsageEvents.Event.MOVE_TO_FOREGROUND -> if (event.packageName != currentApp) {
                    close(event.timeStamp)
                    currentApp = event.packageName
                    start = event.timeStamp
                }
                UsageEvents.Event.MOVE_TO_BACKGROUND ->
                    if (event.packageName == currentApp) close(event.timeStamp)
            }
        }
        close(now) // still on screen
        return spans
    }
}
