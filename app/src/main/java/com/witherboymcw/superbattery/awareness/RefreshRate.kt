package com.witherboymcw.superbattery.awareness

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.util.Log
import android.view.Display
import android.view.View
import android.view.WindowManager
import kotlin.math.roundToInt

/**
 * Reports the nominal refresh rate of the active Android display mode.
 * LTPO changes within a mode are ignored. A mode switch changes the result.
 */
object RefreshRateAwareness {

    private const val TAG = "RefreshRateAwareness"

    const val DEFAULT_REFRESH_RATE_HZ = 60

    /**
     * Resolves the active [Display] for the given [context], supporting visual contexts on API 30+
     * (e.g. foldable cover/inner displays) and falling back safely to the default display for
     * non-visual contexts such as Application or Service.
     */
    fun resolveDisplay(context: Context): Display? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                return context.display
            } catch (_: UnsupportedOperationException) {
                // Non-visual contexts (such as Application or Service) fall back to DisplayManager.
            }
        }

        context.getSystemService(DisplayManager::class.java)
            ?.getDisplay(Display.DEFAULT_DISPLAY)
            ?.let { return it }

        @Suppress("DEPRECATION")
        return (context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)?.defaultDisplay
    }

    private fun Float?.isValidRefreshRate(): Boolean = this != null && isFinite() && this > 0f

    fun resolveRefreshRateHz(displayRefreshRate: Float?, modeRefreshRate: Float?): Float? {
        return when {
            modeRefreshRate.isValidRefreshRate() -> modeRefreshRate
            displayRefreshRate.isValidRefreshRate() -> displayRefreshRate
            else -> null
        }
    }

    /**
     * Normalizes a raw refresh rate in Hz (such as 59.94f or 120.00001f) to the nearest whole Hz
     * integer (such as 60 or 120), falling back to [DEFAULT_REFRESH_RATE_HZ] for invalid values.
     */
    fun normalizeRefreshRate(refreshRateHz: Float): Int {
        if (!refreshRateHz.isFinite() || refreshRateHz <= 0f) {
            return DEFAULT_REFRESH_RATE_HZ
        }
        return refreshRateHz.roundToInt().coerceAtLeast(1)
    }

    /**
     * Returns the active mode refresh rate in Hz as a float for the given [display], or
     * [DEFAULT_REFRESH_RATE_HZ] if unavailable.
     */
    fun getCurrentRefreshRateHz(display: Display?): Float {
        if (display == null) return DEFAULT_REFRESH_RATE_HZ.toFloat()
        val modeRate = try {
            display.mode?.refreshRate
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read active display mode", e)
            null
        }
        return try {
            val fallback = if (modeRate.isValidRefreshRate()) null else display.refreshRate
            resolveRefreshRateHz(fallback, modeRate) ?: DEFAULT_REFRESH_RATE_HZ.toFloat()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read display refresh rate", e)
            DEFAULT_REFRESH_RATE_HZ.toFloat()
        }
    }

    /**
     * Returns the active mode refresh rate in Hz rounded to an integer (e.g., 60, 120, 165)
     * for the given [display].
     */
    fun getCurrentRefreshRate(display: Display?): Int {
        return normalizeRefreshRate(getCurrentRefreshRateHz(display))
    }

    /**
     * Returns the active mode refresh rate in Hz as a float for the display associated with [context].
     */
    fun getCurrentRefreshRateHz(context: Context): Float {
        return try {
            getCurrentRefreshRateHz(resolveDisplay(context))
        } catch (e: Exception) {
            Log.w(TAG, "Failed to resolve display for refresh rate", e)
            DEFAULT_REFRESH_RATE_HZ.toFloat()
        }
    }

    /**
     * Returns the active mode refresh rate in Hz rounded to an integer (e.g., 60, 120, 165)
     * for the display associated with [context].
     */
    fun getCurrentRefreshRate(context: Context): Int {
        return normalizeRefreshRate(getCurrentRefreshRateHz(context))
    }

    /**
     * Returns the active mode refresh rate in Hz as a float for the display hosting [view].
     */
    fun getCurrentRefreshRateHz(view: View): Float {
        return try {
            val display = view.display ?: resolveDisplay(view.context)
            getCurrentRefreshRateHz(display)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read view display refresh rate", e)
            DEFAULT_REFRESH_RATE_HZ.toFloat()
        }
    }

    /**
     * Returns the active mode refresh rate in Hz rounded to an integer (e.g., 60, 120, 165)
     * for the display hosting [view].
     */
    fun getCurrentRefreshRate(view: View): Int {
        return normalizeRefreshRate(getCurrentRefreshRateHz(view))
    }

    /**
     * Returns the sorted list of distinct refresh rates (in whole Hz) supported by [display].
     */
    fun getSupportedRefreshRates(display: Display?): List<Int> {
        if (display == null) return emptyList()
        return try {
            display.supportedModes
                .asSequence()
                .mapNotNull { mode ->
                    val rate = mode.refreshRate
                    if (rate.isValidRefreshRate()) normalizeRefreshRate(rate) else null
                }
                .distinct()
                .sorted()
                .toList()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read supported display refresh rates", e)
            emptyList()
        }
    }

    /**
     * Returns the sorted list of distinct refresh rates (in whole Hz) supported by the display
     * associated with [context].
     */
    fun getSupportedRefreshRates(context: Context): List<Int> {
        return try {
            getSupportedRefreshRates(resolveDisplay(context))
        } catch (e: Exception) {
            Log.w(TAG, "Failed to resolve display for supported refresh rates", e)
            emptyList()
        }
    }
}
