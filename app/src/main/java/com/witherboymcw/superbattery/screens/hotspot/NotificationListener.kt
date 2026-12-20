package com.witherboymcw.superbattery.screens.hotspot

import android.app.Notification
import android.app.NotificationManager
import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import androidx.core.content.edit
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.media.AudioManager
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.content.ContextCompat
import com.witherboymcw.superbattery.monitors.HotspotRootMonitor
import com.witherboymcw.superbattery.settings.AppPreferences
import com.witherboymcw.superbattery.widgets.BatteryWidget
import com.witherboymcw.superbattery.widgets.BackgroundWidgetUpdater
import kotlinx.coroutines.*
import org.json.JSONArray
import java.lang.ref.WeakReference

object HotspotRuleLoader {
    private const val TAG = "HotspotRuleLoader"
    private const val RULES_FILE = "hotspot_rules.json"

    @Volatile
    private var cachedRules: List<CompiledHotspotRule>? = null

    fun getRules(context: Context): List<CompiledHotspotRule> {
        cachedRules?.let { return it }
        val loaded = loadFromAssets(context)
        val finalRules = loaded.ifEmpty { HotspotNotificationParser.DEFAULT_RULES }
        cachedRules = finalRules
        return finalRules
    }

    private fun loadFromAssets(context: Context): List<CompiledHotspotRule> {
        return try {
            val jsonString = context.assets.open(RULES_FILE).use { stream ->
                stream.bufferedReader().use { it.readText() }
            }
            val jsonArray = JSONArray(jsonString)
            val list = mutableListOf<CompiledHotspotRule>()
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                val oem = obj.optString("oem", "Unknown OEM")
                val patternsArr = obj.optJSONArray("title_patterns")
                val patterns = mutableListOf<String>()
                if (patternsArr != null) {
                    for (j in 0 until patternsArr.length()) {
                        patterns.add(patternsArr.getString(j))
                    }
                }
                val noDevPattern = obj.optString("no_device_regex")
                val connPattern = obj.optString("connected_regex")
                if (patterns.isNotEmpty() && noDevPattern.isNotBlank() && connPattern.isNotBlank()) {
                    val compiledTitles = patterns.map { pattern ->
                        Regex(pattern, setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                    }
                    list.add(
                        CompiledHotspotRule(
                            oem = oem,
                            compiledTitleRegexes = compiledTitles,
                            noDeviceRegex = Regex(noDevPattern, RegexOption.IGNORE_CASE),
                            connectedRegex = Regex(connPattern, RegexOption.IGNORE_CASE),
                        ),
                    )
                }
            }
            list
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load $RULES_FILE from assets, using default rules", e)
            emptyList()
        }
    }
}

class HotspotNotificationListener : NotificationListenerService() {

    private val widgetOwner = Any()
    private val listenerScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    @Volatile private var connected = false
    private var stateReceiverRegistered = false
    private var dateFormatObserverRegistered = false

