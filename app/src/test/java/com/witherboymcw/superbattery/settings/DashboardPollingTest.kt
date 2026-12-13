package com.witherboymcw.superbattery.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DashboardPollingTest {
    @Test
    fun intervalOptionsAreOrderedAndAccepted() {
        val card = optionCards.single { it.section == SettingsSection.FREQUENCY }
        val values = listOf(DashboardPolling.SCREEN, DashboardPolling.THIRTY_HZ, 500L, 1000L, 2000L)
        assertEquals(values, card.options.map { it.value })
        assertTrue(values.all(DashboardPolling::isValid))
        assertFalse(DashboardPolling.isValid(-1L))
        assertEquals(1000L, AppPreferences.DEFAULT_REFRESH_INTERVAL_MS)
    }

    @Test
    fun screenModeTracksChangesWhileFixedRatesIgnoreDisplay() {
        assertEquals(8_333_333L, DashboardPolling.periodNanos(DashboardPolling.SCREEN) { 120f })
        assertEquals(16_666_666L, DashboardPolling.periodNanos(DashboardPolling.SCREEN) { 60f })
        assertEquals(33_333_333L, DashboardPolling.periodNanos(DashboardPolling.THIRTY_HZ) { error("fixed") })
        for (ms in listOf(500L, 1000L, 2000L)) {
            assertEquals(ms * 1_000_000, DashboardPolling.periodNanos(ms) { error("fixed") })
        }
    }

    @Test
    fun workTimeDoesNotAccumulateAndMissedTicksAreSkipped() {
        assertEquals(110L, DashboardPolling.nextDeadline(100L, 10L, 103L))
        assertEquals(140L, DashboardPolling.nextDeadline(100L, 10L, 135L))
    }
}
