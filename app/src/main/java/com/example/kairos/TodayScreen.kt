package com.example.kairos

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.*
import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.example.kairos.ui.theme.Coral
import com.example.kairos.ui.theme.StatusColors
import com.example.kairos.ui.theme.Violet
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * The "Today" tab: a greeting, today's total as a big number,
 * a few quick stats, and every app used today as a card.
 */
@Composable
fun TodayScreen(
    apps: List<AppUsage>,
    limits: Map<String, Int>, // packageName -> daily limit in minutes
    usualByNowMs: Long?, // usual use at this time of day, null = not known yet
    dailyLimit: Int?, // for all apps together, in minutes; null = not set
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
    entrance: () -> Float, // 0 to 1 while the app comes in: the big number counts up with it
    modifier: Modifier = Modifier,
    bottomSpace: Dp = 0.dp // room for the floating tab bar
) {
    // The app whose settings are open (null = the panel is closed)
    var editing by remember { mutableStateOf<AppUsage?>(null) }
    editing?.let { app ->
        AppSettingsSheet(
            app = app,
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
    val longest = apps.maxOfOrNull { it.timeMs } ?: 1L

    LazyColumn(
        modifier = modifier.fillMaxSize().fadingEdges(bottomSpace),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 16.dp + bottomSpace),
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
            // All three as tall as the tallest, for when large text needs a second line
            Row(
                Modifier.height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StatCard("$opens", "opens", Modifier.weight(1f).fillMaxHeight())
                StatCard("${apps.size}", "apps used", Modifier.weight(1f).fillMaxHeight())
                StatCard(
                    if (opens > 0) formatDuration(total / opens) else "–",
                    "per open",
                    Modifier.weight(1f).fillMaxHeight()
                )
            }
        }
        if (apps.isNotEmpty()) {
            item { SectionTitle("Where your time goes") }
            item {
                // Add up today's apps per category, in the fixed category order
                val byCategory = Category.entries.mapNotNull { cat ->
                    val ms = apps.filter { it.category == cat }.sumOf { it.timeMs }
                    if (ms > 0) CategoryUsage(cat, ms) else null
                }
                CategoryBreakdown(byCategory)
            }
        }
        item {
            Column {
                SectionTitle("Most used")
                Text(
                    "Tap an app to set a daily limit or change its category",
                    modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = onGlowColor
                )
            }
        }
        if (apps.isEmpty()) {
            item {
                Text(
                    "No app usage yet today. Nice!",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        itemsIndexed(apps, key = { _, app -> app.packageName }) { rank, app ->
            AppCard(
                app = app,
                limitMinutes = limits[app.packageName],
                fraction = app.timeMs.toFloat() / longest,
                shareOfDay = if (total > 0) (app.timeMs * 100 / total).toInt() else 0,
                // Top 3 apps get the full gradient, the rest a quieter violet
                highlight = rank < 3,
                onClick = { editing = app }
            )
        }
    }
}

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
            color = onGlowColor
        )
        Text(
            greeting,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.ExtraBold
        )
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

/**
 * Today's total as one big number, right on the glowing background. Below it: where you stand
 * against your daily limit, or without one, against your usual use at this time of day.
 */
@Composable
private fun TodayHero(total: Long, entrance: () -> Float, usualByNowMs: Long?, dailyLimit: Int?, onEditLimit: () -> Unit) {
    val comparison = usualByNowMs?.let { UsualComparison(total, it) }
    val limit = dailyLimit?.let { DailyLimitStatus(total, it) }
    val primary = MaterialTheme.colorScheme.primary
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 28.dp, bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            formatDuration((total * entrance()).toLong()),
            style = MaterialTheme.typography.displayLarge.copy(
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.05).em,
                lineHeight = 1.05.em
            ),
            maxLines = 1,
            // As big as fits, up to 88sp: "12h 45m" or a large system font needs more room
            autoSize = TextAutoSize.StepBased(minFontSize = 40.sp, maxFontSize = 88.sp)
        )
        Text("screen time today", style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(18.dp))
        if (limit != null) {
            Pill(limit.arrow, limit.text, if (limit.reached || limit.near) StatusColors.over else primary)
            Spacer(Modifier.height(14.dp))
            GradientBar(
                fraction = limit.fraction,
                modifier = Modifier.fillMaxWidth(0.7f),
                brush = SolidColor(if (limit.reached) StatusColors.over else primary)
            )
            Spacer(Modifier.height(12.dp))
        } else if (comparison != null) {
            Pill(
                comparison.arrow, comparison.text,
                if (comparison.above) StatusColors.over else if (comparison.below) StatusColors.good else primary
            )
            Spacer(Modifier.height(8.dp))
        }
        Text(
            when {
                comparison == null -> "After a few days, Kairos compares today with your usual use."
                limit != null -> "${comparison.arrow} ${comparison.text}"
                else -> "Compared with this time of day in the last week"
            },
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(14.dp))
        OutlinedButton(
            onClick = onEditLimit,
            border = glassBorder,
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = glassColor,
                contentColor = MaterialTheme.colorScheme.onSurface
            )
        ) {
            Text(if (limit == null) "Set a daily limit" else "Change daily limit", fontWeight = FontWeight.Bold)
        }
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
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(12.dp))
        Text(
            "Kairos needs Usage Access to see how long you use each app. " +
                "Everything stays on your phone.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(32.dp))
        Button(
            onClick = onGrant,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            shape = RoundedCornerShape(50)
        ) {
            Text("Grant access", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
    }
}

/**
 * One app: icon, name, time, a bar, and opens / share of today.
 * With a daily limit, the bar fills towards the limit and the card shows the time left.
 */
@Composable
private fun AppCard(
    app: AppUsage,
    limitMinutes: Int?,
    fraction: Float,
    shareOfDay: Int,
    highlight: Boolean,
    onClick: () -> Unit
) {
    val limitStatus = limitMinutes?.let { LimitStatus(app.timeMs, it) }
    val showStatus = limitStatus != null && (limitStatus.near || limitStatus.reached)
    KairosCard(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .clickable(onClick = onClick)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val icon = app.icon
            if (icon != null) {
                Image(
                    bitmap = icon.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
            } else {
                Spacer(Modifier.size(44.dp))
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
                    Text(
                        formatDuration(app.timeMs),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                    if (limitMinutes != null) {
                        Text(
                            " of ${formatLimit(limitMinutes)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                GradientBar(
                    fraction = if (limitMinutes != null) app.timeMs / (limitMinutes * 60_000f)
                    else fraction,
                    height = 6.dp,
                    brush = when {
                        limitStatus?.reached == true -> SolidColor(StatusColors.over)
                        highlight -> Brush.horizontalGradient(listOf(Violet, Coral))
                        else -> SolidColor(Violet.copy(alpha = 0.55f))
                    }
                )
                Spacer(Modifier.height(6.dp))
                val opensText = if (app.opens == 1) "1 open" else "${app.opens} opens"
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Category: a small dot in its color plus its name
                    Box(
                        Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(app.category.color)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        // Near or over a limit, that message (on the right) replaces the share of today
                        if (showStatus) "${app.category.label} · $opensText"
                        else "${app.category.label} · $opensText · $shareOfDay% of today",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (limitStatus != null && showStatus) {
                        Spacer(Modifier.width(8.dp))
                        if (limitStatus.reached) {
                            Text(
                                "↑ ",
                                color = StatusColors.over,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Text(
                            limitStatus.text,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
