package com.example.kairos

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * "Where your time goes": one bar split into colored pieces (one per category,
 * always in the same order), then a list with each category's name, time and share.
 * The list is what makes it readable without relying on color.
 */
@Composable
fun CategoryBreakdown(categories: List<CategoryUsage>, modifier: Modifier = Modifier) {
    val total = categories.sumOf { it.timeMs }
    KairosCard(modifier.fillMaxWidth()) {
        if (total == 0L) {
            Text("Nothing used yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@KairosCard
        }
        // The segmented bar. Gaps of 2dp between pieces keep the colors apart.
        val shown = animatedFraction(1f)
        Row(
            Modifier
                .fillMaxWidth(shown.coerceAtLeast(0.01f))
                .height(14.dp)
                .clip(RoundedCornerShape(50)),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            categories.forEach { c ->
                Box(
                    Modifier
                        .weight(c.timeMs.toFloat())
                        .fillMaxHeight()
                        .background(c.category.color)
                )
            }
        }
        Spacer(Modifier.height(16.dp))

        // The list, biggest first. Colors follow the category, not the position.
        categories.sortedByDescending { it.timeMs }.forEach { c ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(c.category.color)
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    c.category.label,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    "${(c.timeMs * 100 / total)}%",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.width(16.dp))
                Text(
                    formatDuration(c.timeMs),
                    modifier = Modifier.widthIn(min = 64.dp),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = androidx.compose.ui.text.style.TextAlign.End
                )
            }
        }
    }
}
