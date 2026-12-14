package com.witherboymcw.superbattery

import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.MotionEvent
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.ViewModelProvider
import com.witherboymcw.superbattery.awareness.ChinAwareness
import com.witherboymcw.superbattery.awareness.NotchOverlayEditor
import com.witherboymcw.superbattery.battery.BatteryMonitorService
import com.witherboymcw.superbattery.core.LocaleManager
import com.witherboymcw.superbattery.monitors.SystemMonitorManager
import com.witherboymcw.superbattery.screens.dashboard.DashboardRenderer
import com.witherboymcw.superbattery.screens.dashboard.DashboardSubScreenManager
import com.witherboymcw.superbattery.screens.dashboard.DashboardTelemetryPoller
import com.witherboymcw.superbattery.screens.dashboard.DashboardViewModel
import com.witherboymcw.superbattery.screens.dashboard.DashboardViews
import com.witherboymcw.superbattery.screens.dashboard.MiniSquareGraphController
import com.witherboymcw.superbattery.screens.hotspot.HotspotViewController
import com.witherboymcw.superbattery.screens.settings.SettingsViewController
import com.witherboymcw.superbattery.screens.standby.StandbyViewController
import com.witherboymcw.superbattery.settings.AppPreferences
import com.witherboymcw.superbattery.ui.OledThemeAllInOne
import com.witherboymcw.superbattery.ui.SettingsHost
import com.witherboymcw.superbattery.ui.SystemBarController
import com.witherboymcw.superbattery.utils.DiscordScreenTracker
import com.witherboymcw.superbattery.utils.InputMethodUtils
import com.witherboymcw.superbattery.widgets.BatteryWidget
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : AppCompatActivity(), SettingsHost {
    // SettingsHost implementation
    override fun <T : View> findView(id: Int): T? = findViewById(id)
    override val settingsActionButton: View? get() = dashboardViews.btnSettings

    internal val notchOverlayEditor = NotchOverlayEditor(this)
    private val settingsViewController = SettingsViewController()
    private val hotspotViewController = HotspotViewController()
    private val standbyViewController = StandbyViewController()
    private val dashboardSubScreenManager by lazy {
        DashboardSubScreenManager(
            this,
            settingsViewController,
            hotspotViewController,
            standbyViewController,
        )
    }
    internal val systemBarController by lazy { SystemBarController(this) }
    internal val discordScreenTracker by lazy {
        DiscordScreenTracker(this) { standbyViewController.isOpen }
    }

    private val dashboardViewModel by lazy { ViewModelProvider(this)[DashboardViewModel::class.java] }
    private val refreshIntervalState = MutableStateFlow(DEFAULT_REFRESH_INTERVAL_MS)
    internal var refreshIntervalMs = DEFAULT_REFRESH_INTERVAL_MS
        set(value) {
            field = value
            refreshIntervalState.value = value
        }

    internal val dashboardViews by lazy { DashboardViews(this) }
    internal val dashboardRenderer by lazy { DashboardRenderer(dashboardViews, this) }
    private val dashboardTelemetryPoller by lazy {
        DashboardTelemetryPoller(
            this,
            systemMonitorManager,
            dashboardViewModel,
            dashboardRenderer,
            standbyViewController::updateMetrics,
        )
    }
    internal val miniSquareGraphController by lazy {
        MiniSquareGraphController(this, dashboardViews)
    }

    internal var thickChinOverrideLevel: Int? = null


    internal lateinit var systemMonitorManager: SystemMonitorManager

    override fun onCreate(savedInstanceState: Bundle?) {
        LocaleManager.ensureInitialLanguage(this)
        OledThemeAllInOne.applyActivityTheme(this)

        if (savedInstanceState != null) {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }

        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            splashScreen.setOnExitAnimationListener { splashScreenView ->
                splashScreenView.remove()
            }
        }
        systemMonitorManager = SystemMonitorManager(this)
        window.decorView.post {
            if (isFinishing || isDestroyed) return@post
            try {
                startService(Intent(this, BatteryMonitorService::class.java))
            } catch (e: Exception) {
                Log.w(TAG, "Failed to start battery monitor service", e)
                // Guard against background service execution limits on Android 8.0+
            }
        }
        systemBarController.configureWindowForEdgeToEdge()
        dashboardSubScreenManager.updateLayoutIfNeeded(savedInstanceState)
        dashboardSubScreenManager.handleWidgetIntent(intent)
        dashboardSubScreenManager.startLifecycleObservers()
        dashboardTelemetryPoller.startPolling(refreshIntervalState)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        this.intent = intent
        dashboardSubScreenManager.handleWidgetIntent(intent)
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.action == MotionEvent.ACTION_DOWN) {
            InputMethodUtils.clearFocusOnTouchOutside(this, ev)
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        dashboardSubScreenManager.saveInstanceState(outState)
    }

    override fun onStart() {
        discordScreenTracker.onStart()
        super.onStart()
    }

    override fun onStop() {
        super.onStop()
        discordScreenTracker.onStop()
    }

    override fun onResume() {
        super.onResume()
        discordScreenTracker.onResume()
        systemBarController.onResume()
        dashboardSubScreenManager.onResume()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        systemBarController.onWindowFocusChanged(hasFocus)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        dashboardSubScreenManager.onConfigurationChanged()
    }

    override fun onUserLeaveHint() {
        refreshWidgets()
        super.onUserLeaveHint()
    }

    override fun onPause() {
        dashboardSubScreenManager.onPause()
        systemBarController.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        discordScreenTracker.onDestroy()
        dashboardSubScreenManager.onDestroy()
        systemBarController.onDestroy()
        super.onDestroy()
    }

    internal fun updatePermissionStatuses() {
        settingsViewController.updatePermissionStatuses()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        dashboardSubScreenManager.onRequestPermissionsResult(requestCode)
    }

    internal fun refreshWidgets() {
        BatteryWidget.updateAllWidgets(applicationContext)
    }

    internal fun applyThickChinPadding(overrideLevel: Int? = thickChinOverrideLevel) {
        ChinAwareness.applyThickChinPadding(this, overrideLevel)
    }

    companion object {
        private const val TAG = "MainActivity"
        private const val DEFAULT_REFRESH_INTERVAL_MS = AppPreferences.DEFAULT_REFRESH_INTERVAL_MS
        internal const val NOTIFICATION_PERMISSION_REQUEST = 1001
        internal const val PHONE_STATE_PERMISSION_REQUEST = 1002
    }
}
