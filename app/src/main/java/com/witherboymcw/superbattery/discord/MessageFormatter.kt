package com.witherboymcw.superbattery.discord

import android.content.Context
import com.witherboymcw.superbattery.monitors.BatteryInfo
import com.witherboymcw.superbattery.screens.settings.SettingsHelper

internal object MessageFormatter {
    fun formatWarning(
        context: Context,
        deviceName: String,
        warning: DiscordBatteryWarning,
        info: BatteryInfo,
    ): String {
        val localized = SettingsHelper.getLocalizedContext(context)
        return when (warning.group) {
            DiscordWarningGroup.TEMPERATURE -> {
                val temperature = SettingsHelper.formatDashboardTemperature(context, info.temperatureC)
                localized.getString(warning.messageRes, deviceName, temperature)
            }
            DiscordWarningGroup.VOLTAGE ->
                localized.getString(warning.messageRes, deviceName, info.voltageMv)
            else -> localized.getString(warning.messageRes, deviceName, info.voltageMv, info.level)
        }
    }

    fun composeMessage(userId: String, messages: List<String>): String =
        (listOf("<@${userId.trim()}>") + messages).joinToString("\n")
}
