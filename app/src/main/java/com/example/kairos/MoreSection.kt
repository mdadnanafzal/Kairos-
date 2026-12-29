package com.example.kairos

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The tile for social media: your break reminder. A tap opens its settings. */
@Composable
fun SocialTile(
    breakMinutes: Int?, // null = no break reminders
    socialLimit: Int?, // for all social apps together, in minutes; null = not set
    canNotify: Boolean, // false = Android doesn't show these notifications
    onSetBreak: (Int?) -> Unit,
    onSetLimit: (Int?) -> Unit,
    onOpenNotificationSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    var editing by remember { mutableStateOf(false) }
    if (editing) {
        SocialSheet(
            breakMinutes, socialLimit, canNotify, onSetBreak, onSetLimit, onOpenNotificationSettings,
            onDismiss = { editing = false }
        )
    }
    Panel(modifier) {
        Column(Modifier.fillMaxSize().pressable { editing = true }.padding(18.dp)) {
            TileTitle("Social media")
            Spacer(Modifier.height(10.dp))
            DotNumber(breakMinutes?.let { formatLimit(it) } ?: "–", 44.sp)
            Text(
                if (breakMinutes == null) "no break reminder" else "break reminder",
                style = MaterialTheme.typography.bodyMedium
            )
            if (socialLimit != null) {
                Text(
                    "limit ${formatLimit(socialLimit)} a day",
                    style = MaterialTheme.typography.bodySmall,
                    color = quietColor
                )
            }
        }
    }
}

/** The end of the Today page: offers the home screen widget while there's none. */
@Composable
fun WidgetOffer(onAddWidget: () -> Unit) {
    Panel { MoreRow("Home screen widget", "Today's screen time at a glance", "Add", onAddWidget) }
}

/** One setting: its name and a short line on the left, what a tap does on the right. */
@Composable
private fun MoreRow(title: String, detail: String, action: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .pressable(onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            action,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
        )
    }
}

private val breakChoices = listOf(15, 20, 30, 45) // minutes

/** Bottom panel for social apps. It stays open after a choice, because there are two of them. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun SocialSheet(
    breakMinutes: Int?,
    limitMinutes: Int?,
    canNotify: Boolean,
    onSetBreak: (Int?) -> Unit,
    onSetLimit: (Int?) -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onDismiss: () -> Unit
) {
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
            Text("Social media", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Muted("For all apps in the Social category together. Tap an app on Today to change its category.", start = 0.dp)
            if (!canNotify && (breakMinutes != null || limitMinutes != null)) {
                Spacer(Modifier.height(12.dp))
                Text(
                    "Notifications are off, so Kairos can't tell you about either of these.",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(8.dp))
                QuietButton("Open notification settings", onOpenNotificationSettings)
            }
            SectionTitle("Break reminder")
            Muted("After this long without a real break of 5 minutes")
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LimitChip("Off", selected = breakMinutes == null) { onSetBreak(null) }
                breakChoices.forEach { minutes ->
                    LimitChip(formatLimit(minutes), selected = breakMinutes == minutes) { onSetBreak(minutes) }
                }
            }
            SectionTitle("Daily limit")
            Muted("Kairos tells you once when you reach it. It doesn't block anything.")
            Spacer(Modifier.height(8.dp))
            LimitPicker(limitMinutes, onSetLimit)
        }
    }
}

@Composable
private fun Muted(text: String, start: Dp = 4.dp) {
    Text(
        text,
        modifier = Modifier.padding(start = start),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}
