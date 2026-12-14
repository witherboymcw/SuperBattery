package com.witherboymcw.superbattery.core

import com.witherboymcw.superbattery.R

/**
 * Centralized palette and threshold state resolvers for battery, voltage, RAM, and temperature metrics.
 */
object MetricColors {
    const val COLOR_GREEN: Int = -16718218
    const val COLOR_ORANGE: Int = 0xFFFF9100.toInt()
    const val COLOR_AMBER: Int = 0xFFFFB300.toInt()
    const val COLOR_RED: Int = 0xFFFF5252.toInt()
    const val COLOR_BLUE: Int = 0xFF007AFF.toInt()
    const val COLOR_GRAY: Int = 0xFF8E8E93.toInt()

    /**
     * 3-tier color logic for voltage graph points/samples:
     * - >= 20%: Green
     * - 11..19%: Amber
     * - <= 10%: Red
     */
    fun getBatteryColor(percent: Int): Int = when {
        percent >= 20 -> COLOR_GREEN
        percent <= 10 -> COLOR_RED
        else -> COLOR_AMBER
    }

    /**
     * 4-tier status color logic for the battery card ring and widget battery percentages:
     * - > 50%: Green
     * - 21..50%: Amber
     * - 11..20%: Orange
     * - <= 10%: Red
     */
    fun getBatteryStatusColor(percent: Int): Int = when {
        percent > 50 -> COLOR_GREEN
        percent in (21..50) -> COLOR_AMBER
        percent in (11..20) -> COLOR_ORANGE
        else -> COLOR_RED
    }

    fun getRamColor(usedPercent: Float): Int = when {
        usedPercent >= 90f -> COLOR_RED
        usedPercent >= 80f -> COLOR_AMBER
        else -> COLOR_GREEN
    }

    fun getTemperatureColor(celsius: Float): Int = when {
        celsius <= 40f -> COLOR_GREEN
        celsius < 45f -> COLOR_AMBER
        else -> COLOR_RED
    }

    fun getTemperatureStatusRes(celsius: Float): Int = when {
        celsius <= 40f -> R.string.temp_status_nominal
        celsius < 45f -> R.string.temp_status_hot
        else -> R.string.temp_status_critical
    }
}
