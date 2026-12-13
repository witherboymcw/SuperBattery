package com.witherboymcw.superbattery.settings

internal object DashboardPolling {
    // Keep the original millisecond preference values. Zero selects the active display mode.
    const val SCREEN = 0L
    const val THIRTY_HZ = 33L

    fun isValid(value: Long) = when (value) {
        SCREEN, THIRTY_HZ, 500L, 1_000L, 2_000L -> true
        else -> false
    }

    inline fun periodNanos(value: Long, screenHz: () -> Float): Long = when (value) {
        SCREEN -> (1_000_000_000.0 / screenHz()).toLong().coerceAtLeast(1L)
        THIRTY_HZ -> 1_000_000_000L / 30
        else -> value * 1_000_000L
    }

    fun nextDeadline(previous: Long, period: Long, now: Long): Long {
        val next = previous + period
        return if (next > now) next else now + period - (now - next) % period
    }
}
