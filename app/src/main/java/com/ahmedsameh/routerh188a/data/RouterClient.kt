package com.ahmedsameh.routerh188a.data

/**
 * Boundary between the UI and the router.
 *
 * Implementations:
 * - [MockRouterClient]: stateful in-memory preview for UI testing without a router.
 * - [ZteH188aClient]: real HTTP client for Vodafone ZTE ZXHN H188A (H188A V2.1.1P9N3_VDF).
 *
 * Security rules:
 * - Router credentials must never be committed, logged, or sent to external hosts.
 * - Saved credentials are encrypted on-device via Android Keystore ([SecureCredentialsStore]).
 */
interface RouterClient {
    suspend fun snapshot(): RouterSnapshot

    suspend fun testConnection(): Result<RouterStatus>

    suspend fun updateWifi(update: WifiUpdate): Result<Unit>

    suspend fun updateDns(primary: String, secondary: String): Result<Unit>

    suspend fun setDeviceBlocked(macAddress: String, blocked: Boolean): Result<Unit>

    suspend fun reconnectWan(): Result<Unit>

    suspend fun reboot(): Result<Unit>
}
