package com.example.kairos

import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import com.example.kairos.ui.theme.KairosTheme

class MainActivity : ComponentActivity() {

    // The ViewModel holds the data; `by viewModels()` creates it once and reuses it
    private val viewModel: KairosViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Make sure the background history save is scheduled (does nothing if it already is)
        HistoryWorker.schedule(this)
        LimitWorker.schedule(this) // and the check for limit warnings
        enableEdgeToEdge()
        setContent {
            KairosTheme {
                KairosApp(
                    viewModel.state,
                    onSetCategory = viewModel::setCategory,
                    onSetLimit = viewModel::setLimit,
                    onSetDailyLimit = viewModel::setDailyLimit,
                    onSnoozeBatteryTip = viewModel::snoozeBatteryTip,
                    onSnoozeWatcherTip = viewModel::snoozeWatcherTip
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Reload every time you come back to the app (e.g. after granting access)
        viewModel.refresh()
    }
}

/** The tabs in the bottom bar. */
enum class Tab(val label: String, @param:DrawableRes val icon: Int) {
    TODAY("Today", R.drawable.ic_today),
    ANALYTICS("Analytics", R.drawable.ic_analytics)
}

/** The whole app: a permission prompt, or the bottom bar with the selected tab. */
@Composable
fun KairosApp(
    state: KairosState,
    onSetCategory: (String, Category?) -> Unit,
    onSetLimit: (String, Int?) -> Unit,
    onSetDailyLimit: (Int?) -> Unit,
    onSnoozeBatteryTip: () -> Unit,
    onSnoozeWatcherTip: () -> Unit
) {
    val context = LocalContext.current
    // rememberSaveable keeps the selected tab even when the phone is rotated
    var selectedTab by rememberSaveable { mutableStateOf(Tab.TODAY) }

    // Shows Android's "Allow notifications?" question. We don't need the answer here:
    // closing it triggers onResume, which refreshes the state.
    val askToNotify = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {}

    // Ask when a limit is set: that's when it's clear what the notifications are for
    fun askIfNeeded(minutes: Int?) {
        if (minutes != null && LimitNotifications.needsPermission(context)) {
            askToNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    val setDailyLimit = { minutes: Int? ->
        onSetDailyLimit(minutes)
        askIfNeeded(minutes)
    }

    AuroraBackground {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent, // the glow behind shows through
            contentColor = MaterialTheme.colorScheme.onBackground,
            bottomBar = {
                // No tabs until there's something to show
                if (state.hasAccess) TabPill(selectedTab, onSelect = { selectedTab = it })
            }
        ) { innerPadding ->
            // The lists run on behind the floating tabs, so they get that space inside instead
            val bottomSpace = innerPadding.calculateBottomPadding()
            val modifier = Modifier.padding(top = innerPadding.calculateTopPadding())
            // Average of the last (up to) 7 saved days (newest come first), to suggest a daily limit
            val weekAverageMs = state.history.take(7).map { it.totalMs }
                .takeIf { it.isNotEmpty() }?.average()?.toLong()
            when {
                state.loading -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                !state.hasAccess -> PermissionPrompt(modifier.padding(bottom = bottomSpace)) {
                    context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                }
                selectedTab == Tab.TODAY ->
                    TodayScreen(
                        apps = state.todayApps,
                        limits = state.limits,
                        usualByNowMs = state.usualByNowMs,
                        dailyLimit = state.dailyLimit,
                        averageMs = weekAverageMs,
                        onSetDailyLimit = setDailyLimit,
                        onSetCategory = onSetCategory,
                        onSetLimit = { packageName, minutes ->
                            onSetLimit(packageName, minutes)
                            askIfNeeded(minutes)
                        },
                        canNotify = state.canNotify,
                        showBatteryTip = state.showBatteryTip,
                        onSnoozeBatteryTip = onSnoozeBatteryTip,
                        showWatcherTip = state.showWatcherTip,
                        watcherWasOn = state.watcherWasOn,
                        onSnoozeWatcherTip = onSnoozeWatcherTip,
                        onOpenNotificationSettings = {
                            openSettingsPage(
                                context,
                                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                            )
                        },
                        modifier = modifier,
                        bottomSpace = bottomSpace
                    )
                selectedTab == Tab.ANALYTICS ->
                    AnalyticsScreen(
                        history = state.history,
                        todayTotalMs = state.todayApps.sumOf { it.timeMs },
                        dailyLimit = state.dailyLimit,
                        averageMs = weekAverageMs,
                        onSetDailyLimit = setDailyLimit,
                        weekCategories = state.weekCategories,
                        monthCategories = state.monthCategories,
                        saveFailed = state.historySaveFailed,
                        modifier = modifier,
                        bottomSpace = bottomSpace
                    )
            }
        }
    }
}
