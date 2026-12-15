package com.witherboymcw.superbattery.discord

import com.witherboymcw.superbattery.R
import com.witherboymcw.superbattery.monitors.BatteryInfo
import com.witherboymcw.superbattery.settings.AppPreferences

internal enum class DiscordWarningGroup { LOW_BATTERY, FULL_BATTERY, TEMPERATURE, VOLTAGE }

internal enum class DiscordBatteryWarning(val messageRes: Int, val group: DiscordWarningGroup, val severity: Int) {
    LOW(R.string.discord_message_low_battery, DiscordWarningGroup.LOW_BATTERY, 1),
    CRITICAL(R.string.discord_message_critical_battery, DiscordWarningGroup.LOW_BATTERY, 2),
    NEAR_FULL(R.string.discord_message_near_full_battery, DiscordWarningGroup.FULL_BATTERY, 1),
    FILLED(R.string.discord_message_filled_battery, DiscordWarningGroup.FULL_BATTERY, 2),
    OVERHEATED(R.string.discord_message_overheated_battery, DiscordWarningGroup.TEMPERATURE, 1),
    OVERVOLTAGED(R.string.discord_message_overvoltaged_battery, DiscordWarningGroup.VOLTAGE, 1);

    companion object {
        fun hasVoltageReading(info: BatteryInfo): Boolean = info.voltageMv > 0

        fun hasChargeReading(info: BatteryInfo): Boolean =
            hasVoltageReading(info) && info.level in 0..100

        fun hasTemperatureReading(info: BatteryInfo): Boolean =
            info.temperatureC.isFinite() && info.temperatureC > 0f

        fun classify(info: BatteryInfo): DiscordBatteryWarning? {
            if (!hasChargeReading(info)) return null
            return if (info.isCharging) {
                when {
                    info.level >= 92 -> FILLED
                    info.level >= 85 -> NEAR_FULL
                    else -> null
                }
            } else {
                when {
                    info.voltageMv <= 3400 || info.level <= 10 -> CRITICAL
                    info.level <= 20 -> LOW
                    else -> null
                }
            }
        }

        fun classifyOverheated(info: BatteryInfo): DiscordBatteryWarning? =
            if (hasTemperatureReading(info) && info.temperatureC >= 45f) OVERHEATED else null

        /** User-configured voltage triggers, expressed in mV per cell. */
        fun overvoltageThresholdMv(batteryType: String): Int? = when (batteryType) {
            AppPreferences.BATTERY_TYPE_32V -> 3620
            AppPreferences.BATTERY_TYPE_37V -> 4220
            AppPreferences.BATTERY_TYPE_385V -> 4420
            else -> null
        }

        fun classifyOvervoltaged(info: BatteryInfo, batteryType: String, isDualCell: Boolean = false): DiscordBatteryWarning? {
            if (!hasVoltageReading(info)) return null
            val thresholdMv = overvoltageThresholdMv(batteryType) ?: return null
            // Follow the existing power calculation's convention: a dual-cell reading
            // of at least 5500 mV represents the whole pack, not a single cell.
            val reportedThreshold = if (isDualCell && info.voltageMv >= 5500) thresholdMv * 2 else thresholdMv
            return if (info.voltageMv >= reportedThreshold) OVERVOLTAGED else null
        }

        fun selected(low: Boolean, full: Boolean, overheated: Boolean, overvoltaged: Boolean): List<DiscordBatteryWarning> =
            entries.filter {
                when (it.group) {
                    DiscordWarningGroup.LOW_BATTERY -> low
                    DiscordWarningGroup.FULL_BATTERY -> full
                    DiscordWarningGroup.TEMPERATURE -> overheated
                    DiscordWarningGroup.VOLTAGE -> overvoltaged
                }
            }
    }
}

/** Send each severity once per uninterrupted warning episode, independently for charge, heat and voltage. */
internal class DiscordBatteryAlertTracker {
    private var group: DiscordWarningGroup? = null
    private var sentSeverity = 0

    fun observe(warning: DiscordBatteryWarning?): Boolean {
        if (warning?.group != group) {
            group = warning?.group
            sentSeverity = 0
        }
        return warning != null && warning.severity > sentSeverity
    }

    fun markSent(warning: DiscordBatteryWarning) {
        sentSeverity = maxOf(sentSeverity, warning.severity)
    }
}
