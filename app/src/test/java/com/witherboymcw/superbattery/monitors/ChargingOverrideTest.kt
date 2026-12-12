package com.witherboymcw.superbattery.monitors

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChargingOverrideTest {
    @Test
    fun usbTransitionsAreIndependentOfPercentageAndDoNotRepeat() {
        val plugged = PowerInput.parse("usb/online=0\npc_port/online=1\nbattery/status=Charging")!!
        val unplugged = PowerInput.parse("usb/online=0\npc_port/online=0\nbattery/status=Discharging")!!
        assertEquals(PowerInput.USB, plugged)
        assertEquals(PowerInput.NONE, unplugged)
        assertEquals(listOf("dumpsys battery unplug", "dumpsys battery set -f status 3"),
            unplugged.commandsAfter(plugged))
        assertTrue(unplugged.commandsAfter(unplugged).isEmpty())
        assertEquals(listOf("dumpsys battery set usb 1", "dumpsys battery set -f status 2"),
            plugged.commandsAfter(unplugged))
        assertTrue(plugged.commandsAfter(plugged).isEmpty())
    }

    @Test
    fun hardwareReadFailureDoesNotFakeAnUnplug() {
        assertNull(PowerInput.parse(""))
        assertNull(PowerInput.parse("battery/status=Unknown"))
        assertEquals(PowerInput.USB, PowerInput.parse("battery/status=Full"))
        assertEquals(PowerInput.NONE, PowerInput.parse("battery/status=Not charging"))
        assertEquals(PowerInput.USB, PowerInput.parse("usb/present=1\nbattery/status=Not charging"))
    }

    @Test
    fun firstSyncAndSourceHandoverSetBothPlugAndStatus() {
        val ac = PowerInput.parse("ac/online=1\nusb/online=1")!!
        val wireless = PowerInput.parse("wireless/online=1\nusb/online=0")!!
        assertEquals(listOf("dumpsys battery set ac 1", "dumpsys battery set -f status 2"),
            ac.commandsAfter(null))
        assertEquals(listOf("dumpsys battery set wireless 1", "dumpsys battery set ac 0",
            "dumpsys battery set -f status 2"), wireless.commandsAfter(ac))
    }
}
