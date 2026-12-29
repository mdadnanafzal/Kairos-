package com.example.kairos

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * The "Today" tab: a greeting, today's total as a big number,
 * a few quick stats, and the apps used today in one list.
 */
@Composable
fun TodayScreen(
    apps: List<AppUsage>,
    limits: Map<String, Int>, // packageName -> daily limit in minutes
    usualByNowMs: Long?, // usual use at this time of day, null = not known yet
    dailyLimit: Int?, // for all apps together, in minutes; null = not set
    streak: Streak, // days in a row within the daily limit
    keptDays: Pair<Int, Int>, // of the last 7 days: how many within the limit, how many saved
    averageMs: Long?, // average per day, null = no saved days yet
    onSetDailyLimit: (minutes: Int?) -> Unit,
    onSetCategory: (packageName: String, category: Category?) -> Unit,
    onSetLimit: (packageName: String, minutes: Int?) -> Unit,
    canNotify: Boolean,
    onOpenNotificationSettings: () -> Unit,
    showBatteryTip: Boolean,
    onSnoozeBatteryTip: () -> Unit,
    showWatcherTip: Boolean,
    watcherWasOn: Boolean,
    onSnoozeWatcherTip: () -> Unit,
    socialTile: @Composable (Modifier) -> Unit,
    entrance: () -> Float, // 0 to 1 while the app comes in: the big number counts up with it
    more: @Composable () -> Unit, // the "More" section at the end of the page
    modifier: Modifier = Modifier,
    bottomSpace: Dp = 0.dp // room for the floating tab bar
) {
    // The app whose settings are open (null = the panel is closed)
    var editing by remember { mutableStateOf<AppUsage?>(null) }
    editing?.let { app ->
        AppSettingsSheet(
            app = app,
            dayTotalMs = apps.sumOf { it.timeMs },
            limitMinutes = limits[app.packageName],
            onPickLimit = { minutes ->
                onSetLimit(app.packageName, minutes)
                editing = null
            },
            onPickCategory = { cat ->
                onSetCategory(app.packageName, cat)
                editing = null
            },
            onDismiss = { editing = null }
        )
    }

    var editingDailyLimit by remember { mutableStateOf(false) }
    if (editingDailyLimit) {
        DailyLimitSheet(
            current = dailyLimit,
            averageMs = averageMs,
            onPick = {
                onSetDailyLimit(it)
                editingDailyLimit = false
            },
            onDismiss = { editingDailyLimit = false }
        )
    }

    // The tips only matter when there are limits. One at a time, most important first:
    // the limit watcher (blocking), then notifications, then battery.
    val context = LocalContext.current
    val watcherTip = showWatcherTip && limits.isNotEmpty()
    var showWatcherGuide by remember { mutableStateOf(false) }
    if (!watcherTip) showWatcherGuide = false // turned on: the guide closes by itself
    if (showWatcherGuide) {
        WatcherGuideSheet(
            onAgree = { WatcherGuide.openSettings(context) },
            onNotNow = onSnoozeWatcherTip,
            onDismiss = { showWatcherGuide = false }
        )
    }

    val hasAnyLimit = limits.isNotEmpty() || dailyLimit != null
    val batteryTip = showBatteryTip && hasAnyLimit && canNotify && !watcherTip
    var showGuide by remember { mutableStateOf(false) }
    // Once the setting is right, batteryTip turns false and the guide closes by itself
    if (!batteryTip) showGuide = false
    if (showGuide) {
        BatteryGuideSheet(
            onOpenSettings = { BatteryGuide.openAppInfo(context) },
            onDismiss = { showGuide = false }
        )
    }

    val total = apps.sumOf { it.timeMs }
    val opens = apps.sumOf { it.opens }
    var showAll by rememberSaveable { mutableStateOf(false) } // the whole app list, or the top

    LazyColumn(
        modifier = modifier.fillMaxSize().fadingEdges(bottomSpace),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp + bottomSpace),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Greeting() }
        if (hasAnyLimit && !canNotify && !watcherTip) {
            item {
                NoticeCard(
                    title = "Limit warnings are off",
                    text = "Allow notifications so Kairos can tell you when you're close to a limit.",
                    action = "Open settings",
                    onAction = onOpenNotificationSettings
                )
            }
        } else if (watcherTip) {
            item {
                NoticeCard(
                    title = if (watcherWasOn) "Blocking is turned off" else "Block apps when time is up",
                    text = if (watcherWasOn) "The Accessibility permission was switched off, so Kairos can't block apps at their limit."
                    else "Kairos can close off an app once you reach its limit. It needs one more permission.",
                    action = if (watcherWasOn) "Turn on again" else "See how it works",
                    onAction = { showWatcherGuide = true },
                    onNotNow = onSnoozeWatcherTip
                )
            }
        } else if (batteryTip) {
            item {
                NoticeCard(
                    title = "Warnings may come late",
                    text = "Your phone can pause Kairos to save battery. Fixing it takes a minute.",
                    action = "Show me how",
                    onAction = { showGuide = true },
                    onNotNow = onSnoozeBatteryTip
                )
            }
        }
        item { TodayHero(total, entrance, usualByNowMs, dailyLimit, onEditLimit = { editingDailyLimit = true }) }
        item {
            // Same height side by side. Without a daily limit there's nothing to be proud of yet
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (dailyLimit != null) StreakTile(streak, keptDays, Modifier.weight(1f).fillMaxHeight())
                socialTile(Modifier.weight(1f).fillMaxHeight())
            }
        }
        item {
            StatsRow(
                listOf(
                    Stat("$opens", "opens"),
                    Stat("${apps.size}", "apps used"),
                    Stat(if (opens > 0) formatDuration(total / opens) else "–", "per open")
                )
            )
        }
        if (apps.isNotEmpty()) {
            item {
                // Add up today's apps per category, in the fixed category order
                val byCategory = Category.entries.mapNotNull { cat ->
                    val ms = apps.filter { it.category == cat }.sumOf { it.timeMs }
                    if (ms > 0) CategoryUsage(cat, ms) else null
                }
                CategoryBreakdown(byCategory)
            }
        }
        if (apps.isEmpty()) {
            item {
                Text(
                    "No app usage yet today. Nice!",
                    modifier = Modifier.padding(horizontal = 6.dp),
                    color = onWallColor
                )
            }
        }
        if (apps.isNotEmpty()) {
            item {
                Panel {
                    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 6.dp)) {
                        TileTitle("Most used")
                        Text(
                            "Tap an app to set a limit or change its category",
                            style = MaterialTheme.typography.bodySmall,
                            color = quietColor
                        )
                    }
                    val shown = if (showAll) apps else apps.take(TOP_APPS)
                    shown.forEachIndexed { i, app ->
                        if (i > 0) RowDivider(start = 74.dp) // starts next to the icons
                        AppRow(app, limits[app.packageName], onClick = { editing = app })
                    }
                    if (apps.size > TOP_APPS) {
                        RowDivider()
                        Text(
                            if (showAll) "Show less" else "Show all ${apps.size} apps",
                            modifier = Modifier
                                .fillMaxWidth()
                                .pressable { showAll = !showAll }
                                .padding(vertical = 16.dp),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
        item { more() }
    }
}

/** How many apps show before "Show all". */
private const val TOP_APPS = 6

/** "Good evening" + today's date. */
@Composable
private fun Greeting() {
    val now = LocalDateTime.now()
    val greeting = when (now.hour) {
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        in 17..22 -> "Good evening"
        else -> "Good night" // 11 pm to 5 am
    }
    Column(Modifier.padding(start = 4.dp, bottom = 4.dp)) {
        Text(
            now.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")),
            style = MaterialTheme.typography.bodyMedium,
            color = onWallColor
        )
        PageTitle(greeting)
    }
}

/** A card with a short message and up to two buttons, for things that need attention. */
@Composable
private fun NoticeCard(
    title: String,
    text: String,
    action: String,
    onAction: () -> Unit,
    onNotNow: (() -> Unit)? = null // null = no "Not now" button
) {
    KairosCard(Modifier.fillMaxWidth()) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(Modifier.align(Alignment.End)) {
            if (onNotNow != null) {
                TextButton(onClick = onNotNow) { Text("Not now") }
            }
            TextButton(onClick = onAction) { Text(action, fontWeight = FontWeight.Bold) }
        }
    }
}

