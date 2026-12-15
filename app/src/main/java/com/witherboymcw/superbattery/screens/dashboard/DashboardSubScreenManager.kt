package com.witherboymcw.superbattery.screens.dashboard

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.WindowManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import com.witherboymcw.superbattery.MainActivity
import com.witherboymcw.superbattery.R
import com.witherboymcw.superbattery.awareness.ChinAwareness
import com.witherboymcw.superbattery.awareness.FoldableAwareness
import com.witherboymcw.superbattery.awareness.NotchAwareness
import com.witherboymcw.superbattery.screens.hotspot.HotspotViewController
import com.witherboymcw.superbattery.screens.settings.SettingsViewController
import com.witherboymcw.superbattery.screens.standby.StandbyViewController
import com.witherboymcw.superbattery.ui.SwipeBackFrameLayout
import com.witherboymcw.superbattery.widgets.BatteryWidget
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal class DashboardSubScreenManager(
    private val activity: MainActivity,
    private val settingsViewController: SettingsViewController,
    private val hotspotViewController: HotspotViewController,
    private val standbyViewController: StandbyViewController,
) {
    private val layout = DashboardLayoutCoordinator(
        activity, settingsViewController, hotspotViewController, standbyViewController,
    )
    private val clockFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    private val secondsFormat = SimpleDateFormat("ss", Locale.getDefault())
    private val reusableDate = Date()

    fun startLifecycleObservers() {
        updateFoldableUiState()
        activity.lifecycleScope.launch {
            activity.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { observeWindowLayoutChanges() }
                launch { updateClock() }
            }
        }
    }

    fun onResume() {
        activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        layout.loadRefreshInterval()
        activity.updatePermissionStatuses()
        activity.systemMonitorManager.startMonitoring()
        standbyViewController.onResume(activity)
        NotchAwareness.updateAllHeaders(activity)
    }

    fun onConfigurationChanged() {
        layout.onConfigurationChanged()
    }

    fun onRequestPermissionsResult(requestCode: Int) {
        when (requestCode) {
            MainActivity.NOTIFICATION_PERMISSION_REQUEST -> activity.updatePermissionStatuses()
            MainActivity.PHONE_STATE_PERMISSION_REQUEST -> {
                activity.updatePermissionStatuses()
                activity.systemMonitorManager.refreshSimState()
            }
        }
    }

    fun onPause() {
        activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        activity.notchOverlayEditor.dismiss()
        settingsViewController.flushThickChinCommit()
        activity.systemMonitorManager.stopMonitoring()
        standbyViewController.onPause()
    }

    fun onDestroy() {
        settingsViewController.unbind()
        hotspotViewController.unbind()
        standbyViewController.unbind()
        (activity.findViewById<View>(R.id.settings_container) as? SwipeBackFrameLayout)
            ?.swipeListener = null
        (activity.findViewById<View>(R.id.hotspot_container) as? SwipeBackFrameLayout)
            ?.swipeListener = null
        (activity.findViewById<View>(R.id.standby_container) as? SwipeBackFrameLayout)
            ?.swipeListener = null
        activity.notchOverlayEditor.dismiss()
    }

    fun handleWidgetIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(BatteryWidget.EXTRA_CLOSE_SETTINGS, false) != true) return
        intent.removeExtra(BatteryWidget.EXTRA_CLOSE_SETTINGS)
        settingsViewController.closeScreen(activity, animate = false)
        hotspotViewController.closeScreen(activity, animate = false)
        standbyViewController.closeScreen(activity, animate = false)
    }

    private suspend fun observeWindowLayoutChanges() {
        try {
            WindowInfoTracker.getOrCreate(activity)
                .windowLayoutInfo(activity)
                .collect { layoutInfo ->
                    val hasFoldingFeature = layoutInfo.displayFeatures.any { it is FoldingFeature }
                    if (hasFoldingFeature) {
                        FoldableAwareness.markFoldingFeatureDetected(detected = true)
                        activity.applyThickChinPadding()
                        updateFoldableUiState()
                    }
                    updateLayoutIfNeeded()
                }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w(TAG, "Failed to observe window layout changes", error)
        }
    }

    private suspend fun updateClock() {
        while (true) {
            reusableDate.time = System.currentTimeMillis()
            activity.dashboardViews.tvHeaderClock?.text = clockFormat.format(reusableDate)
            activity.dashboardViews.tvHeaderSeconds?.text = secondsFormat.format(reusableDate)
            standbyViewController.onClockTick(reusableDate.time)
            delay((1_000L - System.currentTimeMillis() % 1_000L).milliseconds)
        }
    }

    private fun updateFoldableUiState() {
        ChinAwareness.checkFoldableChinVisibility(activity)
    }

    fun updateLayoutIfNeeded(savedInstanceState: Bundle? = null): Boolean =
        layout.updateLayoutIfNeeded(savedInstanceState)

    fun saveInstanceState(outState: Bundle) = layout.saveInstanceState(outState)

    private companion object {
        const val TAG = "DashboardSubScreenManager"
    }
}
