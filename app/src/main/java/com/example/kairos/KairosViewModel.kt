package com.example.kairos

import android.app.Application
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** Everything the screens need to draw themselves. */
data class KairosState(
    val loading: Boolean = true,
    val hasAccess: Boolean = false,
    val todayApps: List<AppUsage> = emptyList(),
    val usualByNowMs: Long? = null, // usual use at this time of day, null = not known yet
    val dailyLimit: Int? = null, // for all apps together, in minutes; null = not set
    val limits: Map<String, Int> = emptyMap(), // packageName -> daily limit in minutes
    val canNotify: Boolean = true, // false = limit warnings can't be shown
    val showBatteryTip: Boolean = false, // true = the phone may delay limit warnings
    val showWatcherTip: Boolean = false, // true = the limit watcher isn't turned on
    val watcherWasOn: Boolean = false, // true = it was on before, so it got turned off
    val history: List<DaySummary> = emptyList(),  // saved past days, newest first
    val streak: Streak = Streak(0, 0), // days in a row within the daily limit
    val weekCategories: List<CategoryUsage> = emptyList(), // last 7 days incl. today
    val monthCategories: List<CategoryUsage> = emptyList(), // last 30 days incl. today
    val socialBreakMinutes: Int? = null, // remind of a break after this long, null = off
    val socialLimit: Int? = null, // for all social apps together, in minutes; null = not set
    val canNotifySocial: Boolean = true, // false = the social media notifications can't be shown
    val canAddWidget: Boolean = false, // true = no widget yet, and Kairos can offer one
    val historySaveFailed: Boolean = false
)

/**
 * Loads the data and keeps it while the app is open. The screens only *show* [state];
 * all the loading and saving happens here. A ViewModel also survives screen rotation,
 * so nothing has to reload when the phone turns sideways.
 */
class KairosViewModel(application: Application) : AndroidViewModel(application) {

    // `private set` means only this class can change it; screens can only read it
    var state by mutableStateOf(KairosState())
        private set

    private var refreshJob: Job? = null

    /** Reloads everything. Called each time the app comes back to the front. */
    fun refresh() {
        val context = getApplication<Application>()
        refreshJob?.cancel() // if a previous refresh is still running, stop it
        refreshJob = viewModelScope.launch {
            val hasAccess = UsageRepository.hasUsageAccess(context)
            if (!hasAccess) {
                state = state.copy(loading = false, hasAccess = false)
                return@launch
            }

            // 1. Today first, so the main screen appears quickly (off the main thread).
            //    Load the user's hand-picked categories before, so today's apps use them.
            WatcherGuide.noteState(context)
            var usualByNow = state.usualByNowMs
            var limits = state.limits // keep the current ones if loading fails
            val today = withContext(Dispatchers.IO) {
                try {
                    Categories.setOverrides(UsageDatabase.get(context).usageDao().getCategoryOverrides())
                } catch (e: Exception) {
                    Log.e("Kairos", "Loading category choices failed", e)
                }
                try {
                    limits = UsageDatabase.get(context).usageDao().getLimits()
                        .associate { it.packageName to it.minutes }
                } catch (e: Exception) {
                    Log.e("Kairos", "Loading limits failed", e)
                }
                usualByNow = UsualPace.byNow(context)
                UsageRepository.getTodayUsage(context)
            }
            state = state.copy(loading = false, hasAccess = true, todayApps = today, limits = limits,
                usualByNowMs = usualByNow,
                dailyLimit = DailyLimit.get(context),
                canNotify = LimitNotifications.canNotify(context),
                socialBreakMinutes = SocialSettings.breakMinutes(context),
                socialLimit = SocialSettings.dailyMinutes(context),
                canNotifySocial = LimitNotifications.canNotifySocial(context),
                canAddWidget = KairosWidget.canOffer(context),
                showBatteryTip = BatteryGuide.shouldShow(context),
                showWatcherTip = WatcherGuide.shouldShow(context),
                watcherWasOn = WatcherGuide.wasOn(context))

            // 2. Then save any finished days we haven't saved yet, and read the history
            try {
                var streak = state.streak
                val loaded = withContext(Dispatchers.IO) {
                    HistoryRepository.saveMissingDays(context)
                    val dao = UsageDatabase.get(context).usageDao()
                    val todayPairs = today.map { it.packageName to it.timeMs }
                    // Categories for the same days as the charts: saved days + today
                    suspend fun categoriesForLast(days: Long): List<CategoryUsage> {
                        val from = LocalDate.now().minusDays(days - 1).toString()
                        val saved = dao.getAppTotalsSince(from).map { it.packageName to it.timeMs }
                        return Categories.summarize(context, saved + todayPairs)
                    }
                    val summaries = dao.getDaySummaries()
                    streak = loadStreak(context, dao, summaries)
                    Triple(summaries, categoriesForLast(7), categoriesForLast(30))
                }
                state = state.copy(
                    history = loaded.first,
                    streak = streak,
                    weekCategories = loaded.second,
                    monthCategories = loaded.third,
                    historySaveFailed = false
                )
            } catch (e: Exception) {
                if (e is CancellationException) throw e // a newer refresh took over: not an error
                Log.e("Kairos", "Saving history failed", e)
                state = state.copy(historySaveFailed = true)
            }

            // 3. Keep the home screen widget in step with the app
            KairosWidget.refresh(context)
        }
    }

