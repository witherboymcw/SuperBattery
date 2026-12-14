package com.witherboymcw.superbattery.screens.dashboard

import android.app.ActivityManager
import android.os.SystemClock
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.witherboymcw.superbattery.awareness.BatteryPowerInfo
import com.witherboymcw.superbattery.awareness.RefreshRateAwareness
import com.witherboymcw.superbattery.awareness.getBatteryPowerInfo
import com.witherboymcw.superbattery.monitors.BatteryInfo
import com.witherboymcw.superbattery.monitors.NetworkSpeed
import com.witherboymcw.superbattery.monitors.RootBatteryOverrideManager
import com.witherboymcw.superbattery.monitors.SystemMonitorManager
import com.witherboymcw.superbattery.settings.DashboardPolling
import com.witherboymcw.superbattery.screens.settings.SettingsHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.milliseconds

class DashboardTelemetryPoller(
    private val activity: ComponentActivity,
    private val systemMonitorManager: SystemMonitorManager,
    private val dashboardViewModel: DashboardViewModel,
    private val dashboardRenderer: DashboardRenderer,
    private val updateStandbyMetrics: (DashboardUiState) -> Unit,
) {
    private val memoryInfo = ActivityManager.MemoryInfo()
    private var lastRootCheckMs = -500L

    fun startPolling(refreshIntervalState: StateFlow<Long>) {
        activity.lifecycleScope.launch {
            activity.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                refreshIntervalState.collectLatest { intervalMs ->
                    var deadline = SystemClock.elapsedRealtimeNanos()
                    while (this@repeatOnLifecycle.isActive) {
                        val period = DashboardPolling.periodNanos(intervalMs) {
                            RefreshRateAwareness.getCurrentRefreshRateHz(activity)
                        }
                        pollDashboard()
                        val now = SystemClock.elapsedRealtimeNanos()
                        deadline = DashboardPolling.nextDeadline(deadline, period, now)
                        delay((((deadline - now) + 999_999L) / 1_000_000L).milliseconds)
                    }
                }
            }
        }
    }

    suspend fun pollDashboard() {
        val telemetry = try {
            withContext(Dispatchers.IO) {
                val batteryInfo = systemMonitorManager.getDashboardBatteryInfo()
                val networkSpeed = systemMonitorManager.updateNetworkSpeed()
                val powerInfo = getBatteryPowerInfo(
                    activity.applicationContext,
                    batteryInfoOverride = batteryInfo,
                )
                val memoryManager = activity.getSystemService(ActivityManager::class.java)
                val totalMemBytes: Long
                val availMemBytes: Long
                synchronized(memoryInfo) {
                    memoryManager?.getMemoryInfo(memoryInfo)
                    totalMemBytes = memoryInfo.totalMem
                    availMemBytes = memoryInfo.availMem
                }

                DashboardTelemetry(
                    batteryInfo = batteryInfo,
                    powerInfo = powerInfo,
                    networkSpeed = networkSpeed,
                    totalMemBytes = totalMemBytes,
                    availMemBytes = availMemBytes,
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w(TAG, "Failed to collect dashboard telemetry", error)
            return
        }

        if (activity.isFinishing || activity.isDestroyed) return

        val (
            batteryInfo,
            powerInfo,
            networkSpeed,
            totalMemBytes,
            availMemBytes,
        ) = telemetry

        dashboardRenderer.updateRingerModeIcon(systemMonitorManager.ringerModeState.value)
        dashboardRenderer.updateWifiStatus(systemMonitorManager.wifiState.value)
        dashboardRenderer.updateBluetoothStatus(systemMonitorManager.bluetoothState.value)
        dashboardRenderer.updateSimSignalStatus(systemMonitorManager.simState.value)
        val uiState = dashboardViewModel.buildUiState(
            batteryInfo = batteryInfo,
            powerInfo = powerInfo,
            networkSpeed = networkSpeed,
            totalMemBytes = totalMemBytes,
            availMemBytes = availMemBytes,
            voltageUnit = SettingsHelper.getVoltageUnit(activity),
            ramUnit = SettingsHelper.getRamUnit(activity),
            tempUnit = SettingsHelper.getTemperatureUnit(activity),
            isUseSuperBattery = SettingsHelper.isUseSuperBatteryCounter(activity),
        )

        uiState.batteryPercent?.let { percent ->
            val now = SystemClock.elapsedRealtime()
            if (now - lastRootCheckMs < ROOT_UPDATE_INTERVAL_MS) return@let
            lastRootCheckMs = now
            RootBatteryOverrideManager.updateSystemBatteryAsync(
                activity.applicationContext,
                percent,
            )
        }

        updateStandbyMetrics(uiState)
        dashboardRenderer.renderDashboardUiState(uiState)
    }

    private data class DashboardTelemetry(
        val batteryInfo: BatteryInfo,
        val powerInfo: BatteryPowerInfo?,
        val networkSpeed: NetworkSpeed,
        val totalMemBytes: Long,
        val availMemBytes: Long,
    )

    private companion object {
        const val TAG = "DashboardTelemetryPoller"
        const val ROOT_UPDATE_INTERVAL_MS = 500L
    }
}
