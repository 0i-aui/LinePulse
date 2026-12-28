package com.ahmedsameh.routerh188a

import com.ahmedsameh.routerh188a.data.MockRouterClient
import com.ahmedsameh.routerh188a.data.WifiUpdate
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MockRouterClientTest {

    @Test
    fun snapshot_isMockAndMatchesTargetFirmware() = runTest {
        val snapshot = MockRouterClient().snapshot()

        assertTrue(snapshot.isMockData)
        assertEquals("ZTE ZXHN H188A", snapshot.status.model)
        assertEquals("H188A V2.1.1P9N3_VDF", snapshot.status.firmware)
        assertTrue(snapshot.devices.all { it.ipMasked.contains("•••") })
    }

    @Test
    fun updateWifi_updatesSsidMaxDevicesAndSpeedLimit() = runTest {
        val client = MockRouterClient()
        val result = client.updateWifi(
            WifiUpdate(
                ssid = "MyHomeNet",
                password = "newpassword123",
                maxDevices = 16,
                speedLimitMbps = 10,
                enabled = false,
            ),
        )
        assertTrue(result.isSuccess)
        val updated = client.snapshot()
        assertEquals("MyHomeNet", updated.wifi.ssid)
        assertEquals(16, updated.wifi.maxDevices)
        assertEquals(10, updated.wifi.speedLimitMbps)
        assertFalse(updated.wifi.enabled)
    }

    @Test
    fun updateWifi_rejectsShortPasswordAndBlankSsid() = runTest {
        val client = MockRouterClient()
        assertTrue(
            client.updateWifi(WifiUpdate("", null, 10, null, true)).isFailure,
        )
        assertTrue(
            client.updateWifi(WifiUpdate("ValidSSID", "short", 10, null, true)).isFailure,
        )
    }

    @Test
    fun updateDns_validatesIpv4AndUpdatesSnapshot() = runTest {
        val client = MockRouterClient()
        assertTrue(client.updateDns("not-an-ip", "").isFailure)
        assertTrue(client.updateDns("9.9.9.9", "149.112.112.112").isSuccess)

        val updated = client.snapshot()
        assertEquals("9.9.9.9", updated.primaryDns)
        assertEquals("149.112.112.112", updated.secondaryDns)
    }

    @Test
    fun setDeviceBlocked_togglesDeviceState() = runTest {
        val client = MockRouterClient()
        val firstMac = client.snapshot().devices.first().macAddress
        assertTrue(client.setDeviceBlocked(firstMac, true).isSuccess)
        assertTrue(client.snapshot().devices.first().isBlocked)
        assertTrue(client.setDeviceBlocked(firstMac, false).isSuccess)
        assertFalse(client.snapshot().devices.first().isBlocked)
    }

    @Test
    fun updateWifi_updates5gChannelPowerAndHidden() = runTest {
        val client = MockRouterClient()
        val res = client.updateWifi(
            WifiUpdate(
                ssid = "Home24",
                password = null,
                maxDevices = 20,
                speedLimitMbps = null,
                enabled = true,
                signalPercent = 60,
                channel = "11",
                hidden = true,
                ssid5g = "Home5G",
                password5g = "secret5g123",
                enabled5g = false,
                hidden5g = true,
            ),
        )
        assertTrue(res.isSuccess)
        val wifi = client.snapshot().wifi
        assertEquals("Home24", wifi.ssid)
        assertEquals(60, wifi.signalPercent)
        assertEquals("11", wifi.channel)
        assertTrue(wifi.hidden)
        assertEquals("Home5G", wifi.ssid5g)
        assertFalse(wifi.enabled5g)
        assertTrue(wifi.hidden5g)
    }

    @Test
    fun reconnectWan_rotatesWanIpAndMaintainsMask() = runTest {
        val client = MockRouterClient()
        val beforeIp = client.snapshot().status.wanIp
        assertTrue(client.reconnectWan().isSuccess)
        val after = client.snapshot().status
        assertTrue(after.wanIp != beforeIp)
        assertTrue(after.wanIpMasked.contains("•••"))
    }

    @Test
    fun setDeviceBlocked_supportsManualMacAndRejectsInvalidMac() = runTest {
        val client = MockRouterClient()
        assertTrue(client.setDeviceBlocked("not-a-mac", true).isFailure)
        assertTrue(client.setDeviceBlocked("12:34:56:78:9a:bc", true).isSuccess)
        val blocked = client.snapshot().devices.firstOrNull { it.macAddress == "12:34:56:78:9A:BC" }
        assertTrue(blocked != null && blocked.isBlocked)
    }

    @Test
    fun updateWifi_rejectsOversized5gSsid() = runTest {
        val client = MockRouterClient()
        val result = client.updateWifi(
            WifiUpdate(
                ssid = "Home24",
                password = null,
                maxDevices = 16,
                speedLimitMbps = null,
                enabled = true,
                ssid5g = "x".repeat(33),
                enabled5g = true,
            ),
        )
        assertTrue(result.isFailure)
    }
}
