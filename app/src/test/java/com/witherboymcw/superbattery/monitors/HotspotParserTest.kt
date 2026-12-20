package com.witherboymcw.superbattery.monitors

import org.junit.Assert.*
import org.junit.Test

class HotspotParserTest {

    @Test
    fun driverReportingOnlyTheAccessPointIsUnusable() {
        val own = "aa:bb:cc:11:22:33"
        assertNull(HotspotParser.driverStations(listOf(own, "Station $own (on wlan1)", "STATIONS_OK")))
        assertNull(HotspotParser.driverStations(listOf(own)))
        assertNotNull(HotspotParser.driverStations(listOf(own, "STATIONS_OK")))
    }

    @Test
    fun onlyCurrentWifiTetheringIdentifiesHotspot() {
        val other = listOf("usb0 - TetheredState", "bt-pan - TetheredState", "log: wlan1 - TetheredState")
        assertNull(HotspotParser.tetheredInterface(other))
        assertEquals("wlan1", HotspotParser.tetheredInterface(other + "  wlan1 - TetheredState - lastError = 0"))
    }

    @Test
    fun stationListOverridesCachedClientsEvenWhenEmpty() {
        val mac = "aa:bb:cc:11:22:33"
        val metadata = listOf("192.168.43.1 0x1 0x2 $mac * wlan1", "1699999999 $mac 192.168.43.1 Phone *")
        val neighbors = listOf("192.168.43.1 lladdr $mac REACHABLE")
        assertTrue(HotspotParser.connectedClients("wlan1", emptyList(), neighbors, metadata).isEmpty())
        assertTrue(HotspotParser.connectedClients("wlan1", null, emptyList(), metadata).isEmpty())
        val stations = listOf("Station ${mac.uppercase()} (on wlan1)", "Station $mac (on wlan1)")
        assertEquals(
            mapOf(mac to ("192.168.43.1" to "Phone")),
            HotspotParser.connectedClients("wlan1", stations, emptyList(), metadata),
        )
    }

    @Test
    fun fallbackRequiresReachableNeighbors() {
        val mac = "aa:bb:cc:11:22:33"
        val prefix = "192.168.43.1 lladdr $mac "
        for (state in listOf("DELAY", "PROBE", "PERMANENT", "STALE", "FAILED")) {
            assertTrue(HotspotParser.connectedClients("wlan1", null, listOf(prefix + state), emptyList()).isEmpty())
        }
        val live = HotspotParser.connectedClients("wlan1", null, listOf(prefix + "REACHABLE"), emptyList())
        assertEquals(setOf(mac), live.keys)
    }

    @Test
    fun testParseHostapdLine() {
        val connectedLine = "<3>AP-STA-CONNECTED A4:C3:F0:11:22:33"
        val parsedConnected = HotspotParser.parseHostapdLine(connectedLine)
        assertNotNull(parsedConnected)
        assertEquals("CONNECTED", parsedConnected!!.first)
        assertEquals("A4:C3:F0:11:22:33", parsedConnected.second)

        val disconnectedLine = "<3>AP-STA-DISCONNECTED A4:C3:F0:11:22:33"
        val parsedDisconnected = HotspotParser.parseHostapdLine(disconnectedLine)
        assertNotNull(parsedDisconnected)
        assertEquals("DISCONNECTED", parsedDisconnected!!.first)
        assertEquals("A4:C3:F0:11:22:33", parsedDisconnected.second)
        
        val invalidLine = "some other text"
        assertNull(HotspotParser.parseHostapdLine(invalidLine))
    }

    @Test
    fun testParseDnsmasqLeaseLine() {
        val leaseLine = "1699999999 A4:C3:F0:11:22:33 192.168.43.101 Galaxy-S23-Ultra *"
        val parsedLease = HotspotParser.parseDnsmasqLeaseLine(leaseLine)
        assertNotNull(parsedLease)
        assertEquals("A4:C3:F0:11:22:33", parsedLease!!.first)
        assertEquals("192.168.43.101", parsedLease.second)
        assertEquals("Galaxy-S23-Ultra", parsedLease.third)
    }

