package com.witherboymcw.superbattery.settings

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import com.witherboymcw.superbattery.MainActivity
import com.witherboymcw.superbattery.R
import com.witherboymcw.superbattery.awareness.ChinAwareness
import com.witherboymcw.superbattery.awareness.FoldableAwareness
import com.witherboymcw.superbattery.cards.SimpleSeekbarCard

class ThickChin(private val activity: MainActivity) {

    private val commitHandler = Handler(Looper.getMainLooper())
    private var pendingThickChinLevel: Int? = null

    private val commitRunnable = Runnable {
        flushCommit()
    }

    fun flushCommit() {
        commitHandler.removeCallbacks(commitRunnable)
        pendingThickChinLevel?.let { level ->
            ChinAwareness.saveThickChinLevel(activity, level)
            pendingThickChinLevel = null
        }
    }

    fun scheduleCommit() {
        commitHandler.removeCallbacks(commitRunnable)
        commitHandler.postDelayed(commitRunnable, 500L)
    }

    fun bind(savedInstanceState: Bundle?) {
        if (FoldableAwareness.isFoldableDevice(activity)) {
            activity.findViewById<View>(R.id.card_thick_chin)?.visibility = View.GONE
            return
        }

        val headerThickChin = activity.findViewById<View>(R.id.header_thick_chin)
        val dropdownThickChin = activity.findViewById<View>(R.id.dropdown_thick_chin)
        val arrowThickChin = activity.findViewById<ImageView>(R.id.arrow_thick_chin)
        val selectedThickChinText = activity.findViewById<TextView>(R.id.selected_thick_chin_text)
        val savedThickChinLevel = ChinAwareness.getThickChinLevel(activity)
        pendingThickChinLevel = savedThickChinLevel

        fun updateThickChin(newLevel: Int) {
            val level = newLevel.coerceIn(ChinAwareness.MIN_CHIN_LEVEL, ChinAwareness.MAX_CHIN_LEVEL)
            pendingThickChinLevel = level
            activity.thickChinOverrideLevel = level
            activity.applyThickChinPadding(level)
            scheduleCommit()
        }

        SimpleSeekbarCard.bind(
            headerView = headerThickChin,
            dropdownView = dropdownThickChin,
            arrowView = arrowThickChin,
            valueTextView = selectedThickChinText,
            savedInstanceStateKey = ChinAwareness.KEY_THICK_CHIN_DROPDOWN_OPEN,
            savedInstanceState = savedInstanceState,
            currentValue = savedThickChinLevel,
            min = ChinAwareness.MIN_CHIN_LEVEL,
            max = ChinAwareness.MAX_CHIN_LEVEL,
            minLabel = activity.getString(R.string.thick_chin_val_min),
            maxLabel = activity.getString(R.string.thick_chin_val_max),
            valueFormatter = { activity.getString(R.string.summary_thick_chin, it) },
            onProgressUpdate = { progress ->
                updateThickChin(progress)
            },
            onCommit = {
                scheduleCommit()
            },
        )
    }
}
