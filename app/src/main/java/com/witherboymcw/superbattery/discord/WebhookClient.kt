package com.witherboymcw.superbattery.discord

import android.content.Context
import android.util.Log
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLConnection
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

internal data class DiscordCredentials(val webhookUrl: String, val userId: String, val deviceName: String)

internal enum class WebhookResult { SENT, FAILED, BLOCKED }

internal object DiscordWebhookClient {
    private const val TAG = "DiscordWebhook"

    fun send(
        context: Context,
        credentials: DiscordCredentials,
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
