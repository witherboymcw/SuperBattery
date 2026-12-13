package com.witherboymcw.superbattery.screens.dashboard

import android.os.Bundle
import android.content.Intent
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Toast
import androidx.core.view.ViewCompat
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import com.witherboymcw.superbattery.MainActivity
import com.witherboymcw.superbattery.R
import com.witherboymcw.superbattery.awareness.ChinAwareness
import com.witherboymcw.superbattery.awareness.CornerAwareness
import com.witherboymcw.superbattery.awareness.FoldableAwareness
import com.witherboymcw.superbattery.awareness.NotchAwareness
import com.witherboymcw.superbattery.screens.hotspot.HotspotViewController
import com.witherboymcw.superbattery.screens.settings.SettingsViewController
import com.witherboymcw.superbattery.screens.standby.StandbyViewController
import com.witherboymcw.superbattery.ui.OledThemeAllInOne
import com.witherboymcw.superbattery.utils.DrawerNavigationHelper
import com.witherboymcw.superbattery.widgets.BatteryWidget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds

internal class DashboardSubScreenManager(
    private val activity: MainActivity,
    private val settingsViewController: SettingsViewController,
    private val hotspotViewController: HotspotViewController,
    private val standbyViewController: StandbyViewController,
) {
    private var currentLayoutResId = 0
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
        loadRefreshInterval()
        activity.updatePermissionStatuses()
        activity.systemMonitorManager.startMonitoring()
        standbyViewController.onResume(activity)
        NotchAwareness.updateAllHeaders(activity)
    }

    fun onConfigurationChanged() {
        updateLayoutIfNeeded()
        NotchAwareness.updateAllHeaders(activity)
        activity.applyThickChinPadding()
        restoreOpenSubScreensAfterConfigurationChange()
        activity.miniSquareGraphController.applyGraphBackgrounds(
            OledThemeAllInOne.getEffectiveThemeForGraph(activity),
        )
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
        (activity.findViewById<View>(R.id.settings_container) as? com.witherboymcw.superbattery.ui.SwipeBackFrameLayout)
            ?.swipeListener = null
        (activity.findViewById<View>(R.id.hotspot_container) as? com.witherboymcw.superbattery.ui.SwipeBackFrameLayout)
            ?.swipeListener = null
        (activity.findViewById<View>(R.id.standby_container) as? com.witherboymcw.superbattery.ui.SwipeBackFrameLayout)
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
            android.util.Log.w(TAG, "Failed to observe window layout changes", error)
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

    private fun loadRefreshInterval() {
        activity.refreshIntervalMs =
            com.witherboymcw.superbattery.settings.AppPreferences.getRefreshIntervalMs(activity)
    }

    fun bindLayout() {
        ViewCompat.setOnApplyWindowInsetsListener(activity.findViewById(R.id.main)) { view, insets ->
            view.setPadding(0, 0, 0, 0)
            activity.applyThickChinPadding()
            (activity.findViewById<View>(R.id.dashboard) as? DashboardLayout)
                ?.updateSystemGestureInsets(insets)
            CornerAwareness.applyAsymmetricCorners(activity, insets)
            NotchAwareness.updateAllHeaders(activity)

            if (activity.systemBarController.areSystemBarsVisible(insets)) {
                activity.systemBarController.scheduleHideSystemBars(300L)
            }

            insets
        }

        activity.dashboardViews.btnSettings?.setOnClickListener {
            settingsViewController.openScreen(activity)
        }

        activity.dashboardViews.cardBattery?.setOnLongClickListener {
            activity.discordScreenTracker.showDiscordTestPrompt()
            true
        }

        activity.dashboardViews.cardNetwork?.setOnClickListener {
            if (!hotspotViewController.isOpen) {
                hotspotViewController.openScreen(activity)
            }
        }

        val clockTapListener = View.OnClickListener {
            if (!standbyViewController.isOpen) {
                standbyViewController.openScreen(activity)
            }
        }
        activity.dashboardViews.tvHeaderClock?.setOnClickListener(clockTapListener)
        activity.dashboardViews.tvHeaderSeconds?.setOnClickListener(clockTapListener)

        activity.findViewById<View>(R.id.dashboard)?.let { dashboard ->
            DrawerNavigationHelper.setupDashboardSwipeToOpen(
                activity, dashboard, settingsViewController, hotspotViewController, standbyViewController,
            )
        }
    }

    fun updateLayoutIfNeeded(savedInstanceState: Bundle? = null): Boolean {
        val isMiniSquare = FoldableAwareness.isMiniSquareMode(activity)
        val targetLayout = if (isMiniSquare) R.layout.activity_main_mini_square else R.layout.activity_main

        if (currentLayoutResId == targetLayout) {
            return false
        }

        val isSettingsOpen = settingsViewController.isOpen ||
                (savedInstanceState?.getBoolean(SettingsViewController.KEY_SETTINGS_OPEN) == true) ||
                (activity.findViewById<View>(R.id.settings_container)?.isVisible == true)
        val isHotspotOpen = hotspotViewController.isOpen ||
                (savedInstanceState?.getBoolean(KEY_HOTSPOT_OPEN) == true) ||
                (activity.findViewById<View>(R.id.hotspot_container)?.isVisible == true)
        val isStandbyOpen = standbyViewController.isOpen ||
                (savedInstanceState?.getBoolean(KEY_STANDBY_OPEN) == true) ||
                (activity.findViewById<View>(R.id.standby_container)?.isVisible == true)

        activity.discordScreenTracker.blockDiscordForInteractiveScreen()
        if (currentLayoutResId != 0) {
            settingsViewController.unbind()
            hotspotViewController.unbind()
            standbyViewController.unbind()
        }

        activity.setContentView(targetLayout)
        currentLayoutResId = targetLayout
        activity.dashboardViews.refresh()
        activity.dashboardRenderer.reset()

        initDashboardViews()
        activity.applyThickChinPadding()
        activity.miniSquareGraphController.applyGraphBackgrounds(
            OledThemeAllInOne.getEffectiveThemeForGraph(activity),
        )

        activity.systemBarController.hideSystemBars()
        loadRefreshInterval()
        initializeMetricCards()
        bindLayout()

        val rootContainer = activity.findViewById<ViewGroup>(R.id.main)
        fun isCurrentRoot() =
            !activity.isFinishing && !activity.isDestroyed &&
                    activity.findViewById<View>(R.id.main) === rootContainer

        if (isSettingsOpen) {
            val layoutRes = if (isMiniSquare) R.layout.layout_settings_single_column else R.layout.layout_settings
            val view = LayoutInflater.from(activity).inflate(layoutRes, rootContainer, false)
            rootContainer.addView(view)
            view.visibility = View.VISIBLE
            OledThemeAllInOne.applyThemeToAllCards(view, activity)
            OledThemeAllInOne.applySolidCardTheme(activity.findViewById(R.id.card_settings_back), activity)
            activity.applyThickChinPadding()
            NotchAwareness.updateAllHeaders(activity)
            setupSettingsScreen(savedInstanceState)
            settingsViewController.restoreOpenState(activity)
        } else {
            activity.window.decorView.post {
                if (isCurrentRoot()) {
                    val layoutRes = if (isMiniSquare) R.layout.layout_settings_single_column else R.layout.layout_settings
                    androidx.asynclayoutinflater.view.AsyncLayoutInflater(activity)
                        .inflate(layoutRes, rootContainer) { view, _, _ ->
                            if (isCurrentRoot()) {
                                rootContainer.addView(view)
                                OledThemeAllInOne.applyThemeToAllCards(view, activity)
                                OledThemeAllInOne.applySolidCardTheme(
                                    activity.findViewById(R.id.card_settings_back), activity,
                                )
                                activity.applyThickChinPadding()
                                NotchAwareness.updateAllHeaders(activity)
                                setupSettingsScreen(savedInstanceState)
                            }
                        }
                }
            }
        }

        if (isHotspotOpen) {
            val layoutRes = if (isMiniSquare) R.layout.layout_hotspot_single_column else R.layout.layout_hotspot
            val view = LayoutInflater.from(activity).inflate(layoutRes, rootContainer, false)
            rootContainer.addView(view)
            view.visibility = View.VISIBLE
            OledThemeAllInOne.applyThemeToAllCards(view, activity)
            OledThemeAllInOne.applySolidCardTheme(activity.findViewById(R.id.card_hotspot_back), activity)
            activity.applyThickChinPadding()
            NotchAwareness.updateAllHeaders(activity)
            setupHotspotScreen(savedInstanceState)
            hotspotViewController.restoreOpenState(activity)
        } else {
            activity.window.decorView.post {
                if (isCurrentRoot()) {
                    val layoutRes = if (isMiniSquare) R.layout.layout_hotspot_single_column else R.layout.layout_hotspot
                    androidx.asynclayoutinflater.view.AsyncLayoutInflater(activity)
                        .inflate(layoutRes, rootContainer) { view, _, _ ->
                            if (isCurrentRoot()) {
                                rootContainer.addView(view)
                                OledThemeAllInOne.applyThemeToAllCards(view, activity)
                                OledThemeAllInOne.applySolidCardTheme(
                                    activity.findViewById(R.id.card_hotspot_back), activity,
                                )
                                activity.applyThickChinPadding()
                                NotchAwareness.updateAllHeaders(activity)
                                setupHotspotScreen(savedInstanceState)
                            }
                        }
                }
            }
        }

        if (isStandbyOpen) {
            val view = LayoutInflater.from(activity).inflate(R.layout.layout_standby, rootContainer, false)
            rootContainer.addView(view)
            view.visibility = View.VISIBLE
            OledThemeAllInOne.applyThemeToAllCards(view, activity)
            ViewCompat.requestApplyInsets(view)
            setupStandbyScreen(savedInstanceState)
            standbyViewController.restoreOpenState(activity)
        } else {
            activity.window.decorView.post {
                if (isCurrentRoot()) {
                    androidx.asynclayoutinflater.view.AsyncLayoutInflater(activity)
                        .inflate(R.layout.layout_standby, rootContainer) { view, _, _ ->
                            if (isCurrentRoot()) {
                                rootContainer.addView(view)
                                OledThemeAllInOne.applyThemeToAllCards(view, activity)
                                ViewCompat.requestApplyInsets(view)
                                setupStandbyScreen(savedInstanceState)
                            }
                        }
                }
            }
        }

        return true
    }

    fun saveInstanceState(outState: Bundle) {
        if (settingsViewController.isOpen ||
            activity.findViewById<View>(R.id.settings_container)?.isVisible == true
        ) {
            outState.putBoolean(SettingsViewController.KEY_SETTINGS_OPEN, true)
        }
        if (hotspotViewController.isOpen ||
            activity.findViewById<View>(R.id.hotspot_container)?.isVisible == true
        ) {
            outState.putBoolean(KEY_HOTSPOT_OPEN, true)
        }
        if (standbyViewController.isOpen ||
            activity.findViewById<View>(R.id.standby_container)?.isVisible == true
        ) {
            outState.putBoolean(KEY_STANDBY_OPEN, true)
        }

        com.witherboymcw.superbattery.settings.SettingsSection.entries.forEach { section ->
            if (activity.findViewById<View>(section.dropdownId)?.isVisible == true) {
                outState.putBoolean(section.stateKey, true)
            }
        }
        val scrollView = activity.findViewById<android.widget.ScrollView>(R.id.settings_scroll_view)
            ?: activity.findViewById(R.id.settings_scroll_left)
        scrollView?.let {
            outState.putInt(SettingsViewController.KEY_SETTINGS_SCROLL_Y, it.scrollY)
        }
        val rightScrollView = activity.findViewById<android.widget.ScrollView>(R.id.settings_scroll_right)
        rightScrollView?.let {
            outState.putInt(SettingsViewController.KEY_SETTINGS_SCROLL_RIGHT_Y, it.scrollY)
        }
        val hotspotRecyclerView =
            activity.findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.hotspot_recycler_view)
        val hotspotLayoutManager =
            hotspotRecyclerView?.layoutManager as? androidx.recyclerview.widget.LinearLayoutManager
        if (hotspotLayoutManager != null) {
            val firstPosition = hotspotLayoutManager.findFirstVisibleItemPosition()
            val firstChild = hotspotLayoutManager.findViewByPosition(firstPosition)
            outState.putInt(
                HotspotViewController.KEY_HOTSPOT_SCROLL_POSITION,
                firstPosition,
            )
            outState.putInt(
                HotspotViewController.KEY_HOTSPOT_SCROLL_OFFSET,
                firstChild?.top ?: 0,
            )
        }
    }

    fun restoreOpenSubScreensAfterConfigurationChange() {
        val hotspotContainer = activity.findViewById<View>(R.id.hotspot_container)
        if (hotspotViewController.isOpen || hotspotContainer?.isVisible == true) {
            hotspotViewController.restoreOpenState(activity)
        }
        val standbyContainer = activity.findViewById<View>(R.id.standby_container)
        if (standbyViewController.isOpen || standbyContainer?.isVisible == true) {
            standbyViewController.restoreOpenState(activity)
        }
    }

    fun setupSettingsScreen(savedInstanceState: Bundle? = null) {
        settingsViewController.bind(activity, savedInstanceState)
    }

    fun setupHotspotScreen(savedInstanceState: Bundle? = null) {
        hotspotViewController.bind(activity, savedInstanceState)
    }

    fun setupStandbyScreen(savedInstanceState: Bundle? = null) {
        standbyViewController.bind(activity, savedInstanceState)
    }

    private fun initializeMetricCards() {
        activity.dashboardRenderer.setBatteryCard(
            R.string.metric_battery,
            activity.getString(R.string.placeholder_dash),
            0,
        )
    }

    private fun initDashboardViews() {
        activity.dashboardViews.ramGraph?.suppressMinYLabel = true
        activity.dashboardViews.tempGraph?.suppressMinYLabel = true
        activity.dashboardRenderer.updateBatteryRingGeometry()
        setupRingerModeControls()

        val isMiniSquare = FoldableAwareness.isMiniSquareMode(activity)
        activity.dashboardViews.voltageGraph?.hideYAxisLabels = isMiniSquare
        activity.dashboardViews.ramGraph?.hideYAxisLabels = isMiniSquare
        activity.dashboardViews.tempGraph?.hideYAxisLabels = isMiniSquare
        activity.miniSquareGraphController.bindGraphHeaderOffsets(isMiniSquare)
        activity.miniSquareGraphController.setupMiniSquareGraphSwitching()
    }

    private fun setupRingerModeControls() {
        activity.dashboardViews.btnRingerModeToggle?.setOnClickListener {
            activity.systemMonitorManager.toggleRingerMode {
                Toast.makeText(
                    activity,
                    R.string.grant_notification_access,
                    Toast.LENGTH_SHORT,
                ).show()
                try {
                    activity.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                } catch (error: Exception) {
                    android.util.Log.w(TAG, "Failed to open notification policy settings", error)
                }
            }
        }
    }

    private companion object {
        const val TAG = "DashboardSubScreenManager"
        const val KEY_HOTSPOT_OPEN = "key_hotspot_open"
        const val KEY_STANDBY_OPEN = "key_standby_open"
    }
}
