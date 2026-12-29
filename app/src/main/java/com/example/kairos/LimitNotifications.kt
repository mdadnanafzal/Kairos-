package com.example.kairos

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import java.time.LocalDate

/** Shows all of Kairos' notifications: limit warnings and social media breaks. */
object LimitNotifications {
    private const val LIMITS = "limit_warnings"
    private const val SOCIAL = "social_breaks"
    private const val DAILY_TAG = "daily-limit"
    private const val SOCIAL_LIMIT_TAG = "social-limit"

    /** Android 13+ asks the user before an app may send notifications. */
    fun needsPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED

    /** False if the user turned off Kairos' notifications, or just the limit warnings. */
    fun canNotify(context: Context): Boolean = canNotify(context, LIMITS)

    /** The same for the social media reminders, which have their own switch in Android. */
    fun canNotifySocial(context: Context): Boolean = canNotify(context, SOCIAL)

    private fun canNotify(context: Context, channelId: String): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java)
        createChannels(manager)
        val channel = manager.getNotificationChannel(channelId)
        return !needsPermission(context) && manager.areNotificationsEnabled() &&
            channel.importance != NotificationManager.IMPORTANCE_NONE
    }

    /**
     * Shows the 80% or 95% warning, unless it's too early or this one was already shown
     * today. Returns true if it showed one.
     */
    fun warnIfNeeded(context: Context, limit: AppLimit, usedMs: Long): Boolean {
        val level = warningLevel(usedMs, limit.minutes) ?: return false
        if (!canNotify(context) || alreadyWarned(context, limit, level)) return false
        show(context, limit.packageName, warningText(appName(context, limit.packageName), usedMs, limit.minutes))
        rememberWarning(context, limit, level)
        return true
    }

    /**
     * The same for the limit for all apps together: once at 80% and once when it's reached.
     * [usedMs] is today's total.
     */
    fun warnDailyIfNeeded(context: Context, limitMinutes: Int, usedMs: Long): Boolean {
        val level = dailyWarningLevel(usedMs, limitMinutes) ?: return false
        // Remembered like an app's warnings, under a name no app can have
        val memory = AppLimit(DAILY_TAG, limitMinutes)
        if (!canNotify(context) || alreadyWarned(context, memory, level)) return false
        show(context, DAILY_TAG, dailyWarningText(usedMs, limitMinutes))
        Log.d("Kairos", "daily limit: $level% warning at ${usedMs / 1000}s of ${limitMinutes * 60}s")
        rememberWarning(context, memory, level)
        return true
    }

    /** Says the limit is reached, every time the app is opened after that. */
    fun showLimitReached(context: Context, limit: AppLimit, usedMs: Long) {
        if (!canNotify(context)) return
        show(context, limit.packageName, warningText(appName(context, limit.packageName), usedMs, limit.minutes))
        rememberWarning(context, limit, 100) // so the background check doesn't repeat it
    }

    /** Says that blocking stopped because the Accessibility permission was turned off. */
    fun showBlockingOff(context: Context) {
        show(
            context, context.packageName,
            WarningText("Blocking is turned off", "Kairos can't block apps at their limit. Tap to turn it on again.")
        )
    }

    /** Suggests a break after a long stretch of social apps. */
    fun showSocialBreak(context: Context, usedMs: Long) {
        show(context, "social-break", socialBreakText(usedMs), SOCIAL)
    }

    /** Says once a day that all social apps together reached their limit. [usedMs] is their total today. */
    fun warnSocialLimitIfNeeded(context: Context, limitMinutes: Int, usedMs: Long): Boolean {
        if (usedMs < limitMinutes * 60_000L) return false
        val memory = AppLimit(SOCIAL_LIMIT_TAG, limitMinutes)
        if (!canNotifySocial(context) || alreadyWarned(context, memory, 100)) return false
        show(context, SOCIAL_LIMIT_TAG, socialLimitText(usedMs, limitMinutes), SOCIAL)
        Log.d("Kairos", "social limit: warning at ${usedMs / 1000}s of ${limitMinutes * 60}s")
        rememberWarning(context, memory, 100)
        return true
    }

    /** The app is covered by the "Time's up" page, so its notification is no longer needed. */
    fun markBlocked(context: Context, limit: AppLimit) {
        context.getSystemService(NotificationManager::class.java).cancel(limit.packageName, 1)
        rememberWarning(context, limit, 100) // so the background check doesn't warn as well
    }

    // A small file that remembers the last warning per app, so each level comes once a day.
    // The day and the limit are part of it: a new day or a new limit starts fresh.
    private fun sent(context: Context) =
        context.getSharedPreferences("limit_warnings", Context.MODE_PRIVATE)

    private fun memoryKey(limit: AppLimit) = "${LocalDate.now()}|${limit.minutes}|"

    private fun alreadyWarned(context: Context, limit: AppLimit, level: Int): Boolean {
        val saved = sent(context).getString(limit.packageName, null) ?: return false
        val key = memoryKey(limit)
        return saved.startsWith(key) && saved.removePrefix(key).toInt() >= level
    }

    private fun rememberWarning(context: Context, limit: AppLimit, level: Int) {
        sent(context).edit().putString(limit.packageName, memoryKey(limit) + level).apply()
    }

    private fun appName(context: Context, packageName: String): String {
        val pm = context.packageManager
        return try {
            pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
        } catch (e: PackageManager.NameNotFoundException) {
            packageName
        }
    }

    // A new notification with the same tag replaces the old one. For limits the tag is the
    // package name, so the 95% warning replaces the 80% one of the same app.
    private fun show(context: Context, tag: String, text: WarningText, channelId: String = LIMITS) {
        val manager = context.getSystemService(NotificationManager::class.java)
        createChannels(manager)
        // Tapping the notification opens Kairos (or brings it back if it's already open)
        val open = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_hourglass)
            .setContentTitle(text.title)
            .setContentText(text.body)
            .setContentIntent(PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE))
            .setAutoCancel(true) // disappears when tapped
            .build()
        manager.notify(tag, 1, notification)
        Log.d("Kairos", "notification: ${text.title}")
    }

    /**
     * A channel is a group of notifications the user can control in Android's settings.
     * HIGH importance makes a warning pop up at the top of the screen. Creating a channel
     * that already exists does nothing.
     */
    private fun createChannels(manager: NotificationManager) {
        val limits = NotificationChannel(LIMITS, "Limit warnings", NotificationManager.IMPORTANCE_HIGH)
        limits.description = "When you're close to an app's limit or your daily limit"
        val social = NotificationChannel(SOCIAL, "Social media", NotificationManager.IMPORTANCE_HIGH)
        social.description = "Break reminders, and when you reach your social media limit"
        manager.createNotificationChannels(listOf(limits, social))
    }
}
