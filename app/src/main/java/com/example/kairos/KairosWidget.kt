package com.example.kairos

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.text.format.DateFormat
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.example.kairos.ui.theme.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import java.util.Date

/** What the widget shows. */
data class WidgetData(
    val hasAccess: Boolean = true,
    val totalMs: Long = 0L,
    val usualByNowMs: Long? = null, // usual use at this time of day, null = not known yet
    val dailyLimit: Int? = null, // for all apps together, in minutes; null = not set
    val topApps: List<AppUsage> = emptyList(), // the 3 most used today
    val limits: Map<String, Int> = emptyMap(), // packageName -> daily limit in minutes
    val updatedAt: Long = 0L,
    val refreshing: Boolean = false
)

/**
 * The home screen widget. It's written with Glance, which looks like Compose, but Android
 * draws it inside the home screen app, so only simple shapes and the phone's font work.
 */
class KairosWidget : GlanceAppWidget() {

    // We draw one version for each of these sizes; Android shows the best one that fits
    override val sizeMode = SizeMode.Responsive(setOf(SMALL, MEDIUM, WIDE, SLIM, TALL, LARGE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val widgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        WidgetSettings.load(context, widgetId)
        loadData(context)
        provideContent {
            // Redraws by itself whenever the numbers or the opacity change
            val current by data.collectAsState()
            val opacities by WidgetSettings.opacities.collectAsState()
            WidgetContent(current, opacities[widgetId] ?: 100)
        }
    }

    companion object {
        // One row high: about 100dp on a Galaxy S25 Ultra
        val SMALL = DpSize(110.dp, 80.dp)  // only the total
        val MEDIUM = DpSize(265.dp, 80.dp) // top apps next to the total, icons and times only
        val WIDE = DpSize(300.dp, 80.dp)   // the same, with app names

        // Two rows or more
        val SLIM = DpSize(110.dp, 170.dp)  // top apps below the total, icons and times only
        val TALL = DpSize(180.dp, 170.dp)  // the same, with app names
        val LARGE = DpSize(300.dp, 170.dp) // like TALL; without it Android would pick WIDE

        private val data = MutableStateFlow(WidgetData())

        /** True if there's no Kairos widget yet and the home screen lets apps offer one. */
        fun canOffer(context: Context): Boolean {
            val manager = AppWidgetManager.getInstance(context)
            val receiver = ComponentName(context, KairosWidgetReceiver::class.java)
            return manager.isRequestPinAppWidgetSupported && manager.getAppWidgetIds(receiver).isEmpty()
        }

        /** Android shows its own "Add to home screen" question; the user decides there. */
        fun offer(context: Context) {
            AppWidgetManager.getInstance(context)
                .requestPinAppWidget(ComponentName(context, KairosWidgetReceiver::class.java), null, null)
        }

        /** Works out today's numbers again and redraws. Does nothing if no widget is placed. */
        suspend fun refresh(context: Context) {
            try {
                val placed = GlanceAppWidgetManager(context).getGlanceIds(KairosWidget::class.java)
                if (placed.isEmpty()) return
                loadData(context)
                KairosWidget().updateAll(context)
                Log.d("Kairos", "widget: refreshed")
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.w("Kairos", "widget: refresh failed", e)
            }
        }

        /** The refresh button. Says "Refreshing…" briefly, so you can see that the tap worked. */
        suspend fun refreshFromButton(context: Context) {
            data.value = data.value.copy(refreshing = true)
            try {
                KairosWidget().updateAll(context)
                delay(800)
                refresh(context)
            } finally { // also if something failed, or it would say "Refreshing…" forever
                data.value = data.value.copy(refreshing = false)
            }
            KairosWidget().updateAll(context)
        }

        private suspend fun loadData(context: Context) = withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val fresh = if (!UsageRepository.hasUsageAccess(context)) {
                WidgetData(hasAccess = false, updatedAt = now)
            } else {
                val dao = UsageDatabase.get(context).usageDao()
                val usage = UsageRepository.calculateUsage(context, UsageRepository.startOfToday(), now)
                WidgetData(
                    totalMs = usage.values.sumOf { it.timeMs },
                    usualByNowMs = UsualPace.byNow(context),
                    dailyLimit = DailyLimit.get(context),
                    topApps = usage.entries.sortedByDescending { it.value.timeMs }.take(3)
                        .map { (pkg, numbers) -> UsageRepository.withNameAndIcon(context, pkg, numbers) },
                    limits = dao.getLimits().associate { it.packageName to it.minutes },
                    updatedAt = now
                )
            }
            // Keep "Refreshing…" on: only refreshFromButton() decides when it ends
            data.value = fresh.copy(refreshing = data.value.refreshing)
        }
    }
}

