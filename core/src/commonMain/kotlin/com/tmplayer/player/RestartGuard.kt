package com.tmplayer.player

/** One per awaitBytesAt call. A new seek never inherits the previous target's delay. */
internal class RestartGuard {
    private var sentNs: Long? = null

    fun sent(nowNs: Long) {
        sentNs = nowNs
    }

    /** TDLib may still report the old offset or an inactive download after a request. */
    fun ready(nowNs: Long): Boolean {
        val last = sentNs ?: return true
        return nowNs - last >= 1_000_000_000L
    }
}
