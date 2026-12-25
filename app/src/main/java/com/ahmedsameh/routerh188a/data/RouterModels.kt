package com.ahmedsameh.routerh188a.data

/**
 * Plain models describing what the dashboard shows.
 *
 * These are intentionally independent of any router protocol so the real
 * H188A client (added once the endpoint map is ready) only has to map
 * router responses into these types.
 */
data class RouterStatus(
    val model: String,
    val firmware: String,
    /** Human-readable connection state, e.g. mock preview vs. live router. */
    val connectionState: String,
    val uptime: String,
)

data class WifiSettings(
    val ssid: String,
    val band: String,
    val maxDevices: Int,
    val signalPercent: Int,
    val speedLimitMbps: Int?,
)

data class ConnectedDevice(
    val name: String,
    val macMasked: String,
    val ipMasked: String,
    val connectionType: String,
)

data class DslInfo(
    val lineStatus: String,
    val downstreamMbps: Double,
    val upstreamMbps: Double,
    val attenuationDb: Double,
    val noiseMarginDb: Double,
)

data class RouterSnapshot(
    val status: RouterStatus,
    val wifi: WifiSettings,
    val devices: List<ConnectedDevice>,
    val dsl: DslInfo,
    val primaryDns: String,
    val secondaryDns: String,
    val usageTodayMb: Int,
    /** True while data comes from [MockRouterClient] instead of a real router. */
    val isMockData: Boolean,
)
