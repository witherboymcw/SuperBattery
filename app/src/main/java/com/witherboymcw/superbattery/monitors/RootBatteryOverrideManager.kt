package com.witherboymcw.superbattery.monitors

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.witherboymcw.superbattery.awareness.BatteryMath
import com.witherboymcw.superbattery.settings.AppPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

object RootBatteryOverrideManager {
    private const val TAG = "RootBatteryOverride"
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val operationMutex = Mutex()

    @Volatile
    private var lastOverriddenPercentage: Int = -1

    fun getLastOverriddenPercentageForTesting(): Int = lastOverriddenPercentage

    private fun getCurrentSystemBatteryLevel(context: Context): Int {
        return try {
            val batteryIntent = ContextCompat.registerReceiver(
                context,
                null,
                IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                ContextCompat.RECEIVER_EXPORTED
            )
            val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            BatteryMath.getSystemBatteryPercentage(level, scale)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read system battery level", e)
            -1
        }
    }

    suspend fun updateSystemBattery(
        context: Context,
        percentage: Int,
        forceEnable: Boolean = false
    ): Boolean = withContext(Dispatchers.IO) {
        operationMutex.lock()
        try {
            if (!forceEnable && !AppPreferences.isRootOverrideSystemBatteryEnabled(context)) {
                return@withContext false
            }

            if (percentage !in 1..100) {
                Log.w(TAG, "Refusing to override system battery with invalid percentage: $percentage")
                return@withContext false
            }

            val clamped = percentage.coerceIn(1, 100)

            if (forceEnable) {
                // When enabling from Settings, ALWAYS verify root access even if target percentage matches system level
                val rootCheck = PersistentRootShell.exec("id")
                if (!rootCheck.isSuccess) {
                    Log.w(TAG, "Root verification failed when enabling override: ${rootCheck.output}")
                    return@withContext false
                }
            }

            if (lastOverriddenPercentage == clamped) return@withContext true

            if (lastOverriddenPercentage == -1) {
                val systemLevel = getCurrentSystemBatteryLevel(context)
                if (systemLevel == clamped) {
                    Log.d(TAG, "Target $clamped% matches current system level $systemLevel%. Skipping initial dumpsys override.")
                    lastOverriddenPercentage = clamped
                    return@withContext true
                }
            }

            Log.d(TAG, "Executing: dumpsys battery set level $clamped")
            val result = PersistentRootShell.exec("dumpsys battery set level $clamped")
            if (result.isSuccess) {
                lastOverriddenPercentage = clamped
                true
            } else {
                Log.w(TAG, "Failed to override system battery level: ${result.output}")
                false
            }
        } finally {
            operationMutex.unlock()
        }
    }

    suspend fun resetSystemBattery(context: Context): Boolean = withContext(Dispatchers.IO) {
        operationMutex.lock()
        try {
            Log.d(TAG, "Executing: dumpsys battery reset")
            val result = PersistentRootShell.exec("dumpsys battery reset")
            if (result.isSuccess) {
                lastOverriddenPercentage = -1
                true
            } else {
                Log.w(TAG, "Failed to reset system battery: ${result.output}")
                false
            }
        } finally {
            operationMutex.unlock()
        }
    }

    /** Fire-and-forget background update call. */
    fun updateSystemBatteryAsync(context: Context, percentage: Int) {
        val appContext = context.applicationContext
        scope.launch { updateSystemBattery(appContext, percentage) }
    }

    /** Fire-and-forget background reset call. */
    fun resetSystemBatteryAsync(context: Context) {
        val appContext = context.applicationContext
        scope.launch { resetSystemBattery(appContext) }
    }

    internal fun resetInternalStateForTesting() {
        lastOverriddenPercentage = -1
    }
}