/** App icons without their colors, so orange stays the only one. Duller icons also tempt less. */
val blackAndWhite = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

/**
 * Today's total as one big number in dots. Below it: where you stand against your daily limit,
 * and against your usual use at this time of day.
 */
@Composable
private fun TodayHero(total: Long, entrance: () -> Float, usualByNowMs: Long?, dailyLimit: Int?, onEditLimit: () -> Unit) {
    val comparison = usualByNowMs?.let { UsualComparison(total, it) }
    val limit = dailyLimit?.let { DailyLimitStatus(total, it) }
    KairosCard {
        TileTitle("Screen time today")
        Text(
            dotDuration(formatDuration((total * entrance()).toLong())),
            style = MaterialTheme.typography.displayLarge.copy(lineHeight = 1.15.em),
            maxLines = 1,
            // As big as fits: "12h 45m" or a large system font needs more room
            autoSize = TextAutoSize.StepBased(minFontSize = 36.sp, maxFontSize = 92.sp)
        )
        if (limit != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (limit.reached || limit.near) {
                    StatusIcon(limit.arrow ?: "!", 18.dp)
                    Spacer(Modifier.width(6.dp))
                }
                // The number above already says how much; this only adds what it's measured against
                Text(
                    if (limit.reached || limit.near) limit.text
                    else "of your ${formatLimit(dailyLimit)} daily limit",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (limit.reached || limit.near) FontWeight.SemiBold else FontWeight.Normal
                )
            }
            Spacer(Modifier.height(16.dp))
            SquareBar(limit.fraction, rows = 2, over = limit.reached)
        }
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                comparison?.text ?: "After a few days, Kairos compares today with your usual use.",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.width(12.dp))
            QuietButton(if (limit == null) "Set a limit" else "Change", onEditLimit)
        }
    }
}

