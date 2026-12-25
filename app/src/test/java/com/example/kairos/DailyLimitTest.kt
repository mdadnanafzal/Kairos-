package com.example.kairos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DailyLimitTest {
    private val minute = 60_000L

    @Test
    fun textsFitTheSituation() {
        assertEquals("1h 20m of your 3h limit", DailyLimitStatus(80 * minute, 180).text)
        assertEquals("Close to your limit: 25m left", DailyLimitStatus(155 * minute, 180).text)
        assertEquals("Daily limit reached", DailyLimitStatus(180 * minute + 59_000, 180).text)
        assertEquals("20m over your daily limit", DailyLimitStatus(200 * minute, 180).text)
    }

    @Test
    fun leftIsOnlyShownFrom80Percent() {
        for (used in 0L until 144L) {
            val s = DailyLimitStatus(used * minute, 180)
            assertFalse((s.text + s.shortText).contains("left"))
        }
        assertTrue(DailyLimitStatus(144 * minute, 180).text.contains("left"))
        assertFalse(LimitStatus(47 * minute, 60).near)
        assertTrue(LimitStatus(48 * minute, 60).near)
    }

    @Test
    fun countsOnlyFinishedDaysInTheRange() {
        fun day(day: String, minutes: Long) = DaySummary(day, minutes * minute, 1, 1)
        val history = listOf(
            day("2026-12-26", 10),       // today: not finished
            day("2026-12-25", 180),      // exactly the limit: kept
            day("2026-12-24", 181),
            day("2026-12-19", 60),       // 7 days ago: still counts
            day("2026-12-18", 60)        // too old
        )
        assertEquals(2 to 3, daysWithinLimit(history, 180, 7, LocalDate.parse("2026-12-26")))
        assertEquals(3 to 4, daysWithinLimit(history, 180, 30, LocalDate.parse("2026-12-26")))
    }

    @Test
    fun yardstickIgnoresSeconds() {
        val limit = Yardstick(180 * minute, "limit")
        assertFalse(limit.isAbove(180 * minute + 59_000))
        assertTrue(limit.isAbove(181 * minute))
    }

    @Test
    fun warnsAt80PercentAndAtTheLimit() {
        assertEquals(null, dailyWarningLevel(144 * minute - 1, 180))
        assertEquals(80, dailyWarningLevel(144 * minute, 180))
        assertEquals(100, dailyWarningLevel(180 * minute, 180))
        assertEquals(144 * minute, nextDailyMarkMs(0, 180))
        assertEquals(180 * minute, nextDailyMarkMs(144 * minute, 180))
        assertEquals(null, nextDailyMarkMs(180 * minute, 180))
        assertEquals("You've used 2h 24m of 3h today, 36m left.", dailyWarningText(144 * minute, 180).body)
        assertEquals("Daily limit reached", dailyWarningText(200 * minute, 180).title)
    }

    @Test
    fun suggestionIsABitBelowTheAverage() {
        assertEquals(180, suggestedLimit(201 * minute)) // 3h 21m -> 3h
        assertEquals(null, suggestedLimit(25 * minute))
    }
}
