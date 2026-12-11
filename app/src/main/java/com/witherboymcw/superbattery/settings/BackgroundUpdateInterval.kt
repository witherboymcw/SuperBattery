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

    fun bind(activity: Activity, savedInstanceState: Bundle?) {
        val section = SettingsSection.BACKGROUND_UPDATE
        val header = activity.findViewById<View>(section.headerId) ?: return
        val dropdown = activity.findViewById<View>(section.dropdownId) ?: return
        val arrow = header.findViewById<ImageView>(section.arrowId)
        val valueText = header.findViewById<TextView>(R.id.card_simple_seekbar_value)
        val seekBar = dropdown.findViewById<SeekBar>(R.id.card_simple_seekbar_seekbar)

        header.findViewById<TextView>(R.id.card_simple_seekbar_title).setText(section.titleRes)
        header.findViewById<TextView>(R.id.card_simple_seekbar_subtitle)
            .setText(R.string.background_update_interval_subtitle)
        arrow.contentDescription = activity.getString(section.titleRes)
        seekBar.contentDescription = activity.getString(section.titleRes)
        seekBar.max = MAX_SECONDS
        seekBar.keyProgressIncrement = 1

        fun update(seconds: Int) {
            val interval = seconds.coerceIn(0, MAX_SECONDS)
            seekBar.progress = interval
            valueText.text = format(interval)
            AppPreferences.setBackgroundUpdateIntervalSeconds(activity, interval)
        }

        SimpleSeekbarCard.bind(
            headerView = header,
            dropdownView = dropdown,
            arrowView = arrow,
            valueTextView = valueText,
            seekBar = seekBar,
            savedInstanceStateKey = section.stateKey,
            savedInstanceState = savedInstanceState,
            currentValue = AppPreferences.getBackgroundUpdateIntervalSeconds(activity),
            valueFormatter = ::format,
            onProgressUpdate = ::update,
            onCommit = ::update
        )

        val getCurrent = { seekBar.progress }
        SimpleSeekbarCard.setupRepeatButton(dropdown.findViewById(R.id.btn_seekbar_minus_10), -10, ::update, getCurrent)
        SimpleSeekbarCard.setupRepeatButton(dropdown.findViewById(R.id.btn_seekbar_minus_1), -1, ::update, getCurrent)
        SimpleSeekbarCard.setupRepeatButton(dropdown.findViewById(R.id.btn_seekbar_plus_1), 1, ::update, getCurrent)
        SimpleSeekbarCard.setupRepeatButton(dropdown.findViewById(R.id.btn_seekbar_plus_10), 10, ::update, getCurrent)
    }
}
