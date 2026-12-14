package com.witherboymcw.superbattery.settings

import android.app.Activity
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.SeekBar
import android.widget.TextView
import com.witherboymcw.superbattery.R
import com.witherboymcw.superbattery.cards.SimpleSeekbarCard
import java.util.Locale

object BackgroundUpdateInterval {
    const val MAX_SECONDS = 3600

    internal fun format(seconds: Int): String {
        val value = seconds.coerceIn(0, MAX_SECONDS)
        return String.format(Locale.ROOT, "%d:%02d:%02d", value / 3600, value / 60 % 60, value % 60)
    }

    fun updateVisibility(activity: Activity) {
        val card = activity.findViewById<View>(R.id.card_background_update_interval) ?: return
        val section = SettingsSection.BACKGROUND_UPDATE
        val dropdown = activity.findViewById<View>(section.dropdownId)
        val valueText = activity.findViewById<TextView>(R.id.card_simple_seekbar_value)
        val isUseSuper = AppPreferences.isUseSuperBatteryCounter(activity)

        if (!isUseSuper) {
            AppPreferences.setBackgroundUpdateIntervalSeconds(activity, 0)
            card.visibility = View.GONE
            dropdown?.visibility = View.GONE
            val controls = dropdown?.findViewById<View>(R.id.seekbar_controls)
            if (controls != null) {
                val seekBar = controls.findViewById<SeekBar>(R.id.card_simple_seekbar_seekbar)
                seekBar?.progress = 0
            }
            valueText?.text = format(0)

            val settingsDetailTitle = activity.findViewById<TextView>(R.id.settings_detail_title)
            if (settingsDetailTitle != null && settingsDetailTitle.text == activity.getString(section.titleRes)) {
                activity.findViewById<View>(SettingsSection.LANGUAGE.headerId)?.performClick()
            }
        } else {
            card.visibility = View.VISIBLE
        }
    }

    fun bind(activity: Activity, savedInstanceState: Bundle?) {
        val section = SettingsSection.BACKGROUND_UPDATE
        val header = activity.findViewById<View>(section.headerId) ?: return
        val dropdown = activity.findViewById<View>(section.dropdownId) ?: return
        val arrow = header.findViewById<ImageView>(section.arrowId)
        val valueText = header.findViewById<TextView>(R.id.card_simple_seekbar_value)
        fun update(seconds: Int) {
            AppPreferences.setBackgroundUpdateIntervalSeconds(activity, seconds.coerceIn(0, MAX_SECONDS))
        }

        SimpleSeekbarCard.bind(
            headerView = header,
            dropdownView = dropdown,
            arrowView = arrow,
            valueTextView = valueText,
            savedInstanceStateKey = section.stateKey,
            savedInstanceState = savedInstanceState,
            currentValue = AppPreferences.getBackgroundUpdateIntervalSeconds(activity),
            max = MAX_SECONDS,
            minLabel = activity.getString(R.string.background_update_interval_off),
            maxLabel = activity.getString(R.string.background_update_interval_one_hour),
            valueFormatter = ::format,
            onProgressUpdate = ::update,
            onCommit = ::update,
        )

        updateVisibility(activity)
    }
}
