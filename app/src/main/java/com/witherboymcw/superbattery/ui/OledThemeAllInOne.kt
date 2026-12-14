package com.witherboymcw.superbattery.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.hardware.display.DisplayManager
import android.os.Build
import android.provider.Settings
import android.util.Log
import android.view.Display
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.MaterialColors
import com.witherboymcw.superbattery.R
import com.witherboymcw.superbattery.screens.dashboard.HistoryGraphView
import com.witherboymcw.superbattery.settings.AppPreferences

/**
 * Top-level hardware condition checker for guaranteed OLED display detection.
 * Preserved for unit testing and hardware condition evaluation.
 */
internal fun checkGuaranteedOledConditions(
    hasFingerprint: Boolean,
    hasUdfps: Boolean,
    isWideColorGamut: Boolean,
    desiredMinLuminance: Float?,
    supportedHdrTypesCount: Int,
    isAodSupported: Boolean,
): Boolean {
    return (hasFingerprint && hasUdfps) ||
            (isWideColorGamut &&
                    (desiredMinLuminance == 0.0f) &&
                    (supportedHdrTypesCount >= 2) &&
                    isAodSupported)
}

/**
 * Hardware OLED display detector.
 */
object OledDetector {
    private const val TAG = "OledTheme"
    @SuppressLint("DiscouragedApi")
    fun isGuaranteedOled(context: Context): Boolean {
        val hasFingerprint = context.packageManager.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT)
        val hasUdfps = context.packageManager.hasSystemFeature("android.hardware.fingerprint.under_display")
                || context.packageManager.hasSystemFeature("vendor.display.enable_udfps")
        @Suppress("DEPRECATION")
        val display: Display? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            context.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)
                ?: (context as? Activity)?.display
        } else {
            (context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)?.defaultDisplay
                ?: (context as? Activity)?.windowManager?.defaultDisplay
        }
        val wide = display?.isWideColorGamut == true
        val doze = try {
            Settings.Secure.getInt(context.contentResolver, "doze_always_on", 0) != 0
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read doze setting", e)
            false
        }
        // Reading this framework bool is required for legacy Always-On display detection.
        val id = context.resources.getIdentifier("config_dozeAlwaysOn", "bool", "android")
        val configDoze = id != 0 && try {
            context.resources.getBoolean(id)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read always-on display configuration", e)
            false
        }
        val hdrCapabilities: Display.HdrCapabilities? = display?.hdrCapabilities
        @Suppress("DEPRECATION")
        val supportedHdrTypes: IntArray? = hdrCapabilities?.supportedHdrTypes
        return checkGuaranteedOledConditions(
            hasFingerprint,
            hasUdfps,
            wide,
            hdrCapabilities?.desiredMinLuminance,
            supportedHdrTypes?.size ?: 0,
            (doze || configDoze),
        )
    }
}

/**
 * Unified OLED Theme Architecture & Helper.
 * Encapsulates screen hardware detection, theme selection preferences, activity theme application,
 * card view styling, and graph background theme application.
 */
object OledThemeAllInOne {

    const val OPTION_NONE = "none"
    const val OPTION_OLED = "oled"
    const val OPTION_NOT_OLED = "not_oled"

    /**
     * Determines whether OLED mode should be considered effective based on user preference or hardware detection.
     */
    fun isEffectiveOled(context: Context): Boolean {
        val assumeOled = AppPreferences.getAssumeOled(context)
        return when (assumeOled) {
            OPTION_OLED -> true
            OPTION_NOT_OLED -> false
            else -> OledDetector.isGuaranteedOled(context)
        }
    }

    /**
     * Checks if the OLED theme is currently active (either explicitly selected or system default with effective OLED in night mode).
     */
    fun isOledThemeActive(context: Context): Boolean {
        val savedTheme = AppPreferences.getAppTheme(context)
        val isEffective = isEffectiveOled(context)
        val isNight = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        return savedTheme == OPTION_OLED || (savedTheme == "system" && isEffective && isNight)
    }

    /**
     * Returns the effective theme name for history graphs ("oled" or saved theme).
     */
    fun getEffectiveThemeForGraph(context: Context): String {
        val savedTheme = AppPreferences.getAppTheme(context)
        return if (isOledThemeActive(context)) OPTION_OLED else savedTheme
    }

