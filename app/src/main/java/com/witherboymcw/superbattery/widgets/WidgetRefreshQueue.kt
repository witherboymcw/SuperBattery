package com.witherboymcw.superbattery.widgets

import android.content.BroadcastReceiver
import android.content.Context
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** While a snapshot is being published, combine new requests into one follow-up refresh. */
internal class WidgetRefreshQueue(
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    private val mutex = Mutex()
    private var pending: Job? = null

    @Synchronized
    fun request(refresh: suspend () -> Unit): Job {
        pending?.let { return it }
        val job = scope.launch(start = CoroutineStart.LAZY) {
            mutex.withLock {
                synchronized(this@WidgetRefreshQueue) { pending = null }
                try {
                    refresh()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (e: Exception) {
                    Log.w("WidgetRefresh", "Failed to refresh widgets", e)
                }
            }
        }
        pending = job
        job.start()
        return job
    }
}

internal fun BroadcastReceiver.refreshWidgetsAsync(context: Context) {
    val result = goAsync()
    BatteryWidget.updateAllWidgets(context).invokeOnCompletion { result?.finish() }
}
