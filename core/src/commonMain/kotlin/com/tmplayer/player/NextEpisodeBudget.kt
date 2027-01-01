package com.tmplayer.player

/** Guard the current episode before starting network work for its successor. */
object NextEpisodeBudget {
    fun allows(bufferedMs: Long, positionMs: Long, durationMs: Long, speed: Float, playing: Boolean): Boolean {
        if (!playing || positionMs < 0 || durationMs <= positionMs || bufferedMs <= positionMs) return false
        if (!speed.isFinite() || speed <= 0f) return false
        // A fully buffered ending needs no more network even when only a few seconds remain.
        return bufferedMs >= durationMs || bufferedMs - positionMs >= 8_000.0 * speed
    }
}
