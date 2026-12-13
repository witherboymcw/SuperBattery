package com.witherboymcw.superbattery.screens.settings

import androidx.activity.ComponentActivity
import androidx.appcompat.app.AlertDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.witherboymcw.superbattery.R
import com.witherboymcw.superbattery.settings.AppPreferences
import com.witherboymcw.superbattery.settings.OptionSpec
import com.witherboymcw.superbattery.settings.batteryTypeOptions

/**
 * The warning stays disabled during this flow. Only an explicit selection of a
 * known battery type can enable it. Every step replaces the previous dialog.
 */
internal class OvervoltageSetupDialogs(
    private val activity: ComponentActivity,
    private val onBatteryTypeSelected: (OptionSpec<String>) -> Unit,
) {
    private var activeDialog: AlertDialog? = null

    fun showBatteryTypePicker() {
        val labels = batteryTypeOptions.map { activity.getString(it.labelRes) }.toTypedArray()
        show(
            MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.overvoltage_setup_select_title)
                .setItems(labels) { dialog, index ->
                    dialog.dismiss()
                    val option = batteryTypeOptions[index]
                    val (_, value, _, _) = option
                    if (AppPreferences.isKnownBatteryType(value)) {
                        onBatteryTypeSelected(option)
                    } else {
                        showModdedBatteryQuestion()
                    }
                },
        )
    }

    private fun showModdedBatteryQuestion() {
        show(
            MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.overvoltage_setup_modded_question)
                .setPositiveButton(R.string.overvoltage_setup_yes) { dialog, _ ->
                    dialog.dismiss()
                    showModdedBatteryInstructions()
                }
                .setNegativeButton(R.string.overvoltage_setup_no) { dialog, _ ->
                    dialog.dismiss()
                    showStockBatteryInstructions()
                },
        )
    }

    private fun showModdedBatteryInstructions() {
        show(
            MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.overvoltage_setup_identify_title)
                .setMessage(R.string.overvoltage_setup_modded_instructions)
                .setPositiveButton(R.string.overvoltage_setup_choose_now) { dialog, _ ->
                    dialog.dismiss()
                    showBatteryTypePicker()
                }
                .setNegativeButton(R.string.overvoltage_setup_ok, null),
        )
    }

    private fun showStockBatteryInstructions() {
        show(
            MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.overvoltage_setup_identify_title)
                .setMessage(R.string.overvoltage_setup_stock_instructions)
                .setPositiveButton(R.string.overvoltage_setup_choose_now) { dialog, _ ->
                    dialog.dismiss()
                    showBatteryTypePicker()
                }
                .setNegativeButton(R.string.overvoltage_setup_ok, null),
        )
    }

    private fun show(builder: MaterialAlertDialogBuilder) {
        dismiss()
        if (activity.isFinishing || activity.isDestroyed) return
        val dialog = builder.setCancelable(true).create()
        dialog.setCanceledOnTouchOutside(true)
        dialog.setOnDismissListener {
            if (activeDialog === dialog) activeDialog = null
        }
        activeDialog = dialog
        dialog.show()
    }

    fun dismiss() {
        activeDialog?.dismiss()
        activeDialog = null
    }
}
