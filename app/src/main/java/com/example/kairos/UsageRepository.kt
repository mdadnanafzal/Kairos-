package com.example.kairos

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.os.Process
import androidx.core.graphics.drawable.toBitmap
import java.util.Calendar

/** One row on the "Today" screen. */
data class AppUsage(
    val packageName: String,
    val appName: String,
    val icon: Bitmap?,
    val timeMs: Long,
    val opens: Int,
    val category: Category
)

/** Time and opens for one app in some period (no name or icon). */
data class UsageNumbers(val timeMs: Long, val opens: Int)

object UsageRepository {

    /** An app must stay on screen at least this long to count as "opened". */
    private const val MIN_OPEN_MS = 2_000L

    /** True if the user has turned on "Usage access" for Kairos in Settings. */
    fun hasUsageAccess(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /** Midnight today, in milliseconds. */
    fun startOfToday(): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    /** Everything used today (since midnight), with names and icons, most used first. */
    fun getTodayUsage(context: Context): List<AppUsage> =
        calculateUsage(context, startOfToday(), System.currentTimeMillis())
            .map { (pkg, numbers) -> withNameAndIcon(context, pkg, numbers) }
            .sortedByDescending { it.timeMs }

    /** Adds the app's name, icon and category to its numbers. */
    fun withNameAndIcon(context: Context, packageName: String, numbers: UsageNumbers): AppUsage {
        val pm = context.packageManager
        val info = try {
            pm.getApplicationInfo(packageName, 0)
        } catch (e: PackageManager.NameNotFoundException) {
            null
        }
        return AppUsage(
            packageName = packageName,
            appName = info?.let { pm.getApplicationLabel(it).toString() } ?: packageName,
            icon = info?.let { pm.getApplicationIcon(it).toBitmap(96, 96) },
            timeMs = numbers.timeMs,
            opens = numbers.opens,
            category = Categories.categoryFor(context, packageName)
        )
    }

    /**
     * Works out how long each app was on screen between [from] and [to] (milliseconds),
     * and how many times it was opened. Used for today and for saving past days.
     * It replays the phone's "app came to front" / "app went to back" events.
     */
    @Suppress("DEPRECATION") // MOVE_TO_FOREGROUND/BACKGROUND work on every Android version we support
    fun calculateUsage(context: Context, from: Long, to: Long): Map<String, UsageNumbers> {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val pm = context.packageManager

        val times = mutableMapOf<String, Long>()
        val opens = mutableMapOf<String, Int>()

        var currentApp: String? = null   // app on screen right now (while replaying events)
        var currentStart = 0L
        var lastClosedApp: String? = null
        var lastClosedAt = 0L

        // A "visit" is one open of an app. Quick hops between screens of the same app
        // are part of the same visit. We decide whether it counts as an open when it ends.
        var visitApp: String? = null
        var visitStart = 0L
        var visitCountable = false   // false if it started before `from` or while locked
        var phoneLocked = false

        fun finishVisit(endedAt: Long) {
            val app = visitApp ?: return
            // Skip flashes (e.g. Clock blinking up after you dismiss an alarm)
            if (visitCountable && endedAt - visitStart >= MIN_OPEN_MS) {
                opens[app] = (opens[app] ?: 0) + 1
            }
            visitApp = null
        }

        fun endSession(at: Long) {
            val app = currentApp ?: return
            // Only count the part of the session that falls inside from..to
            val start = maxOf(currentStart, from)
            val end = minOf(at, to)
            if (end > start) times[app] = (times[app] ?: 0L) + (end - start)
            lastClosedApp = app
            lastClosedAt = at
            currentApp = null
        }

        // Start 3 hours early so an app that was already open at `from` is counted
        val events = usm.queryEvents(from - 3 * 60 * 60 * 1000L, to)
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val pkg = event.packageName
            when (event.eventType) {
                UsageEvents.Event.MOVE_TO_FOREGROUND -> {
                    if (currentApp != pkg) {
                        endSession(event.timeStamp)
                        // Moving between screens inside the same app is not a new "open"
                        val sameAppContinuing =
                            pkg == lastClosedApp && event.timeStamp - lastClosedAt < 2_000
                        if (!sameAppContinuing) {
                            finishVisit(lastClosedAt)
                            visitApp = pkg
                            visitStart = event.timeStamp
                            // Alarms, timers and calls pop up on the lock screen by themselves;
                            // the user didn't open them, so they don't count
                            visitCountable = !phoneLocked && event.timeStamp >= from
                        }
                        currentApp = pkg
                        currentStart = event.timeStamp
                    }
                }
                UsageEvents.Event.MOVE_TO_BACKGROUND -> {
                    if (currentApp == pkg) endSession(event.timeStamp)
                }
                // Lock screen shown / hidden (these events exist on Android 9+)
                UsageEvents.Event.KEYGUARD_SHOWN -> phoneLocked = true
                UsageEvents.Event.KEYGUARD_HIDDEN -> phoneLocked = false
            }
        }
        endSession(to)
        finishVisit(lastClosedAt)

        // The home screen (launcher) isn't an "app you used", so leave it out
        val launcher = pm.resolveActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
            PackageManager.MATCH_DEFAULT_ONLY
        )?.activityInfo?.packageName

        return times
            .filter { (pkg, ms) ->
                ms > 0 && pkg != launcher && pkg != context.packageName &&
                    // Only keep apps that have an icon in the app drawer (skips hidden system parts)
                    pm.getLaunchIntentForPackage(pkg) != null
            }
            .mapValues { (pkg, ms) -> UsageNumbers(ms, opens[pkg] ?: 0) }
    }

    /**
     * The time of the oldest usage event Android still has (it deletes old ones after
     * roughly a week), or null if there are none. We only save days fully covered by it.
     */
    fun oldestEventTime(context: Context, lookBackDays: Int): Long? {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val now = System.currentTimeMillis()
        val events = usm.queryEvents(now - lookBackDays * 24L * 60 * 60 * 1000, now)
        if (!events.hasNextEvent()) return null
        val event = UsageEvents.Event()
        events.getNextEvent(event)
        return event.timeStamp
    }
}

/** 3h 25m / 12m / <1m */
fun formatDuration(ms: Long): String {
    val totalMinutes = ms / 60_000
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return when {
        hours > 0 -> "${hours}h ${minutes}m"
        minutes > 0 -> "${minutes}m"
        else -> "<1m"
    }
}
