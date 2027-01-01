package com.tmplayer.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Deterministic sequences across the download, speed and rebuffer policies. No network or clock. */
class StreamRecoverySequenceTest {
    private val videoRate = 1_000_000L

    @Test
    fun backwardSeekDropsOldSpeedUntilTheNewWindowHasSamples() {
        val speed = SpeedMeter()
        speed.sample(8_000_000, 0)
        speed.sample(11_000_000, 1_000)
        assertEquals(1_500L, RebufferTarget.ms(speed.bytesPerSec, videoRate, 0))

        val target = 500_000L
        assertTrue(DownloadWindow.needsRestart(target, 8_000_000, 3_000_000, true, false))
        assertEquals(0L, DownloadWindow.availableAt(target, 20_000_000, 8_000_000, 3_000_000, false))
        speed.sample(500_000, 1_100)
        assertEquals(4_000L, RebufferTarget.ms(speed.bytesPerSec, videoRate, 0))
        speed.sample(2_000_000, 2_100)
        assertEquals(2_500L, RebufferTarget.ms(speed.bytesPerSec, videoRate, 0))
    }

    @Test
    fun cachedPrefixJumpDoesNotTurnASlowConnectionIntoAFastOne() {
        val speed = SpeedMeter()
        speed.sample(0, 0)
        speed.sample(700_000, 1_000)
        speed.sample(90_000_000, 1_100)
        assertEquals(700_000L, speed.bytesPerSec)
        assertEquals(4_000L, RebufferTarget.ms(speed.bytesPerSec, videoRate, 0))
        speed.sample(92_000_000, 2_100)
        assertEquals(1_090_000L, speed.bytesPerSec)
    }

    @Test
    fun restoredLinkCanRequestBytesAfterIdleRetriesRunOut() {
        var asked = 0
        for (ms in 0L..32_000L step 1_000L) {
            val retry = DownloadWindow.shouldReask(ms, asked, linkChanged = false)
            assertEquals(ms in setOf(8_000L, 16_000L, 24_000L), retry, "idle ms=$ms")
            if (retry) asked++
        }
        assertTrue(DownloadWindow.shouldReask(32_001, asked, linkChanged = true))
        assertFalse(DownloadWindow.wakeNeedsReconnect(32_001, 32_001, flowing = true))
    }

    @Test
    fun trackSwitchDoesNotEscalateRealStallsAndOldStallsExpire() {
        val gate = RebufferTarget.StallGate()
        val history = RebufferTarget.Stalls()
        fun waitAt(ms: Long): Long? {
            gate.playing()
            if (!gate.isStall(ms)) return null
            return RebufferTarget.ms(2 * videoRate, videoRate, history.add(ms))
        }
        assertEquals(1_500L, waitAt(1_000))
        gate.tracksChanged(2_000)
        assertEquals(null, waitAt(3_999))
        assertEquals(4_000L, waitAt(4_000))
        assertEquals(8_000L, waitAt(5_000))
        assertEquals(1_500L, waitAt(65_000))
    }
}
