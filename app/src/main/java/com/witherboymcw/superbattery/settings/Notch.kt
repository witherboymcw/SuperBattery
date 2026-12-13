package com.witherboymcw.superbattery.settings

import android.content.SharedPreferences
import android.os.Bundle
import android.os.Handler
import android.os.Looper

import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.RadioGroup
import android.widget.SeekBar
import android.widget.TextView
import com.witherboymcw.superbattery.MainActivity
import com.witherboymcw.superbattery.R
import com.witherboymcw.superbattery.awareness.NotchAwareness
import com.witherboymcw.superbattery.cards.SimpleSeekbarCard
import com.witherboymcw.superbattery.cards.SimpleOptionCard

class Notch(private val activity: MainActivity) {

    companion object {
        const val KEY_NOTCH_DROPDOWN_OPEN = "key_notch_dropdown_open"
    }

    private val commitHandler = Handler(Looper.getMainLooper())

    private var headerNotch: View? = null
    private var dropdownNotch: View? = null
    private var arrowNotch: ImageView? = null
    private var selectedNotchText: TextView? = null

    private var prefListener: SharedPreferences.OnSharedPreferenceChangeListener? = null

    fun bind(savedInstanceState: Bundle?) {
        headerNotch = activity.findViewById(R.id.header_notch)
        dropdownNotch = activity.findViewById(R.id.dropdown_notch)
        arrowNotch = activity.findViewById(R.id.arrow_notch)
        selectedNotchText = activity.findViewById(R.id.selected_notch_text)

        val notchModeGroup = activity.findViewById<RadioGroup>(R.id.notch_mode_radio_group)
        val notchPosContainer = activity.findViewById<View>(R.id.notch_position_container)
        val notchPosGroup = activity.findViewById<RadioGroup>(R.id.notch_position_radio_group)
        val btnSetNotchPos = activity.findViewById<Button>(R.id.btn_set_notch_position)

        // Each nested slider reuses the same seekbar controls as standalone cards.
        val selectedNotchSizeText = activity.findViewById<TextView>(R.id.selected_notch_size_text)
        val sizeControls = activity.findViewById<View>(R.id.notch_size_controls)
        val notchSizeSeekBar = sizeControls?.findViewById<SeekBar>(R.id.card_simple_seekbar_seekbar)
        val selectedNotchPillText = activity.findViewById<TextView>(R.id.selected_notch_pill_text)
        val pillControls = activity.findViewById<View>(R.id.notch_pill_controls)
        val notchPillSeekBar = pillControls?.findViewById<SeekBar>(R.id.card_simple_seekbar_seekbar)

        val prefs = AppPreferences.getPreferences(activity)

        if (headerNotch != null && dropdownNotch != null && arrowNotch != null && selectedNotchText != null) {

            fun syncSeekBars() {
                val mode = AppPreferences.getNotchCustomMode(activity, NotchAwareness.MODE_SYSTEM)
                selectedNotchText?.text = when (mode) {
                    NotchAwareness.MODE_FORCE -> activity.getString(R.string.summary_notch_mode_force)
                    NotchAwareness.MODE_IGNORE -> activity.getString(R.string.summary_notch_mode_ignore)
                    else -> activity.getString(R.string.summary_notch_mode_system)
                }
                notchPosContainer?.visibility = if (mode == NotchAwareness.MODE_FORCE) View.VISIBLE else View.GONE

                val isCenter = AppPreferences.isNotchCenter(activity)
                if (isCenter) {
                    notchPosGroup?.check(R.id.notch_pos_center)
                } else {
                    notchPosGroup?.check(R.id.notch_pos_not_center)
                }

                val sizeDp = AppPreferences.getNotchRadius(activity, NotchAwareness.DEFAULT_NOTCH_RADIUS)
                selectedNotchSizeText?.text = activity.getString(R.string.summary_notch_size, sizeDp.toInt())
                if (notchSizeSeekBar?.progress != sizeDp.toInt()) {
                    notchSizeSeekBar?.progress = sizeDp.toInt()
                }

                val pillDp = AppPreferences.getNotchPillWidth(activity, NotchAwareness.DEFAULT_NOTCH_PILL_WIDTH)
                selectedNotchPillText?.text = activity.getString(R.string.summary_notch_pill, pillDp.toInt())
                if (notchPillSeekBar?.progress != pillDp.toInt()) {
                    notchPillSeekBar?.progress = pillDp.toInt()
                }
            }

            notchModeGroup?.setOnCheckedChangeListener(null)
            notchModeGroup?.check(when (AppPreferences.getNotchCustomMode(activity, NotchAwareness.MODE_SYSTEM)) {
                NotchAwareness.MODE_FORCE -> R.id.notch_mode_force
                NotchAwareness.MODE_IGNORE -> R.id.notch_mode_ignore
                else -> R.id.notch_mode_system
            },)
            syncSeekBars()

            prefListener?.let { prefs.unregisterOnSharedPreferenceChangeListener(it) }
            prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                if (key == NotchAwareness.KEY_NOTCH_RADIUS ||
                    key == NotchAwareness.KEY_NOTCH_PILL_WIDTH ||
                    key == NotchAwareness.KEY_NOTCH_IS_CENTER ||
                    key == NotchAwareness.KEY_NOTCH_CUSTOM_MODE) {
                    syncSeekBars()
                }
            }
            prefs.registerOnSharedPreferenceChangeListener(prefListener)

            notchModeGroup?.setOnCheckedChangeListener { _, checkedId ->
                val mode = when (checkedId) {
                    R.id.notch_mode_force -> NotchAwareness.MODE_FORCE
                    R.id.notch_mode_ignore -> NotchAwareness.MODE_IGNORE
                    else -> NotchAwareness.MODE_SYSTEM
                }
                AppPreferences.setNotchCustomMode(activity, mode)
                syncSeekBars()
                NotchAwareness.updateAllHeaders(activity)
            }

            notchPosGroup?.setOnCheckedChangeListener { _, checkedId ->
                AppPreferences.setNotchCenter(activity, checkedId == R.id.notch_pos_center)
                NotchAwareness.updateAllHeaders(activity)
            }

            sizeControls?.let {
                SimpleSeekbarCard.bindControls(
                    controls = it,
                    valueTextView = selectedNotchSizeText,
                    currentValue = AppPreferences.getNotchRadius(activity, NotchAwareness.DEFAULT_NOTCH_RADIUS).toInt(),
                    min = NotchAwareness.MIN_NOTCH_RADIUS.toInt(),
                    max = NotchAwareness.MAX_NOTCH_RADIUS.toInt(),
                    valueFormatter = { value -> activity.getString(R.string.summary_notch_size, value) },
                    onProgressUpdate = {},
                    onCommit = { value ->
                        AppPreferences.setNotchRadius(activity, value.toFloat())
                        syncSeekBars()
                        NotchAwareness.updateAllHeaders(activity)
                    },
                )
            }

            pillControls?.let {
                SimpleSeekbarCard.bindControls(
                    controls = it,
                    valueTextView = selectedNotchPillText,
                    currentValue = AppPreferences.getNotchPillWidth(activity, NotchAwareness.DEFAULT_NOTCH_PILL_WIDTH).toInt(),
                    min = NotchAwareness.MIN_NOTCH_PILL_WIDTH.toInt(),
                    max = NotchAwareness.MAX_NOTCH_PILL_WIDTH.toInt(),
                    valueFormatter = { value -> activity.getString(R.string.summary_notch_pill, value) },
                    onProgressUpdate = {},
                    onCommit = { value ->
                        AppPreferences.setNotchPillWidth(activity, value.toFloat())
                        syncSeekBars()
                        NotchAwareness.updateAllHeaders(activity)
                    },
                )
            }

            btnSetNotchPos?.setOnClickListener {
                activity.notchOverlayEditor.show()
            }

            SimpleOptionCard.setupExpandableHeader(
                headerNotch, dropdownNotch, arrowNotch, KEY_NOTCH_DROPDOWN_OPEN, savedInstanceState,
            )
        }
    }

    fun unbind() {
        activity.notchOverlayEditor.dismiss()
        prefListener?.let {
            val prefs = AppPreferences.getPreferences(activity)
            prefs.unregisterOnSharedPreferenceChangeListener(it)
            prefListener = null
        }
        commitHandler.removeCallbacksAndMessages(null)
        headerNotch = null
        dropdownNotch = null
        arrowNotch = null
        selectedNotchText = null
    }
}
