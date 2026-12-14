package com.witherboymcw.superbattery.settings

import android.content.Context
import androidx.annotation.IdRes
import androidx.annotation.StringRes
import com.witherboymcw.superbattery.R

enum class SettingsSection(
    @param:IdRes val headerId: Int,
    @param:IdRes val dropdownId: Int,
    @param:IdRes val arrowId: Int,
    @param:StringRes val titleRes: Int,
    @param:StringRes val subtitleRes: Int,
    @param:IdRes val summaryId: Int?,
    val stateKey: String,
) {
    LANGUAGE(R.id.header_language, R.id.dropdown_language, R.id.arrow_language, R.string.language, R.string.language_subtitle, R.id.selected_language_text, "language_dropdown_open"),
    PERMISSIONS(R.id.header_super_permissions, R.id.dropdown_super_permissions, R.id.arrow_super_permissions, R.string.super_permissions_header, R.string.super_permissions_subtitle, R.id.selected_super_permissions_text, "super_permissions_dropdown_open"),
    FREQUENCY(R.id.header_update_frequency, R.id.dropdown_update_frequency, R.id.arrow_update_frequency, R.string.update_frequency, R.string.update_frequency_subtitle, R.id.selected_frequency_text, "frequency_dropdown_open"),
    BACKGROUND_UPDATE(R.id.card_simple_seekbar_header, R.id.card_simple_seekbar_dropdown, R.id.card_simple_seekbar_arrow, R.string.background_update_interval, R.string.background_update_interval_subtitle, R.id.card_simple_seekbar_value, "background_update_interval_dropdown_open"),
    THEME(R.id.header_theme, R.id.dropdown_theme, R.id.arrow_theme, R.string.theme_header, R.string.theme_subtitle, R.id.selected_theme_text, "theme_dropdown_open"),
    HARDWARE(R.id.header_hardware_preferences, R.id.dropdown_hardware_preferences, R.id.arrow_hardware_preferences, R.string.hardware_preferences, R.string.hardware_preferences_subtitle, R.id.selected_hardware_preferences_text, "hardware_preferences_dropdown_open"),
    VOLTAGE_UNIT(R.id.header_voltage_unit, R.id.dropdown_voltage_unit, R.id.arrow_voltage_unit, R.string.voltage_unit_header, R.string.voltage_unit_subtitle, R.id.selected_voltage_unit_text, "voltage_unit_dropdown_open"),
    RAM_UNIT(R.id.header_ram_unit, R.id.dropdown_ram_unit, R.id.arrow_ram_unit, R.string.ram_unit_header, R.string.ram_unit_subtitle, R.id.selected_ram_unit_text, "ram_unit_dropdown_open"),
    TEMP_UNIT(R.id.header_temp_unit, R.id.dropdown_temp_unit, R.id.arrow_temp_unit, R.string.temp_unit_header, R.string.temp_unit_subtitle, R.id.selected_temp_unit_text, "temp_unit_dropdown_open"),
    BATTERY_TYPE(R.id.header_battery_type, R.id.dropdown_battery_type, R.id.arrow_battery_type, R.string.battery_type_header, R.string.battery_type_subtitle, R.id.selected_battery_type_text, "battery_type_dropdown_open"),
    DISCORD_PING_INFO(R.id.header_discord_ping_info, R.id.dropdown_discord_ping_info, R.id.arrow_discord_ping_info, R.string.discord_ping_info_header, R.string.discord_ping_info_subtitle, R.id.selected_discord_ping_info_text, "discord_ping_info_dropdown_open"),
    DISCORD_WARNINGS(R.id.header_discord_warnings, R.id.dropdown_discord_warnings, R.id.arrow_discord_warnings, R.string.discord_warnings_header, R.string.discord_warnings_subtitle, R.id.selected_discord_warnings_text, "discord_warnings_dropdown_open"),
    THICK_CHIN(R.id.header_thick_chin, R.id.dropdown_thick_chin, R.id.arrow_thick_chin, R.string.thick_chin_header, R.string.thick_chin_subtitle, R.id.selected_thick_chin_text, "key_thick_chin_dropdown_open"),
    NOTCH(R.id.header_notch, R.id.dropdown_notch, R.id.arrow_notch, R.string.notch_header, R.string.notch_subtitle, R.id.selected_notch_text, "key_notch_dropdown_open"),
    ASSUME_OLED(R.id.header_assume_oled, R.id.dropdown_assume_oled, R.id.arrow_assume_oled, R.string.assume_oled_header, R.string.assume_oled_subtitle, R.id.selected_assume_oled_text, "key_assume_oled_dropdown_open")
}

data class OptionSpec<T>(
    @param:IdRes val radioId: Int,
    val value: T,
    @param:StringRes val labelRes: Int,
    @param:StringRes val summaryRes: Int,
)

class OptionCardSpec<T>(
    val section: SettingsSection,
    val emoji: String,
    @param:IdRes val radioGroupId: Int,
    val options: List<OptionSpec<T>>,
    val read: (Context) -> T,
    val write: (Context, T) -> Unit,
)
