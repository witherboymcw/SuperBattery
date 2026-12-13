package com.witherboymcw.superbattery.settings

import androidx.appcompat.app.AppCompatDelegate
import com.witherboymcw.superbattery.MainActivity
import com.witherboymcw.superbattery.ui.OledThemeAllInOne
import com.witherboymcw.superbattery.R
import com.witherboymcw.superbattery.core.LocaleManager
import com.witherboymcw.superbattery.core.SupportedLanguage

internal val batteryTypeOptions = listOf(
    OptionSpec(R.id.battery_type_other, AppPreferences.DEFAULT_BATTERY_TYPE, R.string.battery_type_other, R.string.summary_battery_type_other),
    OptionSpec(R.id.battery_type_32v, AppPreferences.BATTERY_TYPE_32V, R.string.battery_type_32v, R.string.summary_battery_type_32v),
    OptionSpec(R.id.battery_type_37v, AppPreferences.BATTERY_TYPE_37V, R.string.battery_type_37v, R.string.summary_battery_type_37v),
    OptionSpec(R.id.battery_type_385v, AppPreferences.BATTERY_TYPE_385V, R.string.battery_type_385v, R.string.summary_battery_type_385v),
)

val optionCards: List<OptionCardSpec<*>> = listOf(
    OptionCardSpec<String>(
        section = SettingsSection.LANGUAGE,
        emoji = "🌐",
        radioGroupId = R.id.language_radio_group,
        options = listOf(
            OptionSpec(R.id.lang_system, SupportedLanguage.SYSTEM.tag, R.string.at_system, R.string.summary_language_system),
            OptionSpec(R.id.lang_vietnamese, SupportedLanguage.VIETNAMESE.tag, R.string.language_vietnamese, R.string.summary_language_vietnamese),
            OptionSpec(R.id.lang_chinese_simplified, SupportedLanguage.CHINESE_SIMPLIFIED.tag, R.string.language_simplified_chinese, R.string.summary_language_simplified_chinese),
            OptionSpec(R.id.lang_english, SupportedLanguage.ENGLISH_US.tag, R.string.language_english_us, R.string.summary_language_english_us),
            OptionSpec(R.id.lang_english_uk, SupportedLanguage.ENGLISH_UK.tag, R.string.language_english_uk, R.string.summary_language_english_uk),
            OptionSpec(R.id.lang_brainrot, SupportedLanguage.BRAINROT.tag, R.string.language_brainrot, R.string.summary_language_brainrot),
        ),
        read = { context -> LocaleManager.normalizeLanguageTag(AppPreferences.getAppLanguage(context)) },
        write = { context, value ->
            if (context is MainActivity) {
                LocaleManager.setAppLanguage(context, value)
            }
        },
    ),
    OptionCardSpec<Long>(
        section = SettingsSection.FREQUENCY,
        emoji = "⏱️",
        radioGroupId = R.id.frequency_radio_group,
        options = listOf(
            OptionSpec(R.id.freq_screen, DashboardPolling.SCREEN, R.string.update_screen_refresh_rate, R.string.summary_update_screen_refresh_rate),
            OptionSpec(R.id.freq_30, DashboardPolling.THIRTY_HZ, R.string.update_thirty_per_second, R.string.summary_update_thirty_per_second),
            OptionSpec(R.id.freq_500, 500L, R.string.update_every_half_second, R.string.summary_update_every_half_second),
            OptionSpec(R.id.freq_1000, 1_000L, R.string.update_every_second, R.string.summary_update_every_second),
            OptionSpec(R.id.freq_2000, 2_000L, R.string.update_every_two_seconds, R.string.summary_update_every_two_seconds),
        ),
        read = { context -> AppPreferences.getRefreshIntervalMs(context) },
        write = { context, value ->
            AppPreferences.setRefreshIntervalMs(context, value)
            if (context is MainActivity) {
                context.refreshIntervalMs = value
            }
        },
    ),
    OptionCardSpec<String>(
        section = SettingsSection.THEME,
        emoji = "🎨",
        radioGroupId = R.id.theme_radio_group,
        options = listOf(
            OptionSpec(R.id.theme_system, "system", R.string.at_system, R.string.summary_theme_system),
            OptionSpec(R.id.theme_light, "light", R.string.theme_light, R.string.summary_theme_light),
            OptionSpec(R.id.theme_dark, "dark", R.string.theme_dark, R.string.summary_theme_dark),
            OptionSpec(R.id.theme_oled, "oled", R.string.theme_oled, R.string.summary_theme_oled),
        ),
        read = { context -> AppPreferences.getAppTheme(context) },
        write = { context, targetMode ->
            AppPreferences.setAppTheme(context, targetMode)
            val mode = when (targetMode) {
                "light" -> AppCompatDelegate.MODE_NIGHT_NO
                "dark", "oled" -> AppCompatDelegate.MODE_NIGHT_YES
                else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            }
            AppCompatDelegate.setDefaultNightMode(mode)
            if (context is MainActivity) context.recreate()
        },
    ),
    OptionCardSpec<String>(
        section = SettingsSection.VOLTAGE_UNIT,
        emoji = "⚡",
        radioGroupId = R.id.voltage_unit_radio_group,
        options = listOf(
            OptionSpec(R.id.voltage_unit_mv, "mv", R.string.voltage_unit_mv, R.string.summary_voltage_unit_mv),
            OptionSpec(R.id.voltage_unit_v, "v", R.string.voltage_unit_v, R.string.summary_voltage_unit_v),
        ),
        read = { context -> AppPreferences.getVoltageUnitCode(context) },
        write = { context, value ->
            AppPreferences.setVoltageUnitCode(context, value)
            if (context is MainActivity) {
                context.refreshWidgets()
            }
        },
    ),
    OptionCardSpec<String>(
        section = SettingsSection.RAM_UNIT,
        emoji = "💾",
        radioGroupId = R.id.ram_unit_radio_group,
        options = listOf(
            OptionSpec(R.id.ram_unit_mb, "mb", R.string.ram_unit_mb, R.string.summary_ram_unit_mb),
            OptionSpec(R.id.ram_unit_gb, "gb", R.string.ram_unit_gb, R.string.summary_ram_unit_gb),
        ),
        read = { context -> AppPreferences.getRamUnitCode(context) },
        write = { context, value ->
            AppPreferences.setRamUnitCode(context, value)
            if (context is MainActivity) {
                context.refreshWidgets()
            }
        },
    ),
    OptionCardSpec<String>(
        section = SettingsSection.TEMP_UNIT,
        emoji = "🌡️",
        radioGroupId = R.id.temp_unit_radio_group,
        options = listOf(
            OptionSpec(R.id.temp_unit_celsius, "celsius", R.string.temp_unit_celsius, R.string.summary_temp_unit_celsius),
            OptionSpec(R.id.temp_unit_fahrenheit, "fahrenheit", R.string.temp_unit_fahrenheit, R.string.summary_temp_unit_fahrenheit),
            OptionSpec(R.id.temp_unit_kelvin, "kelvin", R.string.temp_unit_kelvin, R.string.summary_temp_unit_kelvin),
        ),
        read = { context -> AppPreferences.getTempUnitCode(context) },
        write = { context, value ->
            AppPreferences.setTempUnitCode(context, value)
            if (context is MainActivity) {
                context.refreshWidgets()
            }
        },
    ),
    OptionCardSpec<String>(
        section = SettingsSection.BATTERY_TYPE,
        emoji = "🔋",
        radioGroupId = R.id.battery_type_radio_group,
        options = batteryTypeOptions,
        read = { context -> AppPreferences.getBatteryType(context) },
        write = { context, value -> AppPreferences.setBatteryType(context, value) },
    ),
    OptionCardSpec<String>(
        section = SettingsSection.ASSUME_OLED,
        emoji = "🖥️",
        radioGroupId = R.id.assume_oled_radio_group,
        options = listOf(
            OptionSpec(R.id.assume_oled_none, OledThemeAllInOne.OPTION_NONE, R.string.assume_oled_opt_none, R.string.summary_assume_oled_opt_none),
            OptionSpec(R.id.assume_oled_force_oled, OledThemeAllInOne.OPTION_OLED, R.string.assume_oled_opt_oled, R.string.summary_assume_oled_opt_oled),
            OptionSpec(R.id.assume_oled_not_oled, OledThemeAllInOne.OPTION_NOT_OLED, R.string.assume_oled_opt_not_oled, R.string.summary_assume_oled_opt_not_oled),
        ),
        read = { context -> AppPreferences.getAssumeOled(context) },
        write = { context, value ->
            AppPreferences.setAssumeOled(context, value)
            if (context is MainActivity) context.recreate()
        },
    ),
)
