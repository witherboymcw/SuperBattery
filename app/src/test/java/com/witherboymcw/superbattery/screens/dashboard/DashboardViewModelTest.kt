package com.witherboymcw.superbattery.screens.dashboard

import com.witherboymcw.superbattery.monitors.BatteryInfo
import com.witherboymcw.superbattery.monitors.NetworkSpeed
import com.witherboymcw.superbattery.R
import com.witherboymcw.superbattery.utils.RamUnit
import com.witherboymcw.superbattery.utils.TempUnit
import com.witherboymcw.superbattery.utils.VoltageUnit
import com.witherboymcw.superbattery.awareness.BatteryPowerInfo
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DashboardViewModelTest {

    private lateinit var viewModel: DashboardViewModel

    @Before
    fun setUp() {
        viewModel = DashboardViewModel()
    }

    @Test
    fun testBuildUiStateWithoutContext_normalBattery() {
        val batteryInfo = BatteryInfo(
            voltageMv = 3800,
            temperatureC = 35.0f,
            level = 80,
            scale = 100,
            status = 2,
            isCharging = true
        )
        val powerInfo = BatteryPowerInfo(isCharging = true, powerWatts = 15.0f, currentMilliAmperes = 3000f, voltageVolts = 5.0f)
        val networkSpeed = NetworkSpeed(isSupported = true, totalTxBytes = 1024L, txRate = 100L, totalRxBytes = 2048L, rxRate = 200L)

        val state = viewModel.buildUiState(
            batteryInfo = batteryInfo,
            powerInfo = powerInfo,
            networkSpeed = networkSpeed,
            totalMemBytes = 8_000_000_000L,
            availMemBytes = 4_000_000_000L,
            voltageUnit = VoltageUnit.MV,
            ramUnit = RamUnit.GB,
            tempUnit = TempUnit.CELSIUS,
            isUseSuperBattery = false,
            sampleTime = 1000L
        )

        assertEquals(80, state.batteryPercent)
        assertEquals(3800, state.voltageMv)
        assertTrue(state.hasPowerInfo)
        assertEquals(15.0f, state.powerWatts, 0.001f)
        assertTrue(state.isCharging)
        assertEquals(R.string.charging_true, state.voltageTitleRes)
        assertEquals(R.string.temp_status_nominal, state.temperatureStatusRes)
        assertEquals(35.0f, state.temperatureC, 0.001f)
    }

    @Test
    fun pendingBatteryKeepsRamUpdatingAndLeavesBothGraphsReadyForFirstReading() {
        fun sample(info: BatteryInfo, time: Long) = viewModel.buildUiState(
            batteryInfo = info,
            powerInfo = null,
            networkSpeed = NetworkSpeed(isSupported = false),
            totalMemBytes = 8_000_000_000L,
            availMemBytes = 4_000_000_000L,
            voltageUnit = VoltageUnit.MV,
            ramUnit = RamUnit.GB,
            tempUnit = TempUnit.CELSIUS,
            isUseSuperBattery = true,
            sampleTime = time,
        )

        val pending = BatteryInfo(temperatureC = Float.NaN)
        val state = sample(pending, 1000L)
        assertNull(state.batteryPercent)
        assertEquals(R.string.placeholder_dash, state.temperatureStatusRes)
        assertTrue(state.voltageSamples.isEmpty())
        assertTrue(state.temperatureSamples.isEmpty())
        assertEquals(1, state.ramSamples.size)

        sample(BatteryInfo(voltageMv = 3936, temperatureC = 29.6f, level = 48), 1347L)
        assertEquals(3936f, viewModel.voltageHistory.single().value, 0f)
        assertEquals(29.6f, viewModel.temperatureHistory.single().value, 0f)
        sample(pending, 9000L)
        assertEquals(1, viewModel.voltageHistory.size)
        assertEquals(1, viewModel.temperatureHistory.size)
        sample(pending, 80_000L)
        assertTrue(viewModel.voltageHistory.isEmpty())
        assertTrue(viewModel.temperatureHistory.isEmpty())
    }

    @Test
    fun voltageTitleUsesPlugStatusAndSignedPower() {
        fun title(plugged: Boolean, watts: Float?) = viewModel.buildUiState(
            batteryInfo = BatteryInfo(voltageMv = 4000, isPluggedIn = plugged),
            powerInfo = watts?.let {
                BatteryPowerInfo(it > 0f, abs(it), abs(it) * 250f, 4f)
            },
            networkSpeed = NetworkSpeed(isSupported = false),
            totalMemBytes = 1000L,
            availMemBytes = 500L,
            voltageUnit = VoltageUnit.MV,
            ramUnit = RamUnit.GB,
            tempUnit = TempUnit.CELSIUS,
            isUseSuperBattery = true,
            sampleTime = 1000L
        ).voltageTitleRes

        assertEquals(R.string.charging_true, title(plugged = true, watts = 2f))
        assertEquals(R.string.not_charging, title(plugged = true, watts = 0f))
        assertEquals(R.string.not_charging, title(plugged = true, watts = -2f))
        assertEquals(R.string.voltage_title, title(plugged = false, watts = -2f))
        assertEquals(R.string.voltage_title, title(plugged = false, watts = 0f))
        assertEquals(R.string.voltage_title, title(plugged = true, watts = null))
    }

    @Test
    fun testHighTemperatureAlert() {
        val batteryInfo = BatteryInfo(
            voltageMv = 3900,
            temperatureC = 46.0f,
            level = 50,
            scale = 100
        )
        val state = viewModel.buildUiState(
            batteryInfo = batteryInfo,
            powerInfo = null,
            networkSpeed = NetworkSpeed(isSupported = false),
            totalMemBytes = 4_000_000_000L,
            availMemBytes = 2_000_000_000L,
            voltageUnit = VoltageUnit.V,
            ramUnit = RamUnit.MB,
            tempUnit = TempUnit.CELSIUS,
            isUseSuperBattery = true,
            sampleTime = 1000L
        )

        assertEquals(R.string.temp_status_critical, state.temperatureStatusRes)
    }

    @Test
    fun testVoltageShiftState() {
        val now = 1_000L

        // Default range
        assertEquals(Pair(3300f, 4300f), viewModel.getVoltageBoundsMv())
        assertFalse(viewModel.isVoltageShiftedHigh)

        // Add high voltage > 4250mV triggers shift high
        viewModel.addVoltageSample(4280f, now)
        assertTrue(viewModel.isVoltageShiftedHigh)
        assertEquals(Pair(3550f, 4550f), viewModel.getVoltageBoundsMv())

        // The offscreen high sample is still retained but no longer sets the axis range.
        viewModel.addVoltageSample(3800f, now + 70_000L)
        assertEquals(2, viewModel.voltageHistory.size)
        assertFalse(viewModel.isVoltageShiftedHigh)
        assertEquals(Pair(3300f, 4300f), viewModel.getVoltageBoundsMv())
    }
}