/**
 * The orange tile: your days in a row within the limit. Without a streak it shows how many of the
 * last days were within it, so a streak that ended isn't rubbed in.
 */
@Composable
private fun StreakTile(streak: Streak, keptDays: Pair<Int, Int>, modifier: Modifier) {
    KairosCard(modifier, orange = true, padding = 18.dp) {
        TileTitle("Within your limit")
        Spacer(Modifier.height(10.dp))
        val (kept, saved) = keptDays
        DotNumber("${if (streak.current > 0) streak.current else kept}", 44.sp)
        Text(
            when {
                streak.current == 1 -> "day so far"
                streak.current > 1 -> "days in a row"
                else -> "of the last $saved ${if (saved == 1) "day" else "days"}"
            },
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

/** Shown instead of the app until the user turns on Usage Access. */
@Composable
fun PermissionPrompt(modifier: Modifier = Modifier, onGrant: () -> Unit) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ProgressRing(fraction = 0.7f, size = 140.dp, strokeWidth = 14.dp) {}
        Spacer(Modifier.height(32.dp))
        Text(
            "Take back your time",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(12.dp))
        Text(
            "Kairos needs Usage Access to see how long you use each app. " +
                "Everything stays on your phone.",
            style = MaterialTheme.typography.bodyLarge,
            color = onWallColor,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(32.dp))
        KairosButton("Grant access", onGrant)
    }
}

/**
 * One app in the list: icon, name, category and opens on the left, the time on the right.
 * Only apps with a limit get a bar, so a bar always means the same: how close the limit is.
 */
@Composable
private fun AppRow(app: AppUsage, limitMinutes: Int?, onClick: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val small = MaterialTheme.typography.bodySmall
    Row(
        Modifier
            .fillMaxWidth()
            .pressable(onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val icon = app.icon
        if (icon != null) {
            Image(
                bitmap = icon.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(9.dp)),
                colorFilter = blackAndWhite
            )
        } else {
            Spacer(Modifier.size(40.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    app.appName,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.width(8.dp))
                DurationText(app.timeMs, MaterialTheme.typography.titleMedium)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${app.category.label} · ${if (app.opens == 1) "1 open" else "${app.opens} opens"}",
                    modifier = Modifier.weight(1f),
                    style = small,
                    color = muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (limitMinutes != null) {
                    val status = LimitStatus(app.timeMs, limitMinutes)
                    Spacer(Modifier.width(8.dp))
                    if (status.reached) {
                        StatusIcon("↑")
                        Spacer(Modifier.width(4.dp))
                    }
                    if (status.near || status.reached) Text(status.text, style = small, fontWeight = FontWeight.SemiBold)
                    else Text("of ${formatLimit(limitMinutes)}", style = small, color = muted)
                }
            }
            if (limitMinutes != null) {
                Spacer(Modifier.height(8.dp))
                SquareBar(app.timeMs / (limitMinutes * 60_000f), over = LimitStatus(app.timeMs, limitMinutes).reached)
            }
        }
    }
}
