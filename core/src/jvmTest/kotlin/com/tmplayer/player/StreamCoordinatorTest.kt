package com.tmplayer.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StreamCoordinatorTest {
    private val stream = StreamCoordinator()
    private fun measure(bytes: Long) {
        stream.sample(0, 0, 0, 1)
        stream.sample(0, bytes, 1000, 1)
    }

    private fun warm(
        now: Long = 1000, buffered: Long = 10_000, active: Boolean = false, speed: Float = 1f,
        online: Boolean = true, link: Long = 1,
    ) = stream.mayWarm(buffered, 0, 30_000, speed, true, active, now, online, link, 1_000_000)

    @Test fun windowChangeDoesNotCountCachedPrefixAsThroughput() {
        measure(3_000_000)
        assertTrue(warm())
        stream.sample(5_000_000, 9_000_000, 2000, 1)
        assertEquals(0L, stream.rate(2000, 1))
        assertFalse(warm(now = 2000))
    }

    @Test fun noFreshBytesOrLinkChangeInvalidatesTheEstimate() {
        measure(3_000_000)
        assertEquals(0L, stream.rate(4001, 1))
        assertEquals(0L, stream.rate(1001, 2))
        assertFalse(warm(link = 2, buffered = 15_000))
        stream.sample(0, 4_000_000, 2000, 2)
        assertFalse(warm(now = 4999, link = 2, buffered = 15_000))
        assertTrue(warm(now = 5000, link = 2, buffered = 15_000))
    }

    @Test fun warmupYieldsToActualPlaybackDemand() {
        measure(1_200_000)
        assertFalse(warm())
        assertTrue(warm(active = true))
        assertFalse(warm(active = true, speed = 2f, buffered = 20_000))
        assertTrue(warm(buffered = 30_000))
        assertFalse(warm(buffered = 30_000, online = false))
    }

    @Test fun seeksDoNotShortenStallProtectionOrLeakIntoNextItem() {
        measure(3_000_000)
        stream.stall(1000)
        stream.seek(2000)
        stream.seek(3000)
        stream.ready(3100)
        assertFalse(warm(now = 8999, buffered = 15_000))
        assertTrue(warm(now = 9000, buffered = 15_000))
        assertEquals(2, stream.seeks)
        stream.reset()
        assertEquals(0, stream.seeks)
        assertEquals(0, stream.stalls)
        assertTrue(warm(buffered = 12_000))
    }

    @Test fun reserveRespondsToSpeedAndIsBounded() {
        measure(1_500_000)
        fun reserve(speed: Float) = stream.reserveMs(1000, 1, 1_000_000, speed)
        assertEquals(4000L, reserve(1f))
        assertEquals(10_000L, reserve(1.25f))
        assertEquals(20_000L, reserve(2f))
        assertEquals(0L, reserve(Float.NaN))
        assertEquals(0L, stream.reserveMs(5000, 1, 1_000_000, 1f))
    }

    @Test fun cachedSeekCanFinishWithoutBufferingAndOnlyFinishesOnce() {
        stream.seek(2000)
        assertTrue(stream.seeking)
        assertEquals(2000L, stream.ready(2000))
        assertEquals(0L, stream.readyMs)
        assertFalse(stream.seeking)
        assertEquals(null, stream.ready(2010))
        stream.moving(32)
        assertEquals(32L, stream.movingMs)
    }

    @Test fun burstOnlyTimesFinalTargetAndStopsWarmupWhileWaiting() {
        stream.seek(1000)
        stream.seek(1200)
        assertFalse(warm(now = 6000, buffered = 30_000))
        assertEquals(null, stream.ready(1100))
        assertEquals(1200L, stream.ready(6200))
        assertEquals(5000L, stream.readyMs)
        stream.seek(7000)
        stream.moving(120)
        assertEquals(null, stream.movingMs)
        stream.cancelSeek()
        assertFalse(stream.seeking)
        assertEquals(null, stream.ready(7300))
    }

    @Test fun firstFrameAndSeekSamplesBelongToOneVideo() {
        stream.firstFrame(-1)
        stream.firstFrame(890)
        stream.firstFrame(1200)
        assertEquals(890L, stream.firstFrameMs)
        stream.seek(3000)
        stream.reset()
        assertEquals(null, stream.firstFrameMs)
        assertFalse(stream.seeking)
    }

    @Test fun cachedJumpDoesNotRefreshTheLineOrResurrectExpiredThroughput() {
        measure(3_000_000)
        stream.sample(0, 99_000_000, 1100, 1)
        assertEquals(0L, stream.rate(4001, 1))
        stream.sample(0, 99_001_000, 4200, 1)
        assertEquals(0L, stream.rate(4200, 1))
        stream.sample(0, 99_201_000, 5200, 1)
        assertEquals(200_000L, stream.rate(5200, 1))
        assertFalse(warm(now = 5200, buffered = 20_000))
    }

    @Test fun invalidAndLateEventsCannotMoveTheCurrentWindow() {
        measure(2_000_000)
        stream.sample(-1, 200, 1001, 2)
        stream.sample(500, 123, 999, 2)
        stream.sample(0, -1, 1900, 1)
        assertEquals(2_000_000L, stream.rate(2000, 1))
    }
}