    /**
     * Saves the user's choice of category for an app, or removes it when [category] is
     * null (back to automatic). Then reloads so every screen shows the change.
     */
    fun setCategory(packageName: String, category: Category?) {
        val context = getApplication<Application>()
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val dao = UsageDatabase.get(context).usageDao()
                    if (category == null) dao.removeCategoryOverride(packageName)
                    else dao.setCategoryOverride(CategoryOverride(packageName, category.name))
                }
            } catch (e: Exception) {
                Log.e("Kairos", "Saving category choice failed", e)
            }
            refresh()
        }
    }

    /** "Not now" on the battery tip: hides it for a week. */
    fun snoozeBatteryTip() {
        BatteryGuide.snooze(getApplication())
        state = state.copy(showBatteryTip = false)
    }

    /** "Not now" on the limit watcher tip: hides it for a week. */
    fun snoozeWatcherTip() {
        WatcherGuide.snooze(getApplication())
        state = state.copy(showWatcherTip = false)
    }

    /** Saves after how many minutes to remind of a break from social apps. Null = never. */
    fun setSocialBreak(minutes: Int?) {
        SocialSettings.setBreakMinutes(getApplication(), minutes)
        state = state.copy(socialBreakMinutes = minutes)
    }

    /** Saves the limit for all social apps together, or removes it when [minutes] is null. */
    fun setSocialLimit(minutes: Int?) {
        SocialSettings.setDailyMinutes(getApplication(), minutes)
        state = state.copy(socialLimit = minutes)
    }

    /** Saves the limit for all apps together, or removes it when [minutes] is null. */
    fun setDailyLimit(minutes: Int?) {
        val context = getApplication<Application>()
        DailyLimit.set(context, minutes)
        state = state.copy(dailyLimit = minutes)
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    UsageDatabase.get(context).usageDao()
                        .saveDailyLimitChange(DailyLimitChange(LocalDate.now().toString(), minutes ?: 0))
                }
            } catch (e: Exception) {
                Log.e("Kairos", "Saving the daily limit for streaks failed", e)
            }
            refresh() // also redraws the widget
        }
    }

    /** Saves a daily limit for an app, or removes it when [minutes] is null. */
    fun setLimit(packageName: String, minutes: Int?) {
        val context = getApplication<Application>()
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val dao = UsageDatabase.get(context).usageDao()
                    if (minutes == null) dao.removeLimit(packageName)
                    else dao.setLimit(AppLimit(packageName, minutes))
                }
            } catch (e: Exception) {
                Log.e("Kairos", "Saving limit failed", e)
            }
            refresh()
        }
    }
}
