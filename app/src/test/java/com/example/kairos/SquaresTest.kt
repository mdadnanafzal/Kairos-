package com.example.kairos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SquaresTest {

    @Test
    fun `any use shows at least one square, and only a full bar is full`() {
        assertEquals(0, squaresOn(0f, 39))
        assertEquals(1, squaresOn(0.001f, 39))
        assertEquals(39, squaresOn(1f, 39))
        assertEquals(39, squaresOn(1.5f, 39))
    }

    @Test
    fun `category parts and their gaps fill the bar exactly`() {
        val columns = shareColumns(listOf(100L, 60L, 30L, 10L), 39)
        assertEquals(39, columns.sum() + 3)
        assertEquals(columns.sortedDescending(), columns)
    }

    @Test
    fun `a tiny category still gets a column`() {
        val columns = shareColumns(listOf(10_000_000L, 1L, 1L), 39)
        assertEquals(listOf(35, 1, 1), columns)
    }

    @Test
    fun `a day never lands on the wrong side of the line`() {
        val limit = Yardstick(180 * 60_000L, "limit")
        assertEquals(10, rowsFor(180 * 60_000L, limit, 10))
        assertTrue(rowsFor(181 * 60_000L, limit, 10) > 10)
        assertEquals(1, rowsFor(60_000L, limit, 10))
    }

    @Test
    fun `small categories and Other are joined`() {
        val shares = topCategories(
            listOf(
                CategoryUsage(Category.SOCIAL, 50), CategoryUsage(Category.ENTERTAINMENT, 40),
                CategoryUsage(Category.GAMES, 5), CategoryUsage(Category.PRODUCTIVITY, 30),
                CategoryUsage(Category.OTHER, 100)
            )
        )
        assertEquals(listOf("Social", "Entertainment", "Productivity", "Other"), shares.map { it.label })
        assertEquals(105L, shares.last().timeMs)
    }
}