    private val dateFormatObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            refreshWidgets()
        }
    }

    private val stateChangeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            refreshWidgets()
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        Log.d(TAG, "=== CONNECTED ===")
        connected = true
        connectedListenerRef = WeakReference(this)
        registerStateChangeReceiver()
        registerDateFormatObserver()
        HotspotRootMonitor.startMonitoring(this, widgetOwner)
        BackgroundWidgetUpdater.start(this, widgetOwner)
        checkHotspotNotification()
    }

    override fun onListenerDisconnected() {
        Log.d(TAG, "=== DISCONNECTED ===")
        cleanup()
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        cleanup()
        listenerScope.cancel()
        super.onDestroy()
    }

    private fun cleanup() {
        connected = false
        listenerScope.coroutineContext.cancelChildren()
        HotspotRootMonitor.stopMonitoring(widgetOwner)
        BackgroundWidgetUpdater.stop(widgetOwner)
        if (stateReceiverRegistered) {
            try {
                unregisterReceiver(stateChangeReceiver)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to unregister state receiver", e)
            } finally {
                stateReceiverRegistered = false
            }
        }
        if (dateFormatObserverRegistered) {
            try {
                contentResolver.unregisterContentObserver(dateFormatObserver)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to unregister date format observer", e)
            } finally {
                dateFormatObserverRegistered = false
            }
        }
        if (connectedListenerRef?.get() === this) {
            connectedListenerRef = null
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (!connected) return
        val notification = sbn ?: return
        listenerScope.launch {
            val newStatus = hotspotStatusFromNotification(notification) ?: run {
                Log.d(TAG, "Notification not recognized as hotspot status")
                return@launch
            }
            Log.d(TAG, "Recognized hotspot status: $newStatus")
            ensureActive()
            if (setCurrentStatus(this@HotspotNotificationListener, newStatus)) {
                Log.d(TAG, "Status changed -> requesting widget refresh")
                refreshWidgets()
            }
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (!connected) return
        val removedNotification = sbn ?: return
        listenerScope.launch {
            if (hotspotStatusFromNotification(removedNotification) != null && isActive) {
                checkHotspotNotification(excludingKey = removedNotification.key)
            }
        }
    }

    private fun checkHotspotNotification(excludingKey: String? = null) {
        if (!connected) return
        listenerScope.launch {
            val activeNotifs = try {
                activeNotifications
            } catch (e: Exception) {
                Log.w(TAG, "Failed to read active notifications", e)
                return@launch
            } ?: return@launch
            val statuses = activeNotifs.asSequence()
                .filterNotNull()
                .filterNot { it.key == excludingKey }
                .mapNotNull(::hotspotStatusFromNotification)
                .toList()

            if (statuses.isEmpty() && AppPreferences.isRootHotspotMonitorEnabled(this@HotspotNotificationListener)) {
                return@launch
            }

            val newStatus = statuses.maxByOrNull { status ->
                when (status) {
                    is HotspotState.OnConnected -> 2
                    is HotspotState.OnEmpty -> 1
                    is HotspotState.OFF -> 0
                }
            } ?: HotspotState.OFF

            ensureActive()
            if (setCurrentStatus(this@HotspotNotificationListener, newStatus)) refreshWidgets()
        }
    }

    private fun refreshStatusFromWidgetTap() {
        checkHotspotNotification()
    }

    private fun hotspotStatusFromNotification(sbn: StatusBarNotification): HotspotState? {
        val notif = sbn.notification ?: return null
        val extras = notif.extras ?: return null

        val titleCharSeq = try { extras.getCharSequence(Notification.EXTRA_TITLE) } catch (e: Exception) { Log.w(TAG, "Failed to read notification title", e); null }
        val bigTitleCharSeq = try { extras.getCharSequence(Notification.EXTRA_TITLE_BIG) } catch (e: Exception) { Log.w(TAG, "Failed to read expanded notification title", e); null }
        val notificationTitle = listOfNotNull(titleCharSeq, bigTitleCharSeq)
            .asSequence()
            .filter { it.isNotBlank() }
            .joinToString(" ")

        val sb = StringBuilder()
        fun appendText(cs: CharSequence?) {
            if (!cs.isNullOrBlank()) {
                sb.append(cs).append(' ')
            }
        }

        try {
            appendText(notif.tickerText)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read notification ticker", e)
        }

        try {
            val keys: Set<String>? = extras.keySet()
            keys?.forEach { key ->
                try {
                    @Suppress("DEPRECATION")
                    val value: Any? = extras.get(key)
                    when (value) {
                        is CharSequence -> appendText(value)
                        is Array<*> -> value.filterIsInstance<CharSequence>().forEach { appendText(it) }
                        is Iterable<*> -> value.filterIsInstance<CharSequence>().forEach { appendText(it) }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to read notification extra $key", e)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to enumerate notification extras", e)
        }

        val notificationContent = sb.toString()
        val rules = HotspotRuleLoader.getRules(this)

        return HotspotNotificationParser.parseNotification(
            notificationTitle = notificationTitle,
            notificationContent = notificationContent,
            rules = rules,
        )
    }

    private fun registerStateChangeReceiver() {
        if (stateReceiverRegistered) return

        try {
            val filter = IntentFilter().apply {
                addAction(WifiManager.WIFI_STATE_CHANGED_ACTION)
                addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
                addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED)
                addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
                addAction(NotificationManager.ACTION_NOTIFICATION_POLICY_CHANGED)
                addAction(Intent.ACTION_CONFIGURATION_CHANGED)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_USER_PRESENT)
                addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
                addAction(Intent.ACTION_BATTERY_LOW)
                addAction(Intent.ACTION_BATTERY_OKAY)
                addAction(Intent.ACTION_LOCALE_CHANGED)
                addAction(Intent.ACTION_DATE_CHANGED)
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
            }
    
            ContextCompat.registerReceiver(
                this,
                stateChangeReceiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED,
            )
            stateReceiverRegistered = true
        } catch (e: Exception) {
            Log.w(TAG, "Failed to register state change receiver", e)
        }
    }

    private fun registerDateFormatObserver() {
        if (dateFormatObserverRegistered) return
        try {
            contentResolver.registerContentObserver(
                Settings.System.getUriFor(Settings.System.TIME_12_24),
                false,
                dateFormatObserver,
            )
            // If the second URI is unavailable we must still unregister the first.
            dateFormatObserverRegistered = true
            contentResolver.registerContentObserver(
                Settings.System.getUriFor("date_format"),
                false,
                dateFormatObserver,
            )
        } catch (e: Exception) {
            Log.w(TAG, "Failed to register date format observer", e)
        }
    }

    private fun refreshWidgets() {
        if (connected) BatteryWidget.updateAllWidgets(applicationContext)
    }

    companion object {
        private const val TAG = "HotspotListener"
        private const val PREFERENCES_NAME = "hotspot_notification_state"
        private const val KEY_STATE = "state"
        private const val KEY_CLIENTS = "clients"

        sealed class HotspotState {
            data object OFF : HotspotState()
            data object OnEmpty : HotspotState()
            data class OnConnected(val clients: Int) : HotspotState()
        }

        var currentStatus: HotspotState = HotspotState.OFF
            private set

        @Volatile
        private var connectedListenerRef: WeakReference<HotspotNotificationListener>? = null

        internal fun refreshFromWidgetTap() {
            connectedListenerRef?.get()?.refreshStatusFromWidgetTap()
        }

        @Synchronized
        internal fun setCurrentStatus(context: Context, status: HotspotState): Boolean {
            if (AppPreferences.isRootHotspotMonitorEnabled(context)) return false
            val changed = loadCurrentStatus(context) != status
            if (!changed) return false
            currentStatus = status
            context.getSharedPreferences(PREFERENCES_NAME, MODE_PRIVATE).edit {
                putString(KEY_STATE, when (status) {
                    HotspotState.OFF -> "off"
                    HotspotState.OnEmpty -> "on_empty"
                    is HotspotState.OnConnected -> "on_connected"
                },)
                putInt(KEY_CLIENTS, (status as? HotspotState.OnConnected)?.clients ?: 0)
            }
            return true
        }

        @Synchronized
        internal fun loadCurrentStatus(context: Context): HotspotState {
            if (AppPreferences.isRootHotspotMonitorEnabled(context)) return HotspotRootMonitor.status
            val preferences = context.getSharedPreferences(PREFERENCES_NAME, MODE_PRIVATE)
            val status = when (preferences.getString(KEY_STATE, "off")) {
                "on_empty" -> HotspotState.OnEmpty
                "on_connected" -> HotspotState.OnConnected(preferences.getInt(KEY_CLIENTS, 0).coerceAtLeast(0))
                else -> HotspotState.OFF
            }
            currentStatus = status
            return status
        }
    }
}
