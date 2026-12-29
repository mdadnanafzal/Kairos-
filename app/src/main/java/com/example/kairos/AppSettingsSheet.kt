package com.example.kairos

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Bottom panel for one app: its daily limit and its category.
 * Picking the automatic category removes the user's choice (so Kairos keeps following
 * its own rules for that app). A null limit means "no limit".
 */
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
    KairosSheet(
        title = app.appName,
        onDismiss = onDismiss,
        icon = app.icon?.let {
            {
                Image(
                    it.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier.size(48.dp).clip(InnerShape),
                    colorFilter = blackAndWhite
                )
            }
        }
    ) {
        KairosCard {
            TileTitle("Today")
            DotNumber(formatDuration(app.timeMs), 56.sp)
            Text(
                listOfNotNull(
                    if (app.opens == 1) "1 open" else "${app.opens} opens",
                    if (dayTotalMs > 0) "${app.timeMs * 100 / dayTotalMs}% of your day" else null
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium
            )
        }
        SectionTitle("Daily limit")
        LimitPicker(limitMinutes, onPickLimit)
        SectionTitle("Category")
        Panel {
            val tick = rememberTick()
            Category.entries.forEachIndexed { i, cat ->
                if (i > 0) RowDivider()
                CategoryRow(cat.label, selected = cat == app.category, automatic = cat == automatic) {
                    tick()
                    onPickCategory(if (cat == automatic) null else cat)
                }
            }
        }
    }
}

@Composable
private fun CategoryRow(label: String, selected: Boolean, automatic: Boolean, onPick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .pressable(onPick)
            .heightIn(min = 52.dp)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
        if (automatic) {
            Text("Automatic", style = MaterialTheme.typography.labelMedium, color = quietColor)
            Spacer(Modifier.width(8.dp))
        }
        if (selected) {
            Icon(
                painterResource(R.drawable.ic_check),
                contentDescription = "Selected",
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

private val limitPresets = listOf(30, 60, 120) // minutes

/** Tiles for the usual limits, plus "Custom" which opens hour and minute steppers. */
@Composable
fun LimitPicker(
    current: Int?,
    onPick: (Int?) -> Unit,
    presets: List<Int> = limitPresets,
    customStart: Int = 45 // where "Custom" begins if there's no limit yet
) {
    val isCustom = current != null && current !in presets
    var showCustom by remember { mutableStateOf(isCustom) }

    val choices = listOf(Choice("No limit", current == null && !showCustom) {
        showCustom = false
        onPick(null)
    }) + presets.map { minutes ->
        Choice(formatLimit(minutes), current == minutes && !showCustom) {
            showCustom = false // some panels stay open after a choice
            onPick(minutes)
        }
    } + Choice("Custom", showCustom) { showCustom = true }
    ChoiceTiles(choices, perRow = 3)

    if (showCustom) {
        var hours by remember { mutableIntStateOf((current ?: customStart) / 60) }
        var minutes by remember { mutableIntStateOf((current ?: customStart) % 60) }
        val total = hours * 60 + minutes
        KairosCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Stepper("hours", hours, step = 1, max = 23) { hours = it }
                Stepper("minutes", minutes, step = 5, max = 55) { minutes = it }
            }
            Spacer(Modifier.height(20.dp))
            KairosButton(
                if (total > 0) "Set limit to ${formatLimit(total)}" else "Choose a time",
                onClick = { onPick(total) },
                enabled = total > 0 // a limit of 0 minutes makes no sense
            )
        }
    }
}

/** One of a few options, of which one is chosen. */
class Choice(val label: String, val selected: Boolean, val onPick: () -> Unit)

/** The options as small tiles of the same size; the chosen one is orange. */
@Composable
fun ChoiceTiles(choices: List<Choice>, perRow: Int) {
    val tick = rememberTick()
    val colors = MaterialTheme.colorScheme
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        choices.chunked(perRow).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { choice ->
                    Surface(
                        selected = choice.selected,
                        onClick = { tick(); choice.onPick() },
                        modifier = Modifier.weight(1f).semantics { role = Role.RadioButton },
                        shape = InnerShape,
                        color = if (choice.selected) colors.primary else colors.surfaceContainer,
                        contentColor = if (choice.selected) colors.onPrimary else colors.onSurface,
                        shadowElevation = 3.dp
                    ) {
                        Box(Modifier.matte().heightIn(min = 52.dp).padding(4.dp), contentAlignment = Alignment.Center) {
                            Text(
                                choice.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}

/** A big number with - and + buttons below it, kept between 0 and [max]. */
@Composable
private fun Stepper(label: String, value: Int, step: Int, max: Int, onChange: (Int) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        DotNumber("$value", 56.sp)
        Text(label, style = MaterialTheme.typography.bodySmall, color = quietColor)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // The descriptions are read aloud by TalkBack, Android's screen reader
            StepButton(R.drawable.ic_minus, "Fewer $label", enabled = value - step >= 0) { onChange(value - step) }
            StepButton(R.drawable.ic_plus, "More $label", enabled = value + step <= max) { onChange(value + step) }
        }
    }
}

@Composable
private fun StepButton(icon: Int, description: String, enabled: Boolean, onClick: () -> Unit) {
    val tick = rememberTick()
    FilledTonalIconButton(
        onClick = { tick(); onClick() },
        enabled = enabled,
        modifier = Modifier.size(52.dp).semantics { contentDescription = description },
        shape = InnerShape
    ) { Icon(painterResource(icon), contentDescription = null, Modifier.size(20.dp)) }
}
