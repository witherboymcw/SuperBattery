package com.witherboymcw.superbattery.utils

import org.junit.Assert.assertEquals
import org.junit.Test
import com.witherboymcw.superbattery.utils.DiscordAlertEscalation.Action

class DiscordAlertEscalationTest {
    @Test
    fun threeLocalAlertsBeforeDiscordAt180Seconds() {
        val escalation = DiscordAlertEscalation()

        assertEquals(Action.LOCAL_NOTIFICATION, escalation.nextAction(0, true))
        escalation.recordNotificationPosted(0)
        assertEquals(Action.WAIT, escalation.nextAction(59_999, true))
        assertEquals(1L, escalation.remainingMs(59_999))

        assertEquals(Action.LOCAL_NOTIFICATION, escalation.nextAction(60_000, true))
        escalation.recordNotificationPosted(60_000)
        assertEquals(Action.WAIT, escalation.nextAction(119_999, true))

        assertEquals(Action.LOCAL_NOTIFICATION, escalation.nextAction(120_000, true))
        escalation.recordNotificationPosted(120_000)
        assertEquals(3, escalation.postedNotifications)
        assertEquals(Action.WAIT, escalation.nextAction(179_999, true))
        assertEquals(Action.DISCORD, escalation.nextAction(180_000, true))
    }

    @Test
    fun notificationsDeniedMeansImmediateDiscord() {
        val escalation = DiscordAlertEscalation()
        assertEquals(Action.DISCORD, escalation.nextAction(0, false))
        assertEquals(0, escalation.postedNotifications)
    }

    @Test
    fun notificationPermissionRevokedDuringSequenceFallsBackWithoutWaiting() {
        val escalation = DiscordAlertEscalation()
        escalation.recordNotificationPosted(0)
        assertEquals(Action.DISCORD, escalation.nextAction(20_000, false))
    }

    @Test
    fun lateBatteryCheckDoesNotBurstMultipleReminders() {
        val escalation = DiscordAlertEscalation()
        escalation.recordNotificationPosted(0)
        // The process was suspended and did not run until 150 seconds later.
        assertEquals(Action.LOCAL_NOTIFICATION, escalation.nextAction(150_000, true))
        escalation.recordNotificationPosted(150_000)
        assertEquals(Action.WAIT, escalation.nextAction(150_001, true))
        assertEquals(Action.LOCAL_NOTIFICATION, escalation.nextAction(210_000, true))
    }
}
