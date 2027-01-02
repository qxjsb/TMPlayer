package com.tmplayer.player

/** One per Android player, called on the application thread. No timers or network of its own. */
class StreamCoordinator {
    val meter = SpeedMeter()
    private var offset: Long? = null
    private var generation: Long? = null
    private var previous = -1L
    private var advancedAt: Long? = null
    private var holdUntil = 0L
    var stalls = 0
        private set
    var seeks = 0
        private set

    fun reset() {
        clearWindow()
        generation = null
        holdUntil = 0L
        stalls = 0
        seeks = 0
    }

    private fun clearWindow() {
        offset = null
        previous = -1L
        advancedAt = null
        meter.reset()
    }

    fun seek(nowMs: Long) {
        seeks++
        clearWindow()
        holdUntil = maxOf(holdUntil, nowMs + 2_000)
    }

    fun stall(nowMs: Long) {
        stalls++
        holdUntil = maxOf(holdUntil, nowMs + 8_000)
    }

    fun sample(start: Long, prefix: Long, nowMs: Long, link: Long) {
        if (generation != null && generation != link) holdUntil = maxOf(holdUntil, nowMs + 3_000)
        if (generation != link || start != offset || prefix < previous) clearWindow()
        generation = link
        if (start < 0 || prefix < 0) return
        offset = start
        if (previous >= 0 && prefix > previous) advancedAt = nowMs
        previous = prefix
        meter.sample(prefix, nowMs)
    }

    fun rate(nowMs: Long, link: Long): Long {
        val at = advancedAt ?: return 0
        return if (generation == link && nowMs - at in 0..3_000L) meter.bytesPerSec else 0
    }

    /** Extra loading reserve only. Never increases the initial start threshold. */
    fun reserveMs(nowMs: Long, link: Long, videoBytesPerSec: Long, speed: Float): Long {
        if (!speed.isFinite() || speed <= 0 || videoBytesPerSec <= 0) return 0
        val line = rate(nowMs, link)
        if (line == 0L) return 0
        val demand = videoBytesPerSec.toDouble() * speed
        val seconds = when {
            line < demand -> 12
            line < demand * 1.3 -> 8
            else -> 4
        }
        return (seconds * 1000.0 * speed).toLong().coerceIn(4_000L, 20_000L)
    }

    /** Start with 30% spare throughput. Keep an existing transfer while playback still keeps up. */
    fun mayWarm(
        bufferedMs: Long, positionMs: Long, durationMs: Long, speed: Float, playing: Boolean,
        active: Boolean, nowMs: Long, online: Boolean, link: Long, videoBytesPerSec: Long,
    ): Boolean {
        if (!online || !NextEpisodeBudget.allows(bufferedMs, positionMs, durationMs, speed, playing, active)) return false
        if (bufferedMs >= durationMs) return true
        if (nowMs < holdUntil || (generation != null && generation != link)) return false
        val measured = rate(nowMs, link)
        if (measured == 0L || videoBytesPerSec <= 0L) {
            return bufferedMs - positionMs >= (if (active) 8_000.0 else 12_000.0) * speed
        }
        return measured >= videoBytesPerSec.toDouble() * speed * (if (active) 1.0 else 1.3)
    }
}
