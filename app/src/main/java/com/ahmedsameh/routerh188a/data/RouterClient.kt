package com.ahmedsameh.routerh188a.data

/**
 * Boundary between the UI and the router.
 *
 * The only implementation for now is [MockRouterClient]. A real client for
 * the Vodafone ZTE ZXHN H188A (firmware H188A V2.1.1P9N3_VDF) will be added
 * behind this same interface once its login/session endpoints are mapped.
 *
 * Security rules for the real client:
 * - Router credentials must never be committed, logged, or sent to chat.
 * - Any saved credential must be encrypted on-device (Android Keystore).
 * - Start with read-only calls; reboot/settings writes come later.
 */
interface RouterClient {
    suspend fun snapshot(): RouterSnapshot

    /** Display-only placeholder action in the scaffold; real reboot comes later. */
    suspend fun reboot(): Result<Unit>
}
