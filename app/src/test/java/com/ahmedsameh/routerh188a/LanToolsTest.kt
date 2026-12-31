package com.ahmedsameh.routerh188a

import com.ahmedsameh.routerh188a.data.LanScanner
import com.ahmedsameh.routerh188a.data.MacVendorLookup
import com.ahmedsameh.routerh188a.data.NetworkDiagnostics
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LanToolsTest {

    @Test
    fun macVendorLookup_normalizesAndFindsKnownVendors() {
        assertEquals("Apple", MacVendorLookup.lookup("00:03:93:11:22:33"))
        assertEquals("Apple", MacVendorLookup.lookup("f0-18-98-aa-bb-cc"))
        assertEquals("ZTE", MacVendorLookup.lookup("cc1afa998877"))
        assertEquals("Samsung", MacVendorLookup.lookup("c0:bd:d1:12:34:56"))
        assertEquals("Xiaomi", MacVendorLookup.lookup("34:CE:00:AB:CD:EF"))
    }

    @Test
    fun macVendorLookup_detectsRandomizedAndUnknownAddresses() {
        // 0x02 bit set -> locally administered / randomized
        assertTrue(MacVendorLookup.isRandomizedMac("da:a1:19:00:11:22"))
        assertEquals(MacVendorLookup.RANDOMIZED_LABEL, MacVendorLookup.lookup("da:a1:19:00:11:22"))

        // Valid globally unique but unlisted prefix
        assertFalse(MacVendorLookup.isRandomizedMac("00:99:88:77:66:55"))
        assertNull(MacVendorLookup.lookup("00:99:88:77:66:55"))

        // Malformed
        assertNull(MacVendorLookup.lookup("zz"))
        assertNull(MacVendorLookup.lookup(""))
    }

    @Test
    fun lanScanner_subnetPrefixAcceptsPrivateIpv4Only() {
        assertEquals("192.168.1", LanScanner.subnetPrefixOf("192.168.1.42"))
        assertEquals("10.0.0", LanScanner.subnetPrefixOf("10.0.0.5"))
        assertNull(LanScanner.subnetPrefixOf("8.8.8.8"))
        assertNull(LanScanner.subnetPrefixOf("invalid"))
    }

    @Test
    fun lanScanner_classifiesRiskyPortsCorrectly() {
        val telnet = LanScanner.classifyPort(23, 5L)
        assertTrue(telnet.isRisky)
        assertEquals("Telnet", telnet.service)

        val tr069 = LanScanner.classifyPort(7547, 8L)
        assertTrue(tr069.isRisky)
        assertEquals("TR-069", tr069.service)

        val https = LanScanner.classifyPort(443, 3L)
        assertFalse(https.isRisky)
        assertEquals("HTTPS", https.service)
    }

    @Test
    fun lanScanner_rejectsPublicHostForPortScan() {
        var threw = false
        try {
            runBlocking { LanScanner.scanPorts("1.1.1.1") }
        } catch (_: IllegalArgumentException) {
            threw = true
        }
        assertTrue("Expected public IP port scan to be rejected", threw)
    }

    @Test
    fun networkDiagnostics_computesJitterMinAvgMaxAndLoss() {
        val summary = NetworkDiagnostics.computePingSummary(
            label = "Router",
            host = "192.168.1.1",
            samples = listOf(10L, 20L, null, 30L),
        )
        assertTrue(summary.reachable)
        assertEquals(4, summary.sent)
        assertEquals(3, summary.received)
        assertEquals(25, summary.lossPercent)
        assertEquals(10L, summary.minMs)
        assertEquals(20L, summary.avgMs)
        assertEquals(30L, summary.maxMs)
        // Deltas: |20-10|=10, |30-20|=10 -> avg jitter = 10
        assertEquals(10L, summary.jitterMs)
    }

    @Test
    fun networkDiagnostics_handlesAllLostSamples() {
        val summary = NetworkDiagnostics.computePingSummary(
            label = "Down",
            host = "192.168.1.250",
            samples = listOf(null, null, null, null),
        )
        assertFalse(summary.reachable)
        assertEquals(100, summary.lossPercent)
        assertNull(summary.avgMs)
        assertNull(summary.jitterMs)
    }
}
