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
import java.io.File
import java.io.IOException

/**
 * Source module responsible for querying and building BatteryInfo snapshots.
 */
class BatteryMonitor(
    private val voltageFile: File = File(VOLTAGE_PATH),
    private val checkRoot: suspend () -> Boolean = {
        val result = PersistentRootShell.exec("id -u")
        result.isSuccess && result.output.trim() == "0"
    },
    private val readRootVoltage: suspend () -> String? = {
        PersistentRootShell.exec("cat $VOLTAGE_PATH").takeIf { it.isSuccess }?.output
    }
) {
    // Only accessed by the dashboard's serialized refresh job.
    private var rootAvailable: Boolean? = null
    private var retryRootAfterMs = 0L
    private val canReadVoltage by lazy { voltageFile.canRead() }

    companion object {
        private const val VOLTAGE_PATH = "/sys/class/power_supply/battery/voltage_now"
        private const val TAG = "BatteryMonitorSource"
        private const val THROTTLE_INTERVAL_MS = 200L

        internal fun readVoltageMv(file: File, fallbackMv: Int): Int {
            val raw = try {
                file.bufferedReader().use { it.readLine()?.trim()?.toIntOrNull() }
            } catch (_: IOException) {
                null
            } catch (_: SecurityException) {
                null
            } ?: return fallbackMv
            return normalizeMv(raw) ?: fallbackMv
        }

        private fun normalizeMv(raw: Int): Int? {
            val mv = if (raw > 100_000) raw / 1000 else raw
            return mv.takeIf { it in 1..20_000 }
        }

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

    // Called by the foreground dashboard only. Reading voltage never sets Android’s battery level.
    suspend fun getDashboardBatteryInfo(context: Context, intent: Intent? = null): BatteryInfo = withContext(Dispatchers.IO) {
        if (AppPreferences.isRootOverrideSystemBatteryEnabled(context)) {
            // Recheck authorization after leaving override mode.
            rootAvailable = null
            retryRootAfterMs = 0L
            // The existing override poller already reads the full hardware snapshot.
            return@withContext getBatteryInfo(context)
        }
        val directMv = if (canReadVoltage) readVoltageMv(voltageFile, 0) else 0
        val voltage = directMv.takeIf { it > 0 } ?: readDashboardRootVoltage()
        parseBatteryIntent(context, intent ?: getBatteryIntent(context), liveMv = voltage)
    }

    private suspend fun readDashboardRootVoltage(): Int? {
        val now = SystemClock.elapsedRealtime()
        if (now < retryRootAfterMs) return null
        // Probe once per dashboard instance. Never ask for root on each tick after a denial.
        val granted = rootAvailable ?: checkRoot().also {
            rootAvailable = it
            Log.d(TAG, "Dashboard root access available: $it")
        }
        if (!granted) return null
        val mv = readRootVoltage()?.trim()?.toIntOrNull()?.let { normalizeMv(it) }
        if (mv == null) {
            rootAvailable = null
            retryRootAfterMs = now + 60_000L
        }
        return mv
    }

    suspend fun refreshBatteryInfo(
        context: Context,
        intent: Intent? = null,
        bypassThrottle: Boolean = false
    ): BatteryInfo = withContext(Dispatchers.IO) {
        val now = SystemClock.elapsedRealtime()
        val isRootOverride = AppPreferences.isRootOverrideSystemBatteryEnabled(context)
        if (isRootOverride && !bypassThrottle && cachedBatteryInfo.voltageMv > 0 &&
            cachedBatteryInfo.level >= 0 && (now - lastRefreshTimeMs) < THROTTLE_INTERVAL_MS
        ) {
            return@withContext cachedBatteryInfo
        }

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

        parseBatteryIntent(context, batteryIntent, readHardware = true)
    }

    fun getBatteryInfo(context: Context, intent: Intent? = null): BatteryInfo {
        if (AppPreferences.isRootOverrideSystemBatteryEnabled(context) &&
            cachedBatteryInfo.voltageMv > 0 && cachedBatteryInfo.level >= 0 &&
            SystemClock.elapsedRealtime() - lastRefreshTimeMs < 5_000L
        ) {
            return cachedBatteryInfo
        }

        // Return the sticky system reading until the asynchronous root poll has populated the cache.
        return parseBatteryIntent(context, intent ?: getBatteryIntent(context))
    }

    private fun parseBatteryIntent(
        context: Context,
        batteryIntent: Intent?,
        readHardware: Boolean = false,
        liveMv: Int? = null
    ): BatteryInfo {
        val systemMv = batteryIntent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val rawVoltageMv = liveMv ?: if (readHardware && canReadVoltage) readVoltageMv(voltageFile, systemMv) else systemMv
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
