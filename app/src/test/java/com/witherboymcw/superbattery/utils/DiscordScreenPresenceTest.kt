package com.witherboymcw.superbattery.utils

import com.witherboymcw.superbattery.discord.DiscordScreenPresence
import com.witherboymcw.superbattery.discord.DiscordScreenPresence.Screen
import org.junit.Assert.*
import org.junit.Test

class DiscordScreenPresenceTest {
    @Test
    fun hiddenAppAndStandbyPermitDiscordWhileInteractiveScreensBlockIt() {
        val presence = DiscordScreenPresence()
        val activity = Any()
        assertFalse(presence.blocks(screenInteractive = true))

        assertTrue(presence.update(activity, Screen.INTERACTIVE))
        assertTrue(presence.blocks(screenInteractive = true))

        assertTrue(presence.update(activity, Screen.STANDBY))
        assertFalse(presence.blocks(screenInteractive = true))

        assertTrue(presence.update(activity, Screen.INTERACTIVE))
        assertTrue(presence.blocks(screenInteractive = true))

        assertTrue(presence.update(activity, Screen.HIDDEN))
        assertFalse(presence.blocks(screenInteractive = true))
    }

    @Test
    fun screenOffAllowsDiscordEvenIfActivityHasNotStopped() {
        val presence = DiscordScreenPresence()
        presence.update(Any(), Screen.INTERACTIVE)
        assertTrue(presence.blocks(screenInteractive = true))
        assertFalse(presence.blocks(screenInteractive = false))
        assertTrue(presence.blocks(screenInteractive = true))
    }

    @Test
    fun anyVisibleDashboardBlocksDiscordAcrossMultipleActivityInstances() {
        val presence = DiscordScreenPresence()
        val first = Any()
        val second = Any()

        assertTrue(presence.update(first, Screen.INTERACTIVE))
        assertFalse(presence.update(second, Screen.INTERACTIVE))
        assertFalse(presence.update(first, Screen.STANDBY))
        assertTrue(presence.blocks(screenInteractive = true))

        assertTrue(presence.update(second, Screen.HIDDEN))
        assertFalse(presence.blocks(screenInteractive = true))
        assertFalse(presence.update(first, Screen.HIDDEN))
    }

    @Test
    fun repeatedPreDrawCallbacksDoNotTriggerRedundantVisibilityChanges() {
        val presence = DiscordScreenPresence()
        val activity = Any()
        assertTrue(presence.update(activity, Screen.INTERACTIVE))
        assertFalse(presence.update(activity, Screen.INTERACTIVE))
        assertTrue(presence.update(activity, Screen.STANDBY))
        assertFalse(presence.update(activity, Screen.STANDBY))
    }
}
