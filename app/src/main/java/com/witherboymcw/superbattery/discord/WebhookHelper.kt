package com.witherboymcw.superbattery.discord

import android.content.Context
import android.util.Log
import com.witherboymcw.superbattery.R
import com.witherboymcw.superbattery.monitors.BatteryInfo
import com.witherboymcw.superbattery.settings.AppPreferences
import com.witherboymcw.superbattery.core.BatteryMonitor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object WebhookHelper {
    private const val TAG = "DiscordWebhook"
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val scheduler = AlertScheduler(scope, ::credentials)
    private val testLock = Any()
    private var testJob: Job? = null

    fun isValidUserId(userId: String): Boolean {
        val trimmed = userId.trim()
        return trimmed.length in 1..20 && trimmed.all { it in '0'..'9' } && trimmed.any { it != '0' }
    }

    private fun credentials(context: Context): DiscordCredentials? {
        val webhook = AppPreferences.getDiscordWebhookUrl(context).trim()
        val userId = AppPreferences.getDiscordUserId(context).trim()
        if (webhook.isBlank() || !isValidUserId(userId)) return null
        val deviceName = AppPreferences.getDiscordDeviceName(context).trim()
        return if (deviceName.isNotEmpty()) DiscordCredentials(webhook, userId, deviceName) else null
    }

    fun onBatteryInfo(context: Context, info: BatteryInfo) = scheduler.onBatteryInfo(context, info)

    internal fun onScreenAvailable(context: Context) = scheduler.onScreenAvailable(context)

    internal fun handlesLocalAlert(context: Context, info: BatteryInfo, warning: DiscordBatteryWarning): Boolean =
        scheduler.handlesLocalAlert(context, info, warning)

    internal fun composeMessage(userId: String, messages: List<String>): String =
        MessageFormatter.composeMessage(userId, messages)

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

        val messages = warnings.map {
            MessageFormatter.formatWarning(context, credentials.deviceName, it, info)
        }
        val message = composeMessage(credentials.userId, messages)
        val result = DiscordWebhookClient.send(context, credentials, message, manualTest = true)
        if (result == WebhookResult.SENT) TestResult.SENT else TestResult.FAILED
    }
}
