package com.witherboymcw.superbattery.widgets

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.witherboymcw.superbattery.settings.AppPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

/**
 * A single periodic widget updater shared by the existing background services.
 * All owner changes and preference callbacks run on the main thread.
 * At interval 0 no periodic job is scheduled; event-driven refreshes are independent.
 */
internal object BackgroundWidgetUpdater {
    private const val TAG = "BackgroundWidgetUpdater"
    private val owners = mutableSetOf<Any>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var appContext: Context? = null
    private var preferences: SharedPreferences? = null
    private var updateJob: Job? = null

    private val preferenceListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if ((key == null || key == AppPreferences.KEY_BACKGROUND_UPDATE_INTERVAL_SECONDS)) {
            restartTimer()
        }
    }

    fun start(context: Context, owner: Any) {
        if (!owners.add(owner) || owners.size > 1) return
        val ctx = context.applicationContext
        appContext = ctx
        preferences = AppPreferences.getPreferences(ctx).also {
            it.registerOnSharedPreferenceChangeListener(preferenceListener)
        }
        restartTimer()
    }

    fun stop(owner: Any) {
        if (!owners.remove(owner) || owners.isNotEmpty()) return
        updateJob?.cancel()
        updateJob = null
        preferences?.unregisterOnSharedPreferenceChangeListener(preferenceListener)
        preferences = null
        appContext = null
    }

    private fun restartTimer() {
        updateJob?.cancel()
        updateJob = null
        val ctx = appContext ?: return
        val interval = AppPreferences.getBackgroundUpdateIntervalSeconds(ctx)
        if (interval == 0) return

        updateJob = scope.launch {
            runPeriodicWidgetUpdates(interval, { AppPreferences.getBackgroundUpdateIntervalSeconds(ctx) }) {
                try {
                    BatteryWidget.updateAllWidgets(ctx).join()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Periodic widget refresh failed", e)
                }
            }
        }
    }
}

/** Wait before each refresh and avoid stacking refreshes if a previous one is slow. */
internal suspend fun runPeriodicWidgetUpdates(
    intervalSeconds: Int,
    currentInterval: () -> Int,
    wait: suspend (Long) -> Unit = { delay(it.milliseconds) },
    refresh: suspend () -> Unit,
) {
    if (intervalSeconds <= 0) return
    while (currentCoroutineContext().isActive) {
        wait(intervalSeconds * 1000L)
        if (!currentCoroutineContext().isActive || currentInterval() != intervalSeconds) return
        refresh()
    }
}
