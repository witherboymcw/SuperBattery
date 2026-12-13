package com.witherboymcw.superbattery.monitors

import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Build
import android.os.PowerManager
import android.util.Log
import androidx.annotation.MainThread
import androidx.core.content.ContextCompat
import com.witherboymcw.superbattery.settings.AppPreferences
import com.witherboymcw.superbattery.source.AudioRinger
import com.witherboymcw.superbattery.source.BatteryMonitor
import com.witherboymcw.superbattery.source.ConnectivityMonitor
import com.witherboymcw.superbattery.source.NetworkTraffic
import com.witherboymcw.superbattery.utils.DiscordWebhookHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.milliseconds

/**
 * SystemMonitorManager is an independent coordinator responsible for orchestrating dedicated
 * source modules ([com.witherboymcw.superbattery.source.BatteryMonitor], [com.witherboymcw.superbattery.source.NetworkTraffic], [com.witherboymcw.superbattery.source.ConnectivityMonitor], [com.witherboymcw.superbattery.source.AudioRinger])
 * and exposing reactive Kotlin StateFlows for UI state collection without memory leaks.
 */
class SystemMonitorManager(context: Context) {

    private val appContext: Context = context.applicationContext

    private val batterySource = BatteryMonitor()
    private val networkTrafficSource = NetworkTraffic()
    private val connectivitySource = ConnectivityMonitor()
    private val ringerSource = AudioRinger()

    private var session: CoroutineScope? = null
    private var receiver: BroadcastReceiver? = null

    // Broadcast delivery is on main, dashboard sampling on I/O. Never mutate a published intent.
    @Volatile private var latestBatteryIntent: Intent? = null

    private val bluetooth = MonitorReading(initial = false, read = ::isBluetoothEnabled)
    val bluetoothState = bluetooth.state
    private val ringer = MonitorReading(AudioManager.RINGER_MODE_NORMAL, ::getRingerMode)
    val ringerModeState = ringer.state
    private val ringerMutex = Mutex()
    private val sim = MonitorReading(initial = false, read = ::isSimReady)
    val simState = sim.state

    private val _batteryInfoState = MutableStateFlow<BatteryInfo?>(null)
    val batteryInfoState: StateFlow<BatteryInfo?> = _batteryInfoState.asStateFlow()

    private val wifi = MonitorReading(initial = false, read = ::isWifiConnected)
    val wifiState = wifi.state

    private val _networkSpeedState = MutableStateFlow(NetworkSpeed())
    val networkSpeedState: StateFlow<NetworkSpeed> = _networkSpeedState.asStateFlow()

    @MainThread
    fun startMonitoring(enableContinuousPolling: Boolean = true) {
        if (session != null) return
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val batteryRequests = Channel<Intent?>(Channel.CONFLATED)
        val listener = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                if (!scope.isActive) return
                when (intent.action) {
                    BluetoothAdapter.ACTION_STATE_CHANGED -> bluetooth.refresh(scope)
                    AudioManager.RINGER_MODE_CHANGED_ACTION -> ringer.refresh(scope)
                    ACTION_SIM_STATE_CHANGED, ACTION_SIM_CARD_STATE_CHANGED -> refreshSimState()
                    Intent.ACTION_BATTERY_CHANGED, Intent.ACTION_POWER_CONNECTED, Intent.ACTION_POWER_DISCONNECTED -> {
                        latestBatteryIntent = intent.takeIf { it.action == Intent.ACTION_BATTERY_CHANGED }
                        batteryRequests.trySend(latestBatteryIntent)
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            if (enableContinuousPolling) {
                addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
                addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
                addAction(ACTION_SIM_STATE_CHANGED)
                addAction(ACTION_SIM_CARD_STATE_CHANGED)
            }
        }
        val sticky = try {
            ContextCompat.registerReceiver(appContext, listener, filter, ContextCompat.RECEIVER_EXPORTED)
        } catch (e: RuntimeException) {
            scope.cancel()
            Log.w(TAG, "Failed to register system monitor receiver", e)
            return
        }
        receiver = listener
        session = scope
        latestBatteryIntent = sticky?.takeIf { it.action == Intent.ACTION_BATTERY_CHANGED }
        batteryRequests.trySend(latestBatteryIntent)

        // Serialize reads, keeping only the newest pending event during a slow hardware read.
        scope.launch {
            for (intent in batteryRequests) {
                try {
                    val useRoot = AppPreferences.isRootOverrideSystemBatteryEnabled(appContext)
                    val info = withContext(Dispatchers.IO) {
                        if (useRoot) batterySource.refreshBatteryInfo(appContext, intent)
                        else batterySource.getBatteryInfo(appContext, intent)
                    }
                    if (useRoot) DiscordWebhookHelper.onBatteryInfo(appContext, info)
                    _batteryInfoState.value = info
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    Log.w(TAG, "Battery refresh failed", error)
                }
            }
        }
        // The background service consumes only battery events.
        if (!enableContinuousPolling) return

        bluetooth.refresh(scope)
        ringer.refresh(scope)
        refreshSimState()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            connectivitySource.registerTelephonyCallback(appContext) {
                if (scope.isActive) refreshSimState()
            }
        }
        wifi.refresh(scope)
        connectivitySource.registerWifiCallback(appContext) { connected ->
            scope.launch { wifi.publish(connected) }
        }

        scope.launch(Dispatchers.IO) {
            val powerManager = appContext.getSystemService(PowerManager::class.java)
            while (isActive) {
                delay(AppPreferences.getRefreshIntervalMs(appContext).coerceAtLeast(MIN_ROOT_POLL_MS).milliseconds)
                if (!AppPreferences.isRootOverrideSystemBatteryEnabled(appContext)) continue
                try {
                    if (powerManager?.isInteractive != false) batteryRequests.trySend(latestBatteryIntent)
                } catch (e: RuntimeException) {
                    Log.w(TAG, "Cannot query display power state", e)
                }
            }
        }
    }

