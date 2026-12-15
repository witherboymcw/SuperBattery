package com.witherboymcw.superbattery.core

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
import com.witherboymcw.superbattery.monitors.SysfsBatteryData
import com.witherboymcw.superbattery.screens.settings.SettingsHelper
import com.witherboymcw.superbattery.settings.AppPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * Source module responsible for querying and building BatteryInfo snapshots.
 */
class BatteryMonitor(
    private val voltageFile: File = File(VOLTAGE_PATH),
    private val readSysfsBattery: suspend () -> SysfsBatteryData? = { PersistentRootShell.readSysfsBattery() },
    private val checkRoot: suspend () -> Boolean = {
        val result = PersistentRootShell.exec("id -u")
        (result.isSuccess && result.output.trim() == "0")
    },
    private val readRootVoltage: suspend () -> String? = {
        PersistentRootShell.exec("cat $VOLTAGE_PATH").takeIf { it.isSuccess }?.output
    },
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
                file.bufferedReader(bufferSize = 32).use { it.readLine()?.trim()?.toIntOrNull() }
            } catch (_: IOException) {
                null
            } catch (_: SecurityException) {
                null
            } ?: return fallbackMv
            return normalizeMv(raw) ?: fallbackMv
        }

        private fun normalizeMv(raw: Int): Int? {
            val mv = if (raw > 100_000) raw / 1000 else raw
            return mv.takeIf { it in (1..20_000) }
        }

        private const val ROOT_CACHE_TTL_MS = 5_000L
        private val pendingBattery = BatteryInfo(temperatureC = Float.NaN)
        private val refreshMutex = Mutex()
        private data class RootSnapshot(val info: BatteryInfo, val timestamp: Long)
        @Volatile private var rootSnapshot: RootSnapshot? = null

        private fun cachedReading(maxAgeMs: Long, sinceMs: Long = 0L): BatteryInfo? {
            val (info, timestamp) = rootSnapshot ?: return null
            if (timestamp < sinceMs) return null
            val age = SystemClock.elapsedRealtime() - timestamp
            return info.takeIf { (it.voltageMv > 0) && (it.level >= 0) && (age in 0 until maxAgeMs) }
        }
    }

    fun getBatteryIntent(context: Context): Intent? {
        return try {
            ContextCompat.registerReceiver(
                context,
                null,
                IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                ContextCompat.RECEIVER_EXPORTED,
            )
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read battery status intent", e)
            null
        }
    }

    // Called by the foreground dashboard only. Reading voltage never sets Android’s battery level.
    suspend fun getDashboardBatteryInfo(
        context: Context,
        intent: Intent? = null,
        sessionStartMs: Long = 0L,
    ): BatteryInfo = withContext(Dispatchers.IO) {
        if (AppPreferences.isRootOverrideSystemBatteryEnabled(context)) {
            // Recheck authorization after leaving override mode.
            rootAvailable = null
            retryRootAfterMs = 0L
            // Setting Android's level freezes its sticky voltage and temperature. Only show
            // hardware data fresh enough for the monitor's initial (throttled) resume read.
            return@withContext cachedReading(ROOT_CACHE_TTL_MS, sessionStartMs - THROTTLE_INTERVAL_MS)
                ?: pendingBattery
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
        bypassThrottle: Boolean = false,
    ): BatteryInfo = withContext(Dispatchers.IO) {
        if (AppPreferences.isRootOverrideSystemBatteryEnabled(context)) {
            refreshMutex.withLock {
                if (!AppPreferences.isRootOverrideSystemBatteryEnabled(context)) return@withLock
                if (!bypassThrottle) cachedReading(THROTTLE_INTERVAL_MS)?.let { return@withContext it }
                val sysfs = readSysfsBattery() ?: return@withLock
                val batteryIntent = intent ?: getBatteryIntent(context)
                val rawMv = sysfs.voltageMv
                val systemLevel = if (sysfs.capacityInt in (0..100)) sysfs.capacityInt else (batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1)
                val isUseSuperBattery = SettingsHelper.isUseSuperBatteryCounter(context)
                val finalLevel = BatteryMath.getBatteryPercentage(isUseSuperBattery, systemLevel, 100, rawMv)

                val info = BatteryInfo(
                    voltageMv = rawMv,
                    temperatureC = sysfs.tempC,
                    level = finalLevel,
                    scale = 100,
                    status = sysfs.statusInt,
                    isCharging = sysfs.isCharging,
                    isPluggedIn = (batteryIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) > 0,
                )
                rootSnapshot = RootSnapshot(info, SystemClock.elapsedRealtime())
                return@withContext info
            }
        }

        parseBatteryIntent(context, intent ?: getBatteryIntent(context), readHardware = true)
    }

    fun getBatteryInfo(context: Context, intent: Intent? = null): BatteryInfo {
        if (AppPreferences.isRootOverrideSystemBatteryEnabled(context)) {
            cachedReading(ROOT_CACHE_TTL_MS)?.let { return it }
        }

        // Return the sticky system reading until the asynchronous root poll has populated the cache.
        return parseBatteryIntent(context, intent ?: getBatteryIntent(context))
    }

    private fun parseBatteryIntent(
        context: Context,
        batteryIntent: Intent?,
        readHardware: Boolean = false,
        liveMv: Int? = null,
    ): BatteryInfo {
        val systemMv = batteryIntent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val rawVoltageMv = liveMv ?: if ((readHardware) && canReadVoltage) readVoltageMv(voltageFile, systemMv) else systemMv
        val tempRaw = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val temperatureC = tempRaw / 10f
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = (status == BatteryManager.BATTERY_STATUS_CHARGING) ||
                status == BatteryManager.BATTERY_STATUS_FULL

        val isUseSuper = SettingsHelper.isUseSuperBatteryCounter(context)
        val finalLevel = BatteryMath.getBatteryPercentage(isUseSuper, level, scale, rawVoltageMv)

        return BatteryInfo(
            voltageMv = rawVoltageMv,
            temperatureC = temperatureC,
            level = finalLevel,
            scale = 100,
            status = status,
            isCharging = isCharging,
            isPluggedIn = (batteryIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) > 0,
        )
    }
}
