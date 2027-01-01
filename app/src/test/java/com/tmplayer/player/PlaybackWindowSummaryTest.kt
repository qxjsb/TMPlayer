package com.tmplayer.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackWindowSummaryTest {
    private val sample = TraceSample(
        atMs = 12, intervalMs = 5000, bitrateKbps = 8000, tdSpeedBps = 1_000_000,
        decoder = "private", engine = "private", rebuffers = 1, readWaitMs = 6000,
        droppedFrames = 4, underruns = 2, reopens = 3,
    )

    @Test fun retainsOnlyNumbersAndKeepsReaderWaitSeparate() {
        assertEquals(
            " sampledMs=5000 readerWaitMs=6000 rebuffers=1 dropped=4 underruns=2 reopens=3 belowPeakDemandMs=0/5000",
            PlaybackWindowSummary.suffix(listOf(sample)),
        )
    }

    @Test fun differentWindowLengthsAndSpeedsAreWeightedByTime() {
        val samples = listOf(
            sample, sample.copy(speed = 1.5, intervalMs = 1000),
            sample.copy(tdSpeedBps = 999_999, intervalMs = 500),
            sample.copy(tdSpeedBps = 0), sample.copy(bitrateKbps = 0),
        )
        val line = PlaybackWindowSummary.suffix(samples)
        assertTrue(line.contains("sampledMs=16500"))
        assertTrue(line.endsWith("belowPeakDemandMs=1500/6500"))
    }

    @Test fun missingOrInvalidDataNeverReportsZeroPercent() {
        assertEquals("", PlaybackWindowSummary.suffix(emptyList()))
        val samples = listOf(sample.copy(intervalMs = -1), sample.copy(speed = Double.NaN), sample.copy(speed = 0.0))
        assertTrue(PlaybackWindowSummary.suffix(samples).endsWith("belowPeakDemandMs=unknown"))
    }

    @Test fun fullRingDoesNotOverflowInt() {
        val samples = List(TraceLimits.MAX_SAMPLES_PER_SESSION) { sample.copy(intervalMs = Long.MAX_VALUE) }
        assertTrue(PlaybackWindowSummary.suffix(samples).contains("sampledMs=2592000000"))
    }
}
