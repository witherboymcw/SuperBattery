package com.witherboymcw.superbattery.utils

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.witherboymcw.superbattery.R
import com.witherboymcw.superbattery.monitors.BatteryInfo
import com.witherboymcw.superbattery.screens.settings.SettingsHelper
import com.witherboymcw.superbattery.settings.AppPreferences
import com.witherboymcw.superbattery.source.BatteryMonitor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLConnection
import kotlin.time.Duration.Companion.milliseconds

object DiscordWebhookHelper {
    private const val TAG = "DiscordWebhook"
    private const val COOLDOWN_MS = 300_000L
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private data class Credentials(val webhookUrl: String, val userId: String, val deviceName: String)
    private data class Sample(val context: Context, val info: BatteryInfo)

    // One worker owns alert state, so concurrent widget and service updates cannot double-send.
    private val samples = Channel<Sample>(Channel.CONFLATED)
    private class AlertLane(val hasReading: (BatteryInfo) -> Boolean) {
        var tracker = DiscordBatteryAlertTracker()
        var escalation: DiscordAlertEscalation? = null
        var deferredByScreen = false
        var group: DiscordWarningGroup? = null
            private set
        var recheckJob: Job? = null
        var recheckDueAtMs = 0L

        fun cancelRecheck() {
            recheckJob?.cancel()
            recheckJob = null
            recheckDueAtMs = 0L
        }

        fun clearPending() {
            escalation = null
            deferredByScreen = false
            cancelRecheck()
        }

        fun updateGroup(context: Context, newGroup: DiscordWarningGroup?) {
            if (group != newGroup) {
                group?.let { DiscordAlertNotification.cancel(context, it) }
                clearPending()
                group = newGroup
            }
        }

        fun reset(context: Context) {
            tracker = DiscordBatteryAlertTracker()
            updateGroup(context, null)
            clearPending()
        }
    }

    // Charge, temperature and overvoltage warnings may be active simultaneously.
    private val chargeLane = AlertLane { DiscordBatteryWarning.hasChargeReading(it) }
    private val temperatureLane = AlertLane { DiscordBatteryWarning.hasTemperatureReading(it) }
    private val voltageLane = AlertLane { DiscordBatteryWarning.hasVoltageReading(it) }
    private var lastCredentials: Credentials? = null
    private val lastFailedAttempt = mutableMapOf<DiscordBatteryWarning, Long>()
    private val testLock = Any()
    private var testJob: Job? = null

    init {
        scope.launch {
            for ((context, info) in samples) {
                try {
                    processBatteryInfo(context, info)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Battery alert check failed: ${e.javaClass.simpleName}")
                }
            }
        }
    }

    fun isValidUserId(userId: String): Boolean {
        val trimmed = userId.trim()
        return trimmed.length in 1..20 && trimmed.all { it in '0'..'9' } && trimmed.any { it != '0' }
    }

    private fun credentials(context: Context): Credentials? {
        val webhook = AppPreferences.getDiscordWebhookUrl(context).trim()
        val userId = AppPreferences.getDiscordUserId(context).trim()
        if (webhook.isBlank() || !isValidUserId(userId)) return null
        val deviceName = AppPreferences.getDiscordDeviceName(context).trim()
        return if (deviceName.isNotEmpty()) Credentials(webhook, userId, deviceName) else null
    }

    fun onBatteryInfo(context: Context, info: BatteryInfo) {
        // Ignore incomplete or invalid observations rather than resetting the alert episode.
        if (!DiscordBatteryWarning.hasVoltageReading(info) && !DiscordBatteryWarning.hasTemperatureReading(info)) return
        samples.trySend(Sample(context.applicationContext, info))
    }

