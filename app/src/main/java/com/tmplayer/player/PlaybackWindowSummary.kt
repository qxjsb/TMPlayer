package com.tmplayer.player

/**
 * Summarises only the retained readings. Reader waits can overlap and can cross a
 * sample boundary. Their total is neither wall time nor time with a frozen picture.
 * One pass at report export, with no extra recording on the playback thread.
 */
internal object PlaybackWindowSummary {
    fun suffix(samples: List<TraceSample>): String {
        if (samples.isEmpty()) return ""
        var sampled = 0L
        var readerWait = 0L
        var rebuffers = 0L
        var dropped = 0L
        var underruns = 0L
        var reopens = 0L
        var knownMs = 0L
        var belowRateMs = 0L
        for (raw in samples) {
            val s = raw.clamped()
            sampled += s.intervalMs
            readerWait += s.readWaitMs
            rebuffers += s.rebuffers
            dropped += s.droppedFrames
            underruns += s.underruns
            reopens += s.reopens
            // Line speed is bytes/s, bitrate is decimal kbit/s. The trace stores
            // peak playback speed in this window, so this is a demand estimate.
            if (s.tdSpeedBps > 0 && s.bitrateKbps > 0 && raw.speed > 0 && raw.speed.isFinite()) {
                knownMs += s.intervalMs
                if (s.tdSpeedBps < s.bitrateKbps * 125.0 * s.speed) belowRateMs += s.intervalMs
            }
        }
        val below = if (knownMs == 0L) "unknown" else "$belowRateMs/$knownMs"
        return " sampledMs=$sampled readerWaitMs=$readerWait rebuffers=$rebuffers dropped=$dropped" +
            " underruns=$underruns reopens=$reopens belowPeakDemandMs=$below"
    }
}
