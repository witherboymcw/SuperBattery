package com.witherboymcw.superbattery.screens.dashboard

import android.app.Activity
import android.media.AudioManager
import java.util.Locale
import com.witherboymcw.superbattery.R
import com.witherboymcw.superbattery.awareness.BatteryMath
import com.witherboymcw.superbattery.screens.settings.SettingsHelper
import com.witherboymcw.superbattery.core.MetricColors
import com.witherboymcw.superbattery.ui.MetricGraphBinder
import com.witherboymcw.superbattery.utils.Formatters
import com.witherboymcw.superbattery.utils.RamUnit
import com.witherboymcw.superbattery.utils.TempUnit
import com.witherboymcw.superbattery.utils.VoltageUnit

class DashboardRenderer(private val views: DashboardViews, private val activity: Activity) {

    private var lastState: DashboardUiState? = null
    private var lastLocale: Locale? = null
    private var lastRingerMode = -1

    fun reset() {
        lastState = null
        lastRingerMode = -1
    }

    fun setBatteryCard(titleId: Int, value: String, percent: Int = 0, color: Int = MetricColors.getBatteryStatusColor(percent)) {
        views.cardBatteryTitle?.text = activity.getString(titleId)
        views.cardBatteryValue?.text = value
        views.batteryRing?.setProgressAndColor(percent, color)
    }

    fun updateBatteryRingGeometry() {
        views.batteryRing?.startAngle = 210f
        views.batteryRing?.maxSweep = -240f
    }

    fun updateWifiStatus(isConnected: Boolean) {
        views.ivNetworkWifi?.alpha = if (isConnected) 1.0f else 0.3f
    }

    fun updateBluetoothStatus(isConnected: Boolean) {
        views.ivNetworkBluetooth?.alpha = if (isConnected) 1.0f else 0.3f
    }

    fun updateSimSignalStatus(isReady: Boolean) {
        views.ivNetworkSim1?.alpha = if (isReady) 1.0f else 0.3f
    }

    fun updateRingerModeIcon(mode: Int) {
        if (mode == lastRingerMode) return
        lastRingerMode = mode
        val iconRes = when (mode) {
            AudioManager.RINGER_MODE_SILENT -> R.drawable.ic_ringer_silent
            AudioManager.RINGER_MODE_VIBRATE -> R.drawable.ic_ringer_vibrate
            else -> R.drawable.ic_ringer_sound
        }
        views.btnRingerModeToggle?.setImageResource(iconRes)
        views.btnRingerModeToggle?.alpha = 1.0f
    }

