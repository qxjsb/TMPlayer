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
}
