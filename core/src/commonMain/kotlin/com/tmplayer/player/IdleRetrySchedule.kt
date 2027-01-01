package com.tmplayer.player

/**
 * Per blocked read. Quiet time starts over on byte progress or a completed request.
 * Only a restored link replenishes the three idle attempts. Count from completion
 * so a slow request or a late poll cannot trigger several retries back to back.
 */
internal class IdleRetrySchedule(private var quietSinceNs: Long) {
    var asked = 0
        private set

    fun progress(nowNs: Long) {
        quietSinceNs = nowNs
    }

    fun quietMs(nowNs: Long): Long = (nowNs - quietSinceNs) / 1_000_000L

    fun due(nowNs: Long, linkChanged: Boolean): Boolean =
        linkChanged || (asked < DownloadWindow.MAX_IDLE_ASKS && quietMs(nowNs) >= DownloadWindow.NUDGE_IDLE_MS)

    fun sent(nowNs: Long, linkChanged: Boolean) {
        quietSinceNs = nowNs
        asked = if (linkChanged) 0 else asked + 1
    }
}
