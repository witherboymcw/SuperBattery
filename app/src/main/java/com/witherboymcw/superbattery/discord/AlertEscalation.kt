package com.witherboymcw.superbattery.discord

/** The local notification stage for one continuous warning episode. */
internal class DiscordAlertEscalation {
    enum class Action { WAIT, LOCAL_NOTIFICATION, DISCORD }

    var postedNotifications: Int = 0
        private set
    private var nextCheckAtMs = 0L

    fun remainingMs(nowMs: Long): Long = (nextCheckAtMs - nowMs).coerceAtLeast(0L)

    fun nextAction(nowMs: Long, notificationsAllowed: Boolean): Action = when {
        !notificationsAllowed -> Action.DISCORD
        remainingMs(nowMs) > 0L -> Action.WAIT
        postedNotifications < LOCAL_NOTIFICATION_COUNT -> Action.LOCAL_NOTIFICATION
        else -> Action.DISCORD
    }

    fun recordNotificationPosted(nowMs: Long) {
        check(postedNotifications < LOCAL_NOTIFICATION_COUNT)
        postedNotifications++
        nextCheckAtMs = nowMs + INTERVAL_MS
    }

    companion object {
        const val INTERVAL_MS = 60_000L
        private const val LOCAL_NOTIFICATION_COUNT = 3
    }
}
