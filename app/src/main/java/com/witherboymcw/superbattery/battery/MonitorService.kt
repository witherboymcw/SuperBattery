package com.witherboymcw.superbattery.battery

import android.app.Service
import android.content.Intent
import android.os.IBinder
import com.witherboymcw.superbattery.monitors.SystemMonitorManager
import com.witherboymcw.superbattery.monitors.HotspotRootMonitor
import com.witherboymcw.superbattery.monitors.PersistentRootShell
import com.witherboymcw.superbattery.monitors.RootBatteryOverrideManager
import com.witherboymcw.superbattery.widgets.BatteryWidget
import com.witherboymcw.superbattery.widgets.BackgroundWidgetUpdater
import com.witherboymcw.superbattery.settings.AppPreferences
import com.witherboymcw.superbattery.utils.DiscordWebhookHelper
import com.witherboymcw.superbattery.utils.DiscordBatteryWarning
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class BatteryMonitorService : Service() {

    private lateinit var systemMonitorManager: SystemMonitorManager
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        RootBatteryOverrideManager.resumeIfEnabled(this)
        systemMonitorManager = SystemMonitorManager(this)
        systemMonitorManager.startMonitoring(enableContinuousPolling = false)
        HotspotRootMonitor.startMonitoring(this)
        BackgroundWidgetUpdater.start(this, this)
        serviceScope.launch {
            systemMonitorManager.batteryInfoState.collect { info ->
                // Root readings are evaluated at the actual asynchronous refresh sites.
                if (!AppPreferences.isRootOverrideSystemBatteryEnabled(this@BatteryMonitorService)) {
                    DiscordWebhookHelper.onBatteryInfo(this@BatteryMonitorService, info)
                }
                if (info.voltageMv in 1..3400 && !info.isCharging) {
                    if (DiscordWebhookHelper.handlesLocalAlert(
                            this@BatteryMonitorService, info, DiscordBatteryWarning.CRITICAL
                        )) {
                        LowVoltageNotification.suppressForDiscord(this@BatteryMonitorService)
                    } else {
                        LowVoltageNotification.send(this@BatteryMonitorService, info.voltageMv)
                    }
                } else if (info.voltageMv >= 3500 || info.isCharging) {
                    LowVoltageNotification.clearAlertState(this@BatteryMonitorService)
                }
                val refreshIntent = Intent(this@BatteryMonitorService, BatteryWidget::class.java).apply {
                    action = BatteryWidget.ACTION_AUTO_UPDATE
                    setPackage(packageName)
                }
                sendBroadcast(refreshIntent)
            }
        }
    }

    override fun onDestroy() {
        BackgroundWidgetUpdater.stop(this)
        HotspotRootMonitor.stopMonitoring()
        systemMonitorManager.stopMonitoring()
        if (!AppPreferences.isRootOverrideSystemBatteryEnabled(this)) PersistentRootShell.close()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
