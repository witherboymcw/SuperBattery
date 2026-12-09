package com.witherboymcw.superbattery.monitors

import android.content.Context
import android.util.Log
import com.witherboymcw.superbattery.settings.AppPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

object RootBatteryOverrideManager {
    private const val TAG = "RootBatteryOverride"
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var lastOverriddenPercentage: Int = -1

    fun updateSystemBattery(context: Context, percentage: Int) {
        if (!AppPreferences.isRootOverrideSystemBatteryEnabled(context)) return

        if (lastOverriddenPercentage == percentage) return
        lastOverriddenPercentage = percentage

        scope.launch {
            try {
                Log.d(TAG, "Executing: dumpsys battery set level $percentage")
                val proc = Runtime.getRuntime().exec(arrayOf("su", "-c", "dumpsys battery set level $percentage"))
                proc.waitFor()
            } catch (e: Exception) {
                Log.w(TAG, "Failed to override system battery percentage", e)
            }
        }
    }

    fun resetSystemBattery(context: Context) {
        lastOverriddenPercentage = -1
        scope.launch {
            try {
                Log.d(TAG, "Executing: dumpsys battery reset")
                val proc = Runtime.getRuntime().exec(arrayOf("su", "-c", "dumpsys battery reset"))
                proc.waitFor()
            } catch (e: Exception) {
                Log.w(TAG, "Failed to reset system battery", e)
            }
        }
    }
}
