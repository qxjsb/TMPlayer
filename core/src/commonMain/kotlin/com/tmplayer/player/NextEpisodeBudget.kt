package com.tmplayer.player

/** Guard the current episode before starting network work for its successor. */
object NextEpisodeBudget {
    fun allows(bufferedMs: Long, positionMs: Long, durationMs: Long, speed: Float, playing: Boolean, active: Boolean = false): Boolean {
        if (!playing || positionMs < 0 || durationMs <= positionMs || bufferedMs <= positionMs) return false
        if (!speed.isFinite() || speed <= 0f) return false
        // A fully buffered ending needs no more network even when only a few seconds remain.
        // Do not tear down and restart the same preload every half second near the threshold.
        val reserveMs = if (active) 5_000.0 else 8_000.0
        return bufferedMs >= durationMs || bufferedMs - positionMs >= reserveMs * speed
    }
}
