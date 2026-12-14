package com.witherboymcw.superbattery.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.widget.RemoteViews
import com.witherboymcw.superbattery.core.CriticalEventNotification
import com.witherboymcw.superbattery.MainActivity
import com.witherboymcw.superbattery.R
import com.witherboymcw.superbattery.awareness.BatteryMath
import com.witherboymcw.superbattery.source.BatteryMonitor
import com.witherboymcw.superbattery.monitors.RootBatteryOverrideManager
import com.witherboymcw.superbattery.screens.hotspot.HotspotNotificationListener
import com.witherboymcw.superbattery.screens.settings.SettingsHelper
import com.witherboymcw.superbattery.utils.DiscordWebhookHelper
import com.witherboymcw.superbattery.utils.DiscordBatteryWarning
import kotlinx.coroutines.Job

class BatteryWidget : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        refreshWidgetsAsync(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action

        if (
            (action == ACTION_MANUAL_REFRESH ||
                action == ACTION_AUTO_UPDATE ||
                action == Intent.ACTION_POWER_CONNECTED ||
                action == Intent.ACTION_POWER_DISCONNECTED ||
                action == Intent.ACTION_SCREEN_ON)
        ) {
            if (action == ACTION_MANUAL_REFRESH) {
                handleWidgetTap(context)
            }

            refreshWidgetsAsync(context)
        }
    }

    companion object {
        const val ACTION_MANUAL_REFRESH = "com.witherboymcw.superbattery.ACTION_MANUAL_REFRESH"
        const val ACTION_AUTO_UPDATE = "com.witherboymcw.superbattery.ACTION_AUTO_UPDATE"
        const val EXTRA_CLOSE_SETTINGS = "com.witherboymcw.superbattery.EXTRA_CLOSE_SETTINGS"

        internal var lastWidgetTapTimestampMs: Long = 0L

        internal fun isDoubleTap(nowMs: Long, lastTapMs: Long): Boolean {
            val interval = nowMs - lastTapMs
            return interval in 50..400
        }

        internal fun handleWidgetTap(context: Context) {
            val now = SystemClock.elapsedRealtime()
            if (isDoubleTap(now, lastWidgetTapTimestampMs)) {
                lastWidgetTapTimestampMs = 0L
                val mainIntent = Intent(context, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    putExtra(EXTRA_CLOSE_SETTINGS, true)
                }
                context.startActivity(mainIntent)
            } else {
                lastWidgetTapTimestampMs = now
            }
            HotspotNotificationListener.refreshFromWidgetTap()
        }

        internal fun isBatteryLevelCritical(voltageMv: Int, percent: Int): Boolean {
            return voltageMv > 0 && percent in 1..10
        }

        internal fun updateAppWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            smoothedVoltageMv: Int,
            percent: Int,
        ) {
            val views = RemoteViews(context.packageName, R.layout.battery_widget)

            views.setTextViewText(R.id.appwidget_percent, context.getString(R.string.percent_format, percent))
            val percentColor = BatteryMath.percentageColor(percent)
            views.setTextColor(R.id.appwidget_percent, percentColor)

            val voltageUnit = SettingsHelper.getVoltageUnit(context)
            views.setTextViewText(R.id.appwidget_voltage, SettingsHelper.formatVoltage(smoothedVoltageMv, voltageUnit))

            val tapIntent = Intent(context, WidgetTapTrampolineActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
            }
            val tapPendingIntent = PendingIntent.getActivity(
                context,
                appWidgetId,
                tapIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_root, tapPendingIntent)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }

        private val refreshQueue = WidgetRefreshQueue()
        private val monitor = BatteryMonitor()

        internal fun updateAllWidgets(context: Context): Job {
            val app = context.applicationContext
            return refreshQueue.request { refreshAllWidgets(app) }
        }

        private suspend fun refreshAllWidgets(context: Context) {
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val batteryInfo = monitor.refreshBatteryInfo(context)
            DiscordWebhookHelper.onBatteryInfo(context, batteryInfo)
            val smoothedVoltageMv = batteryInfo.voltageMv
            val percent = batteryInfo.level

            if (smoothedVoltageMv > 0 && percent in 1..100) {
                val isCritical = isBatteryLevelCritical(smoothedVoltageMv, percent)
                val localizedContext = SettingsHelper.getLocalizedContext(context)
                updateCriticalEvent(
                    context,
                    "battery_percent",
                    isCritical && !DiscordWebhookHelper.handlesLocalAlert(
                        context, batteryInfo, DiscordBatteryWarning.CRITICAL,
                    ),
                    localizedContext.getString(R.string.critical_percent_title),
                    localizedContext.getString(R.string.critical_percent_message, percent),
                )

                RootBatteryOverrideManager.updateSystemBattery(context, percent)
            }

            val batteryIds = appWidgetManager.getAppWidgetIds(
                ComponentName(context, BatteryWidget::class.java),
            )
            batteryIds.forEach { updateAppWidget(context, appWidgetManager, it, smoothedVoltageMv, percent) }

            val detailsIds = appWidgetManager.getAppWidgetIds(
                ComponentName(context, BatteryDetailsWidget::class.java),
            )
            detailsIds.forEach { BatteryDetailsWidget.updateAppWidgetWithInfo(context, appWidgetManager, it, batteryInfo) }

            CalendarWidgetProvider.updateAllWidgets(context, appWidgetManager)
            SuperWidgetProvider.updateAllWidgetsWithInfo(context, appWidgetManager, batteryInfo)
        }

        internal fun updateCriticalEvent(context: Context, key: String, active: Boolean, title: String, message: String) {
            CriticalEventNotification.update(context, key, active, title, message)
        }
    }
}
