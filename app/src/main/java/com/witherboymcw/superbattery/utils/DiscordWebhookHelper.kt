package com.witherboymcw.superbattery.utils

import android.content.Context
import android.util.Log
import com.witherboymcw.superbattery.settings.AppPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object DiscordWebhookHelper {
    private const val TAG = "DiscordWebhook"
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private const val COOLDOWN_MS = 300_000L // 300 seconds (5 minutes)

    fun sendLowBatteryAlert(context: Context, message: String) {
        if (!AppPreferences.isDiscordNotifyLowBatteryEnabled(context)) return

        val webhookUrl = AppPreferences.getDiscordWebhookUrl(context).trim()
        if (webhookUrl.isEmpty()) return

        val lastPingTime = AppPreferences.getLastDiscordPingTimestamp(context)
        val currentTime = System.currentTimeMillis()

        if (lastPingTime != 0L && currentTime - lastPingTime < COOLDOWN_MS) {
            val remainingSecs = (COOLDOWN_MS - (currentTime - lastPingTime)) / 1000
            Log.d(TAG, "Discord webhook throttled: Cooldown active ($remainingSecs seconds remaining)")
            return
        }

        val userId = AppPreferences.getDiscordUserId(context).trim()
        val mention = if (userId.isNotEmpty()) "<@$userId> " else ""
        val fullMessage = "$mention$message"

        scope.launch {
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
}
