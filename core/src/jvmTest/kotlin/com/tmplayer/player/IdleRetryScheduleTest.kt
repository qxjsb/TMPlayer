package com.tmplayer.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class IdleRetryScheduleTest {
    private fun ns(ms: Long) = ms * 1_000_000L

    @Test fun threeRequestsByTheTwentyFourthSecond() {
        val schedule = IdleRetrySchedule(0)
        val times = (0L..60_000L step 100L).filter { now ->
            schedule.due(ns(now), false).also { if (it) schedule.sent(ns(now), false) }
        }
        assertEquals(listOf(8_000L, 16_000L, 24_000L), times)
    }

    @Test fun aLateWakeCannotCauseCatchUpBursts() {
        val schedule = IdleRetrySchedule(0)
        assertTrue(schedule.due(ns(25_000), false))
        schedule.sent(ns(26_000), false)
        assertFalse(schedule.due(ns(33_999), false))
        assertTrue(schedule.due(ns(34_000), false))
    }

    @Test fun realProgressRestartsQuietTimeButDoesNotRefillBudget() {
        val schedule = IdleRetrySchedule(0)
        schedule.sent(ns(8_000), false)
        schedule.progress(ns(12_000))
        assertFalse(schedule.due(ns(19_999), false))
        assertTrue(schedule.due(ns(20_000), false))
        schedule.sent(ns(20_000), false)
        schedule.sent(ns(28_000), false)
        schedule.progress(ns(29_000))
        assertFalse(schedule.due(ns(50_000), false))
    }

    @Test fun reconnectRestartsBudgetAndKeepsAQuietPeriod() {
        val schedule = IdleRetrySchedule(0)
        for (ms in listOf(8_000L, 16_000L, 24_000L)) schedule.sent(ns(ms), false)
        assertTrue(schedule.due(ns(27_000), true))
        schedule.sent(ns(27_000), true)
        assertEquals(0, schedule.asked)
        assertFalse(schedule.due(ns(34_999), false))
        assertTrue(schedule.due(ns(35_000), false))
    }
}
