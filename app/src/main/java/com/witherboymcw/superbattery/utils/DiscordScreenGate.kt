package com.witherboymcw.superbattery.utils

import android.content.Context
import android.os.PowerManager

/** Track each visible activity independently, including partially visible multi-window activities. */
internal class DiscordScreenPresence {
    enum class Screen { HIDDEN, STANDBY, INTERACTIVE }

    private val interactiveScreens = mutableSetOf<Any>()

    @Synchronized
    fun update(token: Any, screen: Screen): Boolean {
        val wasBlocked = interactiveScreens.isNotEmpty()
        if (screen == Screen.INTERACTIVE) interactiveScreens.add(token)
        else interactiveScreens.remove(token)
        return wasBlocked != interactiveScreens.isNotEmpty()
    }

    @Synchronized
    fun blocks(screenInteractive: Boolean): Boolean =
        screenInteractive && interactiveScreens.isNotEmpty()
}

/** Process-wide admission gate for automatic webhook requests. */
internal object DiscordScreenGate {
    private val presence = DiscordScreenPresence()

    fun update(context: Context, token: Any, screen: DiscordScreenPresence.Screen) {
        if (presence.update(token, screen)) signalChange(context)
    }

    fun onDisplayPowerChanged(context: Context) {
        signalChange(context)
    }

    private fun signalChange(context: Context) {
        if (canPost(context)) {
            DiscordWebhookHelper.onScreenAvailable(context)
        }
    }

    fun canPost(context: Context): Boolean {
        // No interactive application screen is tracked: background or standby.
        if (!presence.blocks(screenInteractive = true)) return true
        val interactive = try {
            context.getSystemService(PowerManager::class.java)?.isInteractive ?: true
        } catch (_: Exception) {
            true // Fail closed if the display state is unavailable.
        }
        return !presence.blocks(interactive)
    }

}
