package com.witherboymcw.superbattery.widgets

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class BackgroundWidgetUpdaterTest {
    @Test
    fun disabledIntervalDoesNotScheduleOrRefresh() = runBlocking {
        runPeriodicWidgetUpdates(0, { 0 }, wait = { fail("Scheduled a disabled timer") }) {
            fail("Refreshed with the timer disabled")
        }
    }

    @Test
    fun refreshesRepeatedlyAtChosenIntervalUntilDisabled() = runBlocking {
        var interval = 61
        val delays = mutableListOf<Long>()
        var refreshes = 0
        runPeriodicWidgetUpdates(interval, { interval }, wait = {
            delays += it
            if (delays.size == 3) interval = 0
        }) {
            refreshes++
        }
        assertEquals(listOf(61000L, 61000L, 61000L), delays)
        assertEquals(2, refreshes)
    }

    @Test
    fun intervalChangePreventsOldTimerFromRefreshing() = runBlocking {
        var interval = 3600
        runPeriodicWidgetUpdates(interval, { interval }, wait = {
            assertEquals(3600000L, it)
            interval = 1
        }) {
            fail("Old interval was still used")
        }
        runPeriodicWidgetUpdates(interval, { interval }, wait = {
            assertEquals(1000L, it)
            interval = 0
        }) {
            fail("Refreshed after the interval was disabled")
        }
    }
}
