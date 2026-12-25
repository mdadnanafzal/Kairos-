package com.example.kairos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LimitsTest {
    private val minute = 60_000L

    @Test
    fun limitsAreWrittenShort() {
        assertEquals("45m", formatLimit(45))
        assertEquals("1h", formatLimit(60))
        assertEquals("1h 30m", formatLimit(90))
    }

    @Test
    fun underTheLimitShowsTimeLeft() {
        // 25m 30s is shown as "25m", so 35m must be left
        val status = LimitStatus(25 * minute + 30_000, 60)
        assertEquals("35m left", status.text)
        assertFalse(status.reached)
    }

    @Test
    fun limitIsReachedExactlyOnTime() {
        assertFalse(LimitStatus(60 * minute - 1, 60).reached)
        val status = LimitStatus(60 * minute, 60)
        assertTrue(status.reached)
        assertEquals("Limit reached", status.text)
    }

    @Test
    fun overTheLimitShowsHowMuch() {
        assertEquals("1h 5m over", LimitStatus(95 * minute, 30).text)
    }

    @Test
    fun warningsStartAt80And95Percent() {
        assertEquals(null, warningLevel(48 * minute - 1, 60))
        assertEquals(80, warningLevel(48 * minute, 60))
        assertEquals(80, warningLevel(57 * minute - 1, 60))
        assertEquals(95, warningLevel(57 * minute, 60))
        assertEquals(95, warningLevel(200 * minute, 60))
    }

    @Test
    fun warningTextFitsTheSituation() {
        assertEquals(
            WarningText("Chess: 12m left today", "You've used 48m of your 1h limit."),
            warningText("Chess", 48 * minute, 60)
        )
        assertEquals("Chess: 1 minute left today", warningText("Chess", 59 * minute, 60).title)
        assertEquals("Chess: daily limit reached", warningText("Chess", 70 * minute, 60).title)
    }

    @Test
    fun nextMarkGoesFrom80To95ToTheLimit() {
        assertEquals(48 * minute, nextMarkMs(0, 60))
        assertEquals(57 * minute, nextMarkMs(48 * minute, 60))
        assertEquals(60 * minute, nextMarkMs(57 * minute, 60))
        assertEquals(null, nextMarkMs(60 * minute, 60))
    }

    @Test
    fun extraMinutesMoveTheEnd() {
        // Limit 60m, extra minutes taken at 70m: they end at 75m
        assertEquals(75 * minute, nextMarkMs(70 * minute, 60, 75 * minute))
        assertEquals(null, nextMarkMs(75 * minute, 60, 75 * minute))
        // The limit was raised to 2h afterwards: the old extra minutes don't matter
        assertEquals(96 * minute, nextMarkMs(80 * minute, 120, 75 * minute))
    }
}
