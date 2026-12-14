package com.witherboymcw.superbattery.monitors

import android.content.Context
import android.util.Log
import com.witherboymcw.superbattery.settings.AppPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.milliseconds

object RootBatteryOverrideManager {
    private const val TAG = "RootBatteryOverride"
    private const val RESET = "dumpsys battery reset -f"
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val operationMutex = Mutex()
    private var powerJob: Job? = null
    private var lastInput: PowerInput? = null

    @Volatile
    private var lastOverriddenPercentage: Int = -1

    fun getLastOverriddenPercentageForTesting(): Int = lastOverriddenPercentage

    // Called under operationMutex. The monitor must run even when the dashboard is paused
    // and widget updates are disabled, since Android no longer announces physical changes.
    private fun startPowerMonitor(context: Context) {
        if (powerJob?.isActive == true) return
        val app = context.applicationContext
        powerJob = scope.launch {
            while (isActive) {
                val success = operationMutex.withLock {
                    if (!AppPreferences.isRootOverrideSystemBatteryEnabled(app)) return@launch
                    syncPowerInput()
                }
                delay((if (success) AppPreferences.getRefreshIntervalMs(app).coerceIn(500L, 2000L) else 5000L).milliseconds)
            }
        }
    }

    fun resumeIfEnabled(context: Context) {
        val app = context.applicationContext
        scope.launch {
            operationMutex.withLock {
                if (AppPreferences.isRootOverrideSystemBatteryEnabled(app)) startPowerMonitor(app)
            }
        }
    }

    private suspend fun syncPowerInput(): Boolean {
        val input = PowerInput.read() ?: return false
        val commands = input.commandsAfter(lastInput)
        if (commands.isEmpty()) return true
        val result = PersistentRootShell.exec(commands.joinToString(" && "))
        if (!result.isSuccess) {
            Log.w(TAG, "Failed to update power input: ${result.output}")
            lastInput = null
            return false
        }
        lastInput = input
        Log.d(TAG, "Applied power input: $input")
        return true
    }

    suspend fun updateSystemBattery(
        context: Context,
        percentage: Int,
        forceEnable: Boolean = false,
    ): Boolean = withContext(Dispatchers.IO) {
        operationMutex.withLock {
            if ((!forceEnable) && (!AppPreferences.isRootOverrideSystemBatteryEnabled(context))) {
                return@withLock false
            }
            if (percentage !in (1..100)) return@withLock false
            if (!forceEnable) {
                startPowerMonitor(context)
                if (lastOverriddenPercentage == percentage) return@withLock true
            }

            // Complete a toggle even if the settings activity is recreated mid-command.
            withContext(NonCancellable) writeLevel@ {
                val result = PersistentRootShell.exec("dumpsys battery set level $percentage")
                if (!result.isSuccess) {
                    Log.w(TAG, "Failed to override battery level: ${result.output}")
                    return@writeLevel false
                }
                lastOverriddenPercentage = percentage
                if (forceEnable) {
                    AppPreferences.setUseSuperBatteryCounter(context, useSuper = true)
                    AppPreferences.setRootOverrideSystemBatteryEnabled(context, isEnabled = true)
                    startPowerMonitor(context)
                }
                true
            }
        }
    }

    suspend fun resetSystemBattery(context: Context): Boolean = withContext(Dispatchers.IO + NonCancellable) {
        operationMutex.withLock {
            val result = PersistentRootShell.exec(RESET)
            if (!result.isSuccess) {
                Log.w(TAG, "Failed to reset battery: ${result.output}")
                return@withLock false
            }
            // Publish the disabled state before queued dashboard, widget or power writes can run.
            AppPreferences.setRootOverrideSystemBatteryEnabled(context, isEnabled = false)
            powerJob?.cancel()
            powerJob = null
            lastInput = null
            lastOverriddenPercentage = -1
            Log.d(TAG, "Restored Android battery management")
            true
        }
    }

    fun updateSystemBatteryAsync(context: Context, percentage: Int) {
        val app = context.applicationContext
        if (AppPreferences.isRootOverrideSystemBatteryEnabled(app)) {
            scope.launch { updateSystemBattery(app, percentage) }
        }
    }

    internal fun resetInternalStateForTesting() {
        lastOverriddenPercentage = -1
        lastInput = null
    }
}
