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
import androidx.core.content.ContextCompat
import com.witherboymcw.superbattery.settings.AppPreferences
import com.witherboymcw.superbattery.source.AudioRinger
import com.witherboymcw.superbattery.source.BatteryMonitor
import com.witherboymcw.superbattery.source.ConnectivityMonitor
import com.witherboymcw.superbattery.source.NetworkTraffic
import com.witherboymcw.superbattery.utils.DiscordWebhookHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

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

    private var isMonitoring = false
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var rootPollingJob: Job? = null

    private val _bluetoothState = MutableStateFlow(isBluetoothEnabled())
    val bluetoothState: StateFlow<Boolean> = _bluetoothState.asStateFlow()

    private val _ringerModeState = MutableStateFlow(getRingerMode())
    val ringerModeState: StateFlow<Int> = _ringerModeState.asStateFlow()

    private val _simState = MutableStateFlow(isSimReady())
    val simState: StateFlow<Boolean> = _simState.asStateFlow()

    private val _batteryInfoState = MutableStateFlow(getBatteryInfo())
    val batteryInfoState: StateFlow<BatteryInfo> = _batteryInfoState.asStateFlow()

    private val _wifiState = MutableStateFlow(isWifiConnected())
    val wifiState: StateFlow<Boolean> = _wifiState.asStateFlow()

    private val _networkSpeedState = MutableStateFlow(NetworkSpeed())
    val networkSpeedState: StateFlow<NetworkSpeed> = _networkSpeedState.asStateFlow()

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            when (intent.action) {
                BluetoothAdapter.ACTION_STATE_CHANGED -> {
                    val isEnabled = isBluetoothEnabled()
                    if (_bluetoothState.value != isEnabled) {
                        _bluetoothState.value = isEnabled
                    }
                }
                AudioManager.RINGER_MODE_CHANGED_ACTION -> {
                    val mode = getRingerMode()
                    if (_ringerModeState.value != mode) {
                        _ringerModeState.value = mode
                    }
                }
                ACTION_SIM_STATE_CHANGED,
                ACTION_SIM_CARD_STATE_CHANGED -> {
                    val isReady = isSimReady()
                    if (_simState.value != isReady) {
                        _simState.value = isReady
                    }
                }
                Intent.ACTION_BATTERY_CHANGED,
                Intent.ACTION_POWER_CONNECTED,
                Intent.ACTION_POWER_DISCONNECTED -> {
                    val batteryIntent = intent.takeIf { it.action == Intent.ACTION_BATTERY_CHANGED }
                    if (AppPreferences.isRootOverrideSystemBatteryEnabled(appContext)) {
                        // Refresh the root snapshot on battery broadcasts even when continuous
                        // polling is off. The cached snapshot can otherwise miss charging changes.
                        scope.launch {
                            val newInfo = batterySource.refreshBatteryInfo(appContext, batteryIntent)
                            DiscordWebhookHelper.onBatteryInfo(appContext, newInfo)
                            if (_batteryInfoState.value != newInfo) {
                                _batteryInfoState.value = newInfo
                            }
                        }
                    } else {
                        val newInfo = batterySource.getBatteryInfo(appContext, batteryIntent)
                        if (_batteryInfoState.value != newInfo) {
                            _batteryInfoState.value = newInfo
                        }
                    }
                }
            }
        }
    }

    fun startMonitoring(enableContinuousPolling: Boolean = true) {
        if (isMonitoring) return
        isMonitoring = true

        networkTrafficSource.resetNetworkStats()

        _bluetoothState.value = isBluetoothEnabled()
        _ringerModeState.value = getRingerMode()
        _simState.value = isSimReady()
        _batteryInfoState.value = getBatteryInfo()
        _wifiState.value = isWifiConnected()

        val filter = IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
            addAction(ACTION_SIM_STATE_CHANGED)
            addAction(ACTION_SIM_CARD_STATE_CHANGED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
        }

        try {
            ContextCompat.registerReceiver(
                appContext,
                receiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED
            )
        } catch (e: Exception) {
            Log.w(TAG, "Failed to register system monitor receiver", e)
            isMonitoring = false
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            connectivitySource.registerTelephonyCallback(appContext) {
                val isReady = isSimReady()
                if (_simState.value != isReady) {
                    _simState.value = isReady
                }
            }
        }

        connectivitySource.registerWifiCallback(appContext) { isConnected ->
            if (_wifiState.value != isConnected) {
                _wifiState.value = isConnected
            }
        }

        updateNetworkSpeed()

        rootPollingJob?.cancel()
        if (enableContinuousPolling) {
            rootPollingJob = scope.launch {
                val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
                while (isActive && isMonitoring) {
                    val interval = AppPreferences.getRefreshIntervalMs(appContext)
                    val isScreenInteractive = powerManager?.isInteractive ?: true
                    if (isScreenInteractive && AppPreferences.isRootOverrideSystemBatteryEnabled(appContext)) {
                        val newInfo = batterySource.refreshBatteryInfo(appContext)
                        DiscordWebhookHelper.onBatteryInfo(appContext, newInfo)
                        if (_batteryInfoState.value != newInfo) {
                            _batteryInfoState.value = newInfo
                        }
                    }
                    delay(interval)
                }
            }
        }
    }

    fun stopMonitoring() {
        if (!isMonitoring) return
        rootPollingJob?.cancel()
        rootPollingJob = null

        try {
            appContext.unregisterReceiver(receiver)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to unregister broadcast receiver", e)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            connectivitySource.unregisterTelephonyCallback(appContext)
        }

        connectivitySource.unregisterWifiCallback(appContext)
        networkTrafficSource.resetNetworkStats()

        isMonitoring = false
    }

    fun isWifiConnected(): Boolean = connectivitySource.isWifiConnected(appContext)

    fun updateNetworkSpeed(): NetworkSpeed {
        val speed = networkTrafficSource.updateNetworkSpeed()
        _networkSpeedState.value = speed
        return speed
    }

    fun isBluetoothEnabled(): Boolean = connectivitySource.isBluetoothEnabled(appContext)

    fun isSimReady(): Boolean = connectivitySource.isSimReady(appContext)

    fun getRingerMode(): Int = ringerSource.getRingerMode(appContext)

    fun toggleRingerMode(onPermissionRequired: (() -> Unit)? = null): Int {
        val updated = ringerSource.toggleRingerMode(appContext, onPermissionRequired)
        _ringerModeState.value = updated
        return updated
    }

    fun getBatteryIntent(): Intent? = batterySource.getBatteryIntent(appContext)

    private fun getBatteryInfo(): BatteryInfo = batterySource.getBatteryInfo(appContext)

    suspend fun getDashboardBatteryInfo(): BatteryInfo = batterySource.getDashboardBatteryInfo(appContext)

    companion object {
        private const val TAG = "SystemMonitorManager"
        private const val ACTION_SIM_STATE_CHANGED = "android.intent.action.SIM_STATE_CHANGED"
        private const val ACTION_SIM_CARD_STATE_CHANGED = "android.telephony.action.SIM_CARD_STATE_CHANGED"
    }
}