    @MainThread
    fun stopMonitoring() {
        val scope = session ?: return
        session = null
        scope.cancel()
        latestBatteryIntent = null
        _batteryInfoState.value = null
        try {
            receiver?.let { appContext.unregisterReceiver(it) }
        } catch (e: RuntimeException) {
            Log.w(TAG, "Failed to unregister broadcast receiver", e)
        } finally {
            receiver = null
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            connectivitySource.unregisterTelephonyCallback(appContext)
        }
        connectivitySource.unregisterWifiCallback(appContext)
        networkTrafficSource.resetNetworkStats()
    }

    fun isWifiConnected(): Boolean = connectivitySource.isWifiConnected(appContext)

    fun updateNetworkSpeed(): NetworkSpeed {
        val speed = networkTrafficSource.updateNetworkSpeed()
        _networkSpeedState.value = speed
        return speed
    }

    fun isBluetoothEnabled(): Boolean = connectivitySource.isBluetoothEnabled(appContext)

    @MainThread
    fun refreshSimState() {
        session?.let { sim.refresh(it) }
    }

    fun isSimReady(): Boolean = connectivitySource.isSimReady(appContext)

    fun getRingerMode(): Int = ringerSource.getRingerMode(appContext)

    @MainThread
    fun toggleRingerMode(onPermissionRequired: () -> Unit) {
        session?.launch {
            ringerMutex.withLock {
                val result = withContext(Dispatchers.IO) { ringerSource.toggleRingerMode(appContext) }
                ringer.publish(result.mode)
                if (result.needsPolicyAccess) onPermissionRequired()
            }
        }
    }

    suspend fun getDashboardBatteryInfo(): BatteryInfo =
        batterySource.getDashboardBatteryInfo(appContext, latestBatteryIntent)

    companion object {
        private const val TAG = "SystemMonitorManager"
        private const val MIN_ROOT_POLL_MS = 500L
        private const val ACTION_SIM_STATE_CHANGED = "android.intent.action.SIM_STATE_CHANGED"
        private const val ACTION_SIM_CARD_STATE_CHANGED = "android.telephony.action.SIM_CARD_STATE_CHANGED"
    }
}

/** Requests and publication run on the owning scope's main dispatcher. Only the read blocks. */
internal class MonitorReading<T>(initial: T, private val read: () -> T) {
    private val current = MutableStateFlow(initial)
    val state = current.asStateFlow()
    private var pending: Job? = null

    @MainThread
    fun refresh(scope: CoroutineScope) {
        pending?.cancel()
        pending = scope.launch {
            current.value = withContext(Dispatchers.IO) { read() }
        }
    }

    @MainThread
    fun publish(value: T) {
        pending?.cancel()
        current.value = value
    }
}
