package com.ahmedsameh.routerh188a.data

/**
 * Boundary between the UI and the router.
 *
 * Implementations:
 *  * - [ZteH188aClient]: real HTTP client for Vodafone ZTE ZXHN H188A (H188A V2.1.1P9N3_VDF).
 *
 * Security rules:
 * - Router credentials must never be committed, logged, sent in plaintext, or sent to external hosts.
 * - Saved credentials are encrypted on-device via Android Keystore ([SecureCredentialsStore]).
 * - No write may report success unless the router positively confirms it AND post-write readback verifies it.
 */
interface RouterClient {
    /**
     * False in the 0.8.0-beta1 read-only build. When false, every write
     * method must fail closed with an honest Arabic message instead of
     * touching the router.
     */
    val writesEnabled: Boolean get() = false

    suspend fun snapshot(): RouterSnapshot

    suspend fun testConnection(): Result<RouterStatus>

    suspend fun updateWifi(update: WifiUpdate): Result<Unit>

    suspend fun updateWifiWithReport(update: WifiUpdate): Result<WifiSaveOutcome> =
        updateWifi(update).map { WifiSaveOutcome(message = "تم تحديث إعدادات الواي فاي.") }

    suspend fun updateDns(primary: String, secondary: String): Result<Unit>

    suspend fun setDeviceBlocked(macAddress: String, blocked: Boolean): Result<Unit>

    suspend fun reboot(): Result<Unit>

    suspend fun logout(): Result<Unit> = Result.success(Unit)
}
