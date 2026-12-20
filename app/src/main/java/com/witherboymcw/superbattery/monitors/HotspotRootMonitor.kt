package com.witherboymcw.superbattery.monitors

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.util.Log
import androidx.core.content.ContextCompat
import com.witherboymcw.superbattery.screens.hotspot.HotspotManager
import com.witherboymcw.superbattery.screens.hotspot.HotspotNotificationListener
import com.witherboymcw.superbattery.screens.hotspot.HotspotNotificationListener.Companion.HotspotState
import com.witherboymcw.superbattery.settings.AppPreferences
import com.witherboymcw.superbattery.widgets.BatteryWidget
import kotlinx.coroutines.*
import kotlin.time.Duration.Companion.milliseconds

object HotspotRootMonitor {

    private const val TAG = "HotspotRootMonitor"
    const val ACTION_WIFI_AP_STATE_CHANGED = "android.net.wifi.WIFI_AP_STATE_CHANGED"
    const val EXTRA_WIFI_AP_STATE = "wifi_state"
    private const val WIFI_AP_STATE_DISABLING = 10
    private const val WIFI_AP_STATE_FAILED = 14
    const val WIFI_AP_STATE_DISABLED = 11
    const val WIFI_AP_STATE_ENABLED = 13

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val owners = mutableSetOf<Any>()
    private var appContext: Context? = null
    private var registered = false
    private var monitorJob: Job? = null

