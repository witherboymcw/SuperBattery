package com.witherboymcw.superbattery.source

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.BatteryManager
import com.witherboymcw.superbattery.core.BatteryMonitor
import com.witherboymcw.superbattery.monitors.SysfsBatteryData
import com.witherboymcw.superbattery.settings.AppPreferences
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BatteryMonitorTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun dashboardIgnoresFrozenBroadcastUntilHardwareIsReadyAndAfterSleep() = runBlocking {
        val context = mock<Context>()
        val prefs = mock<SharedPreferences>()
        whenever(context.getSharedPreferences(any(), any())).thenReturn(prefs)
        whenever(prefs.getBoolean(AppPreferences.KEY_ROOT_OVERRIDE_SYSTEM_BATTERY, false)).thenReturn(true)
        val intent = mock<Intent>()
        whenever(intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0)).thenReturn(4057)
        whenever(intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0)).thenReturn(331)
        var reads = 0
        val monitor = BatteryMonitor(readSysfsBattery = {
            reads++
            SysfsBatteryData(3936, 29.6f, "Charging", BatteryManager.BATTERY_STATUS_CHARGING, true, 48)
        })

        val pending = monitor.getDashboardBatteryInfo(context, intent)
        assertEquals(0, pending.voltageMv)
        assertTrue(pending.temperatureC.isNaN())
        monitor.refreshBatteryInfo(context, intent)
        repeat(3) {
            val live = monitor.getDashboardBatteryInfo(context, intent)
            assertEquals(3936, live.voltageMv)
            assertEquals(29.6f, live.temperatureC, 0.001f)
        }
        // JVM Android stubs timestamp the previous snapshot at elapsed time zero.
        val resumed = monitor.getDashboardBatteryInfo(context, intent, sessionStartMs = 7_000L)
        assertEquals(0, resumed.voltageMv)
        assertTrue(resumed.temperatureC.isNaN())
        assertEquals(1, reads)
    }

    @Test
    fun tracksChangingVoltageWithOverrideOffAndPreservesSystemLevel() = runBlocking {
        val context = mock<Context>()
        val prefs = mock<SharedPreferences>()
        whenever(context.getSharedPreferences(any(), any())).thenReturn(prefs)
        whenever(prefs.getBoolean(AppPreferences.KEY_ROOT_OVERRIDE_SYSTEM_BATTERY, false)).thenReturn(false)
        val intent = mock<Intent>()
        whenever(intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0)).thenReturn(3900)
        whenever(intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)).thenReturn(42)
        whenever(intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)).thenReturn(100)
        val file = folder.newFile("voltage_now")
        file.writeText("4012000\n")
        val monitor = BatteryMonitor(file)
        val first = monitor.refreshBatteryInfo(context, intent, bypassThrottle = true)
        assertEquals(4012, first.voltageMv)
        assertEquals(42, first.level)
        file.writeText("3987\n")
        assertEquals(3987, monitor.refreshBatteryInfo(context, intent, bypassThrottle = true).voltageMv)
    }

    @Test
    fun dashboardDetectsRootAndTracksVoltageWithoutOverridingSystemPercentage() = runBlocking {
        val context = mock<Context>()
        val prefs = mock<SharedPreferences>()
        whenever(context.getSharedPreferences(any(), any())).thenReturn(prefs)
        val intent = mock<Intent>()
        whenever(intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)).thenReturn(58)
        whenever(intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)).thenReturn(100)
        whenever(intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0)).thenReturn(4084)
        val readings = ArrayDeque(listOf("4058000", "4082000", "invalid"))
        var probes = 0
        val monitor =
            BatteryMonitor(folder.root.resolve("unreadable"), checkRoot = { probes++; true }) {
                readings.removeFirst()
            }
        val first = monitor.getDashboardBatteryInfo(context, intent)
        assertEquals(4058, first.voltageMv)
        assertEquals(58, first.level)
        assertEquals(4082, monitor.getDashboardBatteryInfo(context, intent).voltageMv)
        // An invalid response falls back and backs off instead of requesting root each tick.
        repeat(2) { assertEquals(4084, monitor.getDashboardBatteryInfo(context, intent).voltageMv) }
        assertEquals(1, probes)
    }

    @Test
    fun deniedRootFollowsAndroidReportsWithoutRepeatedPrompts() = runBlocking {
        val context = mock<Context>()
        val prefs = mock<SharedPreferences>()
        whenever(context.getSharedPreferences(any(), any())).thenReturn(prefs)
        val intent = mock<Intent>()
        var probes = 0
        val monitor =
            BatteryMonitor(folder.root.resolve("missing"), checkRoot = { probes++; false }) {
                error("Root voltage read after denial")
            }
        for (mv in listOf(4084, 4058, 4082)) {
            whenever(intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0)).thenReturn(mv)
            assertEquals(mv, monitor.getDashboardBatteryInfo(context, intent).voltageMv)
        }
        assertEquals(1, probes)
        val file = folder.newFile("voltage_now")
        file.writeText("4012000")
        val direct = BatteryMonitor(file, checkRoot = { error("Unnecessary root probe") })
        assertEquals(4012, direct.getDashboardBatteryInfo(context, intent).voltageMv)
    }

    @Test
    fun fallsBackToSystemVoltageWhenHardwareIsUnavailable() {
        val file = folder.root.resolve("voltage_now")
        assertEquals(3900, BatteryMonitor.readVoltageMv(file, 3900))
        for (value in listOf("", "unknown", "-1", "0", "99999999")) {
            file.writeText(value)
            assertEquals(3900, BatteryMonitor.readVoltageMv(file, 3900))
        }
    }
}
