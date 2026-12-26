package com.example.kairos

/**
 * How "warm" the background glow is: 0 = calm (blue-violet and teal), 1 = warm (violet and coral).
 * With a daily limit it follows the limit, otherwise the usual use at this time of day.
 * The words and arrows on screen say the same, so nobody has to read the color.
 */
fun dayWarmth(usedMs: Long, limitMinutes: Int?, usualByNowMs: Long?): Float = when {
    // Calm up to half of the limit, then slowly warmer until it's reached
    limitMinutes != null -> (usedMs / (limitMinutes * 60_000f) - 0.5f) / 0.5f
    // Calm at 30 minutes below usual, warm at an hour above
    usualByNowMs != null -> ((usedMs - usualByNowMs) / 60_000f + 30f) / 90f
    else -> NEUTRAL_WARMTH
}.coerceIn(0f, 1f)

/** When there's nothing to compare with yet. */
const val NEUTRAL_WARMTH = 0.5f
