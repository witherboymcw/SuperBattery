package com.witherboymcw.superbattery.monitors

/**
 * Data class representing current battery status snapshot.
 */
data class BatteryInfo(
    val voltageMv: Int = 0,
    val temperatureC: Float = 0f,
    val level: Int = -1,
    val scale: Int = -1,
    val status: Int = -1,
    val isCharging: Boolean = false,
    val isPluggedIn: Boolean = false,
)

/**
 * Data class representing current network speed snapshot.
 */
data class NetworkSpeed(
    val rxRate: Long = 0L,
    val txRate: Long = 0L,
    val totalRxBytes: Long = -1L,
    val totalTxBytes: Long = -1L,
    val isSupported: Boolean = true,
)
