package com.witherboymcw.superbattery.utils

import android.content.Context
import android.util.Log
import com.witherboymcw.superbattery.settings.AppPreferences
import com.witherboymcw.superbattery.source.BatteryMonitor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean

object DiscordWebhookHelper {
    private const val TAG = "DiscordWebhook"
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private const val COOLDOWN_MS = 300_000L // 300 seconds (5 minutes)
    
    // Flag to ensure only one cooldown timer runs at a time
    private val isCooldownTimerRunning = AtomicBoolean(false)

    fun sendLowBatteryAlert(context: Context, voltageMv: Int) {
        if (!AppPreferences.isDiscordNotifyLowBatteryEnabled(context)) return

        val webhookUrl = AppPreferences.getDiscordWebhookUrl(context).trim()
        if (webhookUrl.isEmpty()) return

        val lastPingTime = AppPreferences.getLastDiscordPingTimestamp(context)
        val currentTime = System.currentTimeMillis()
        
        // If we are within the cooldown window
        if (lastPingTime != 0L && currentTime - lastPingTime < COOLDOWN_MS) {
            // Void the attempt immediately if a timer is already running
            if (!isCooldownTimerRunning.compareAndSet(false, true)) return

            val delayMs = COOLDOWN_MS - (currentTime - lastPingTime)
            Log.d(TAG, "Cooldown active. Starting timer for ${delayMs / 1000} seconds to re-check voltage...")
            
            scope.launch {
                try {
                    delay(delayMs)
                    // After the cooldown expires, query the current battery voltage
                    val currentInfo = BatteryMonitor().getBatteryInfo(context)
                    // Re-check conditions: is it still low and not charging?
                    if (currentInfo.voltageMv in 1..3400 && !currentInfo.isCharging) {
                        Log.d(TAG, "Cooldown finished and battery is still low. Firing deferred webhook.")
                        executeWebhook(context, webhookUrl, currentInfo.voltageMv)
                    } else {
                        Log.d(TAG, "Cooldown finished, but battery is no longer low/is charging. Webhook aborted.")
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error during deferred webhook check", e)
                } finally {
                    isCooldownTimerRunning.set(false)
                }
            }
            return
        }

        // If cooldown has already passed, fire immediately
        scope.launch {
            executeWebhook(context, webhookUrl, voltageMv)
        }
    }

    private fun executeWebhook(context: Context, webhookUrl: String, voltageMv: Int) {
        val userId = AppPreferences.getDiscordUserId(context).trim()
        val mention = if (userId.isNotEmpty()) "<@$userId> " else ""
        val message = context.getString(com.witherboymcw.superbattery.R.string.low_voltage_message, voltageMv)
        val fullMessage = "$mention$message"

        try {
            val url = URL(webhookUrl)
            val connection = url.openConnection() as HttpURLConnection
            connection.requestMethod = "POST"
            connection.setRequestProperty("Content-Type", "application/json")
            connection.doOutput = true

            val json = JSONObject().apply {
                put("username", "Low Battery")
                put("avatar_url", "https://cdn.discordapp.com/attachments/1477453768613298361/1548150504024973343/server-icon.png")
                put("content", fullMessage)
            }

            connection.outputStream.use { os ->
                val input = json.toString().toByteArray(Charsets.UTF_8)
                os.write(input, 0, input.size)
            }

            val responseCode = connection.responseCode
            Log.d(TAG, "Discord Webhook sent, response code: $responseCode")

            if (responseCode in 200..299) {
                AppPreferences.setLastDiscordPingTimestamp(context, System.currentTimeMillis())
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to send Discord webhook", e)
        }
    }
}
