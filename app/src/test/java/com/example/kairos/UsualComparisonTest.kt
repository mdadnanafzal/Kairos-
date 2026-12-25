package com.example.kairos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UsualComparisonTest {
    private val minute = 60_000L

    @Test
    fun lessThanUsual() {
        val c = UsualComparison(30 * minute, 120 * minute)
        assertTrue(c.below)
        assertEquals("1h 30m less than usual by now", c.text)
        assertEquals("↓ 1h 30m below usual", c.shortText)
        assertEquals(0.25f, c.fraction)
    }

    @Test
    fun moreThanUsualFillsTheRing() {
        val c = UsualComparison(100 * minute, 60 * minute)
        assertTrue(c.above)
        assertEquals("40m more than usual by now", c.text)
        assertEquals(1f, c.fraction)
    }

    @Test
    fun smallDifferencesDontCount() {
        val c = UsualComparison(64 * minute, 60 * minute)
        assertFalse(c.above || c.below)
        assertTrue(UsualComparison(65 * minute, 60 * minute).above)
    }

    @Test
    fun worksWhenUsualIsZero() {
        assertEquals(0f, UsualComparison(2 * minute, 0).fraction)
        assertEquals(1f, UsualComparison(10 * minute, 0).fraction)
    }

    @Test
    fun neverSaysHowMuchIsLeft() {
        for (today in 0L..300L step 7) {
            val c = UsualComparison(today * minute, 150 * minute)
            assertFalse((c.text + c.shortText).contains("left"))
        }
    }
}
