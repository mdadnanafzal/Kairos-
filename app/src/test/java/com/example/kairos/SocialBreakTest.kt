package com.example.kairos

import org.junit.Assert.assertEquals
import org.junit.Test

class SocialBreakTest {
    private val minute = 60_000L

    private fun span(from: Int, to: Int) = AppSpan(from * minute, to * minute)

    private fun session(now: Int, vararg spans: AppSpan) =
        currentSocialSession(spans.toList(), now * minute, breakMs = 5 * minute)

    @Test
    fun noSocialAppsMeansNoStretch() = assertEquals(null, session(100))

    @Test
    fun shortPausesDontEndTheStretchAndDontCount() {
        // 10m, 4m away, then 12m and still going: 22m in one stretch
        assertEquals(
            SocialSession(10 * minute, 22 * minute, ongoing = true),
            session(36, span(10, 20), span(24, 36))
        )
    }

    @Test
    fun fiveMinutesAwayStartsANewStretch() {
        assertEquals(
            SocialSession(25 * minute, 3 * minute, ongoing = true),
            session(28, span(0, 20), span(25, 28))
        )
    }

    @Test
    fun afterLeavingItIsOverOnceTheBreakIsLongEnough() {
        assertEquals(SocialSession(0, 20 * minute, ongoing = false), session(24, span(0, 20)))
        assertEquals(null, session(25, span(0, 20)))
    }

    @Test
    fun reminderSaysHowLong() {
        assertEquals(
            "You've spent 20m on social apps without a real break.",
            socialBreakText(20 * minute + 500).body
        )
    }
}
