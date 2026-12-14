package com.witherboymcw.superbattery.battery

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.witherboymcw.superbattery.MainActivity
import com.witherboymcw.superbattery.R
import com.witherboymcw.superbattery.settings.Permissions

internal object LowVoltageNotification {
    private const val CHANNEL_ID = "low_battery_voltage"
    private const val NOTIFICATION_ID = 3400
    private const val PREFS_NAME = "low_voltage_alert"
    private const val PREF_ALERT_ACTIVE = "alert_active"

    fun send(context: Context, voltageMv: Int) {
        val preferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (preferences.getBoolean(PREF_ALERT_ACTIVE, false)) return

        if (!Permissions.isPostNotificationsEnabled(context)) return

        val manager = NotificationManagerCompat.from(context)
        if (!createChannel(context)) return
        val openAppIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setContentTitle(context.getString(R.string.low_voltage_title))
            .setContentText(context.getString(R.string.low_voltage_message, voltageMv))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setContentIntent(openAppIntent)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .build()

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) return
            manager.notify(NOTIFICATION_ID, notification)
            preferences.edit { putBoolean(PREF_ALERT_ACTIVE, true) }
        } catch (_: SecurityException) {
            // Notification permission can be revoked while the app is running.
        }
    }

    fun suppressForDiscord(context: Context) {
        val preferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!preferences.getBoolean(PREF_ALERT_ACTIVE, false)) return
        try {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        } catch (_: SecurityException) { }
        clearAlertState(context)
    }

    fun clearAlertState(context: Context) {
        val preferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (preferences.getBoolean(PREF_ALERT_ACTIVE, false)) {
            preferences.edit { putBoolean(PREF_ALERT_ACTIVE, false) }
        }
    }

    private fun createChannel(context: Context): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        return try {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.low_voltage_channel),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 500, 250, 500)
                setSound(
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build(),
                )
            }
            manager.createNotificationChannel(channel)
            true
        } catch (_: SecurityException) {
            false
        }
    }
}
