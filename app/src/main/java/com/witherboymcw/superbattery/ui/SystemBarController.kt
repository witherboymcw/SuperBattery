package com.witherboymcw.superbattery.ui

import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle

class SystemBarController(private val activity: AppCompatActivity) {
    private val rehideHandler = Handler(Looper.getMainLooper())
    private var rehideRetryCount = 0

    private val rehideRunnable = object : Runnable {
        override fun run() {
            if (!activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
            hideSystemBars()
            val rootInsets = ViewCompat.getRootWindowInsets(activity.window.decorView)
            if (areSystemBarsVisible(rootInsets)) {
                if (rehideRetryCount < MAX_REHIDE_RETRIES) {
                    rehideRetryCount++
                    rehideHandler.postDelayed(this, REHIDE_RETRY_DELAY_MS)
                }
            } else {
                rehideRetryCount = 0
            }
        }
    }

    fun configureWindowForEdgeToEdge() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            activity.window.attributes.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            activity.window.attributes.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        activity.enableEdgeToEdge()
    }

    fun onResume() {
        hideSystemBars()
    }

    fun onWindowFocusChanged(hasFocus: Boolean) {
        if (hasFocus) hideSystemBars()
    }

    fun onPause() {
        rehideHandler.removeCallbacks(rehideRunnable)
    }

    fun onDestroy() {
        rehideHandler.removeCallbacks(rehideRunnable)
    }

    fun areSystemBarsVisible(insets: WindowInsetsCompat?): Boolean {
        return insets != null && (
            insets.isVisible(WindowInsetsCompat.Type.statusBars()) ||
                insets.isVisible(WindowInsetsCompat.Type.navigationBars())
            )
    }

    fun scheduleHideSystemBars(delayMs: Long = REHIDE_RETRY_DELAY_MS) {
        rehideRetryCount = 0
        rehideHandler.removeCallbacks(rehideRunnable)
        rehideHandler.postDelayed(rehideRunnable, delayMs)
    }

    fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(activity.window, false)
        val windowInsetsController = WindowCompat.getInsetsController(
            activity.window,
            activity.window.decorView
        )
        windowInsetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
        windowInsetsController.hide(WindowInsetsCompat.Type.systemBars())
    }

    private companion object {
        const val REHIDE_RETRY_DELAY_MS = 300L
        const val MAX_REHIDE_RETRIES = 20
    }
}