    fun renderDashboardUiState(state: DashboardUiState) {
        val dash = activity.getString(R.string.placeholder_dash)
        val locale = SettingsHelper.getAppLocale(activity)
        val previous = lastState.takeIf { locale == lastLocale }
        lastLocale = locale
        lastState = state

        // 1. Battery Card
        if (previous == null || previous.batteryPercent != state.batteryPercent || previous.batteryTitleRes != state.batteryTitleRes) {
            val batteryValueText = state.batteryPercent?.let { activity.getString(R.string.percent_format, it) } ?: dash
            val batteryColor = MetricColors.getBatteryStatusColor(state.batteryPercent ?: 0)
            setBatteryCard(state.batteryTitleRes, batteryValueText, state.batteryPercent ?: 0, batteryColor)
        }

        // 2. Voltage Section
        if (previous?.voltageTitleRes != state.voltageTitleRes) {
            views.tvVoltageTitle?.setText(state.voltageTitleRes)
        }

        if (previous?.voltageMv != state.voltageMv || previous.voltageUnit != state.voltageUnit) {
            views.tvVoltageCurrent?.text = if (state.voltageMv > 0) {
                SettingsHelper.formatVoltage(state.voltageMv, state.voltageUnit)
            } else dash
        }

        if (previous?.hasPowerInfo != state.hasPowerInfo || previous.isCharging != state.isCharging ||
            previous.powerWatts != state.powerWatts) {
            views.tvVoltagePower?.text = if (state.hasPowerInfo) {
                val signedWatts = if (state.isCharging || state.powerWatts == 0f) state.powerWatts else -state.powerWatts
                val sign = if (state.isCharging && signedWatts > 0f) "+" else ""
                String.format(locale, "%s%.1fW", sign, signedWatts)
            } else dash
        }

        val (minVoltage, maxVoltage, voltageSuffix) = when (state.voltageUnit) {
            VoltageUnit.MV -> Triple(state.minVoltageMv, state.maxVoltageMv, " " + activity.getString(
                R.string.unit_mv))
            VoltageUnit.V -> Triple(state.minVoltageMv / 1000f, state.maxVoltageMv / 1000f, " " + activity.getString(
                R.string.unit_v))
        }
        val voltageDecimalPlaces = if (state.voltageUnit == VoltageUnit.V) 2 else 0

        MetricGraphBinder.updateGraph(
            graph = views.voltageGraph,
            samples = state.voltageSamples,
            minValue = minVoltage,
            maxValue = maxVoltage,
            suffix = voltageSuffix,
            currentTimeMs = state.sampleTime,
            locale = locale,
            decimalPlaces = voltageDecimalPlaces,
            valueTransform = { rawMv -> SettingsHelper.convertVoltage(rawMv, state.voltageUnit) },
            valueColor = { voltage ->
                val rawMv = SettingsHelper.convertToVoltageMv(voltage, state.voltageUnit).toInt()
                val percent = if (state.isUseSuperBattery) {
                    if (rawMv > 0) BatteryMath.calculatePercentage(rawMv) else 0
                } else {
                    BatteryMath.getSystemBatteryPercentage(state.batteryLevel, state.batteryScale)
                }
                MetricColors.getBatteryColor(percent)
            }
        )

        // 3. RAM Section
        if (previous?.ramPercent != state.ramPercent) {
            views.tvRamCurrent?.text = activity.getString(R.string.percent_format, state.ramPercent)
        }

        val ramSuffixStr = activity.getString(if (state.ramUnit == RamUnit.GB) R.string.unit_gb else R.string.unit_mb)
        if (previous?.usedRamMb != state.usedRamMb || previous.ramUnit != state.ramUnit) {
            val ramValConverted = SettingsHelper.convertRam(state.usedRamMb.toFloat(), state.ramUnit)
            views.tvRamUsageDetail?.text = if (state.ramUnit == RamUnit.GB) {
                String.format(locale, "%.1f %s", ramValConverted, ramSuffixStr)
            } else {
                String.format(locale, "%.0f %s", ramValConverted, ramSuffixStr)
            }
        }

        val maxRam = SettingsHelper.convertRam(state.totalRamMb.toFloat(), state.ramUnit).coerceAtLeast(0.1f)
        val ramSuffix = " $ramSuffixStr"
        val ramDecimalPlaces = if (state.ramUnit == RamUnit.GB) 1 else 0

        MetricGraphBinder.updateGraph(
            graph = views.ramGraph,
            samples = state.ramSamples,
            minValue = 0f,
            maxValue = maxRam,
            suffix = ramSuffix,
            currentTimeMs = state.sampleTime,
            locale = locale,
            decimalPlaces = ramDecimalPlaces,
            valueTransform = { rawMb -> SettingsHelper.convertRam(rawMb, state.ramUnit) },
            valueColor = { ramVal ->
                val ramMb = SettingsHelper.convertToRamMb(ramVal, state.ramUnit)
                val ramUsedPercent = if (state.totalRamMb > 0) ramMb * 100f / state.totalRamMb else 0f
                MetricColors.getRamColor(ramUsedPercent)
            }
        )

        // 4. Temperature Section
        if (previous?.temperatureC != state.temperatureC || previous.tempUnit != state.tempUnit) {
            views.tvTemperatureCurrent?.text = SettingsHelper.formatDashboardTemperature(activity, state.temperatureC)
        }

        if (previous?.temperatureStatusRes != state.temperatureStatusRes) {
            views.tvTemperatureStatus?.text = activity.getString(state.temperatureStatusRes)
        }

        val (minTemp, maxTemp, tempSuffix) = when (state.tempUnit) {
            TempUnit.CELSIUS -> Triple(0f, 60f, activity.getString(R.string.unit_celsius))
            TempUnit.FAHRENHEIT -> Triple(32f, 140f, activity.getString(R.string.unit_fahrenheit))
            TempUnit.KELVIN -> Triple(273f, 333f, " " + activity.getString(R.string.unit_kelvin))
        }

        MetricGraphBinder.updateGraph(
            graph = views.tempGraph,
            samples = state.temperatureSamples,
            minValue = minTemp,
            maxValue = maxTemp,
            suffix = tempSuffix,
            currentTimeMs = state.sampleTime,
            locale = locale,
            decimalPlaces = 0,
            valueTransform = { rawC -> SettingsHelper.convertTemperature(rawC, state.tempUnit) },
            valueColor = { tempVal ->
                val celsius = SettingsHelper.convertToCelsius(tempVal, state.tempUnit)
                MetricColors.getTemperatureColor(celsius)
            }
        )

        // 5. Network Speed Section
        if (previous?.isNetworkSupported == state.isNetworkSupported &&
            previous.netTxTotalBytes == state.netTxTotalBytes && previous.netTxSpeedBps == state.netTxSpeedBps &&
            previous.netRxTotalBytes == state.netRxTotalBytes && previous.netRxSpeedBps == state.netRxSpeedBps
        ) return

        if (!state.isNetworkSupported) {
            val unavail = activity.getString(R.string.network_unavailable)
            views.tvNetTxTotal?.text = unavail
            views.tvNetTxSpeed?.text = dash
            views.tvNetRxTotal?.text = unavail
            views.tvNetRxSpeed?.text = dash
        } else {
            views.tvNetTxTotal?.text = Formatters.formatByteSize(state.netTxTotalBytes)
            views.tvNetTxSpeed?.text = activity.getString(R.string.network_rate, Formatters.formatByteSize(state.netTxSpeedBps))
            views.tvNetRxTotal?.text = Formatters.formatByteSize(state.netRxTotalBytes)
            views.tvNetRxSpeed?.text = activity.getString(R.string.network_rate, Formatters.formatByteSize(state.netRxSpeedBps))
        }
    }
}
