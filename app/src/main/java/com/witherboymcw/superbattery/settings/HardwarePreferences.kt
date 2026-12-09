package com.witherboymcw.superbattery.settings

import android.os.Bundle
import android.view.View
import android.widget.CheckBox
import android.widget.ImageView
import android.widget.TextView
import com.witherboymcw.superbattery.MainActivity
import com.witherboymcw.superbattery.R
import com.witherboymcw.superbattery.ui.CheckboxItemSpec
import com.witherboymcw.superbattery.ui.SimpleCheckboxCard

class HardwarePreferences(private val activity: MainActivity) {

    companion object {
        const val KEY_HARDWARE_PREFERENCES_DROPDOWN_OPEN = "hardware_preferences_dropdown_open"
    }

    fun bind(savedInstanceState: Bundle?, onHardwarePrefChanged: () -> Unit) {
        val header = activity.findViewById<View>(R.id.header_hardware_preferences)
        val dropdown = activity.findViewById<View>(R.id.dropdown_hardware_preferences)
        val arrow = activity.findViewById<ImageView>(R.id.arrow_hardware_preferences)
        val summaryText = activity.findViewById<TextView>(R.id.selected_hardware_preferences_text)

        val cbUseSuperBatt = activity.findViewById<CheckBox>(R.id.cb_use_super_battery)
        val cbDualCell = activity.findViewById<CheckBox>(R.id.cb_dual_cell_battery)
        val cbRootHotspot = activity.findViewById<CheckBox>(R.id.cb_root_hotspot_monitor)
        val cbRootOverrideSystemBattery = activity.findViewById<CheckBox>(R.id.cb_root_override_system_battery)

        val isUseSuperBatt = AppPreferences.isUseSuperBatteryCounter(activity)
        val isDualCell = AppPreferences.isDualCellBattery(activity)
        val isRootHotspot = AppPreferences.isRootHotspotMonitorEnabled(activity)
        val isRootOverrideSystemBattery = AppPreferences.isRootOverrideSystemBatteryEnabled(activity)

        if (isRootOverrideSystemBattery) {
            cbUseSuperBatt?.isChecked = true
            cbUseSuperBatt?.isEnabled = false
        }

        val items = listOf(
            CheckboxItemSpec(
                checkBox = cbUseSuperBatt,
                initialChecked = isRootOverrideSystemBattery || isUseSuperBatt,
                onCheckedChange = { isChecked ->
                    AppPreferences.setUseSuperBatteryCounter(activity, isChecked)
                    onHardwarePrefChanged()
                }
            ),
            CheckboxItemSpec(
                checkBox = cbDualCell,
                initialChecked = isDualCell,
                onCheckedChange = { isChecked ->
                    AppPreferences.setDualCellBattery(activity, isChecked)
                    onHardwarePrefChanged()
                }
            ),
            CheckboxItemSpec(
                checkBox = cbRootHotspot,
                initialChecked = isRootHotspot,
                onCheckedChange = { isChecked ->
                    AppPreferences.setRootHotspotMonitorEnabled(activity, isChecked)
                    com.witherboymcw.superbattery.monitors.HotspotRootMonitor.evaluateSettings()
                    onHardwarePrefChanged()
                }
            ),
            CheckboxItemSpec(
                checkBox = cbRootOverrideSystemBattery,
                initialChecked = isRootOverrideSystemBattery,
                onCheckedChange = { isChecked ->
                    if (isChecked) {
                        cbUseSuperBatt?.isChecked = true
                        cbUseSuperBatt?.isEnabled = false
                        AppPreferences.setUseSuperBatteryCounter(activity, true)
                    } else {
                        cbUseSuperBatt?.isEnabled = true
                    }
                    AppPreferences.setRootOverrideSystemBatteryEnabled(activity, isChecked)
                    if (!isChecked) {
                        com.witherboymcw.superbattery.monitors.RootBatteryOverrideManager.resetSystemBattery(activity)
                    }
                    onHardwarePrefChanged()
                }
            )
        )

        SimpleCheckboxCard.bind(
            headerView = header,
            dropdownView = dropdown,
            arrowView = arrow,
            summaryTextView = summaryText,
            savedInstanceStateKey = KEY_HARDWARE_PREFERENCES_DROPDOWN_OPEN,
            savedInstanceState = savedInstanceState,
            items = items
        )
    }
}
