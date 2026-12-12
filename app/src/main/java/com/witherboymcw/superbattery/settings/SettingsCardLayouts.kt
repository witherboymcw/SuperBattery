package com.witherboymcw.superbattery.settings

import android.app.Activity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioGroup
import android.widget.TextView
import com.witherboymcw.superbattery.R
import com.witherboymcw.superbattery.cards.SimpleCheckboxCard

/** Configures reusable layouts with section-specific IDs and localized content. */
internal object SettingsCardLayouts {
    fun prepare(activity: Activity) {
        SettingsSection.entries.forEach { spec ->
            val header = activity.findViewById<View>(spec.headerId) ?: return@forEach
            header.findViewById<TextView>(R.id.settings_card_title).setText(spec.titleRes)
            header.findViewById<TextView>(R.id.settings_card_subtitle).setText(spec.subtitleRes)
            val arrow = header.findViewById<ImageView>(R.id.settings_card_arrow)
                ?: header.findViewById<ImageView>(spec.arrowId)
            arrow.id = spec.arrowId
            arrow.contentDescription = activity.getString(spec.titleRes)
            val summary = header.findViewById<TextView>(R.id.settings_card_value)
                ?: spec.summaryId?.let { header.findViewById<TextView>(it) }
            if (spec.summaryId == null) {
                summary?.visibility = View.GONE
            } else {
                summary?.id = spec.summaryId
            }
        }

        optionCards.forEach { spec ->
            val dropdown = activity.findViewById<View>(spec.section.dropdownId) ?: return@forEach
            val group = dropdown.findViewById<RadioGroup>(R.id.card_simple_option_radio_group)
                ?: dropdown.findViewById<RadioGroup>(spec.radioGroupId)
            group.id = spec.radioGroupId
        }

        activity.findViewById<View>(R.id.dropdown_discord_ping_info)
            ?.findViewById<LinearLayout>(R.id.card_simple_string_inputs_container)
            ?.id = R.id.discord_ping_info_inputs_container

        SimpleCheckboxCard.populateRows(activity.findViewById(R.id.dropdown_super_permissions), listOf(
            R.id.cb_permission_post_notifications to R.string.perm_post_notifications,
            R.id.cb_permission_notification_access to R.string.perm_notification_access,
            R.id.cb_permission_phone_state to R.string.perm_phone_state,
            R.id.cb_permission_overlay to R.string.perm_overlay,
        ))

        SimpleCheckboxCard.populateRows(activity.findViewById(R.id.dropdown_discord_warnings), listOf(
            R.id.cb_discord_notify_low_battery to R.string.discord_notify_low_battery,
            R.id.cb_discord_notify_full_battery to R.string.discord_notify_full_battery,
            R.id.cb_discord_notify_overheated_battery to R.string.discord_notify_overheated_battery,
            R.id.cb_discord_notify_overvoltaged_battery to R.string.discord_notify_overvoltaged_battery,
        ))

        SimpleCheckboxCard.populateRows(activity.findViewById(R.id.dropdown_hardware_preferences), listOf(
            R.id.cb_use_super_battery to R.string.use_super_battery_counter,
            R.id.cb_root_override_system_battery to R.string.root_override_system_battery,
            R.id.cb_update_dashboard_faster to R.string.update_dashboard_faster,
            R.id.cb_dual_cell_battery to R.string.dual_serial_cell_battery,
            R.id.cb_root_hotspot_monitor to R.string.root_count_clients_without_notification,
        ))
    }
}
