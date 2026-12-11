package com.witherboymcw.superbattery.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.witherboymcw.superbattery.monitors.DeviceConnectionCounter
import com.witherboymcw.superbattery.R
import com.witherboymcw.superbattery.utils.DiscordWebhookHelper
import com.witherboymcw.superbattery.utils.DiscordBatteryWarning
import com.witherboymcw.superbattery.monitors.BatteryInfo
import com.witherboymcw.superbattery.screens.settings.SettingsHelper

class BatteryDetailsWidget : AppWidgetProvider() {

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
    }

    companion object {
        internal fun updateAppWidgetWithInfo(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            batteryInfo: BatteryInfo
        ) {
            val tempCelsius = batteryInfo.temperatureC

            val localizedContext = SettingsHelper.getLocalizedContext(context)
            val views = RemoteViews(context.packageName, R.layout.battery_details_widget)
            val formattedTemp = SettingsHelper.formatWidgetTemperature(context, tempCelsius)
            views.setTextViewText(R.id.appwidget_temperature, formattedTemp)
            val temperatureColor = temperatureColor(tempCelsius)
            views.setTextColor(R.id.appwidget_temperature, temperatureColor)
            if (tempCelsius > 0f) {
                BatteryWidget.updateCriticalEvent(
                    context,
                    "temperature",
                    tempCelsius >= 45f && !DiscordWebhookHelper.handlesLocalAlert(
                        context, batteryInfo, DiscordBatteryWarning.OVERHEATED
                    ),
                    localizedContext.getString(R.string.critical_temperature_title),
                    localizedContext.getString(R.string.critical_temperature_message, formattedTemp)
                )
            }
            views.setTextViewText(
                R.id.appwidget_clients,
                DeviceConnectionCounter.displayText(context)
            )

            val tapIntent = Intent(context, WidgetTapTrampolineActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
            }
            val tapPendingIntent = PendingIntent.getActivity(
                context,
                200_000 + appWidgetId,
                tapIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_details_root, tapPendingIntent)
            appWidgetManager.updateAppWidget(appWidgetId, views)
        }

        internal fun temperatureColor(tempCelsius: Float): Int =
            com.witherboymcw.superbattery.core.MetricColors.getTemperatureColor(tempCelsius)
    }
}
