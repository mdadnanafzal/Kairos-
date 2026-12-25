package com.example.kairos

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Helps the user turn on the limit watcher (LimitWatcherService). */
object WatcherGuide {
    private val snooze = TipSnooze("watcher_guide")

    /**
     * Reads Android's saved list of services the user turned on, like "app1/Service:app2/Service".
     * (AccessibilityManager only lists the ones running this instant, which can be wrong briefly.)
     */
    fun isWatcherOn(context: Context): Boolean =
        Settings.Secure.getString(
            context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ).orEmpty().split(":").any {
            ComponentName.unflattenFromString(it)?.packageName == context.packageName
        }

    // Remembers whether the watcher was ever on, so we can tell "never turned on" apart
    // from "turned off again" (by the user, by Android or by an update).
    private fun prefs(context: Context) =
        context.getSharedPreferences("watcher_state", Context.MODE_PRIVATE)

    fun wasOn(context: Context): Boolean = prefs(context).getBoolean("was_on", false)

    /** Call this now and then: if the watcher is on, it's remembered for later. */
    fun noteState(context: Context) {
        if (!isWatcherOn(context)) return
        prefs(context).edit().putBoolean("was_on", true).putBoolean("told_off", false).apply()
        snooze.clear(context) // an old "Not now" shouldn't hide the notice if it's turned off later
    }

    /** True once each time the watcher is turned off, so we notify only once. */
    fun shouldTellItsOff(context: Context): Boolean =
        !isWatcherOn(context) && wasOn(context) && !prefs(context).getBoolean("told_off", false)

    fun rememberToldItsOff(context: Context) {
        prefs(context).edit().putBoolean("told_off", true).apply()
    }

    fun shouldShow(context: Context): Boolean = !isWatcherOn(context) && !snooze.isActive(context)

    fun snooze(context: Context) = snooze.start(context)

    fun openSettings(context: Context) {
        openSettingsPage(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }
}

/**
 * Opens a page of Android's Settings as a separate app. Without these flags it would open
 * "inside" Kairos, and tapping the Kairos icon would show Settings instead of Kairos.
 */
fun openSettingsPage(context: Context, page: Intent) {
    context.startActivity(
        page.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    )
}

/**
 * Explains why Kairos wants the Accessibility permission BEFORE sending the user to
 * Settings. Google Play requires this: say what is used, why, and let the user refuse.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WatcherGuideSheet(onAgree: () -> Unit, onNotNow: () -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp)
        ) {
            Text(
                "Block apps when time is up",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold
            )
            Spacer(Modifier.height(8.dp))
            Paragraph(
                "Kairos uses Android's Accessibility permission to see which app is open. When " +
                    "you reach a daily limit you set, it covers that app with a \"Time's up\" screen. " +
                    "It also warns you about your daily limit, reminds you to take a break after " +
                    "20 minutes of social apps, " +
                    "and keeps the Kairos widget up to date."
            )
            Paragraph(
                "It only gets the name of the app. It can't read your screen or what you type, " +
                    "and nothing leaves your phone. You can turn it off at any time."
            )
            Paragraph(
                "Android will show a general warning about \"full control\". It's the same for " +
                    "every app with this permission, even though Kairos uses only a small part of it."
            )
            Spacer(Modifier.height(8.dp))
            GuideStep(1, "Tap \"Agree and open settings\"")
            GuideStep(2, "Tap \"Installed apps\" (on some phones \"Downloaded apps\"), then \"Kairos\"")
            GuideStep(3, "Turn it on and allow it")
            Spacer(Modifier.height(12.dp))
            Button(onClick = onAgree, modifier = Modifier.fillMaxWidth()) {
                Text("Agree and open settings", fontWeight = FontWeight.Bold)
            }
            TextButton(onClick = onNotNow, modifier = Modifier.fillMaxWidth()) { Text("Not now") }
        }
    }
}

@Composable
private fun Paragraph(text: String) {
    Text(
        text,
        modifier = Modifier.padding(bottom = 8.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}
