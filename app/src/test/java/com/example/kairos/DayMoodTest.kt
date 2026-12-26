package com.example.kairos

import org.junit.Assert.assertEquals
import org.junit.Test

class DayMoodTest {
    private val minute = 60_000L

    @Test
    fun followsTheDailyLimit() {
        assertEquals(0f, dayWarmth(60 * minute, 120, null), 0.01f)
        assertEquals(0.5f, dayWarmth(90 * minute, 120, null), 0.01f)
        assertEquals(1f, dayWarmth(120 * minute, 120, null), 0.01f)
        assertEquals(1f, dayWarmth(500 * minute, 120, null), 0.01f)
        // The limit counts, not the usual use
        assertEquals(0f, dayWarmth(60 * minute, 120, 0), 0.01f)
    }

    @Test
    fun followsUsualUseWithoutALimit() {
        assertEquals(0f, dayWarmth(20 * minute, null, 60 * minute), 0.01f)
        assertEquals(0.33f, dayWarmth(60 * minute, null, 60 * minute), 0.01f)
        assertEquals(1f, dayWarmth(120 * minute, null, 60 * minute), 0.01f)
        assertEquals(NEUTRAL_WARMTH, dayWarmth(60 * minute, null, null), 0.01f)
    }
}
