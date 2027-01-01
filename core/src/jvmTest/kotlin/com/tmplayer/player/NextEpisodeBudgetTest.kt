package com.tmplayer.player

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NextEpisodeBudgetTest {
    private fun allow(end: Long, speed: Float = 1f, playing: Boolean = true) =
        NextEpisodeBudget.allows(end, 10_000, 30_000, speed, playing)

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
