package com.witherboymcw.superbattery.source

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import android.util.Log

/**
 * Source module responsible for querying and toggling system audio ringer mode (Normal, Vibrate, Silent).
 */
class AudioRinger {

    companion object { private const val TAG = "AudioRingerSource" }

    fun getRingerMode(context: Context): Int {
        return try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            am?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read ringer mode", e)
            AudioManager.RINGER_MODE_NORMAL
        }
    }

    data class ToggleResult(val mode: Int, val needsPolicyAccess: Boolean = false)

    fun toggleRingerMode(context: Context): ToggleResult {
        return try {
            val audio = (context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager)
                ?: return ToggleResult(AudioManager.RINGER_MODE_NORMAL)
            val target = when (audio.ringerMode) {
                AudioManager.RINGER_MODE_NORMAL -> AudioManager.RINGER_MODE_VIBRATE
                AudioManager.RINGER_MODE_VIBRATE -> AudioManager.RINGER_MODE_SILENT
                else -> AudioManager.RINGER_MODE_NORMAL
            }
            val needsAccess = (target == AudioManager.RINGER_MODE_SILENT) &&
                (context.getSystemService(NotificationManager::class.java)?.isNotificationPolicyAccessGranted == false)
            audio.ringerMode = if (needsAccess) AudioManager.RINGER_MODE_NORMAL else target
            ToggleResult(audio.ringerMode, needsAccess)
        } catch (e: SecurityException) {
            Log.w(TAG, "Ringer access denied", e)
            ToggleResult(getRingerMode(context), needsPolicyAccess = true)
        } catch (e: RuntimeException) {
            Log.w(TAG, "Failed to change ringer mode", e)
            ToggleResult(getRingerMode(context))
        }
    }
}