    /** Reevaluate a deferred alert immediately when standby/background becomes eligible. */
    internal fun onScreenAvailable(context: Context) {
        val appContext = context.applicationContext
        scope.launch {
            try {
                if (!DiscordScreenGate.canPost(appContext) || credentials(appContext) == null) return@launch
                if (!AppPreferences.isDiscordNotifyLowBatteryEnabled(appContext) &&
                    !AppPreferences.isDiscordNotifyFullBatteryEnabled(appContext) &&
                    !AppPreferences.isDiscordNotifyOverheatedBatteryEnabled(appContext) &&
                    !AppPreferences.isDiscordNotifyOvervoltagedBatteryEnabled(appContext)
                ) return@launch

                val fresh = BatteryMonitor().refreshBatteryInfo(appContext, bypassThrottle = true)
                onBatteryInfo(appContext, fresh)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Screen-transition battery check failed: ${e.javaClass.simpleName}")
            }
        }
    }

    private suspend fun processBatteryInfo(context: Context, info: BatteryInfo) {
        val credentials = credentials(context)
        if (credentials != lastCredentials) {
            chargeLane.reset(context)
            temperatureLane.reset(context)
            voltageLane.reset(context)
            lastCredentials = credentials
            lastFailedAttempt.clear()
        }
        credentials ?: return

        if (DiscordBatteryWarning.hasChargeReading(info)) {
            val warning = classifyAutomaticWarning(context, info, DiscordWarningGroup.LOW_BATTERY)
            processWarning(context, info, credentials, warning, chargeLane)
        }
        if (DiscordBatteryWarning.hasTemperatureReading(info)) {
            val warning = classifyAutomaticWarning(context, info, DiscordWarningGroup.TEMPERATURE)
            processWarning(context, info, credentials, warning, temperatureLane)
        }
        if (DiscordBatteryWarning.hasVoltageReading(info)) {
            val warning = classifyAutomaticWarning(context, info, DiscordWarningGroup.VOLTAGE)
            processWarning(context, info, credentials, warning, voltageLane)
        }
    }

    private fun classifyAutomaticWarning(
        context: Context, info: BatteryInfo, group: DiscordWarningGroup,
    ): DiscordBatteryWarning? = when (group) {
        DiscordWarningGroup.TEMPERATURE -> DiscordBatteryWarning.classifyOverheated(info)
        DiscordWarningGroup.VOLTAGE -> DiscordBatteryWarning.classifyOvervoltaged(
            info, AppPreferences.getBatteryType(context), AppPreferences.isDualCellBattery(context),
        )
        else -> DiscordBatteryWarning.classify(info)
    }?.takeIf { isAutomaticWarningEnabled(context, it) }

    private fun isAutomaticWarningEnabled(context: Context, warning: DiscordBatteryWarning): Boolean =
        when (warning.group) {
            DiscordWarningGroup.LOW_BATTERY -> AppPreferences.isDiscordNotifyLowBatteryEnabled(context)
            DiscordWarningGroup.FULL_BATTERY -> AppPreferences.isDiscordNotifyFullBatteryEnabled(context)
            DiscordWarningGroup.TEMPERATURE -> AppPreferences.isDiscordNotifyOverheatedBatteryEnabled(context)
            DiscordWarningGroup.VOLTAGE -> AppPreferences.isDiscordNotifyOvervoltagedBatteryEnabled(context)
        }

    /**
     * Standalone battery notifications defer to the escalation workflow only when it
     * actually covers the current condition and the Discord settings are complete.
     */
    internal fun handlesLocalAlert(context: Context, info: BatteryInfo, warning: DiscordBatteryWarning): Boolean {
        if (!isAutomaticWarningEnabled(context, warning)) return false
        val current = classifyAutomaticWarning(context, info, warning.group)
        return current == warning && credentials(context) != null
    }

    private fun remainingCooldown(timestamp: Long, now: Long): Long =
        if (timestamp > 0L) (COOLDOWN_MS - (now - timestamp).coerceAtLeast(0L)).coerceAtLeast(0L) else 0L

