package com.example.kairos

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

/**
 * A background job that compares today's use with the daily limits and warns at 80% and
 * 95%, and reminds of a break from social media. It runs about every 15 minutes, the shortest repeat Android allows, so a warning
 * can come a little late. LimitWatcherService warns on time, but only if the user turned
 * it on; this job is the backup.
 */
class LimitWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        checkLimits(applicationContext)
        checkDailyTotal(applicationContext)
        checkSocial(applicationContext)
        KairosWidget.refresh(applicationContext)
        return Result.success()
    }

    private suspend fun checkLimits(context: Context) {
        try {
            val limits = UsageDatabase.get(context).usageDao().getLimits()
            WatcherGuide.noteState(context)
            if (limits.isNotEmpty() && WatcherGuide.shouldTellItsOff(context) &&
                LimitNotifications.canNotify(context)
            ) {
                LimitNotifications.showBlockingOff(context)
                WatcherGuide.rememberToldItsOff(context)
            }
            if (limits.isEmpty() || !UsageRepository.hasUsageAccess(context) ||
                !LimitNotifications.canNotify(context)
            ) {
                Log.d("Kairos", "limit check: skipped (no limits, usage access or notifications)")
                return
            }
            val usage = UsageRepository.calculateUsage(
                context, UsageRepository.startOfToday(), System.currentTimeMillis()
            )
            var warned = 0
            for (limit in limits) {
                val usedMs = usage[limit.packageName]?.timeMs ?: 0L
                if (LimitNotifications.warnIfNeeded(context, limit, usedMs)) warned++
            }
            Log.d("Kairos", "limit check: ${limits.size} limits, $warned new warnings")
        } catch (e: Exception) {
            if (e is CancellationException) throw e // Android stopped the job: not an error
            Log.w("Kairos", "limit check failed, next try in 15 minutes", e)
        }
    }

    private fun checkDailyTotal(context: Context) {
        try {
            val limitMinutes = DailyLimit.get(context) ?: return
            if (!UsageRepository.hasUsageAccess(context)) return
            val usedMs = UsageRepository.calculateUsage(
                context, UsageRepository.startOfToday(), System.currentTimeMillis()
            ).values.sumOf { it.timeMs }
            val warned = LimitNotifications.warnDailyIfNeeded(context, limitMinutes, usedMs)
            Log.d("Kairos", "daily check: ${usedMs / 60_000}m of ${limitMinutes}m, warned=$warned")
        } catch (e: Exception) {
            Log.w("Kairos", "daily check failed, next try in 15 minutes", e)
        }
    }

    private suspend fun checkSocial(context: Context) {
        try {
            if (!UsageRepository.hasUsageAccess(context)) return
            val session = SocialBreak.current(context)
            val reminded = session != null && SocialBreak.remindIfNeeded(context, session)
            SocialSettings.dailyMinutes(context)?.let {
                LimitNotifications.warnSocialLimitIfNeeded(context, it, SocialBreak.usedTodayMs(context))
            }
            Log.d("Kairos", "social check: ${(session?.usedMs ?: 0L) / 60_000}m in one stretch, reminded=$reminded")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.w("Kairos", "social check failed, next try in 15 minutes", e)
        }
    }

    companion object {
        private const val NAME = "check-limits"

        /** Sets up the repeating job. KEEP = if it's already scheduled, leave it alone. */
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<LimitWorker>(15, TimeUnit.MINUTES).build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
