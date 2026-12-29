package com.example.kairos

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.ui.res.painterResource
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
    dayTotalMs: Long, // all apps together, for this app's share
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
                            .size(48.dp)
                            .clip(RoundedCornerShape(13.dp))
                    )
                    Spacer(Modifier.width(14.dp))
                }
                Column {
                    Text(
                        app.appName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        listOfNotNull(
                            "${formatDuration(app.timeMs)} today",
                            if (app.opens == 1) "1 open" else "${app.opens} opens",
                            if (dayTotalMs > 0) "${app.timeMs * 100 / dayTotalMs}% of your day" else null
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            SectionTitle("Daily limit")
            Spacer(Modifier.height(8.dp))
            LimitPicker(limitMinutes, onPickLimit)
            Spacer(Modifier.height(12.dp))
            SectionTitle("Category")
            Spacer(Modifier.height(8.dp))
            val tick = rememberTick()
            Category.entries.forEach { cat ->
                val isSel = cat == app.category
                val pick = { tick(); onPickCategory(if (cat == automatic) null else cat) }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            if (isSel) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                            else Color.Transparent
                        )
                        .pressable(pick)
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(cat.color)
                    )
                    Spacer(Modifier.width(14.dp))
                    Text(
                        cat.label,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal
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
                        Icon(
                            painterResource(R.drawable.ic_check),
                            contentDescription = "Selected",
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.primary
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
        LimitChip("No limit", selected = current == null && !showCustom) {
            showCustom = false
            onPick(null)
        }
        presets.forEach { minutes ->
            LimitChip(formatLimit(minutes), selected = current == minutes && !showCustom) {
                showCustom = false // some panels stay open after a choice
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
        KairosButton(
            if (total > 0) "Set limit to ${formatLimit(total)}" else "Choose a time",
            onClick = { onPick(total) },
            enabled = total > 0 // a limit of 0 minutes makes no sense
        )
    }
}

@Composable
fun LimitChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val tick = rememberTick()
    val colors = MaterialTheme.colorScheme
    FilterChip(
        selected = selected,
        onClick = { tick(); onClick() },
        label = { Text(label, Modifier.padding(vertical = 10.dp), fontWeight = FontWeight.SemiBold) },
        shape = RoundedCornerShape(50), // round like every other button
        colors = FilterChipDefaults.filterChipColors(
            containerColor = colors.onSurface.copy(alpha = 0.06f),
            labelColor = colors.onSurface,
            selectedContainerColor = colors.primary,
            selectedLabelColor = colors.onPrimary
        ),
        border = null
    )
}

/** A number with - and + buttons, kept between 0 and [max]. */
@Composable
private fun Stepper(label: String, value: Int, step: Int, max: Int, onChange: (Int) -> Unit) {
    val tick = rememberTick()
    Row(verticalAlignment = Alignment.CenterVertically) {
        // The descriptions are read aloud by TalkBack, Android's screen reader
        FilledTonalIconButton(
            onClick = { tick(); onChange(value - step) },
            enabled = value - step >= 0,
            modifier = Modifier.semantics { contentDescription = "Fewer $label" }
        ) { Icon(painterResource(R.drawable.ic_minus), contentDescription = null, Modifier.size(20.dp)) }
        Column(Modifier.width(60.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "$value",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        FilledTonalIconButton(
            onClick = { tick(); onChange(value + step) },
            enabled = value + step <= max,
            modifier = Modifier.semantics { contentDescription = "More $label" }
        ) { Icon(painterResource(R.drawable.ic_plus), contentDescription = null, Modifier.size(20.dp)) }
    }
}