    /**
     * One timer per lane, kept outside the sample worker so recovery and other
     * warnings can be processed immediately. Check freshly read data, not an old sample.
     */
    private fun scheduleRecheck(context: Context, lane: AlertLane, waitMs: Long) {
        val now = SystemClock.elapsedRealtime()
        val dueAt = now + waitMs.coerceAtLeast(0L)
        if (lane.recheckJob?.isActive == true &&
            now < dueAt && lane.recheckDueAtMs in (now + 1L)..dueAt
        ) return

        lane.cancelRecheck()
        lane.recheckDueAtMs = dueAt
        lane.recheckJob = scope.launch {
            delay(waitMs.coerceAtLeast(0L).milliseconds)
            while (isActive) {
                try {
                    val fresh = BatteryMonitor().refreshBatteryInfo(context, bypassThrottle = true)
                    if (lane.hasReading(fresh)) onBatteryInfo(context, fresh)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Deferred battery check failed: ${e.javaClass.simpleName}")
                }

                // If the read failed or the conflated sample was replaced before the
                // worker handled it, retry without sending anything on invalid data.
                delay(DiscordAlertEscalation.INTERVAL_MS.milliseconds)
            }
        }
    }

    private suspend fun processWarning(
        context: Context,
        info: BatteryInfo,
        credentials: Credentials,
        warning: DiscordBatteryWarning?,
        lane: AlertLane,
    ) {
        lane.updateGroup(context, warning?.group)
        if (!lane.tracker.observe(warning) || warning == null) {
            lane.clearPending()
            return
        }

        val now = System.currentTimeMillis()
        val lastPing = maxOf(
            AppPreferences.getLastDiscordPingTimestamp(context, warning.name),
            lastFailedAttempt[warning] ?: 0L,
        )
        val remaining = remainingCooldown(lastPing, now)
        if (remaining > 0) {
            // Keep any existing local escalation progress if the current severity
            // changes to a warning that still has a Discord cooldown.
            scheduleRecheck(context, lane, remaining)
            return
        }

        val canNotify = DiscordAlertNotification.canPost(context)
        if (lane.escalation == null && canNotify) {
            // A recovered condition that quickly returns must not restart local
            // notification sequences on every noisy reading.
            val lastSequence = AppPreferences.getLastDiscordLocalSequenceTimestamp(context, warning.name)
            val localRemaining = remainingCooldown(lastSequence, now)
            if (localRemaining > 0) {
                scheduleRecheck(context, lane, localRemaining)
                return
            }
        }

        val escalation = lane.escalation ?: DiscordAlertEscalation().also { lane.escalation = it }
        val elapsed = SystemClock.elapsedRealtime()
        when (escalation.nextAction(elapsed, canNotify)) {
            DiscordAlertEscalation.Action.WAIT -> {
                scheduleRecheck(context, lane, escalation.remainingMs(elapsed))
                return
            }
            DiscordAlertEscalation.Action.LOCAL_NOTIFICATION -> {
                lane.cancelRecheck()
                val message = formatWarning(context, credentials, warning, info)
                if (DiscordAlertNotification.post(context, warning.group, message)) {
                    if (escalation.postedNotifications == 0) {
                        AppPreferences.setLastDiscordLocalSequenceTimestamp(
                            context, warning.name, System.currentTimeMillis(),
                        )
                    }
                    escalation.recordNotificationPosted(SystemClock.elapsedRealtime())
                    scheduleRecheck(context, lane, DiscordAlertEscalation.INTERVAL_MS)
                    return
                }
                // Notification delivery was rejected or failed: proceed to Discord now.
            }
            DiscordAlertEscalation.Action.DISCORD -> Unit
        }

        // Step (1) is deferred while an interactive app screen is visible. Retain the
        // completed local escalation and cooldown state; a transition triggers a fresh
        // battery reading, and this timer is a fallback if the transition is missed.
        if (!DiscordScreenGate.canPost(context)) {
            lane.deferredByScreen = true
            scheduleRecheck(context, lane, DiscordAlertEscalation.INTERVAL_MS)
            return
        }

        // An alert held back by a visible screen must still be true when delivery resumes.
        val currentInfo = if (lane.deferredByScreen) {
            val fresh = try {
                BatteryMonitor().refreshBatteryInfo(context, bypassThrottle = true)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                scheduleRecheck(context, lane, DiscordAlertEscalation.INTERVAL_MS)
                return
            }
            if (!lane.hasReading(fresh)) {
                scheduleRecheck(context, lane, DiscordAlertEscalation.INTERVAL_MS)
                return
            }
            val currentWarning = classifyAutomaticWarning(context, fresh, warning.group)
            if (currentWarning != warning) {
                // Let the normal worker cancel a recovered condition or process its new severity.
                onBatteryInfo(context, fresh)
                return
            }
            // Re-read the credentials after waiting, too.
            if (this.credentials(context) != credentials) {
                onBatteryInfo(context, fresh)
                return
            }
            fresh
        } else info

        val message = formatWarning(context, credentials, warning, currentInfo)
        val result = executeWebhook(context, credentials, composeMessage(credentials.userId, listOf(message)))
        if (result == WebhookResult.BLOCKED) {
            lane.deferredByScreen = true
            scheduleRecheck(context, lane, DiscordAlertEscalation.INTERVAL_MS)
            return
        }

        lane.clearPending()
        if (DiscordAlertNotification.canPost(context)) {
            DiscordAlertNotification.post(context, warning.group, message)
        }
        if (result == WebhookResult.SENT) {
            lane.tracker.markSent(warning)
            AppPreferences.setLastDiscordPingTimestamp(context, warning.name, System.currentTimeMillis())
            lastFailedAttempt.remove(warning)
        } else {
            // Back off on real network errors, not screen-based deferrals.
            lastFailedAttempt[warning] = System.currentTimeMillis()
            scheduleRecheck(context, lane, COOLDOWN_MS)
        }
    }

