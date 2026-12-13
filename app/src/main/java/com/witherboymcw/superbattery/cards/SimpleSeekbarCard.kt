package com.witherboymcw.superbattery.cards

import android.annotation.SuppressLint
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.widget.ImageView
import android.widget.SeekBar
import android.widget.TextView
import com.witherboymcw.superbattery.R

class SimpleSeekbarCard {

    companion object {
        private val handler = Handler(Looper.getMainLooper())

        private fun setupRepeatButton(
            button: View?,
            delta: Int,
            onUpdate: (Int) -> Unit,
            getCurrent: () -> Int,
            onCommit: () -> Unit = {},
        ) {
            button ?: return
            var repeatCount = 0
            var handledTouch = false
            button.setOnClickListener {
                if (!handledTouch) {
                    onUpdate(getCurrent() + delta)
                    onCommit()
                }
            }
            val repeatRunnable = object : Runnable {
                override fun run() {
                    if (!button.isAttachedToWindow) {
                        handler.removeCallbacks(this)
                        return
                    }
                    repeatCount++
                    val current = getCurrent()
                    onUpdate(current + delta)
                    val nextDelay = if (repeatCount < 3) 500L else 250L
                    handler.postDelayed(this, nextDelay)
                }
            }

            button.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {}
                override fun onViewDetachedFromWindow(v: View) {
                    handler.removeCallbacks(repeatRunnable)
                }
            },)

            button.setOnTouchListener { v, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        v.parent?.requestDisallowInterceptTouchEvent(true)
                        repeatCount = 0
                        handledTouch = true
                        v.isPressed = true
                        val current = getCurrent()
                        onUpdate(current + delta)
                        handler.postDelayed(repeatRunnable, 500L)
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (event.x < 0 || event.x > v.width || event.y < 0 || event.y > v.height) {
                            handler.removeCallbacks(repeatRunnable)
                            v.isPressed = false
                            v.parent?.requestDisallowInterceptTouchEvent(false)
                        }
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        handler.removeCallbacks(repeatRunnable)
                        v.parent?.requestDisallowInterceptTouchEvent(false)
                        v.performClick()
                        handledTouch = false
                        v.isPressed = false
                        onCommit()
                        true
                    }
                    MotionEvent.ACTION_CANCEL -> {
                        handler.removeCallbacks(repeatRunnable)
                        v.parent?.requestDisallowInterceptTouchEvent(false)
                        handledTouch = false
                        v.isPressed = false
                        onCommit()
                        true
                    }
                    else -> false
                }
            }
        }

        /** Bind either a standalone seekbar card or controls nested inside another card. */
        @SuppressLint("ClickableViewAccessibility")
        fun bindControls(
            controls: View,
            valueTextView: TextView?,
            currentValue: Int,
            min: Int = 0,
            max: Int,
            valueFormatter: (Int) -> String = { it.toString() },
            minLabel: String = min.toString(),
            maxLabel: String = max.toString(),
            onProgressUpdate: (Int) -> Unit,
            onCommit: (Int) -> Unit,
        ) {
            require(min <= max)
            val seekBar = controls.findViewById<SeekBar>(R.id.card_simple_seekbar_seekbar)
            seekBar.setOnSeekBarChangeListener(null)
            seekBar.max = max
            seekBar.min = min
            seekBar.keyProgressIncrement = 1
            seekBar.progress = currentValue.coerceIn(min, max)
            valueTextView?.text = valueFormatter(seekBar.progress)

            // A drag can preview values without saving, while buttons and keyboard
            // changes commit each step. Callers decide whether previews have side effects.
            var dragging = false
            fun setSeekBarValue(value: Int) {
                val clamped = value.coerceIn(min, max)
                seekBar.progress = clamped
                valueTextView?.text = valueFormatter(clamped)
                onProgressUpdate(clamped)
                onCommit(clamped)
            }

            seekBar.setOnTouchListener { v, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> v.parent?.requestDisallowInterceptTouchEvent(true)
                    MotionEvent.ACTION_UP -> {
                        v.parent?.requestDisallowInterceptTouchEvent(false)
                        v.performClick()
                    }
                    MotionEvent.ACTION_CANCEL -> v.parent?.requestDisallowInterceptTouchEvent(false)
                }
                false
            }
            seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser) {
                        valueTextView?.text = valueFormatter(progress)
                        onProgressUpdate(progress)
                        if (!dragging) onCommit(progress)
                    }
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {
                    dragging = true
                }
                override fun onStopTrackingTouch(sb: SeekBar?) {
                    dragging = false
                    onCommit(seekBar.progress)
                }
            },)

            val increments = listOf(
                R.id.btn_seekbar_minus_10 to -10,
                R.id.btn_seekbar_minus_1 to -1,
                R.id.btn_seekbar_plus_1 to 1,
                R.id.btn_seekbar_plus_10 to 10,
            )
            increments.forEach { (id, delta) ->
                setupRepeatButton(controls.findViewById(id), delta, ::setSeekBarValue, { seekBar.progress })
            }
            controls.findViewById<TextView>(R.id.seekbar_quick_min).apply {
                text = minLabel
                setOnClickListener { setSeekBarValue(min) }
            }
            controls.findViewById<TextView>(R.id.seekbar_quick_max).apply {
                text = maxLabel
                setOnClickListener { setSeekBarValue(max) }
            }
        }

        fun bind(
            headerView: View?,
            dropdownView: View?,
            arrowView: ImageView?,
            valueTextView: TextView?,
            savedInstanceStateKey: String? = null,
            savedInstanceState: Bundle? = null,
            currentValue: Int,
            min: Int = 0,
            max: Int,
            valueFormatter: (Int) -> String = { it.toString() },
            minLabel: String = min.toString(),
            maxLabel: String = max.toString(),
            onHeaderClick: (() -> Unit)? = null,
            onProgressUpdate: (Int) -> Unit,
            onCommit: (Int) -> Unit,
        ) {
            SimpleOptionCard.setupExpandableHeader(headerView, dropdownView, arrowView, savedInstanceStateKey, savedInstanceState, onHeaderClick)
            val controls = dropdownView?.findViewById<View>(R.id.seekbar_controls) ?: return
            bindControls(controls, valueTextView, currentValue, min, max, valueFormatter,
                minLabel, maxLabel, onProgressUpdate, onCommit,)
        }
    }
}
