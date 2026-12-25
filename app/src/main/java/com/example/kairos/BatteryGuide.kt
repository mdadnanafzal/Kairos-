package com.example.kairos

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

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
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatteryGuideSheet(onOpenSettings: () -> Unit, onDismiss: () -> Unit) {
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
                "Get warnings on time",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "To save battery, your phone can pause apps you're not using. Then Kairos " +
                    "can't check your limits. Kairos only does a short check about every 15 minutes.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(20.dp))
            GuideStep(1, "Tap \"Open settings\" below")
            GuideStep(2, "Scroll down and tap \"Battery\" (on some phones \"App battery usage\")")
            GuideStep(3, "Choose \"Unrestricted\"")
            GuideStep(4, "Come back to Kairos. This tip disappears when it worked")
            Spacer(Modifier.height(12.dp))
            Button(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) {
                Text("Open settings", fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** One numbered line of a guide. */
@Composable
fun GuideStep(number: Int, text: String) {
    Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center
        ) {
            Text("$number", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold)
        }
        Spacer(Modifier.width(14.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}