/** Android talks to the widget through this (see the manifest). */
class KairosWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = KairosWidget()

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        WidgetSettings.forget(context, appWidgetIds)
    }
}

/** Runs when the refresh button is tapped. */
class RefreshAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        KairosWidget.refreshFromButton(context)
    }
}

/**
 * The widget's colors, the same ones as in the app. Normally they follow the phone's light or
 * dark mode. When the background is nearly see-through, they follow the wallpaper instead, and
 * everything is plain light or dark: soft gray, green or red would be hard to read there.
 */
class WidgetColors(context: Context, opacity: Int) {
    private val seeThrough = WidgetSettings.isSeeThrough(opacity)
    private val dark = seeThrough && WidgetSettings.needsLightText(context)

    private fun pick(day: Color, night: Color): ColorProvider {
        if (!seeThrough) return ColorProvider(day, night)
        val fixed = if (dark) night else day
        return ColorProvider(fixed, fixed)
    }

    private val alpha = opacity / 100f
    val background = pick(DaySurface.copy(alpha = alpha), NightSurface.copy(alpha = alpha))
    val track = pick(DaySurfaceHigh, NightSurfaceHigh)
    val accent = pick(VioletDeep, Violet)
    val text = pick(DayText, NightText)
    val muted = if (seeThrough) text else pick(DayTextMuted, NightTextMuted)
    val refresh = if (seeThrough) text else accent
    val good = if (seeThrough) text else pick(StatusColors.GoodLight, StatusColors.GoodDark)
    val over = if (seeThrough) text else pick(StatusColors.OverLight, StatusColors.OverDark)
}

@Composable
fun WidgetContent(data: WidgetData, opacity: Int) {
    val colors = WidgetColors(LocalContext.current, opacity)
    val size = LocalSize.current // one of the sizes listed in KairosWidget
    val modifier = GlanceModifier
        .fillMaxSize()
        .appWidgetBackground()
        .background(colors.background)
        .cornerRadius(24.dp)
        .clickable(actionStartActivity<MainActivity>())
        .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 10.dp)
    when {
        data.topApps.isEmpty() || size == KairosWidget.SMALL ->
            Column(modifier) { Summary(data, colors) }
        size == KairosWidget.WIDE || size == KairosWidget.MEDIUM ->
            Row(modifier) {
                Column(GlanceModifier.width(130.dp)) { Summary(data, colors) }
                Spacer(GlanceModifier.width(8.dp))
                TopApps(data, colors, showNames = size == KairosWidget.WIDE, GlanceModifier.defaultWeight().fillMaxHeight().padding(end = 10.dp))
            }
        else ->
            Column(modifier) {
                Summary(data, colors)
                Spacer(GlanceModifier.height(6.dp))
                TopApps(data, colors, showNames = size != KairosWidget.SLIM, GlanceModifier.fillMaxWidth().defaultWeight().padding(end = 10.dp))
            }
    }
}

