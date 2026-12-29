package com.example.kairos

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

// Bars built from small squares, to match the dot numbers.

/** From one square to the next, and how much of that the square itself fills. */
val SQUARE_STEP = 8.dp
const val SQUARE_FILL = 0.76f

/** Draws one square of the grid that starts at [origin]. */
fun DrawScope.square(color: Color, column: Int, row: Int, step: Float, origin: Offset = Offset.Zero) =
    drawRect(color, origin + Offset(column * step, row * step), Size(step * SQUARE_FILL, step * SQUARE_FILL))

/** How many of [count] squares are on. Anything above zero shows at least one. */
fun squaresOn(fraction: Float, count: Int): Int =
    if (fraction <= 0f) 0 else (fraction * count).roundToInt().coerceIn(1, count)

/** Every other square: how we show "over the limit" without a color. */
fun isCheckered(column: Int, row: Int) = (column + row) % 2 == 0

/** A progress bar of squares. [over] = past the limit: the whole bar, checkered. */
@Composable
fun SquareBar(fraction: Float, modifier: Modifier = Modifier, rows: Int = 1, over: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val shown = animatedFraction(if (over) 1f else fraction.coerceIn(0f, 1f))
    Canvas(modifier.fillMaxWidth().height(SQUARE_STEP * rows)) {
        val columns = (size.width / SQUARE_STEP.toPx()).toInt().coerceAtLeast(1)
        val step = size.width / columns
        val on = squaresOn(shown, columns)
        for (x in 0 until columns) for (y in 0 until rows) {
            val color = when {
                x >= on -> colors.onSurface.copy(alpha = 0.16f)
                over && !isCheckered(x, y) -> continue
                over -> colors.onSurface
                else -> colors.primary
            }
            square(color, x, y, step)
        }
    }
}

/**
 * Divides [columns] over [values] by size, with one empty column between two parts.
 * Every part gets at least one column, and together they fill the bar exactly.
 */
fun shareColumns(values: List<Long>, columns: Int): List<Int> {
    if (values.isEmpty()) return emptyList()
    val free = columns - (values.size - 1)
    val total = values.sum().coerceAtLeast(1)
    val shares = values.map { (it * free / total).toInt().coerceAtLeast(1) }.toMutableList()
    // Rounding leaves a few over (or too many): the biggest part takes the difference
    val biggest = values.indices.maxBy { values[it] }
    shares[biggest] = (shares[biggest] + free - shares.sum()).coerceAtLeast(1)
    return shares
}

/**
 * How many squares high a day's column is, when the limit (or average) is [limitRows] high.
 * Rounding never puts a day on the wrong side of the line.
 */
fun rowsFor(totalMs: Long, yardstick: Yardstick, limitRows: Int): Int {
    val rows = (totalMs.toFloat() / yardstick.ms * limitRows).roundToInt()
    return if (yardstick.isAbove(totalMs)) maxOf(rows, limitRows + 1) else rows.coerceIn(1, limitRows)
}
