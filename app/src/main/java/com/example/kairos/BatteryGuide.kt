package com.example.kairos

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * To save battery, phones (Samsung especially) delay or stop background work, which makes
 * limit warnings late. Setting Kairos' battery use to "Unrestricted" prevents that.
 */
object BatteryGuide {
    private val snooze = TipSnooze("battery_guide")

    /** True if Android may hold back our background work and the user didn't just say "Not now". */
    fun shouldShow(context: Context): Boolean {
        val power = context.getSystemService(PowerManager::class.java)
        return !power.isIgnoringBatteryOptimizations(context.packageName) && !snooze.isActive(context)
    }

    /** "Not now": hide the tip for a week. */
    fun snooze(context: Context) = snooze.start(context)

    /**
     * Opens Android's "App info" page for Kairos. There is also a one-tap system pop-up,
     * but Google Play only allows it for certain kinds of apps, so we show the steps instead.
     */
    fun openAppInfo(context: Context) {
        openSettingsPage(
            context,
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null)
            )
        )
    }
}

/** Bottom panel with the steps for turning off battery optimisation. */
@Composable
fun BatteryGuideSheet(onOpenSettings: () -> Unit, onDismiss: () -> Unit) {
    KairosSheet(
        "Warnings on time", onDismiss,
        subtitle = "To save battery, your phone can pause apps you're not using. Then Kairos " +
            "can't check your limits. Kairos only does a short check about every 15 minutes."
    ) {
        KairosCard {
            GuideStep(1, "Tap \"Open settings\" below")
            GuideStep(2, "Scroll down and tap \"Battery\" (on some phones \"App battery usage\")")
            GuideStep(3, "Choose \"Unrestricted\"")
            GuideStep(4, "Come back to Kairos. This tip disappears when it worked")
        }
        KairosButton("Open settings", onOpenSettings)
    }
}

/** One numbered line of a guide, on a tile. */
@Composable
fun GuideStep(number: Int, text: String) {
    Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        DotNumber("$number", 32.sp, Modifier.widthIn(min = 26.dp))
        Spacer(Modifier.width(14.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}
