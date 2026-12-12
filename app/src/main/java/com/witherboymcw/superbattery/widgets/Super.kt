package com.witherboymcw.superbattery.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.witherboymcw.superbattery.monitors.DeviceConnectionCounter
import com.witherboymcw.superbattery.R
import com.witherboymcw.superbattery.utils.DiscordWebhookHelper
import com.witherboymcw.superbattery.utils.DiscordBatteryWarning
import com.witherboymcw.superbattery.awareness.BatteryMath
import com.witherboymcw.superbattery.monitors.BatteryInfo
import com.witherboymcw.superbattery.screens.settings.SettingsHelper

class SuperWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pending = goAsync()
        BatteryWidget.updateAllWidgetsAsync(context, appWidgetManager) { pending.finish() }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == BatteryWidget.ACTION_MANUAL_REFRESH) {
            BatteryWidget.handleWidgetTap(context)
            val pending = goAsync()
            BatteryWidget.updateAllWidgetsAsync(context, AppWidgetManager.getInstance(context)) { pending.finish() }
        }
        when (intent.action) {
            Intent.ACTION_DATE_CHANGED,
            "android.intent.action.TIME_SET",
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_LOCALE_CHANGED -> {
                val pending = goAsync()
                BatteryWidget.updateAllWidgetsAsync(context, AppWidgetManager.getInstance(context)) { pending.finish() }
            }
        }
    }

    companion object {
        internal fun updateAllWidgetsWithInfo(context: Context, manager: AppWidgetManager, batteryInfo: BatteryInfo) {
            val ids = manager.getAppWidgetIds(ComponentName(context, SuperWidgetProvider::class.java))
            if (ids.isEmpty()) return
            ids.forEach { updateAppWidgetWithInfo(context, manager, it, batteryInfo) }
        }

        internal fun updateAppWidgetWithInfo(context: Context, manager: AppWidgetManager, appWidgetId: Int, batteryInfo: BatteryInfo) {
            val voltage = batteryInfo.voltageMv
            val temperatureC = batteryInfo.temperatureC
            val percent = batteryInfo.level

            val localizedContext = SettingsHelper.getLocalizedContext(context)
            val formattedTemp = SettingsHelper.formatWidgetTemperature(context, temperatureC)
            if (temperatureC > 0f) {
                BatteryWidget.updateCriticalEvent(
                    context,
                    "temperature",
                    temperatureC >= 45f && !DiscordWebhookHelper.handlesLocalAlert(
                        context, batteryInfo, DiscordBatteryWarning.OVERHEATED
                    ),
                    localizedContext.getString(R.string.critical_temperature_title),
                    localizedContext.getString(R.string.critical_temperature_message, formattedTemp)
                )
            }

            val views = RemoteViews(context.packageName, R.layout.widget_super_5x1).apply {
                setTextViewText(R.id.super_temperature, formattedTemp)
                setTextColor(R.id.super_temperature, BatteryDetailsWidget.temperatureColor(temperatureC))
                setTextViewText(R.id.super_clients, DeviceConnectionCounter.displayText(context))
                CalendarWidgetProvider.applyDateText(
                    context,
                    this,
                    R.id.super_solar_date,
                    R.id.super_lunar_date,
                    "EEE, dd - MM"
                )
                setTextViewText(R.id.super_battery_percent, "$percent%")
                setTextColor(R.id.super_battery_percent, BatteryMath.percentageColor(percent))
                val voltageUnit = SettingsHelper.getVoltageUnit(context)
                setTextViewText(R.id.super_voltage, if (voltage > 0) SettingsHelper.formatVoltage(voltage, voltageUnit) else "—")
            }
            val tapIntent = Intent(context, WidgetTapTrampolineActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
            }
            val tapPendingIntent = PendingIntent.getActivity(
                context,
                300_000 + appWidgetId,
                tapIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.super_widget_root, tapPendingIntent)
            manager.updateAppWidget(appWidgetId, views)
        }
    }
}
