package com.example.kairos

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.provider.Settings
import android.telecom.TelecomManager
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Watches which app is on screen, so Kairos knows the moment a limit is reached or a
 * break from social media is due.
 *
 * Android starts this once the user turns it on in Accessibility settings, and calls
 * onAccessibilityEvent() when a new window appears. We only look at the app's package
 * name; the service isn't allowed to read the screen (see res/xml/limit_watcher.xml).
 */
class LimitWatcherService : AccessibilityService() {

    // Everything here runs on the main thread, except the parts inside withContext(IO)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var watchJob: Job? = null
    private var currentApp: String? = null
    private var paused = false // true = we stopped watching currentApp because it wasn't really on screen

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_OFF) {
                watchJob?.cancel()
                return
            }
            // Screen on or unlocked: continue with the app that was open before
            val locked = getSystemService(KeyguardManager::class.java).isKeyguardLocked
            if (!locked) currentApp?.let { startWatching(it) }
        }
    }

    override fun onServiceConnected() {
        Log.d("Kairos", "limit watcher: on")
        WatcherGuide.noteState(this)
        val filter = IntentFilter(Intent.ACTION_SCREEN_OFF).apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT) // = unlocked
        }
        ContextCompat.registerReceiver(this, screenReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val app = event.packageName?.toString() ?: return
        if (app == currentApp && !paused) return // another screen of the same app
        if (!isRealApp(app)) return
        currentApp = app
        startWatching(app)
        // Back on the home screen, where the widget is: show the latest numbers
        if (app == homeApp()) scope.launch { KairosWidget.refresh(this@LimitWatcherService) }
    }

    override fun onInterrupt() {} // only matters for services that speak or vibrate

    override fun onDestroy() {
        // Not registered if Android never finished connecting the service
        try {
            unregisterReceiver(screenReceiver)
        } catch (e: IllegalArgumentException) {
            Log.d("Kairos", "limit watcher: receiver was not registered")
        }
        scope.cancel()
        super.onDestroy()
    }

    private fun startWatching(app: String) {
        paused = false
        watchJob?.cancel()
        // Four timers side by side; cancelling watchJob stops them all
        watchJob = scope.launch {
            launch { retryLaterOnError { watchLimit(app) } }
            launch { retryLaterOnError { watchSocial(app) } }
            launch { retryLaterOnError { watchDailyTotal(app) } }
            launch { retryLaterOnError { watchSocialTotal(app) } }
        }
    }

    private suspend fun retryLaterOnError(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            if (e is CancellationException) throw e // the user moved on to another app
            Log.w("Kairos", "limit watcher failed", e)
            paused = true // try again at the next window
        }
    }

    /** Sleeps until the app's next mark (80%, 95% or the limit itself), acts, and repeats. */
    private suspend fun watchLimit(app: String) {
        var lastUsedMs = -1L
        while (true) {
            val limit = withContext(Dispatchers.IO) {
                UsageDatabase.get(this@LimitWatcherService).usageDao().getLimit(app)
            } ?: return // no limit for this app: nothing to do
            val usedMs = withContext(Dispatchers.IO) {
                UsageRepository.calculateUsage(
                    this@LimitWatcherService, UsageRepository.startOfToday(), System.currentTimeMillis()
                )[app]?.timeMs ?: 0L
            }
            if (usedMs == lastUsedMs) { // the time stands still, so the app isn't on screen
                paused = true
                return
            }
            lastUsedMs = usedMs

            val nextMark = nextMarkMs(usedMs, limit.minutes, ExtraTime.endsAtMs(this, app))
            if (nextMark == null) {
                onLimitReached(limit, usedMs)
                return
            }
            LimitNotifications.warnIfNeeded(this, limit, usedMs)
            delay(maxOf(nextMark - usedMs, 1_000L))
        }
    }

    /** Sleeps until the total of all apps reaches 80% or 100% of the daily limit, and warns. */
    private suspend fun watchDailyTotal(app: String) {
        if (app == packageName || app == homeApp()) return // these don't count as screen time
        var lastUsedMs = -1L
        while (true) {
            val limitMinutes = DailyLimit.get(this) ?: return
            val usedMs = withContext(Dispatchers.IO) {
                UsageRepository.calculateUsage(
                    this@LimitWatcherService, UsageRepository.startOfToday(), System.currentTimeMillis()
                ).values.sumOf { it.timeMs }
            }
            if (usedMs == lastUsedMs) { // the time stands still, so the app isn't on screen
                paused = true
                return
            }
            lastUsedMs = usedMs
            LimitNotifications.warnDailyIfNeeded(this, limitMinutes, usedMs)
            val nextMark = nextDailyMarkMs(usedMs, limitMinutes) ?: return // reached: nothing more to say
            delay(maxOf(nextMark - usedMs, 1_000L))
        }
    }

    /** For a social app: sleeps until the next break reminder is due, shows it, and repeats. */
    private suspend fun watchSocial(app: String) {
        var lastUsedMs = -1L
        while (true) {
            val remindEveryMs = (SocialSettings.breakMinutes(this) ?: return) * 60_000L // null = turned off
            val session = withContext(Dispatchers.IO) { SocialBreak.current(this@LimitWatcherService) }
            if (Categories.categoryFor(this, app) != Category.SOCIAL) return
            val usedMs = session?.usedMs ?: 0L // null = this app was opened just now
            if (usedMs == lastUsedMs) { // the time stands still, so the app isn't on screen
                paused = true
                return
            }
            lastUsedMs = usedMs
            if (session != null) SocialBreak.remindIfNeeded(this, session)
            val untilNext = remindEveryMs - usedMs % remindEveryMs
            delay(maxOf(untilNext, 1_000L))
        }
    }

    /** For a social app: sleeps until all social apps together reach their daily limit, and says so. */
    private suspend fun watchSocialTotal(app: String) {
        var lastUsedMs = -1L
        while (true) {
            val limitMinutes = SocialSettings.dailyMinutes(this) ?: return
            val usedMs = withContext(Dispatchers.IO) { SocialBreak.usedTodayMs(this@LimitWatcherService) }
            if (Categories.categoryFor(this, app) != Category.SOCIAL) return
            if (usedMs == lastUsedMs) { // the time stands still, so the app isn't on screen
                paused = true
                return
            }
            lastUsedMs = usedMs
            LimitNotifications.warnSocialLimitIfNeeded(this, limitMinutes, usedMs)
            val left = limitMinutes * 60_000L - usedMs
            if (left <= 0) return // reached: nothing more to say today
            delay(maxOf(left, 1_000L))
        }
    }

    /** The app is open and its time is up: cover it with the "Time's up" page. */
    private fun onLimitReached(limit: AppLimit, usedMs: Long) {
        // Never cover the lock screen: an alarm or incoming call may be showing there.
        // After unlocking, screenReceiver checks the app again.
        if (getSystemService(KeyguardManager::class.java).isKeyguardLocked) return
        Log.d("Kairos", "limit watcher: ${limit.packageName} reached its limit of ${limit.minutes} min")
        if (isAlwaysAllowed(limit.packageName)) {
            LimitNotifications.showLimitReached(this, limit, usedMs)
        } else {
            LimitNotifications.markBlocked(this, limit)
            BlockActivity.show(this, limit, usedMs)
        }
    }

    /**
     * Calls (also emergency calls) must always work, and the user must always be able to
     * reach Settings to turn Kairos off. These apps get a notification instead of a block.
     */
    private fun isAlwaysAllowed(app: String): Boolean {
        val phoneApp = getSystemService(TelecomManager::class.java)?.defaultDialerPackage
        val settingsApp = Intent(Settings.ACTION_SETTINGS).resolveActivity(packageManager)?.packageName
        return app == phoneApp || app == settingsApp
    }

    /**
     * Keyboards, the notification shade and system pop-ups also open windows, but the app
     * behind them is still the one being used. Only apps from the app drawer and the home
     * screen count as "a different app".
     */
    private fun isRealApp(app: String): Boolean {
        val keyboards = getSystemService(InputMethodManager::class.java).enabledInputMethodList
        if (keyboards.any { it.packageName == app }) return false
        return app == homeApp() || packageManager.getLaunchIntentForPackage(app) != null
    }

    private fun homeApp(): String? = packageManager.resolveActivity(
        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
        PackageManager.MATCH_DEFAULT_ONLY
    )?.activityInfo?.packageName
}
