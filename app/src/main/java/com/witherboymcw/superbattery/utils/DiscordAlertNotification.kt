package com.witherboymcw.superbattery.utils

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
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.witherboymcw.superbattery.MainActivity
import com.witherboymcw.superbattery.R
import com.witherboymcw.superbattery.screens.settings.SettingsHelper
import com.witherboymcw.superbattery.settings.Permissions

/** Local alerts used by the Discord escalation workflow, separate from standalone warnings. */
internal object DiscordAlertNotification {
    private const val CHANNEL_ID = "discord_battery_alerts"
    private const val TAG = "DiscordBatteryAlert"

    fun canPost(context: Context): Boolean {
        return try {
            if (
                !Permissions.isPostNotificationsEnabled(context) ||
                !NotificationManagerCompat.from(context).areNotificationsEnabled()
            ) {
                return false
            }

            val manager = context.getSystemService(NotificationManager::class.java) ?: return false
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val localized = SettingsHelper.getLocalizedContext(context)
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    localized.getString(R.string.discord_alert_notification_channel),
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    enableVibration(true)
                    setSound(
                        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build(),
                    )
                }
                manager.createNotificationChannel(channel)
            }
            // A user can disable this specific notification channel independently.
            (manager.getNotificationChannel(CHANNEL_ID)?.importance ?: NotificationManager.IMPORTANCE_NONE) >
                NotificationManager.IMPORTANCE_NONE
        } catch (e: Exception) {
            Log.w(TAG, "Notification permission/channel check failed: ${e.javaClass.simpleName}")
            false
        }
    }

    /** True means the notification was submitted successfully, not that the user saw it. */
    fun post(context: Context, group: DiscordWarningGroup, message: String): Boolean {
        return canPost(context) && try {
            val localized = SettingsHelper.getLocalizedContext(context)
            val openApp = PendingIntent.getActivity(
                context,
                7100 + group.ordinal,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_warning)
                .setContentTitle(localized.getString(R.string.discord_alert_notification_title))
                .setContentText(message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setContentIntent(openApp)
                .setAutoCancel(true)
                // Replace the previous warning in this group, but sound/vibrate again if allowed.
                .setOnlyAlertOnce(false)
                .build()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                Log.w(TAG, "Notification permission is not granted")
                return false
            }
            NotificationManagerCompat.from(context).notify(TAG, group.ordinal, notification)
            true
        } catch (e: SecurityException) {
            // Permission can change between checking the channel and posting the notification.
            Log.w(TAG, "Notification permission was revoked", e)
            false
        } catch (e: Exception) {
            Log.w(TAG, "Local notification failed: ${e.javaClass.simpleName}")
            false
        }
    }

    fun cancel(context: Context, group: DiscordWarningGroup) {
        try {
            NotificationManagerCompat.from(context).cancel(TAG, group.ordinal)
        } catch (_: Exception) {
            // A permission change must not interrupt Discord alert processing.
        }
    }
}
