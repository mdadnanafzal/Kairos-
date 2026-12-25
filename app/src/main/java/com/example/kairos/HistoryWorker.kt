package com.example.kairos

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/**
 * A background job that saves finished days into our database, even if Kairos isn't
 * opened. Android deletes its usage events after about a week, so without this,
 * days would be lost whenever the app goes unopened for a while.
 *
 * WorkManager runs it about every 6 hours (Android picks the exact moment to save
 * battery). It keeps running after the app is closed and after the phone restarts.
 * Saving is safe to repeat: days that are already saved are skipped.
 */
class HistoryWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        // No usage access (the user turned it off): nothing we can read, try again later
        if (!UsageRepository.hasUsageAccess(applicationContext)) {
            Log.d("Kairos", "background save: no usage access, skipped")
            return Result.success()
        }
        return try {
            val total = HistoryRepository.saveMissingDays(applicationContext)
            Log.d("Kairos", "background save: done, $total days saved in total")
            Result.success()
        } catch (e: Exception) {
            Log.w("Kairos", "background save failed, will retry", e)
            Result.retry()
        }
    }

    companion object {
        private const val NAME = "save-history"

        /** Sets up the repeating job. KEEP = if it's already scheduled, leave it alone. */
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<HistoryWorker>(6, TimeUnit.HOURS).build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