    @Test
    fun testParseIpNeighLine() {
        val neighLine = "192.168.43.101 dev wlan0 lladdr A4:C3:F0:11:22:33 REACHABLE"
        val parsedNeigh = HotspotParser.parseIpNeighLine(neighLine)
        assertNotNull(parsedNeigh)
        assertEquals("A4:C3:F0:11:22:33", parsedNeigh!!.first)
        assertEquals("192.168.43.101", parsedNeigh.second)

        val fourTokenLine = "192.168.228.247 lladdr 8e:23:55:4f:58:4a REACHABLE"
        val parsedFourToken = HotspotParser.parseIpNeighLine(fourTokenLine)
        assertNotNull(parsedFourToken)
        assertEquals("8e:23:55:4f:58:4a", parsedFourToken!!.first)
        assertEquals("192.168.228.247", parsedFourToken.second)

        val staleLine = "192.168.43.102 dev wlan0 lladdr BB:C3:F0:11:22:33 STALE"
        assertNull(HotspotParser.parseIpNeighLine(staleLine))

        val ipv6Line = "fe80::1cef:dbc5:5b1f:4747 dev wlan1 lladdr d2:d5:ed:4b:65:1e REACHABLE"
        assertNull(HotspotParser.parseIpNeighLine(ipv6Line))

        val failedLine = "192.168.43.103 dev wlan0 lladdr CC:C3:F0:11:22:33 FAILED"
        assertNull(HotspotParser.parseIpNeighLine(failedLine))
    }

    @Test
    fun testParseArpLine() {
        val arpLine = "192.168.228.247 0x1 0x2 8e:23:55:4f:58:4a * wlan1"
        val parsed = HotspotParser.parseArpLine(arpLine, "wlan1")
        assertNotNull(parsed)
        assertEquals("8e:23:55:4f:58:4a", parsed!!.first)
        assertEquals("192.168.228.247", parsed.second)

        val invalidFlagsLine = "192.168.228.247 0x1 0x0 8e:23:55:4f:58:4a * wlan1"
        assertNull(HotspotParser.parseArpLine(invalidFlagsLine, "wlan1"))
    }

    @Test
    fun testParseDumpsysTetheringClient() {
        val clientLine = "client: /192.168.228.247 (8e:23:55:4f:58:4a)"
        val parsed = HotspotParser.parseDumpsysTetheringClient(clientLine)
        assertNotNull(parsed)
        assertEquals("8e:23:55:4f:58:4a", parsed!!.first)
        assertEquals("192.168.228.247", parsed.second)

        val complexLine = "{android.net.ip.IpServer@c61e6c1={/192.168.228.247=downstream: 36 (62:1e:0f:26:ad:d3), client: /192.168.228.247 (8e:23:55:4f:58:4a)}}"
        val parsedComplex = HotspotParser.parseDumpsysTetheringClient(complexLine)
        assertNotNull(parsedComplex)
        assertEquals("8e:23:55:4f:58:4a", parsedComplex!!.first)
        assertEquals("192.168.228.247", parsedComplex.second)
    }

    @Test
    fun testParseNetworkStackDhcpLine() {
        val line = "2026-11-28T20:54:15.719557 - [wlan1.DHCP.Repository] Offering new generated lease clientId: 019E5A913F4CFF, hwAddr: 9e:5a:91:3f:4c:ff, netAddr: 192.168.71.19/24, expTime: 809881545,hostname: Redmi-Note-10S"
        val parsed = HotspotParser.parseNetworkStackDhcpLine(line)
        assertNotNull(parsed)
        assertEquals("9e:5a:91:3f:4c:ff", parsed!!.first)
        assertEquals("192.168.71.19", parsed.second)
        assertEquals("Redmi Note 10S", parsed.third)

        val nullHostLine = "hwAddr: 22:b3:8f:de:8a:99, netAddr: 192.168.71.101/24, expTime: 533398783,hostname: null"
        val parsedNullHost = HotspotParser.parseNetworkStackDhcpLine(nullHostLine)
        assertNotNull(parsedNullHost)
        assertEquals("22:b3:8f:de:8a:99", parsedNullHost!!.first)
        assertEquals("192.168.71.101", parsedNullHost.second)
        assertEquals("Unknown Device", parsedNullHost.third)
    }
}