    /**
     * Applies the initial theme configuration for an activity, including first-launch OLED defaults and AppCompatDelegate night mode settings.
     */
    fun applyActivityTheme(activity: AppCompatActivity) {
        val isEffective = isEffectiveOled(activity)

        if (AppPreferences.isFirstLaunch(activity)) {
            AppPreferences.setFirstLaunch(activity, isFirstLaunch = false)
            if (isEffective) {
                AppPreferences.setAppTheme(activity, OPTION_OLED)
            }
        }

        val savedTheme = AppPreferences.getAppTheme(activity)
        when (savedTheme) {
            OPTION_OLED -> {
                activity.setTheme(R.style.Theme_SuperBattery_Oled)
                if (AppCompatDelegate.getDefaultNightMode() != AppCompatDelegate.MODE_NIGHT_YES) {
                    AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
                }
            }
            "system" -> {
                if (isEffective) {
                    val isNight = (activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
                    if (isNight) {
                        activity.setTheme(R.style.Theme_SuperBattery_Oled)
                    }
                }
                if (AppCompatDelegate.getDefaultNightMode() != AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM) {
                    AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
                }
            }
            else -> {
                val targetNightMode = when (savedTheme) {
                    "light" -> AppCompatDelegate.MODE_NIGHT_NO
                    "dark" -> AppCompatDelegate.MODE_NIGHT_YES
                    else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                }
                if (AppCompatDelegate.getDefaultNightMode() != targetNightMode) {
                    AppCompatDelegate.setDefaultNightMode(targetNightMode)
                }
            }
        }
    }

    /**
     * Applies standard card theme styling (transparent background + stroke in OLED mode, solid surface + no stroke in standard mode).
     */
    fun applyCardTheme(card: MaterialCardView?, context: Context, isOled: Boolean = isOledThemeActive(context)) {
        card ?: return
        val strokeWidthPx = (context.resources.displayMetrics.density * 1f).toInt()
        val defaultSurface = MaterialColors.getColor(
            context, com.google.android.material.R.attr.colorSurface, Color.TRANSPARENT,
        )
        val outlineColor = MaterialColors.getColor(
            context, com.google.android.material.R.attr.colorOutline, Color.GRAY,
        )

        card.strokeColor = outlineColor
        card.setCardBackgroundColor(if (isOled) Color.TRANSPARENT else defaultSurface)
        card.strokeWidth = if (isOled) strokeWidthPx else 0
    }

    /**
     * Applies card theme to any View if it is a MaterialCardView.
     */
    fun applyCardTheme(view: View?, context: Context, isOled: Boolean = isOledThemeActive(context)) {
        (view as? MaterialCardView)?.let { applyCardTheme(it, context, isOled) }
    }

    /**
     * Applies solid background styling for back navigation cards.
     */
    fun applySolidCardTheme(card: MaterialCardView?, context: Context) {
        card ?: return
        val defaultSurface = MaterialColors.getColor(
            context, com.google.android.material.R.attr.colorSurface, Color.TRANSPARENT,
        )
        card.setCardBackgroundColor(defaultSurface)
        card.strokeWidth = 0
    }

    /**
     * Recursively applies card theme to all child MaterialCardView elements in a container.
     */
    fun applyThemeToAllCards(view: View?, context: Context, isOled: Boolean = isOledThemeActive(context)) {
        when (view) {
            null -> return
            is MaterialCardView -> {
                if (view.id != R.id.card_settings_back && view.id != R.id.card_hotspot_back) {
                    applyCardTheme(view, context, isOled)
                } else {
                    applyThemeToChildren(view, context, isOled)
                }
            }
            is ViewGroup -> applyThemeToChildren(view, context, isOled)
            else -> Unit
        }
    }

    private fun applyThemeToChildren(view: ViewGroup, context: Context, isOled: Boolean) {
        for (i in 0 until view.childCount) {
            applyThemeToAllCards(view.getChildAt(i), context, isOled)
        }
    }

    /**
     * The view background covers the plot as well as the axes.
     */
    fun applyGraphTheme(context: Context, vararg graphs: HistoryGraphView?, isOled: Boolean = isOledThemeActive(context)) {
        val bg = if (isOled) Color.BLACK else Color.TRANSPARENT
        graphs.forEach { graph -> graph?.setBackgroundColor(bg) }
    }
}
