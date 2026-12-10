package com.witherboymcw.superbattery.core

import com.witherboymcw.superbattery.awareness.BatteryMath
import org.junit.Assert.assertEquals
import org.junit.Test

class MetricColorsTest {

    @Test
    fun testBatteryStatus4TierColors() {
        // Tier 4 / Normal (> 50%) -> Green
        assertEquals(MetricColors.COLOR_GREEN, MetricColors.getBatteryStatusColor(100))
        assertEquals(MetricColors.COLOR_GREEN, MetricColors.getBatteryStatusColor(51))

        // Tier 2 / Moderate (21..50%) -> Yellow
        assertEquals(MetricColors.COLOR_YELLOW, MetricColors.getBatteryStatusColor(50))
        assertEquals(MetricColors.COLOR_YELLOW, MetricColors.getBatteryStatusColor(21))

        // Tier 1 / Warning (11..20%) -> Orange
        assertEquals(MetricColors.COLOR_ORANGE, MetricColors.getBatteryStatusColor(20))
        assertEquals(MetricColors.COLOR_ORANGE, MetricColors.getBatteryStatusColor(11))

        // Tier 0 / Critical (<= 10%) -> Red
        assertEquals(MetricColors.COLOR_RED, MetricColors.getBatteryStatusColor(10))
        assertEquals(MetricColors.COLOR_RED, MetricColors.getBatteryStatusColor(1))
        assertEquals(MetricColors.COLOR_RED, MetricColors.getBatteryStatusColor(0))
        assertEquals(MetricColors.COLOR_RED, MetricColors.getBatteryStatusColor(-1))
    }

    @Test
    fun testBatteryVoltage3TierColors() {
        // >= 20% -> Green
        assertEquals(MetricColors.COLOR_GREEN, MetricColors.getBatteryColor(100))
        assertEquals(MetricColors.COLOR_GREEN, MetricColors.getBatteryColor(20))

        // 11..19% -> Amber
        assertEquals(MetricColors.COLOR_AMBER, MetricColors.getBatteryColor(19))
        assertEquals(MetricColors.COLOR_AMBER, MetricColors.getBatteryColor(11))

        // <= 10% -> Red
        assertEquals(MetricColors.COLOR_RED, MetricColors.getBatteryColor(10))
        assertEquals(MetricColors.COLOR_RED, MetricColors.getBatteryColor(0))
    }

    @Test
    fun testBatteryMathPercentageColorDelegation() {
        assertEquals(MetricColors.COLOR_GREEN, BatteryMath.percentageColor(85))
        assertEquals(MetricColors.COLOR_GREEN, BatteryMath.percentageColor(51))
        assertEquals(MetricColors.COLOR_YELLOW, BatteryMath.percentageColor(50))
        assertEquals(MetricColors.COLOR_YELLOW, BatteryMath.percentageColor(21))
        assertEquals(MetricColors.COLOR_ORANGE, BatteryMath.percentageColor(20))
        assertEquals(MetricColors.COLOR_ORANGE, BatteryMath.percentageColor(11))
        assertEquals(MetricColors.COLOR_RED, BatteryMath.percentageColor(10))
        assertEquals(MetricColors.COLOR_RED, BatteryMath.percentageColor(0))
    }
}
