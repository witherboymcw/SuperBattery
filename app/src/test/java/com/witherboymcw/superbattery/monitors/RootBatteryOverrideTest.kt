package com.witherboymcw.superbattery.monitors

import com.witherboymcw.superbattery.awareness.BatteryMath
import com.witherboymcw.superbattery.widgets.BatteryWidget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RootBatteryOverrideTest {

    @Test
    fun testBatteryInfoStructuralEquality() {
        val info1 = BatteryInfo(voltageMv = 3876, temperatureC = 35.2f, level = 85, scale = 100, status = 2, isCharging = true)
        val info2 = BatteryInfo(voltageMv = 3876, temperatureC = 35.2f, level = 85, scale = 100, status = 2, isCharging = true)
        val info3 = BatteryInfo(voltageMv = 3876, temperatureC = 35.2f, level = 86, scale = 100, status = 2, isCharging = true)

        assertEquals(info1, info2)
        assertEquals(info1.hashCode(), info2.hashCode())
        assertNotEquals(info1, info3)
    }

    @Test
    fun testCriticalBatteryLevelPredicate() {
        val isCritical5 = BatteryWidget.isBatteryLevelCritical(voltageMv = 3600, percent = 5)
        val isCritical10 = BatteryWidget.isBatteryLevelCritical(voltageMv = 3650, percent = 10)
        val isCritical11 = BatteryWidget.isBatteryLevelCritical(voltageMv = 3700, percent = 11)
        val isCriticalUninitialized = BatteryWidget.isBatteryLevelCritical(voltageMv = 0, percent = 5)

        assertTrue(isCritical5)
        assertTrue(isCritical10)
        assertFalse(isCritical11)
        assertFalse(isCriticalUninitialized)
    }

    @Test
    fun testPercentageCalculationAndClamping() {
        val p100 = BatteryMath.calculatePercentage(4150)
        val p0 = BatteryMath.calculatePercentage(3500)
        val pMid = BatteryMath.calculatePercentage(3876)

        assertEquals(100, p100)
        assertEquals(0, p0)
        assertTrue(pMid in 1..99)
    }

    @Test
    fun test60SecondLowestVoltageWindow() {
        BatteryMath.resetForTesting()
        val v1 = BatteryMath.getLowestVoltageIn60sWindow(3900, 1000L)
        assertEquals(3900, v1)

        val v2 = BatteryMath.getLowestVoltageIn60sWindow(3800, 2000L)
        assertEquals(3800, v2)

        val v3 = BatteryMath.getLowestVoltageIn60sWindow(3950, 10000L)
        assertEquals(3800, v3)

        val v4 = BatteryMath.getLowestVoltageIn60sWindow(3950, 70000L)
        assertEquals(3950, v4)
    }

    @Test
    fun testRootBatteryOverrideStateReset() {
        RootBatteryOverrideManager.resetInternalStateForTesting()
        assertEquals(-1, RootBatteryOverrideManager.getLastOverriddenPercentageForTesting())
    }
}
