package com.witherboymcw.superbattery.source

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import com.witherboymcw.superbattery.awareness.BatteryMath
import com.witherboymcw.superbattery.monitors.BatteryInfo
import com.witherboymcw.superbattery.monitors.PersistentRootShell
import com.witherboymcw.superbattery.screens.settings.SettingsHelper
import com.witherboymcw.superbattery.settings.AppPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Source module responsible for querying and building BatteryInfo snapshots.
 */
class BatteryMonitor {

    companion object {
        private const val TAG = "BatteryMonitorSource"
        private const val THROTTLE_INTERVAL_MS = 200L

        @Volatile
        private var cachedBatteryInfo: BatteryInfo = BatteryInfo()
        @Volatile
        private var lastRefreshTimeMs: Long = 0L
    }

    fun getBatteryIntent(context: Context): Intent? {
        return try {
            ContextCompat.registerReceiver(
                context,
                null,
                IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                ContextCompat.RECEIVER_EXPORTED
            )
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read battery status intent", e)
            null
        }
    }

    suspend fun refreshBatteryInfo(
        context: Context,
        intent: Intent? = null,
        bypassThrottle: Boolean = false
    ): BatteryInfo = withContext(Dispatchers.IO) {
        val now = SystemClock.elapsedRealtime()
        if (!bypassThrottle && cachedBatteryInfo.voltageMv > 0 && cachedBatteryInfo.level >= 0 && (now - lastRefreshTimeMs) < THROTTLE_INTERVAL_MS) {
            return@withContext cachedBatteryInfo
        }

        val isRootOverride = AppPreferences.isRootOverrideSystemBatteryEnabled(context)
        val batteryIntent = intent ?: getBatteryIntent(context)

        if (isRootOverride) {
            val sysfs = PersistentRootShell.readSysfsBattery()
            if (sysfs != null) {
                val rawMv = sysfs.voltageMv
                val systemLevel = if (sysfs.capacityInt in 0..100) sysfs.capacityInt else (batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1)
                val isUseSuperBattery = SettingsHelper.isUseSuperBatteryCounter(context)
                val finalLevel = BatteryMath.getBatteryPercentage(isUseSuperBattery, systemLevel, 100, rawMv)

                val info = BatteryInfo(
                    voltageMv = rawMv,
                    temperatureC = sysfs.tempC,
                    level = finalLevel,
                    scale = 100,
                    status = sysfs.statusInt,
                    isCharging = sysfs.isCharging
                )
                cachedBatteryInfo = info
                lastRefreshTimeMs = now
                return@withContext info
            }
        }

        // Fallback or Standard Intent parsing
        val rawVoltageMv = batteryIntent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val tempRaw = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val temperatureC = tempRaw / 10f
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL

        val isUseSuper = SettingsHelper.isUseSuperBatteryCounter(context)
        val finalLevel = BatteryMath.getBatteryPercentage(isUseSuper, level, scale, rawVoltageMv)

        val info = BatteryInfo(
            voltageMv = rawVoltageMv,
            temperatureC = temperatureC,
            level = finalLevel,
            scale = 100,
            status = status,
            isCharging = isCharging
        )
        cachedBatteryInfo = info
        lastRefreshTimeMs = now
        info
    }

    fun getBatteryInfo(context: Context, intent: Intent? = null): BatteryInfo {
        if (AppPreferences.isRootOverrideSystemBatteryEnabled(context) &&
            cachedBatteryInfo.voltageMv > 0 && cachedBatteryInfo.level >= 0
        ) {
            return cachedBatteryInfo
        }

        // Return the sticky system reading until the asynchronous root poll has populated the cache.
        return parseBatteryIntent(context, intent ?: getBatteryIntent(context)).also {
            cachedBatteryInfo = it
        }
    }

    private fun parseBatteryIntent(context: Context, batteryIntent: Intent?): BatteryInfo {
        val rawVoltageMv = batteryIntent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val tempRaw = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val temperatureC = tempRaw / 10f
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL

        val isUseSuper = SettingsHelper.isUseSuperBatteryCounter(context)
        val finalLevel = BatteryMath.getBatteryPercentage(isUseSuper, level, scale, rawVoltageMv)

        return BatteryInfo(
            voltageMv = rawVoltageMv,
            temperatureC = temperatureC,
            level = finalLevel,
            scale = 100,
            status = status,
            isCharging = isCharging
        )
    }
}
