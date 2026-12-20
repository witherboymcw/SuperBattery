package com.witherboymcw.superbattery.battery

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.util.Log
import com.witherboymcw.superbattery.monitors.BatteryInfo
import com.witherboymcw.superbattery.monitors.SystemMonitorManager
import com.witherboymcw.superbattery.monitors.HotspotRootMonitor
import com.witherboymcw.superbattery.monitors.PersistentRootShell
import com.witherboymcw.superbattery.monitors.RootBatteryOverrideManager
import com.witherboymcw.superbattery.widgets.BatteryWidget
import com.witherboymcw.superbattery.widgets.BackgroundWidgetUpdater
import com.witherboymcw.superbattery.settings.AppPreferences
import com.witherboymcw.superbattery.discord.WebhookHelper
import com.witherboymcw.superbattery.discord.DiscordBatteryWarning
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

class BatteryMonitorService : Service() {

    private lateinit var systemMonitorManager: SystemMonitorManager
    private val widgetOwner = Any()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        RootBatteryOverrideManager.resumeIfEnabled(this)
        systemMonitorManager = SystemMonitorManager(this)
        systemMonitorManager.startMonitoring(enableContinuousPolling = false)
        HotspotRootMonitor.startMonitoring(this, widgetOwner)
        BackgroundWidgetUpdater.start(this, widgetOwner)
        serviceScope.launch {
            systemMonitorManager.batteryInfoState.filterNotNull().collect { info ->
                try {
                    handleReading(info)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (e: RuntimeException) {
                    Log.w(TAG, "Cannot process battery event", e)
                }
            }
        }
    }

    private fun handleReading(info: BatteryInfo) {
        val app = applicationContext
        if (!AppPreferences.isRootOverrideSystemBatteryEnabled(app)) {
            WebhookHelper.onBatteryInfo(app, info)
        }
        when {
            info.voltageMv in 1..LOW_VOLTAGE_MV && !info.isCharging -> {
                if (WebhookHelper.handlesLocalAlert(app, info, DiscordBatteryWarning.CRITICAL)) {
                    LowVoltageNotification.suppressForDiscord(app)
                } else {
                    LowVoltageNotification.send(app, info.voltageMv)
                }
            }
            info.voltageMv >= RECOVERY_MV || info.isCharging -> {
                LowVoltageNotification.clearAlertState(app)
            }
        }
        app.sendBroadcast(Intent(app, BatteryWidget::class.java).apply {
            action = BatteryWidget.ACTION_AUTO_UPDATE
            `package` = app.packageName
        },)
    }

    override fun onDestroy() {
        serviceScope.cancel()
        BackgroundWidgetUpdater.stop(widgetOwner)
        HotspotRootMonitor.stopMonitoring(widgetOwner)
        systemMonitorManager.stopMonitoring()
        if (!AppPreferences.isRootOverrideSystemBatteryEnabled(this)) PersistentRootShell.closeAsync()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private companion object {
        const val TAG = "BatteryMonitorService"
        const val LOW_VOLTAGE_MV = 3400
        const val RECOVERY_MV = 3500
    }
}