    enum class TestResult(val messageRes: Int) {
        SENT(R.string.discord_test_sent),
        MISSING_WEBHOOK(R.string.discord_webhook_required),
        INVALID_USER_ID(R.string.discord_user_id_required),
        MISSING_DEVICE_NAME(R.string.discord_device_name_required),
        INVALID_BATTERY(R.string.discord_test_battery_unavailable),
        FAILED(R.string.discord_test_failed)
    }

    fun configurationError(context: Context): TestResult? = when {
        AppPreferences.getDiscordWebhookUrl(context).isBlank() -> TestResult.MISSING_WEBHOOK
        !isValidUserId(AppPreferences.getDiscordUserId(context)) -> TestResult.INVALID_USER_ID
        AppPreferences.getDiscordDeviceName(context).isBlank() -> TestResult.MISSING_DEVICE_NAME
        else -> null
    }

    fun isTestMessagePending(): Boolean = synchronized(testLock) {
        testJob?.isActive == true
    }

    /** Send at most one explicitly confirmed manual test at a time across Activity instances. */
    fun requestTestMessage(context: Context, onResult: (TestResult) -> Unit): Boolean = synchronized(testLock) {
        if (testJob?.isActive == true) return@synchronized false
        val appContext = context.applicationContext
        testJob = scope.launch {
            val result = try {
                sendTestMessage(appContext)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Test message failed: ${e.javaClass.simpleName}")
                TestResult.FAILED
            }
            withContext(Dispatchers.Main) { onResult(result) }
        }
        true
    }

    /** A manually confirmed test is exempt from both automatic cooldowns and screen gating. */
    private suspend fun sendTestMessage(context: Context): TestResult = withContext(Dispatchers.IO) {
        configurationError(context)?.let { return@withContext it }
        val credentials = credentials(context) ?: return@withContext TestResult.FAILED
        val warnings = DiscordBatteryWarning.selected(
            AppPreferences.isDiscordNotifyLowBatteryEnabled(context),
            AppPreferences.isDiscordNotifyFullBatteryEnabled(context),
            AppPreferences.isDiscordNotifyOverheatedBatteryEnabled(context),
            AppPreferences.isDiscordNotifyOvervoltagedBatteryEnabled(context),
        )
        val info = try {
            if (warnings.isEmpty()) BatteryInfo()
            else BatteryMonitor().refreshBatteryInfo(context, bypassThrottle = true)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return@withContext TestResult.INVALID_BATTERY
        }
        if (warnings.any {
                when (it.group) {
                    DiscordWarningGroup.TEMPERATURE -> !DiscordBatteryWarning.hasTemperatureReading(info)
                    DiscordWarningGroup.VOLTAGE -> !DiscordBatteryWarning.hasVoltageReading(info)
                    else -> !DiscordBatteryWarning.hasChargeReading(info)
                }
            }) {
            return@withContext TestResult.INVALID_BATTERY
        }

        val message = formatMessage(context, credentials, warnings, info)
        val result = executeWebhook(context, credentials, message, manualTest = true)
        if (result == WebhookResult.SENT) TestResult.SENT else TestResult.FAILED
    }

