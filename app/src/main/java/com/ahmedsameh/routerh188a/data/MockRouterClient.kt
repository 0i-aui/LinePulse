package com.ahmedsameh.routerh188a.data

/**
 * Temporary fake data so the dashboard can be built and reviewed before
 * the real router protocol is known. Nothing here is a real device, user,
 * address, or credential, and [reboot] is a no-op in this preview.
 */
class MockRouterClient : RouterClient {

    override suspend fun snapshot(): RouterSnapshot = RouterSnapshot(
        status = RouterStatus(
            model = "ZTE ZXHN H188A",
            firmware = "H188A V2.1.1P9N3_VDF",
            connectionState = "Mock preview — not connected to a router",
            uptime = "--",
        ),
        wifi = WifiSettings(
            ssid = "Example-WiFi (mock)",
            band = "2.4 GHz + 5 GHz (mock)",
            maxDevices = 32,
            signalPercent = 82,
            speedLimitMbps = null,
        ),
        devices = listOf(
            ConnectedDevice("Mock phone", "AA:BB:••:••:••:01", "192.168.1.••", "Wi-Fi"),
            ConnectedDevice("Mock laptop", "AA:BB:••:••:••:02", "192.168.1.••", "Wi-Fi"),
        ),
        dsl = DslInfo(
            lineStatus = "Mock",
            downstreamMbps = 0.0,
            upstreamMbps = 0.0,
            attenuationDb = 0.0,
            noiseMarginDb = 0.0,
        ),
        primaryDns = "— (mock)",
        secondaryDns = "— (mock)",
        usageTodayMb = 0,
        isMockData = true,
    )

    override suspend fun reboot(): Result<Unit> = Result.success(Unit)
}
