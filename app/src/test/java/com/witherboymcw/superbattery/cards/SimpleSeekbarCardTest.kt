package com.witherboymcw.superbattery.cards

import android.view.View
import android.widget.SeekBar
import android.widget.TextView
import com.witherboymcw.superbattery.R
import org.junit.Assert.assertEquals
import org.junit.Test
import org.mockito.kotlin.*

class SimpleSeekbarCardTest {
    private class Controls {
        val root = mock<View>()
        val seekBar = mock<SeekBar>()
        val summary = mock<TextView>()
        val buttons = listOf(
            R.id.seekbar_quick_min,
            R.id.btn_seekbar_minus_10,
            R.id.btn_seekbar_minus_1,
            R.id.btn_seekbar_plus_1,
            R.id.btn_seekbar_plus_10,
            R.id.seekbar_quick_max
        ).associateWith { mock<TextView>() }
        var progress = 0
            private set

        init {
            whenever(root.findViewById<SeekBar>(R.id.card_simple_seekbar_seekbar)).thenReturn(seekBar)
            buttons.forEach { (id, button) ->
                whenever(root.findViewById<View>(id)).thenReturn(button)
            }
            whenever(seekBar.progress).thenAnswer { progress }
            doAnswer {
                progress = it.getArgument(0)
                null
            }.whenever(seekBar).progress = any()
        }

        fun click(id: Int) {
            val button = buttons.getValue(id)
            val listener = argumentCaptor<View.OnClickListener>()
            verify(button).setOnClickListener(listener.capture())
            listener.firstValue.onClick(button)
        }
    }

    @Test
    fun customEndpointLabelsAndAdjustmentButtonsUseActualRange() {
        val controls = Controls()
        val commits = mutableListOf<Int>()
        SimpleSeekbarCard.bindControls(
            controls = controls.root,
            valueTextView = controls.summary,
            currentValue = 100,
            max = 3600,
            minLabel = "Off",
            maxLabel = "1h",
            onProgressUpdate = {},
            onCommit = { commits.add(it) }
        )

        verify(controls.buttons.getValue(R.id.seekbar_quick_min)).text = "Off"
        verify(controls.buttons.getValue(R.id.seekbar_quick_max)).text = "1h"

        controls.click(R.id.btn_seekbar_minus_10)
        controls.click(R.id.btn_seekbar_minus_1)
        controls.click(R.id.btn_seekbar_plus_1)
        controls.click(R.id.btn_seekbar_plus_10)
        controls.click(R.id.seekbar_quick_min)
        controls.click(R.id.seekbar_quick_max)

        assertEquals(listOf(90, 89, 90, 100, 0, 3600), commits)
        assertEquals(3600, controls.progress)
    }

    @Test
    fun defaultEndpointLabelsUseNumericBounds() {
        val controls = Controls()
        val commits = mutableListOf<Int>()
        SimpleSeekbarCard.bindControls(
            controls = controls.root,
            valueTextView = controls.summary,
            currentValue = 20,
            min = 8,
            max = 80,
            onProgressUpdate = {},
            onCommit = { commits.add(it) }
        )
        verify(controls.buttons.getValue(R.id.seekbar_quick_min)).text = "8"
        verify(controls.buttons.getValue(R.id.seekbar_quick_max)).text = "80"

        controls.click(R.id.seekbar_quick_min)
        controls.click(R.id.btn_seekbar_minus_10)
        controls.click(R.id.seekbar_quick_max)
        controls.click(R.id.btn_seekbar_plus_10)

        assertEquals(listOf(8, 8, 80, 80), commits)
    }
}
