package com.example.kairos

import android.content.Context
import android.content.pm.PackageManager
import java.time.LocalDate
import java.time.ZoneId

/**
 * Saves finished days (yesterday and earlier) into our own database, because Android
 * deletes its detailed usage events after about a week. Today is never saved here:
 * it isn't over yet, and the Today screen calculates it live.
 */
object HistoryRepository {

    /** How far back to look for days we haven't saved yet. */
    private const val MAX_LOOK_BACK_DAYS = 30

    /**
     * Saves every past day that isn't in the database yet, as long as Android still has
     * all of that day's events. Safe to call every time the app opens.
     * Returns how many days are saved in total.
     */
    suspend fun saveMissingDays(context: Context): Int {
        val dao = UsageDatabase.get(context).usageDao()
        val alreadySaved = dao.getSavedDays().toSet()
        val oldestEvent = UsageRepository.oldestEventTime(context, MAX_LOOK_BACK_DAYS)
            ?: return alreadySaved.size

        val pm = context.packageManager
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        var savedNow = 0

        for (daysAgo in 1..MAX_LOOK_BACK_DAYS) {
            val date = today.minusDays(daysAgo.toLong())
            val key = date.toString() // "2026-12-21"
            if (key in alreadySaved) continue

            val dayStart = date.atStartOfDay(zone).toInstant().toEpochMilli()
            val dayEnd = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            // Android has already deleted part of this day, so it would be incomplete: skip it
            if (oldestEvent > dayStart) continue

            val rows = UsageRepository.calculateUsage(context, dayStart, dayEnd)
                .map { (pkg, numbers) ->
                    DailyUsage(
                        day = key,
                        packageName = pkg,
                        appName = appName(pm, pkg),
                        timeMs = numbers.timeMs,
                        opens = numbers.opens
                    )
                }
            dao.saveDay(key, rows)
            savedNow++
        }
        return alreadySaved.size + savedNow
    }

    private fun appName(pm: PackageManager, pkg: String): String = try {
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (e: PackageManager.NameNotFoundException) {
        pkg
    }
}
