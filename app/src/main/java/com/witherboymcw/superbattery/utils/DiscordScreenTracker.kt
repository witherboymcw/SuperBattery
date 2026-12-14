package com.witherboymcw.superbattery.utils

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Rect
import android.util.Log
import android.view.View
import android.view.ViewTreeObserver
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.witherboymcw.superbattery.R
import com.witherboymcw.superbattery.screens.settings.SettingsHelper

internal class DiscordScreenTracker(
    private val activity: Activity,
    private val isStandbyOpen: () -> Boolean,
) {
    private val discordScreenToken = Any()
    private var discordScreenTrackingActive = false
    private var discordPowerReceiverRegistered = false
    private val discordScreenRect = Rect()
    private val discordPreDrawListener = ViewTreeObserver.OnPreDrawListener {
        updateDiscordScreenPresence()
        true
    }
    private val discordPowerReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            DiscordScreenGate.onDisplayPowerChanged(context)
        }
    }

    fun onStart() {
        // A paused Activity may still be visible (split screen or a translucent dialog).
        // Block before the Activity starts drawing; only onStop removes this token.
        discordScreenTrackingActive = true
        blockDiscordForInteractiveScreen()
        activity.window.decorView.viewTreeObserver.addOnPreDrawListener(discordPreDrawListener)
        try {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_SCREEN_OFF)
            }
            ContextCompat.registerReceiver(
                activity, discordPowerReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            discordPowerReceiverRegistered = true
        } catch (e: Exception) {
            Log.w(TAG, "Unable to observe display power changes", e)
        }
    }

    fun onResume() {
        updateDiscordScreenPresence()
    }

    fun onStop() {
        stopDiscordScreenTracking()
    }

    fun onDestroy() {
        stopDiscordScreenTracking()
    }

    fun blockDiscordForInteractiveScreen() {
        if (!discordScreenTrackingActive) return
        DiscordScreenGate.update(activity, discordScreenToken, DiscordScreenPresence.Screen.INTERACTIVE)
    }

    fun updateDiscordScreenPresence() {
        if (!discordScreenTrackingActive) return

        fun isActuallyVisible(view: View?): Boolean =
            (view != null && view.isShown && view.getGlobalVisibleRect(discordScreenRect))

        val standby = activity.findViewById<View>(R.id.standby_container)
        // A partially opened/closed standby drawer still exposes the dashboard.
        val standbyOnly = isStandbyOpen() && standby != null &&
            standby.isShown && standby.width > 0 && standby.height > 0 &&
            standby.translationX == 0f && standby.translationY == 0f &&
            !isActuallyVisible(activity.findViewById(R.id.settings_container)) &&
            !isActuallyVisible(activity.findViewById(R.id.hotspot_container))

        DiscordScreenGate.update(
            activity, discordScreenToken,
            if (standbyOnly) DiscordScreenPresence.Screen.STANDBY else DiscordScreenPresence.Screen.INTERACTIVE,
        )
    }

    fun showDiscordTestPrompt() {
        if (DiscordWebhookHelper.isTestMessagePending()) return
        val configError = DiscordWebhookHelper.configurationError(activity)
        val dialog = MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.discord_test_title)

        if (configError != null) {
            dialog.setMessage(configError.messageRes)
                .setPositiveButton(android.R.string.ok, null)
        } else {
            dialog.setMessage(R.string.discord_test_prompt)
                .setNegativeButton(R.string.btn_cancel, null)
                .setPositiveButton(R.string.discord_test_send) { _, _ ->
                    // Use the application context so a confirmed test can complete after this
                    // Activity is hidden, including when it is closed rather than paused.
                    val appContext = activity.applicationContext
                    DiscordWebhookHelper.requestTestMessage(appContext) { result ->
                        Toast.makeText(
                            SettingsHelper.getLocalizedContext(appContext), result.messageRes, Toast.LENGTH_LONG,
                        ).show()
                    }
                }
        }
        dialog.show()
    }

    private fun stopDiscordScreenTracking() {
        if (discordScreenTrackingActive) {
            discordScreenTrackingActive = false
            val observer = activity.window.decorView.viewTreeObserver
            if (observer.isAlive) observer.removeOnPreDrawListener(discordPreDrawListener)
        }
        if (discordPowerReceiverRegistered) {
            try {
                activity.unregisterReceiver(discordPowerReceiver)
            } catch (_: IllegalArgumentException) { }
            discordPowerReceiverRegistered = false
        }
        DiscordScreenGate.update(activity, discordScreenToken, DiscordScreenPresence.Screen.HIDDEN)
    }

    private companion object {
        const val TAG = "DiscordScreenTracker"
    }
}