    private fun formatMessage(
        context: Context,
        credentials: Credentials,
        warnings: List<DiscordBatteryWarning>,
        info: BatteryInfo,
    ): String {
        return composeMessage(credentials.userId, warnings.map { formatWarning(context, credentials, it, info) })
    }

    private fun formatWarning(
        context: Context,
        credentials: Credentials,
        warning: DiscordBatteryWarning,
        info: BatteryInfo,
    ): String {
        val localized = SettingsHelper.getLocalizedContext(context)
        return when (warning.group) {
            DiscordWarningGroup.TEMPERATURE -> {
                val temperature = SettingsHelper.formatDashboardTemperature(context, info.temperatureC)
                localized.getString(warning.messageRes, credentials.deviceName, temperature)
            }
            DiscordWarningGroup.VOLTAGE ->
                localized.getString(warning.messageRes, credentials.deviceName, info.voltageMv)
            else -> localized.getString(warning.messageRes, credentials.deviceName, info.voltageMv, info.level)
        }
    }

    internal fun composeMessage(userId: String, messages: List<String>): String =
        (listOf("<@${userId.trim()}>") + messages).joinToString("\n")

    private enum class WebhookResult { SENT, FAILED, BLOCKED }

    private fun executeWebhook(
        context: Context,
        credentials: Credentials,
        content: String,
        manualTest: Boolean = false,
    ): WebhookResult {
        fun mayPost() = manualTest || DiscordScreenGate.canPost(context)

        // Automatic requests remain gated at every network boundary.
        if (!mayPost()) return WebhookResult.BLOCKED
        var connection: HttpURLConnection? = null
        var payloadStarted = false
        return try {
            val openedConnection: URLConnection = URL(credentials.webhookUrl).openConnection()
            val httpConnection: HttpURLConnection = openedConnection as? HttpURLConnection
                ?: return WebhookResult.FAILED
            connection = httpConnection
            connection.requestMethod = "POST"
            connection.setRequestProperty("Content-Type", "application/json")
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            connection.instanceFollowRedirects = false
            connection.doOutput = true

            val json = JSONObject().apply {
                put("username", "Super Battery")
                put("content", content)
                put("allowed_mentions", JSONObject().apply {
                    put("parse", JSONArray())
                    put("users", JSONArray().put(credentials.userId))
                },)
            }

            val payload = json.toString().toByteArray(Charsets.UTF_8)
            connection.setFixedLengthStreamingMode(payload.size)
            if (!mayPost()) return WebhookResult.BLOCKED
            val output = connection.outputStream
            // Network setup may have taken time, during which an interactive screen
            // could have appeared. Do not transmit the message body in that case.
            if (!mayPost()) return WebhookResult.BLOCKED
            payloadStarted = true
            output.use { it.write(payload) }
            val responseCode = connection.responseCode
            Log.d(TAG, "Discord webhook response: $responseCode")
            if (responseCode in 200..299) WebhookResult.SENT else WebhookResult.FAILED
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Do not log exception messages: they can contain the secret webhook URL.
            Log.w(TAG, "Discord webhook failed: ${e.javaClass.simpleName}")
            if (!payloadStarted && !mayPost()) WebhookResult.BLOCKED
            else WebhookResult.FAILED
        } finally {
            connection?.disconnect()
        }
    }
}
