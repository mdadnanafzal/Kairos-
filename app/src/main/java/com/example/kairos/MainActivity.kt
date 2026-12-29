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
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import com.example.kairos.ui.theme.KairosTheme
import kotlinx.coroutines.delay
import java.time.LocalDate

class MainActivity : ComponentActivity() {

    // The ViewModel holds the data; `by viewModels()` creates it once and reuses it
    private val viewModel: KairosViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        // Must come before super.onCreate: from here on Android shows the icon
        val start = StartAnimation(this, isRestart = savedInstanceState != null) { viewModel.state.loading }
        super.onCreate(savedInstanceState)
        // Make sure the background history save is scheduled (does nothing if it already is)
        HistoryWorker.schedule(this)
        LimitWorker.schedule(this) // and the check for limit warnings
        enableEdgeToEdge()
        setContent {
            KairosTheme {
                KairosApp(
                    viewModel.state,
                    start,
                    onSetCategory = viewModel::setCategory,
                    onSetLimit = viewModel::setLimit,
                    onSetDailyLimit = viewModel::setDailyLimit,
                    onSetSocialBreak = viewModel::setSocialBreak,
                    onSetSocialLimit = viewModel::setSocialLimit,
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
    start: StartAnimation,
    onSetCategory: (String, Category?) -> Unit,
    onSetLimit: (String, Int?) -> Unit,
    onSetDailyLimit: (Int?) -> Unit,
    onSetSocialBreak: (Int?) -> Unit,
    onSetSocialLimit: (Int?) -> Unit,
    onSnoozeBatteryTip: () -> Unit,
    onSnoozeWatcherTip: () -> Unit
) {
    val context = LocalContext.current
    // rememberSaveable keeps the selected tab even when the phone is rotated
    var selectedTab by rememberSaveable { mutableStateOf(Tab.TODAY) }
    var switchedTab by remember { mutableStateOf(false) } // no tab animation when the app opens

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

    val openNotificationSettings = {
        openSettingsPage(
            context,
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        )
    }

    // The entrance after the start animation, from 0 to 1: the big number counts up
    val entrance = remember { Animatable(if (start.finished) 1f else 0f) }
    LaunchedEffect(start.finished) {
        if (start.finished) entrance.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
    }
    // Safety net: never leave the numbers at 0 if Android didn't show the icon
    LaunchedEffect(Unit) {
        delay(3_000)
        start.finishAnyway()
    }

    WallBackground {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent, // the wall behind shows through
            contentColor = MaterialTheme.colorScheme.onBackground,
            bottomBar = {
                // No tabs until there's something to show
                if (state.hasAccess) TabPill(selectedTab, onSelect = {
                    switchedTab = true
                    selectedTab = it
                })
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
                else -> TabEntrance(selectedTab, animate = switchedTab) { tab, tabModifier ->
                    when (tab) {
                        Tab.TODAY ->
                            TodayScreen(
                                apps = state.todayApps,
                                limits = state.limits,
                                usualByNowMs = state.usualByNowMs,
                                dailyLimit = state.dailyLimit,
                                streak = state.streak,
                                keptDays = daysWithinLimit(state.history, state.dailyLimit ?: 0, 7, LocalDate.now()),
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
                                entrance = { entrance.value },
                                onOpenNotificationSettings = openNotificationSettings,
                                socialTile = { tileModifier ->
                                    SocialTile(
                                        breakMinutes = state.socialBreakMinutes,
                                        socialLimit = state.socialLimit,
                                        canNotify = state.canNotifySocial,
                                        onSetBreak = {
                                            onSetSocialBreak(it)
                                            askIfNeeded(it)
                                        },
                                        onSetLimit = {
                                            onSetSocialLimit(it)
                                            askIfNeeded(it)
                                        },
                                        onOpenNotificationSettings = openNotificationSettings,
                                        modifier = tileModifier
                                    )
                                },
                                more = {
                                    if (state.canAddWidget) WidgetOffer { KairosWidget.offer(context) }
                                },
                                modifier = modifier.then(tabModifier),
                                bottomSpace = bottomSpace
                            )
                        Tab.ANALYTICS ->
                            AnalyticsScreen(
                                history = state.history,
                                streak = state.streak,
                                todayTotalMs = state.todayApps.sumOf { it.timeMs },
                                dailyLimit = state.dailyLimit,
                                averageMs = weekAverageMs,
                                onSetDailyLimit = setDailyLimit,
                                weekCategories = state.weekCategories,
                                monthCategories = state.monthCategories,
                                saveFailed = state.historySaveFailed,
                                modifier = modifier.then(tabModifier),
                                bottomSpace = bottomSpace
                            )
                    }
                }
            }
        }
    }
}

/**
 * Lets a tab fade in while it glides in from its own side.
 * It never starts fully invisible (which AnimatedContent would do): after that, screen readers
 * kept reading the page behind an open panel.
 */
@Composable
private fun TabEntrance(tab: Tab, animate: Boolean, content: @Composable (Tab, Modifier) -> Unit) {
    key(tab) { // a new tab starts its own animation
        val shown = remember { Animatable(if (animate) 0f else 1f) }
        LaunchedEffect(Unit) { shown.animateTo(1f, tween(280, easing = FastOutSlowInEasing)) }
        val side = if (tab == Tab.TODAY) -1 else 1
        content(tab, Modifier.graphicsLayer {
            alpha = 0.05f + 0.95f * shown.value
            translationX = side * (1f - shown.value) * size.width * 0.08f
        })
    }
}
