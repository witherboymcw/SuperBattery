package com.witherboymcw.superbattery.utils

import android.view.View
import com.witherboymcw.superbattery.MainActivity
import com.witherboymcw.superbattery.R
import com.witherboymcw.superbattery.screens.dashboard.DashboardLayout
import com.witherboymcw.superbattery.screens.dashboard.DashboardLayout.SwipeDirection
import com.witherboymcw.superbattery.screens.hotspot.HotspotViewController
import com.witherboymcw.superbattery.screens.settings.SettingsViewController
import com.witherboymcw.superbattery.screens.standby.StandbyViewController
import com.witherboymcw.superbattery.ui.Motion

/**
 * Helper responsible for orchestrating DashboardLayout swipe gestures
 * to open/close Settings, Hotspot, and Standby containers.
 */
internal object DrawerNavigationHelper {

    fun setupDashboardSwipeToOpen(
        activity: MainActivity,
        dashboardView: View,
        settingsViewController: SettingsViewController,
        hotspotViewController: HotspotViewController,
        standbyViewController: StandbyViewController,
    ) {
        val dashboard = dashboardView as? DashboardLayout ?: return

        dashboard.swipeSensitivity = 1f
        dashboard.canSwipe = {
            !settingsViewController.isOpen && !hotspotViewController.isOpen && !standbyViewController.isOpen
        }
        dashboard.dualSwipeListener = object : DashboardLayout.DualSwipeListener {
            override fun onSwipeStart(direction: SwipeDirection) {
                val screenWidth = dashboard.width.toFloat().takeIf { it > 0 } ?: Motion.FALLBACK_WIDTH
                val screenHeight = dashboard.height.toFloat().takeIf { it > 0 } ?: Motion.FALLBACK_WIDTH
                when (direction) {
                    SwipeDirection.LEFT_TO_SETTINGS -> {
                        val containerSettings = activity.findViewById<View>(R.id.settings_container)
                        containerSettings?.visibility = View.VISIBLE
                        containerSettings?.translationX = screenWidth
                        activity.dashboardViews.btnSettings?.rotation = 0f
                    }
                    SwipeDirection.RIGHT_TO_HOTSPOT -> {
                        val containerHotspot = activity.findViewById<View>(R.id.hotspot_container)
                        containerHotspot?.visibility = View.VISIBLE
                        containerHotspot?.translationX = -screenWidth
                    }
                    SwipeDirection.TOP_TO_STANDBY -> {
                        val containerStandby = activity.findViewById<View>(R.id.standby_container)
                        standbyViewController.prepareForSwipe(activity)
                        containerStandby?.visibility = View.VISIBLE
                        containerStandby?.translationY = -screenHeight
                    }
                    SwipeDirection.NONE -> Unit
                }
            }

            override fun onSwipeProgress(direction: SwipeDirection, delta: Float, targetVal: Float) {
                val screenWidth = dashboard.width.toFloat().takeIf { it > 0 } ?: Motion.FALLBACK_WIDTH
                when (direction) {
                    SwipeDirection.LEFT_TO_SETTINGS -> {
                        val containerSettings = activity.findViewById<View>(R.id.settings_container)
                        containerSettings?.visibility = View.VISIBLE
                        containerSettings?.translationX = targetVal
                        val progress = (1f - (targetVal / screenWidth)).coerceIn(0f, 1f)
                        activity.dashboardViews.btnSettings?.rotation = progress * 90f
                    }
                    SwipeDirection.RIGHT_TO_HOTSPOT -> {
                        val containerHotspot = activity.findViewById<View>(R.id.hotspot_container)
                        containerHotspot?.visibility = View.VISIBLE
                        containerHotspot?.translationX = targetVal
                    }
                    SwipeDirection.TOP_TO_STANDBY -> {
                        val containerStandby = activity.findViewById<View>(R.id.standby_container)
                        containerStandby?.visibility = View.VISIBLE
                        containerStandby?.translationY = targetVal
                    }
                    SwipeDirection.NONE -> Unit
                }
            }

            override fun onSwipeEnd(direction: SwipeDirection, shouldOpen: Boolean) {
                val screenWidth = dashboard.width.toFloat().takeIf { it > 0 } ?: Motion.FALLBACK_WIDTH
                val screenHeight = dashboard.height.toFloat().takeIf { it > 0 } ?: Motion.FALLBACK_WIDTH
                when (direction) {
                    SwipeDirection.LEFT_TO_SETTINGS -> {
                        if (shouldOpen) {
                            settingsViewController.openScreen(activity, fromCurrent = true)
                        } else {
                            val containerSettings = activity.findViewById<View>(R.id.settings_container)
                            settingsViewController.isOpen = false
                            containerSettings?.animate()?.cancel()
                            val remainingDistance = kotlin.math.abs(screenWidth - (containerSettings?.translationX ?: screenWidth))
                            val ratio = (remainingDistance / screenWidth).coerceIn(0f, 1f)
                            val duration = (ratio * 250L).toLong().coerceIn(100L, 250L)
                            containerSettings?.animate()
                                ?.translationX(screenWidth)
                                ?.setDuration(duration)
                                ?.setInterpolator(Motion.interpolator)
                                ?.withLayer()
                                ?.withEndAction { containerSettings.visibility = View.GONE }
                                ?.start()
                            val btnSettings = activity.dashboardViews.btnSettings
                            btnSettings?.animate()?.cancel()
                            btnSettings?.animate()
                                ?.rotation(0f)
                                ?.setDuration(duration)
                                ?.setInterpolator(Motion.interpolator)
                                ?.start()
                        }
                    }
                    SwipeDirection.RIGHT_TO_HOTSPOT -> {
                        if (shouldOpen) {
                            hotspotViewController.openScreen(activity, fromCurrent = true)
                        } else {
                            val containerHotspot = activity.findViewById<View>(R.id.hotspot_container)
                            hotspotViewController.isOpen = false
                            containerHotspot?.animate()?.cancel()
                            val remainingDistance = kotlin.math.abs(-screenWidth - (containerHotspot?.translationX ?: -screenWidth))
                            val ratio = (remainingDistance / screenWidth).coerceIn(0f, 1f)
                            val duration = (ratio * 250L).toLong().coerceIn(100L, 250L)
                            containerHotspot?.animate()
                                ?.translationX(-screenWidth)
                                ?.setDuration(duration)
                                ?.setInterpolator(Motion.interpolator)
                                ?.withLayer()
                                ?.withEndAction { containerHotspot.visibility = View.GONE }
                                ?.start()
                        }
                    }
                    SwipeDirection.TOP_TO_STANDBY -> {
                        if (shouldOpen) {
                            standbyViewController.openScreen(activity, fromCurrent = true)
                        } else {
                            val containerStandby = activity.findViewById<View>(R.id.standby_container)
                            standbyViewController.isOpen = false
                            containerStandby?.animate()?.cancel()
                            val remainingDistance = kotlin.math.abs(-screenHeight - (containerStandby?.translationY ?: -screenHeight))
                            val ratio = (remainingDistance / screenHeight).coerceIn(0f, 1f)
                            val duration = (ratio * 250L).toLong().coerceIn(100L, 250L)
                            containerStandby?.animate()
                                ?.translationY(-screenHeight)
                                ?.setDuration(duration)
                                ?.setInterpolator(Motion.interpolator)
                                ?.withLayer()
                                ?.withEndAction { containerStandby.visibility = View.GONE }
                                ?.start()
                        }
                    }
                    SwipeDirection.NONE -> Unit
                }
            }
        }
    }
}