    @Volatile
    internal var status: HotspotState = HotspotState.OFF
        private set

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            if (intent.action != ACTION_WIFI_AP_STATE_CHANGED) return
            synchronized(this@HotspotRootMonitor) {
                if (!registered) return
                when (intent.getIntExtra(EXTRA_WIFI_AP_STATE, 0)) {
                    WIFI_AP_STATE_ENABLED -> startPolling(ctx.applicationContext, enabled = true)
                    WIFI_AP_STATE_DISABLING, WIFI_AP_STATE_DISABLED, WIFI_AP_STATE_FAILED ->
                        clearSession(ctx.applicationContext)
                }
            }
        }
    }

    @Synchronized
    fun startMonitoring(context: Context, owner: Any) {
        appContext = context.applicationContext
        if (owners.add(owner)) evaluateSettings()
    }

    @Synchronized
    fun stopMonitoring(owner: Any) {
        owners.remove(owner)
        if (owners.isEmpty()) evaluateSettings()
    }

    @Synchronized
    fun evaluateSettings() {
        val ctx = appContext ?: return
        if (owners.isEmpty() || !AppPreferences.isRootHotspotMonitorEnabled(ctx)) {
            if (registered) {
                ctx.unregisterReceiver(receiver)
                registered = false
            }
            if (monitorJob != null || status != HotspotState.OFF) clearSession(ctx)
            scope.launch { HotspotManager.loadPersistedClients(ctx) }
            return
        }
        if (registered) return
        try {
            ContextCompat.registerReceiver(
                ctx, receiver, IntentFilter(ACTION_WIFI_AP_STATE_CHANGED), ContextCompat.RECEIVER_EXPORTED,
            )
            registered = true
        } catch (e: RuntimeException) {
            Log.w(TAG, "Cannot observe hotspot state changes", e)
        }
        // Invalidate any widget text left by a previous process before probing.
        BatteryWidget.updateAllWidgets(ctx)
        startPolling(ctx, enabled = false)
    }

    private fun clearSession(ctx: Context) {
        monitorJob?.cancel()
        monitorJob = null
        publish(ctx, null)
    }

    private fun publish(ctx: Context, clients: Map<String, Pair<String, String>>?) {
        val next = syncStatus(ctx, clients)
        if (status != next) {
            status = next
            BatteryWidget.updateAllWidgets(ctx)
        }
    }

    internal fun syncStatus(ctx: Context, clients: Map<String, Pair<String, String>>?): HotspotState {
        HotspotManager.syncClients(ctx, clients.orEmpty())
        return when {
            clients == null -> HotspotState.OFF
            clients.isEmpty() -> HotspotState.OnEmpty
            else -> HotspotState.OnConnected(clients.size)
        }
    }

    private fun startPolling(ctx: Context, enabled: Boolean) {
        monitorJob?.cancel()
        monitorJob = scope.launch {
            val probe = ClientProbe(ctx.applicationInfo.sourceDir)
            try {
                var misses = 0
                var seenEnabled = enabled
                while (isActive) {
                    val clients = scan(probe)
                    synchronized(this@HotspotRootMonitor) {
                        // A blocking su command can finish after shutdown or a quick restart.
                        if (!isActive || monitorJob !== coroutineContext.job) return@launch
                        publish(ctx, clients)
                        if (clients != null) {
                            seenEnabled = true
                            misses = 0
                        } else if (registered && (!seenEnabled || ++misses >= 3)) {
                            monitorJob = null
                            return@launch
                        }
                    }
                    delay(2500L.milliseconds)
                }
            } finally {
                probe.close()
            }
        }
    }

    // Reuse a single callback process across scans. Older ROMs may lack this hidden API.
    private class ClientProbe(private val apk: String) {
        private var process: Process? = null
        private var reader: java.io.BufferedReader? = null
        private var unavailable = false

        suspend fun stations(): List<String>? {
            if (unavailable) return null
            try {
                val proc = process ?: ProcessBuilder(
                    "su", "-c", "CLASSPATH='$apk' exec app_process /system/bin ${SoftApProbe::class.java.name}",
                ).start().also {
                    process = it
                    reader = it.inputStream.bufferedReader()
                }
                val input = checkNotNull(reader)
                proc.outputStream.write("clients\n".toByteArray())
                proc.outputStream.flush()
                val line = withTimeoutOrNull(3000) {
                    while (!input.ready() && proc.isAlive) delay(25)
                    if (input.ready()) input.readLine() else null
                }
                if (line != null && line.startsWith("CLIENTS:")) {
                    return line.substringAfter(':').split(',').filter { it.isNotBlank() }.map { "Station $it" }
                }
            } catch (e: java.io.IOException) {
                Log.w(TAG, "Wi-Fi callback unavailable", e)
            }
            unavailable = true
            close()
            return null
        }

        fun close() {
            process?.let { proc ->
                runCatching {
                    proc.outputStream.write("stop\n".toByteArray())
                    proc.outputStream.close()
                }
                runCatching {
                    if (!proc.waitFor(1, java.util.concurrent.TimeUnit.SECONDS)) proc.destroy()
                }
            }
            process = null
            reader = null
        }
    }

    private suspend fun scan(probe: ClientProbe): Map<String, Pair<String, String>>? {
        val interfaces = runShellCommand(
            """dumpsys tethering 2>/dev/null | grep ' - TetheredState'""",
        )
        val iface = HotspotParser.tetheredInterface(interfaces)
            ?: runShellCommand(
                $$"""iw dev 2>/dev/null | awk '$1=="Interface"{iface=$2} $1=="type" && $2=="AP"{print iface}'""",
            ).firstOrNull { it.matches(Regex("[a-zA-Z0-9_-]+")) }
            ?: runShellCommand(
                """ip -o -4 addr show up 2>/dev/null""",
            ).firstNotNullOfOrNull { line ->
                Regex("""^\d+: ((?:softap|swlan|ap\d|ap_br)[\w-]*)\s+inet\s""").find(line)?.groupValues?.get(1)
            }
            ?: return null

        val current = probe.stations()
        val lines = runShellCommand(
            """
            cat /sys/class/net/$iface/address 2>/dev/null
            ${if (current == null) "iw dev $iface station dump 2>/dev/null && echo STATIONS_OK" else ""}
            echo NEIGHBORS
            ip neigh show dev $iface 2>/dev/null
            echo METADATA
            cat /proc/net/arp /data/misc/apexdata/com.android.tethering/misc/dhcp/dnsmasq.leases /data/misc/dhcp/dnsmasq.leases 2>/dev/null
            dumpsys network_stack 2>/dev/null | grep 'hwAddr:'
            """.trimIndent(),
        )
        val neighbors = lines.indexOf("NEIGHBORS")
        val metadata = lines.indexOf("METADATA")
        if (neighbors < 0 || metadata <= neighbors) return null
        return HotspotParser.connectedClients(
            iface,
            current ?: HotspotParser.driverStations(lines.take(neighbors)),
            lines.subList(neighbors + 1, metadata),
            lines.drop(metadata + 1),
        )
    }

    private suspend fun runShellCommand(cmd: String): List<String> = withContext(Dispatchers.IO) {
        var proc: Process? = null
        val lines = mutableListOf<String>()
        try {
            proc = Runtime.getRuntime().exec(arrayOf("su", "-c", cmd))
            proc.inputStream.bufferedReader().use { reader ->
                var line = runInterruptible { reader.readLine() }
                while (line != null) {
                    lines.add(line)
                    line = runInterruptible { reader.readLine() }
                }
            }
            runInterruptible { proc.waitFor() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Shell command failed: $cmd", e)
        } finally {
            try { proc?.inputStream?.close() } catch (_: Exception) {}
            try { proc?.errorStream?.close() } catch (_: Exception) {}
            try { proc?.outputStream?.close() } catch (_: Exception) {}
            try { proc?.destroyForcibly() } catch (_: Exception) {}
        }
        lines
    }
}
