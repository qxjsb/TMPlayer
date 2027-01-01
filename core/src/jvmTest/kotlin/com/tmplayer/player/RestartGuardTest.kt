package com.tmplayer.player

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RestartGuardTest {
    @Test fun staleSnapshotCannotRestartAfterAnAsk() {
        val guard = RestartGuard()
        assertTrue(guard.ready(10))
        guard.sent(20)
        assertFalse(guard.ready(10))
        assertFalse(guard.ready(20))
        assertFalse(guard.ready(1_000_000_019))
        assertTrue(guard.ready(1_000_000_020))
    }

    @Test fun freshAskExtendsOnlyItsOwnWait() {
        val guard = RestartGuard()
        guard.sent(0)
        guard.sent(900_000_000)
        assertFalse(guard.ready(1_000_000_000))
        assertTrue(RestartGuard().ready(1_000_000_000))
        assertTrue(guard.ready(1_900_000_000))
    }
}
