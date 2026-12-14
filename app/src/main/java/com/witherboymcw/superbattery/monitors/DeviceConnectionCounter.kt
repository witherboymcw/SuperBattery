package com.witherboymcw.superbattery.monitors

import android.content.Context
import com.witherboymcw.superbattery.R
import com.witherboymcw.superbattery.screens.hotspot.HotspotNotificationListener
import com.witherboymcw.superbattery.screens.settings.SettingsHelper

internal object DeviceConnectionCounter {
    fun displayText(context: Context): String {
        val localizedContext = SettingsHelper.getLocalizedContext(context)
        return when (val status = HotspotNotificationListener.loadCurrentStatus(context)) {
            is HotspotNotificationListener.Companion.HotspotState.OFF ->
                localizedContext.getString(R.string.hotspot_radio_off)
            is HotspotNotificationListener.Companion.HotspotState.OnEmpty ->
                localizedContext.getString(R.string.hotspot_clients_count, 0)
            is HotspotNotificationListener.Companion.HotspotState.OnConnected ->
                localizedContext.getString(R.string.hotspot_clients_count, status.clients)
        }
    }
}
