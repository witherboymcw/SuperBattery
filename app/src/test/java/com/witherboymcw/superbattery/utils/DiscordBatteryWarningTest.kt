package com.witherboymcw.superbattery.utils

import com.witherboymcw.superbattery.discord.DiscordBatteryAlertTracker
import com.witherboymcw.superbattery.discord.DiscordBatteryWarning
import com.witherboymcw.superbattery.discord.WebhookHelper
import com.witherboymcw.superbattery.monitors.BatteryInfo
import com.witherboymcw.superbattery.settings.AppPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscordBatteryWarningTest {
    private fun warning(level: Int, charging: Boolean = false, voltage: Int = 3800) =
        DiscordBatteryWarning.classify(BatteryInfo(voltageMv = voltage, level = level, isCharging = charging))

    @Test
    fun lowBatteryBoundaries() {
        assertNull(warning(21))
        assertEquals(DiscordBatteryWarning.LOW, warning(20))
        assertEquals(DiscordBatteryWarning.LOW, warning(11))
        assertEquals(DiscordBatteryWarning.CRITICAL, warning(10))
        assertEquals(DiscordBatteryWarning.CRITICAL, warning(0))
        assertEquals(DiscordBatteryWarning.CRITICAL, warning(50, voltage = 3400))
        assertNull(warning(10, charging = true))
    }

    @Test
    fun fullBatteryBoundaries() {
        assertNull(warning(84, charging = true))
        assertEquals(DiscordBatteryWarning.NEAR_FULL, warning(85, charging = true))
        assertEquals(DiscordBatteryWarning.NEAR_FULL, warning(91, charging = true))
        assertEquals(DiscordBatteryWarning.FILLED, warning(92, charging = true))
        assertEquals(DiscordBatteryWarning.FILLED, warning(100, charging = true))
        assertNull(warning(100))
    }

    @Test
    fun invalidReadingsDoNotProduceAlerts() {
        assertNull(warning(-1))
        assertNull(warning(101, charging = true))
        assertNull(warning(0, voltage = 0))
    }

    @Test
    fun selectedWarningsIncludeBothTiersOfEachGroup() {
        assertTrue(
            DiscordBatteryWarning.selected(low = false, full = false, overheated = false, overvoltaged = false).isEmpty()
        )
        assertEquals(
            listOf(DiscordBatteryWarning.LOW, DiscordBatteryWarning.CRITICAL),
            DiscordBatteryWarning.selected(low = true, full = false, overheated = false, overvoltaged = false)
        )
        assertEquals(
            listOf(DiscordBatteryWarning.NEAR_FULL, DiscordBatteryWarning.FILLED),
            DiscordBatteryWarning.selected(low = false, full = true, overheated = false, overvoltaged = false)
        )
        assertEquals(
            listOf(DiscordBatteryWarning.OVERHEATED),
            DiscordBatteryWarning.selected(low = false, full = false, overheated = true, overvoltaged = false)
        )
        assertEquals(
            listOf(DiscordBatteryWarning.OVERVOLTAGED),
            DiscordBatteryWarning.selected(low = false, full = false, overheated = false, overvoltaged = true)
        )
        assertEquals(
            listOf(
                DiscordBatteryWarning.LOW,
                DiscordBatteryWarning.CRITICAL,
                DiscordBatteryWarning.NEAR_FULL,
                DiscordBatteryWarning.FILLED,
                DiscordBatteryWarning.OVERHEATED,
                DiscordBatteryWarning.OVERVOLTAGED,
            ),
            DiscordBatteryWarning.selected(low = true, full = true, overheated = true, overvoltaged = true)
        )
    }

    @Test
    fun overvoltageNeedsOnlyAValidVoltageAndUsesSeparateClassification() {
        assertTrue(DiscordBatteryWarning.hasVoltageReading(BatteryInfo(voltageMv = 4400)))
        assertFalse(DiscordBatteryWarning.hasVoltageReading(BatteryInfo(voltageMv = 0)))
        assertFalse(DiscordBatteryWarning.hasChargeReading(BatteryInfo(voltageMv = 4400)))
        assertNull(warning(50, voltage = 4500))
        assertNotEquals(DiscordBatteryWarning.OVERVOLTAGED, warning(95, charging = true, voltage = 4500))
    }

    @Test
    fun overvoltageThresholdsAreInclusiveForAllKnownBatteryTypes() {
        val thresholds = mapOf(
            AppPreferences.BATTERY_TYPE_32V to 3620,
            AppPreferences.BATTERY_TYPE_37V to 4220,
            AppPreferences.BATTERY_TYPE_385V to 4420
        )
        for ((type, expectedThreshold) in thresholds) {
            for (charging in listOf(false, true)) {
                fun reading(voltage: Int) = BatteryInfo(voltageMv = voltage, isCharging = charging)
                assertEquals(expectedThreshold, DiscordBatteryWarning.overvoltageThresholdMv(type))
                assertNull(DiscordBatteryWarning.classifyOvervoltaged(reading(expectedThreshold - 1), type))
                assertEquals(
                    DiscordBatteryWarning.OVERVOLTAGED,
                    DiscordBatteryWarning.classifyOvervoltaged(reading(expectedThreshold), type))
                assertEquals(
                    DiscordBatteryWarning.OVERVOLTAGED,
                    DiscordBatteryWarning.classifyOvervoltaged(reading(expectedThreshold + 1), type))
            }
        }
    }

    @Test
    fun unknownBatteryTypeAndInvalidVoltageCannotTriggerOvervoltage() {
        assertNull(DiscordBatteryWarning.classifyOvervoltaged(BatteryInfo(voltageMv = 5000), AppPreferences.DEFAULT_BATTERY_TYPE))
        assertNull(DiscordBatteryWarning.classifyOvervoltaged(BatteryInfo(voltageMv = 0), AppPreferences.BATTERY_TYPE_37V))
        assertNull(DiscordBatteryWarning.classifyOvervoltaged(BatteryInfo(voltageMv = -1), AppPreferences.BATTERY_TYPE_37V))
    }

    @Test
    fun dualCellPackReadingsUseTwiceThePerCellThreshold() {
        val type = AppPreferences.BATTERY_TYPE_385V
        assertNull(DiscordBatteryWarning.classifyOvervoltaged(BatteryInfo(voltageMv = 8839), type, isDualCell = true))
        assertEquals(
            DiscordBatteryWarning.OVERVOLTAGED,
            DiscordBatteryWarning.classifyOvervoltaged(BatteryInfo(voltageMv = 8840), type, isDualCell = true))
        // Some dual-cell devices report one cell's voltage directly.
        assertEquals(
            DiscordBatteryWarning.OVERVOLTAGED,
            DiscordBatteryWarning.classifyOvervoltaged(BatteryInfo(voltageMv = 4420), type, isDualCell = true))
    }

    @Test
    fun trackerSendsOncePerTierAndResetsWhenEpisodeEnds() {
        val tracker = DiscordBatteryAlertTracker()
        assertTrue(tracker.observe(DiscordBatteryWarning.LOW))
        tracker.markSent(DiscordBatteryWarning.LOW)
        assertFalse(tracker.observe(DiscordBatteryWarning.LOW))
        assertTrue(tracker.observe(DiscordBatteryWarning.CRITICAL))
        tracker.markSent(DiscordBatteryWarning.CRITICAL)
        assertFalse(tracker.observe(DiscordBatteryWarning.CRITICAL))
        assertFalse(tracker.observe(DiscordBatteryWarning.LOW))
        assertFalse(tracker.observe(null))
        assertTrue(tracker.observe(DiscordBatteryWarning.LOW))
        assertTrue(tracker.observe(DiscordBatteryWarning.FILLED))
        tracker.markSent(DiscordBatteryWarning.FILLED)
        assertFalse(tracker.observe(DiscordBatteryWarning.NEAR_FULL))
    }

    @Test
    fun overheatingTriggersAt45DegreesRegardlessOfChargingState() {
        for (charging in listOf(false, true)) {
            assertNull(DiscordBatteryWarning.classifyOverheated(BatteryInfo(temperatureC = 44.9f, isCharging = charging)))
            assertEquals(
                DiscordBatteryWarning.OVERHEATED,
                DiscordBatteryWarning.classifyOverheated(BatteryInfo(temperatureC = 45f, isCharging = charging)))
            assertEquals(
                DiscordBatteryWarning.OVERHEATED,
                DiscordBatteryWarning.classifyOverheated(BatteryInfo(temperatureC = 50f, isCharging = charging)))
        }
        assertNull(DiscordBatteryWarning.classifyOverheated(BatteryInfo(temperatureC = Float.NaN)))
        assertFalse(DiscordBatteryWarning.hasTemperatureReading(BatteryInfo()))
    }

    @Test
    fun temperatureAndChargeAlertsCanCoexistAndResetIndependently() {
        val sample = BatteryInfo(voltageMv = 4100, level = 92, temperatureC = 46f, isCharging = true)
        val charge = DiscordBatteryWarning.classify(sample)!!
        val heat = DiscordBatteryWarning.classifyOverheated(sample)!!
        val chargeTracker = DiscordBatteryAlertTracker()
        val heatTracker = DiscordBatteryAlertTracker()

        assertEquals(DiscordBatteryWarning.FILLED, charge)
        assertEquals(DiscordBatteryWarning.OVERHEATED, heat)
        assertTrue(chargeTracker.observe(charge))
        assertTrue(heatTracker.observe(heat))
        chargeTracker.markSent(charge)
        heatTracker.markSent(heat)
        assertFalse(chargeTracker.observe(charge))
        assertFalse(heatTracker.observe(heat))

        assertFalse(heatTracker.observe(null))
        assertTrue(heatTracker.observe(heat))
        assertFalse(chargeTracker.observe(charge))
    }

    @Test
    fun discordContentMentionsUserOnSeparateLine() {
        assertEquals("<@123456789>\nLow\nCritical\nNear full\nFilled",
            WebhookHelper.composeMessage("123456789", listOf("Low", "Critical", "Near full", "Filled")))
        assertEquals("<@123456789>", WebhookHelper.composeMessage("123456789", emptyList()))
        assertTrue(WebhookHelper.isValidUserId("123456789"))
        assertFalse(WebhookHelper.isValidUserId(""))
        assertFalse(WebhookHelper.isValidUserId("username"))
        assertFalse(WebhookHelper.isValidUserId("@everyone"))
    }
}
