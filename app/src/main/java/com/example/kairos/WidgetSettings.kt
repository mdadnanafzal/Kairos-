package com.example.kairos

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.lifecycleScope
import com.example.kairos.ui.theme.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** How solid each widget's background is, in percent: 100 = solid, 0 = only the wallpaper. */
object WidgetSettings {
    /** Widget id -> opacity. Widgets on screen redraw by themselves when this changes. */
    val opacities = MutableStateFlow<Map<Int, Int>>(emptyMap())

    private fun prefs(context: Context) =
        context.getSharedPreferences("widget_settings", Context.MODE_PRIVATE)

    fun load(context: Context, widgetId: Int): Int {
        val saved = prefs(context).getInt("opacity_$widgetId", 100)
        opacities.update { it + (widgetId to saved) }
        return saved
    }

    fun save(context: Context, widgetId: Int, opacity: Int) {
        prefs(context).edit().putInt("opacity_$widgetId", opacity).apply()
        opacities.update { it + (widgetId to opacity) }
    }

    /** Below this the wallpaper shows through so much that it decides what's readable. */
    fun isSeeThrough(opacity: Int) = opacity < 60

    /** True on a dark wallpaper. Android 12+ can tell; on older phones we assume dark. */
    fun needsLightText(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val colors = WallpaperManager.getInstance(context)
            .getWallpaperColors(WallpaperManager.FLAG_SYSTEM) ?: return true
        return colors.colorHints and WallpaperColors.HINT_SUPPORTS_DARK_TEXT == 0
    }

    /** The widget was removed from the home screen. */
    fun forget(context: Context, widgetIds: IntArray) {
        val edit = prefs(context).edit()
        widgetIds.forEach { edit.remove("opacity_$it") }
        edit.apply()
    }
}

/**
 * The page behind "press and hold the widget -> Settings". Android opens it and says which
 * widget it's for. Its theme shows the wallpaper, so the preview looks like the real thing.
 */
class WidgetSettingsActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val widgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID
        )
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        // Older phones open this page while adding the widget, and would drop the widget
        // if we didn't answer OK. Going back just keeps the current look.
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))

        val saved = WidgetSettings.load(this, widgetId)
        enableEdgeToEdge()
        setContent {
            KairosTheme {
                WidgetSettingsScreen(saved, onCancel = ::finish, onSave = { save(widgetId, it) })
            }
        }
    }

    private fun save(widgetId: Int, opacity: Int) {
        WidgetSettings.save(this, widgetId, opacity)
        lifecycleScope.launch {
            try {
                KairosWidget().updateAll(applicationContext)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.w("Kairos", "widget: redraw failed", e)
            }
            finish()
        }
    }
}

@Composable
private fun WidgetSettingsScreen(saved: Int, onCancel: () -> Unit, onSave: (Int) -> Unit) {
    var opacity by rememberSaveable { mutableIntStateOf(saved) }
    Column(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(20.dp)
    ) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            // Same rule as WidgetColors: a see-through widget follows the wallpaper
            val context = LocalContext.current
            val lightText = remember { WidgetSettings.needsLightText(context) }
            Preview(opacity, dark = if (WidgetSettings.isSeeThrough(opacity)) lightText else isSystemInDarkTheme())
        }
        Column(
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(24.dp))
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
        ) {
            Row {
                Text(
                    "Background opacity",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "$opacity%",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Slider(
                value = opacity.toFloat(),
                onValueChange = { opacity = (it / 5).roundToInt() * 5 }, // steps of 5%
                valueRange = 0f..100f,
                modifier = Modifier.semantics { contentDescription = "Background opacity" }
            )
            Row(Modifier.align(Alignment.End)) {
                TextButton(onClick = onCancel) { Text("Cancel") }
                Spacer(Modifier.width(8.dp))
                Button(onClick = { onSave(opacity) }) { Text("Save", fontWeight = FontWeight.Bold) }
            }
        }
    }
}

/** A drawing of the widget with example numbers, in the same colors as the real one. */
@Composable
private fun Preview(opacity: Int, dark: Boolean) {
    val text = if (dark) NightText else DayText
    val muted = if (WidgetSettings.isSeeThrough(opacity)) text else if (dark) NightTextMuted else DayTextMuted
    Column(
        Modifier
            .fillMaxWidth()
            .background((if (dark) NightSurface else DaySurface).copy(alpha = opacity / 100f), RoundedCornerShape(24.dp))
            .padding(16.dp)
    ) {
        Text("Today", color = muted, fontSize = 12.sp)
        Text("2h 10m", color = text, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { 0.65f },
            modifier = Modifier.fillMaxWidth().height(6.dp),
            color = if (dark) Violet else VioletDeep,
            trackColor = if (dark) NightSurfaceHigh else DaySurfaceHigh,
            gapSize = 0.dp,
            drawStopIndicator = {}
        )
        Spacer(Modifier.height(6.dp))
        Text("↓ 25m below usual", color = muted, fontSize = 12.sp)
    }
}
