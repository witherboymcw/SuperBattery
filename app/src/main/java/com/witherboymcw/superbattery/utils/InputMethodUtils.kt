package com.witherboymcw.superbattery.utils

import android.app.Activity
import android.content.Context
import android.graphics.Rect
import android.view.MotionEvent
import android.view.inputmethod.InputMethodManager
import android.widget.EditText

object InputMethodUtils {
    fun clearFocusOnTouchOutside(activity: Activity, ev: MotionEvent): Boolean {
        val focusedView = (activity.currentFocus as? EditText) ?: return false
        val visibleBounds = Rect()
        focusedView.getGlobalVisibleRect(visibleBounds)
        if (visibleBounds.contains(ev.rawX.toInt(), ev.rawY.toInt())) return false

        focusedView.clearFocus()
        val inputMethodManager =
            activity.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        inputMethodManager?.hideSoftInputFromWindow(focusedView.windowToken, 0)
        return true
    }
}
