package com.witherboymcw.superbattery.screens.dashboard

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ScrollView
import android.widget.Toast
import androidx.annotation.IdRes
import androidx.annotation.LayoutRes
import androidx.asynclayoutinflater.view.AsyncLayoutInflater
import androidx.core.view.ViewCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.witherboymcw.superbattery.MainActivity
import com.witherboymcw.superbattery.R
import com.witherboymcw.superbattery.awareness.CornerAwareness
import com.witherboymcw.superbattery.awareness.FoldableAwareness
import com.witherboymcw.superbattery.awareness.NotchAwareness
import com.witherboymcw.superbattery.screens.hotspot.HotspotViewController
import com.witherboymcw.superbattery.screens.settings.SettingsViewController
import com.witherboymcw.superbattery.screens.standby.StandbyViewController
import com.witherboymcw.superbattery.settings.AppPreferences
import com.witherboymcw.superbattery.settings.SettingsSection
import com.witherboymcw.superbattery.awareness.OledThemeAllInOne
import com.witherboymcw.superbattery.utils.DrawerNavigationHelper

internal class DashboardLayoutCoordinator(
    private val activity: MainActivity,
    private val settingsViewController: SettingsViewController,
    private val hotspotViewController: HotspotViewController,
    private val standbyViewController: StandbyViewController,
) {
    private var currentLayoutResId = 0

    fun onConfigurationChanged() {
        updateLayoutIfNeeded()
        NotchAwareness.updateAllHeaders(activity)
        activity.applyThickChinPadding()
        restoreOpenSubScreensAfterConfigurationChange()
        activity.miniSquareGraphController.applyGraphBackgrounds(
            OledThemeAllInOne.getEffectiveThemeForGraph(activity),
        )
    }

    fun loadRefreshInterval() {
        activity.refreshIntervalMs =
            AppPreferences.getRefreshIntervalMs(activity)
    }

    private fun bindLayout() {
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
            activity.screenTracker.showDiscordTestPrompt()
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

        activity.screenTracker.blockDiscordForInteractiveScreen()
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
        inflateScreen(
            rootContainer,
            if (isMiniSquare) R.layout.layout_settings_single_column else R.layout.layout_settings,
            isSettingsOpen,
        ) {
            applyDrawerStyle(R.id.card_settings_back)
            settingsViewController.bind(activity, savedInstanceState)
            if (isSettingsOpen) settingsViewController.restoreOpenState(activity)
        }
        inflateScreen(
            rootContainer,
            if (isMiniSquare) R.layout.layout_hotspot_single_column else R.layout.layout_hotspot,
            isHotspotOpen,
        ) {
            applyDrawerStyle(R.id.card_hotspot_back)
            hotspotViewController.bind(activity, savedInstanceState)
            if (isHotspotOpen) hotspotViewController.restoreOpenState(activity)
        }
        inflateScreen(rootContainer, R.layout.layout_standby, isStandbyOpen) { view ->
            ViewCompat.requestApplyInsets(view)
            standbyViewController.bind(activity)
            if (isStandbyOpen) standbyViewController.restoreOpenState(activity)
        }
        return true
    }

    private fun applyDrawerStyle(@IdRes backCard: Int) {
        OledThemeAllInOne.applySolidCardTheme(activity.findViewById(backCard), activity)
        activity.applyThickChinPadding()
        NotchAwareness.updateAllHeaders(activity)
    }

    // Restore visible screens before the first frame. Hidden screens can load after it.
    private fun inflateScreen(
        root: ViewGroup,
        @LayoutRes layout: Int,
        isOpen: Boolean,
        bind: (View) -> Unit,
    ) {
        fun attach(view: View) {
            root.addView(view)
            if (isOpen) view.visibility = View.VISIBLE
            OledThemeAllInOne.applyThemeToAllCards(view, activity)
            bind(view)
        }

        if (isOpen) {
            attach(LayoutInflater.from(activity).inflate(layout, root, false))
            return
        }

        // A fold or rotation can replace the root before either callback runs.
        fun isCurrentRoot() = !activity.isFinishing && !activity.isDestroyed &&
            activity.findViewById<View>(R.id.main) === root

        activity.window.decorView.post {
            if (isCurrentRoot()) {
                AsyncLayoutInflater(activity).inflate(layout, root) { view, _, _ ->
                    if (isCurrentRoot()) attach(view)
                }
            }
        }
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

        SettingsSection.entries.forEach { section ->
            if (activity.findViewById<View>(section.dropdownId)?.isVisible == true) {
                outState.putBoolean(section.stateKey, true)
            }
        }
        val scrollView: ScrollView? = activity.findViewById<ScrollView>(R.id.settings_scroll_view)
            ?: activity.findViewById<ScrollView>(R.id.settings_scroll_left)
        scrollView?.let { outState.putInt(SettingsViewController.KEY_SETTINGS_SCROLL_Y, it.scrollY) }
        val rightScrollView = activity.findViewById<ScrollView>(R.id.settings_scroll_right)
        rightScrollView?.let {
            outState.putInt(SettingsViewController.KEY_SETTINGS_SCROLL_RIGHT_Y, it.scrollY)
        }
        val hotspotRecyclerView =
            activity.findViewById<RecyclerView>(R.id.hotspot_recycler_view)
        val hotspotLayoutManager =
            hotspotRecyclerView?.layoutManager as? LinearLayoutManager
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

    private fun restoreOpenSubScreensAfterConfigurationChange() {
        val hotspotContainer = activity.findViewById<View>(R.id.hotspot_container)
        if (hotspotViewController.isOpen || hotspotContainer?.isVisible == true) {
            hotspotViewController.restoreOpenState(activity)
        }
        val standbyContainer = activity.findViewById<View>(R.id.standby_container)
        if (standbyViewController.isOpen || standbyContainer?.isVisible == true) {
            standbyViewController.restoreOpenState(activity)
        }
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
                    Log.w(TAG, "Failed to open notification policy settings", error)
                }
            }
        }
    }

    private companion object {
        const val TAG = "DashboardLayoutCoordinator"
        const val KEY_HOTSPOT_OPEN = "key_hotspot_open"
        const val KEY_STANDBY_OPEN = "key_standby_open"
    }
}
