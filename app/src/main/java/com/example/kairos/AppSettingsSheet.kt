package com.example.kairos

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/**
 * Bottom panel for one app: its daily limit and its category.
 * Picking the automatic category removes the user's choice (so Kairos keeps following
 * its own rules for that app). A null limit means "no limit".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSettingsSheet(
    app: AppUsage,
    limitMinutes: Int?,
    onPickLimit: (Int?) -> Unit,
    onPickCategory: (Category?) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val automatic = remember(app.packageName) {
        Categories.automaticCategoryFor(context, app.packageName)
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        // Open fully at once, so the categories below the limit are not cut off
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                app.icon?.let {
                    Image(
                        it.asImageBitmap(),
                        contentDescription = null,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                    Spacer(Modifier.width(14.dp))
                }
                Column {
                    Text(
                        app.appName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        "${formatDuration(app.timeMs)} today",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            SectionTitle("Daily limit")
            LimitPicker(limitMinutes, onPickLimit)
            Spacer(Modifier.height(12.dp))
            SectionTitle("Category")
            Category.entries.forEach { cat ->
                val isSel = cat == app.category
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            if (isSel) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                            else Color.Transparent
                        )
                        .clickable { onPickCategory(if (cat == automatic) null else cat) }
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(cat.color)
                    )
                    Spacer(Modifier.width(14.dp))
                    Text(
                        cat.label,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (isSel) FontWeight.ExtraBold else FontWeight.Medium
                    )
                    if (cat == automatic) {
                        Text(
                            "Automatic",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    if (isSel) {
                        Text(
                            "✓",
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }
    }
}

private val limitPresets = listOf(30, 60, 120) // minutes

/** Buttons for the usual limits, plus "Custom" which opens hour and minute steppers. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LimitPicker(
    current: Int?,
    onPick: (Int?) -> Unit,
    presets: List<Int> = limitPresets,
    customStart: Int = 45 // where "Custom" begins if there's no limit yet
) {
    val isCustom = current != null && current !in presets
    var showCustom by remember { mutableStateOf(isCustom) }

    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        LimitChip("No limit", selected = current == null && !showCustom) { onPick(null) }
        presets.forEach { minutes ->
            LimitChip(formatLimit(minutes), selected = current == minutes && !showCustom) {
                onPick(minutes)
            }
        }
        LimitChip("Custom", selected = showCustom) { showCustom = true }
    }

    if (showCustom) {
        var hours by remember { mutableIntStateOf((current ?: customStart) / 60) }
        var minutes by remember { mutableIntStateOf((current ?: customStart) % 60) }
        val total = hours * 60 + minutes
        Row(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            Stepper("hours", hours, step = 1, max = 23) { hours = it }
            Stepper("minutes", minutes, step = 5, max = 55) { minutes = it }
        }
        Button(
            onClick = { onPick(total) },
            enabled = total > 0, // a limit of 0 minutes makes no sense
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                if (total > 0) "Set limit to ${formatLimit(total)}" else "Choose a time",
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun LimitChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, fontWeight = FontWeight.SemiBold) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
            selectedLabelColor = MaterialTheme.colorScheme.onSurface
        )
    )
}

/** A number with - and + buttons, kept between 0 and [max]. */
@Composable
private fun Stepper(label: String, value: Int, step: Int, max: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        // The descriptions are read aloud by TalkBack, Android's screen reader
        FilledTonalIconButton(
            onClick = { onChange(value - step) },
            enabled = value - step >= 0,
            modifier = Modifier.semantics { contentDescription = "Fewer $label" }
        ) { Text("−", style = MaterialTheme.typography.titleLarge) }
        Column(Modifier.width(60.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "$value",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        FilledTonalIconButton(
            onClick = { onChange(value + step) },
            enabled = value + step <= max,
            modifier = Modifier.semantics { contentDescription = "More $label" }
        ) { Text("+", style = MaterialTheme.typography.titleLarge) }
    }
}
