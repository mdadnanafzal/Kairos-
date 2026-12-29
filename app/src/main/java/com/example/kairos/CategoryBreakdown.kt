package com.example.kairos

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** One line of the breakdown: a category, or the smaller ones together. */
data class CategoryShare(val label: String, val timeMs: Long)

/**
 * The biggest three categories and the rest as "Other" (which is also our name for apps without
 * a category). More than four greys are too hard to tell apart.
 */
fun topCategories(categories: List<CategoryUsage>): List<CategoryShare> {
    val top = categories.filter { it.category != Category.OTHER }.sortedByDescending { it.timeMs }.take(3)
    val rest = categories.sumOf { it.timeMs } - top.sumOf { it.timeMs }
    return top.map { CategoryShare(it.category.label, it.timeMs) } +
        listOfNotNull(CategoryShare(Category.OTHER.label, rest).takeIf { rest > 0 })
}

/** From the biggest part to "Other". */
private val shades = listOf(Color(0xFFF4F3F1), Color(0xFFBCBAB6), Color(0xFF9A9894), Color(0xFF7A7874))

/**
 * "Where your time goes": one bar of squares in shades of grey, then the same parts as a list.
 * "Show all" lists every category. The names make it readable without telling the greys apart.
 */
@Composable
fun CategoryBreakdown(categories: List<CategoryUsage>, modifier: Modifier = Modifier) {
    val total = categories.sumOf { it.timeMs }
    if (total == 0L) return
    var showAll by rememberSaveable { mutableStateOf(false) }
    val parts = topCategories(categories)
    val canShowAll = categories.count { it.category != Category.OTHER } > 3
    KairosCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TileTitle("Where your time goes", Modifier.weight(1f))
            if (canShowAll) TileLink(if (showAll) "Show less" else "Show all") { showAll = !showAll }
        }
        Spacer(Modifier.height(16.dp))
        val shown = animatedFraction(1f)
        Canvas(Modifier.fillMaxWidth().height(SQUARE_STEP * 4)) {
            val columns = (size.width / SQUARE_STEP.toPx()).toInt()
            val step = size.width / columns
            var start = 0
            shareColumns(parts.map { it.timeMs }, columns).forEachIndexed { i, width ->
                for (x in start until start + width) for (y in 0 until 4) {
                    if (x < columns * shown) square(shades[i], x, y, step, Offset.Zero)
                }
                start += width + 1
            }
        }
        Spacer(Modifier.height(12.dp))
        if (showAll && canShowAll) {
            categories.sortedByDescending { it.timeMs }.forEach { ShareRow(it.category.label, it.timeMs, total, null) }
        } else {
            parts.forEachIndexed { i, part -> ShareRow(part.label, part.timeMs, total, shades[i]) }
        }
    }
}

@Composable
private fun ShareRow(label: String, timeMs: Long, totalMs: Long, shade: Color?) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (shade != null) {
            Box(Modifier.size(10.dp).background(shade))
            Spacer(Modifier.width(12.dp))
        }
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Text(
            if (timeMs * 100 < totalMs) "<1%" else "${timeMs * 100 / totalMs}%",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(16.dp))
        Box(Modifier.widthIn(min = 64.dp), contentAlignment = Alignment.CenterEnd) {
            Text(formatDuration(timeMs), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
        }
    }
}
