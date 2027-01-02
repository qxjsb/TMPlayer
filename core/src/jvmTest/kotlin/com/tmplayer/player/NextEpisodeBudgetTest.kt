package com.tmplayer.player

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NextEpisodeBudgetTest {
    private fun allow(end: Long, speed: Float = 1f, playing: Boolean = true) =
        NextEpisodeBudget.allows(end, 10_000, 30_000, speed, playing)

    @Test fun hysteresisAvoidsChurnAtEightSeconds() {
        fun active(ms: Long, speed: Float = 1f) =
            NextEpisodeBudget.allows(ms, 0, 30_000, speed, true, active = true)
        assertTrue(active(7_999))
        assertTrue(active(5_000))
        assertFalse(active(4_999))
        assertFalse(active(9_999, 2f))
        assertTrue(active(10_000, 2f))
    }

    @Test fun reserveTracksSpeed() {
        assertFalse(allow(17_999))
        assertTrue(allow(18_000))
        assertFalse(allow(25_999, 2f))
        assertTrue(allow(26_000, 2f))
    }

    @Test fun completeTailAndInvalidSamples() {
        assertTrue(NextEpisodeBudget.allows(30_000, 29_000, 30_000, 2f, true))
        assertFalse(allow(Long.MIN_VALUE))
        assertFalse(allow(30_000, Float.NaN))
        assertFalse(allow(30_000, playing = false))
    }
}