/** Today's total with the refresh button, and how it compares with your usual use. */
@Composable
private fun Summary(data: WidgetData, colors: WidgetColors) {
    val time = DateFormat.getTimeFormat(LocalContext.current).format(Date(data.updatedAt))
    Row(GlanceModifier.fillMaxWidth()) {
        Column(GlanceModifier.defaultWeight().padding(top = 4.dp)) {
            Text(
                when {
                    data.refreshing -> "Refreshing…"
                    data.updatedAt == 0L -> "Kairos"
                    else -> "Today, $time"
                },
                style = TextStyle(color = colors.muted, fontSize = 12.sp),
                maxLines = 1
            )
            if (data.hasAccess) Text(
                formatDuration(data.totalMs),
                style = TextStyle(color = colors.text, fontSize = 26.sp, fontWeight = FontWeight.Bold),
                maxLines = 1
            )
        }
        // Bigger than the icon, so it's easy to hit
        Box(
            GlanceModifier.size(44.dp).cornerRadius(22.dp)
                .clickable(actionRunCallback<RefreshAction>()),
            contentAlignment = Alignment.Center
        ) {
            Image(
                ImageProvider(R.drawable.ic_refresh),
                contentDescription = "Refresh",
                modifier = GlanceModifier.size(20.dp),
                colorFilter = ColorFilter.tint(colors.refresh)
            )
        }
    }
    if (!data.hasAccess) {
        Text(
            "Tap to finish setting up Kairos",
            style = TextStyle(color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        )
        return
    }
    Column(GlanceModifier.fillMaxWidth().padding(end = 10.dp)) {
        // The daily limit if there is one, otherwise the comparison with the usual use
        if (data.dailyLimit != null) {
            val limit = DailyLimitStatus(data.totalMs, data.dailyLimit)
            BarAndText(
                limit.fraction, if (limit.reached) colors.over else colors.accent,
                limit.shortText, if (limit.reached || limit.near) colors.over else colors.muted,
                colors
            )
        } else if (data.usualByNowMs != null) {
            val usual = UsualComparison(data.totalMs, data.usualByNowMs)
            BarAndText(
                usual.fraction, if (usual.above) colors.over else colors.accent,
                usual.shortText,
                if (usual.above) colors.over else if (usual.below) colors.good else colors.muted,
                colors
            )
        }
    }
}

/** The most used apps, spread evenly over the height there is. */
@Composable
private fun TopApps(
    data: WidgetData, colors: WidgetColors, showNames: Boolean, modifier: GlanceModifier
) {
    Column(modifier) {
        data.topApps.forEach { app ->
            Row(
                GlanceModifier.fillMaxWidth().defaultWeight(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                app.icon?.let {
                    Image(
                        ImageProvider(it),
                        // Read aloud by TalkBack when the name isn't shown
                        contentDescription = if (showNames) null else app.appName,
                        modifier = GlanceModifier.size(22.dp).cornerRadius(6.dp)
                    )
                    Spacer(GlanceModifier.width(8.dp))
                }
                if (showNames) {
                    Text(
                        app.appName,
                        modifier = GlanceModifier.defaultWeight(),
                        style = TextStyle(color = colors.text, fontSize = 13.sp),
                        maxLines = 1
                    )
                    Spacer(GlanceModifier.width(6.dp))
                }
                AppTime(app.timeMs, data.limits[app.packageName], colors)
            }
        }
    }
}

/** "38m", or "38m of 1h" with a limit. Red with an arrow once the limit is reached. */
@Composable
private fun AppTime(timeMs: Long, limitMinutes: Int?, colors: WidgetColors) {
    val reached = limitMinutes != null && LimitStatus(timeMs, limitMinutes).reached
    val time = formatDuration(timeMs)
    Text(
        when {
            limitMinutes == null -> time
            reached -> "↑ $time of ${formatLimit(limitMinutes)}"
            else -> "$time of ${formatLimit(limitMinutes)}"
        },
        style = TextStyle(
            color = if (reached) colors.over else colors.muted,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        ),
        maxLines = 1
    )
}

/** A bar with a short line of text below it. */
@Composable
private fun BarAndText(
    fraction: Float, barColor: ColorProvider, text: String, textColor: ColorProvider, colors: WidgetColors
) {
    Spacer(GlanceModifier.height(6.dp))
    LinearProgressIndicator(
        progress = fraction,
        modifier = GlanceModifier.fillMaxWidth().height(6.dp),
        color = barColor,
        backgroundColor = colors.track
    )
    Spacer(GlanceModifier.height(6.dp))
    Text(
        text,
        style = TextStyle(color = textColor, fontSize = 12.sp, fontWeight = FontWeight.Medium),
        maxLines = 1
    )
}
