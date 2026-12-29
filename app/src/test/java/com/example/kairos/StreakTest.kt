package com.example.kairos

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class StreakTest {
    private val minute = 60_000L
    private val today = LocalDate.parse("2026-12-30")

    /** Days from 25 December on, with their minutes. Null = not saved. */
    private fun streak(changes: List<DailyLimitChange>, vararg minutes: Int?): Streak {
        val days = minutes.mapIndexedNotNull { i, m -> m?.let { "2026-12-${25 + i}" to it * minute } }
        return calculateStreak(days.map { it.first }, days.toMap(), changes, today)
    }

    private val limit3h = listOf(DailyLimitChange("2026-12-01", 180))

    @Test
    fun countsDaysInARowUpToYesterday() {
        assertEquals(Streak(2, 2), streak(limit3h, 100, 100, 181, 180, 60))
        assertEquals(Streak(0, 4), streak(limit3h, 100, 100, 100, 100, 200))
    }

    @Test
    fun todayDoesNotCountYet() = assertEquals(Streak(5, 5), streak(limit3h, 1, 1, 1, 1, 1, 999))

    @Test
    fun eachDayIsJudgedByItsOwnLimit() {
        val changes = limit3h + DailyLimitChange("2026-12-28", 60)
        assertEquals(Streak(5, 5), streak(changes, 170, 170, 170, 50, 50))
        assertEquals(Streak(0, 3), streak(changes, 170, 170, 170, 170, 170))
    }

    @Test
    fun daysWithoutALimitDontCount() {
        assertEquals(Streak(1, 1), streak(listOf(DailyLimitChange("2026-12-29", 180)), 1, 1, 1, 1, 1))
        assertEquals(Streak(0, 3), streak(limit3h + DailyLimitChange("2026-12-28", 0), 1, 1, 1, 1, 1))
        assertEquals(Streak(0, 0), streak(emptyList(), 1, 1, 1))
    }

    @Test
    fun unknownDaysAreSkippedAndUnusedDaysAreKept() {
        assertEquals(Streak(4, 4), streak(limit3h, 1, 1, null, 1, 1))
        assertEquals(Streak(1, 1), calculateStreak(listOf("2026-12-29"), emptyMap(), limit3h, today))
    }

    @Test
    fun texts() {
        assertEquals("3 days in a row", streakTitle(Streak(3, 5)))
        assertEquals("Your longest: 5 days, by the limit each day had", streakDetail(Streak(3, 5)))
        assertEquals("Break reminder every 20m · no limit", socialSummary(20, null))
        assertEquals("No break reminder · limit 1h a day", socialSummary(null, 60))
        assertEquals("You've spent 1h on social apps today. Your limit is 1h.", socialLimitText(60 * minute, 60).body)
    }
}
