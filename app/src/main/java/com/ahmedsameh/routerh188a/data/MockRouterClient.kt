package com.ahmedsameh.routerh188a.data

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Stateful in-memory preview client so the dashboard and controls can be
 * tested without a physical router. Nothing here is a real device, address,
 * or credential, and [reboot] simulates a restart in preview mode.
 */
class MockRouterClient : RouterClient {

    private val mutex = Mutex()

    private var state = RouterSnapshot(
        status = RouterStatus(
            model = "ZTE ZXHN H188A",
            firmware = "H188A V2.1.1P9N3_VDF",
            connectionState = "وضع المعاينة التجريبي (Demo)",
            uptime = "3d 14h 22m",
            serialNumber = "ZTE••••••••001",
            wanIpMasked = "197.•••.•••.42",
            wanIp = "197.102.44.42",
        ),
        wifi = WifiSettings(
            ssid = "Vodafone-Home-Demo",
            band = "2.4 GHz + 5 GHz",
            maxDevices = 32,
            signalPercent = 100,
            speedLimitMbps = null,
            enabled = true,
            channel = "Auto",
            hidden = false,
            ssid5g = "Vodafone-Home-5G-Demo",
            enabled5g = true,
            channel5g = "Auto",
        ),
        devices = listOf(
            ConnectedDevice(
                name = "Android Phone",
                macMasked = "AA:BB:••:••:••:01",
                ipMasked = "192.168.1.12",
                connectionType = "Wi-Fi 5G",
                macAddress = "AA:BB:00:00:00:01",
                ipAddress = "192.168.1.12",
                isBlocked = false,
            ),
            ConnectedDevice(
                name = "Work Laptop",
                macMasked = "AA:BB:••:••:••:02",
                ipMasked = "192.168.1.18",
                connectionType = "Wi-Fi 2.4G",
                macAddress = "AA:BB:00:00:00:02",
                ipAddress = "192.168.1.18",
                isBlocked = false,
            ),
            ConnectedDevice(
                name = "Smart TV",
                macMasked = "AA:BB:••:••:••:03",
                ipMasked = "192.168.1.25",
                connectionType = "LAN 1",
                macAddress = "AA:BB:00:00:00:03",
                ipAddress = "192.168.1.25",
                isBlocked = false,
            ),
        ),
        dsl = DslInfo(
            lineStatus = "Showtime (Up)",
            downstreamMbps = 32.4,
            upstreamMbps = 4.8,
            attenuationDb = 11.2,
            noiseMarginDb = 14.6,
            maxDownstreamMbps = 48.0,
            maxUpstreamMbps = 8.2,
            modulation = "VDSL2 (17a)",
            upstreamAttenuationDb = 8.4,
            upstreamNoiseMarginDb = 15.1,
            crcErrors = 2,
        ),
        primaryDns = "1.1.1.1",
        secondaryDns = "1.0.0.1",
        usageTodayMb = 4280,
        isMockData = true,
        rxMb = 3810,
        txMb = 470,
    )

    override suspend fun snapshot(): RouterSnapshot = mutex.withLock { state }

    override suspend fun testConnection(): Result<RouterStatus> = mutex.withLock {
        Result.success(state.status)
    }

    override suspend fun updateWifi(update: WifiUpdate): Result<Unit> = mutex.withLock {
        val cleanSsid = update.ssid.trim()
        if (cleanSsid.isEmpty()) {
            return@withLock Result.failure(IllegalArgumentException("اسم الشبكة (SSID) لا يمكن أن يكون فارغًا."))
        }
        if (cleanSsid.length > MAX_SSID_LENGTH) {
            return@withLock Result.failure(IllegalArgumentException("اسم الشبكة (SSID) يجب ألا يزيد عن $MAX_SSID_LENGTH حرفًا."))
        }
        if (update.password != null && update.password.isNotEmpty() &&
            update.password.length !in MIN_WIFI_PASSWORD..MAX_WIFI_PASSWORD
        ) {
            return@withLock Result.failure(IllegalArgumentException("كلمة سر الواي فاي يجب أن تكون من 8 إلى 63 حرفًا."))
        }
        if (update.password5g != null && update.password5g.isNotEmpty() &&
            update.password5g.length !in MIN_WIFI_PASSWORD..MAX_WIFI_PASSWORD
        ) {
            return@withLock Result.failure(IllegalArgumentException("كلمة سر شبكة 5G يجب أن تكون من 8 إلى 63 حرفًا."))
        }
        if (update.ssid5g != null && update.ssid5g.trim().length > MAX_SSID_LENGTH) {
            return@withLock Result.failure(IllegalArgumentException("اسم شبكة 5 GHz يجب ألا يزيد عن $MAX_SSID_LENGTH حرفًا."))
        }
        val cleanSsid5g = update.ssid5g?.trim()?.takeIf { it.isNotEmpty() } ?: state.wifi.ssid5g
        state = state.copy(
            wifi = state.wifi.copy(
                ssid = cleanSsid,
                maxDevices = update.maxDevices.coerceIn(1, 64),
                speedLimitMbps = update.speedLimitMbps,
                enabled = update.enabled,
                signalPercent = update.signalPercent.coerceIn(20, 100),
                channel = update.channel,
                hidden = update.hidden,
                ssid5g = cleanSsid5g,
                enabled5g = update.enabled5g,
                channel5g = update.channel5g,
                hidden5g = update.hidden5g,
            ),
        )
        Result.success(Unit)
    }

    override suspend fun updateDns(primary: String, secondary: String): Result<Unit> = mutex.withLock {
        val p = primary.trim()
        val s = secondary.trim()
        if (!NetworkValidators.isValidIpv4(p) || (s.isNotEmpty() && !NetworkValidators.isValidIpv4(s))) {
            return@withLock Result.failure(IllegalArgumentException("عنوان DNS غير صالح. استخدم صيغة IPv4 مثل 1.1.1.1"))
        }
        state = state.copy(
            primaryDns = p,
            secondaryDns = s.ifEmpty { "—" },
        )
        Result.success(Unit)
    }

    override suspend fun setDeviceBlocked(macAddress: String, blocked: Boolean): Result<Unit> = mutex.withLock {
        if (!NetworkValidators.isValidMac(macAddress)) {
            return@withLock Result.failure(IllegalArgumentException("صيغة MAC Address غير صالحة (مثال: AA:BB:CC:DD:EE:FF)."))
        }
        val normalized = NetworkValidators.normalizeMac(macAddress)
        val exists = state.devices.any {
            it.macAddress.equals(normalized, ignoreCase = true) ||
                it.macMasked.equals(macAddress, ignoreCase = true)
        }
        val updatedDevices = if (exists) {
            state.devices.map { dev ->
                if (dev.macAddress.equals(normalized, ignoreCase = true) ||
                    dev.macMasked.equals(macAddress, ignoreCase = true)
                ) {
                    dev.copy(isBlocked = blocked)
                } else {
                    dev
                }
            }
        } else if (blocked) {
            state.devices + ConnectedDevice(
                name = "جهاز محظور (${normalized.takeLast(5)})",
                macMasked = ZteH188aParser.maskMac(normalized),
                ipMasked = "--",
                connectionType = "MAC Filter",
                macAddress = normalized,
                ipAddress = "--",
                isBlocked = true,
                isOnline = false,
            )
        } else {
            state.devices
        }
        state = state.copy(devices = updatedDevices)
        Result.success(Unit)
    }

    override suspend fun reconnectWan(): Result<Unit> = mutex.withLock {
        val nextOctet = ((state.status.wanIp.substringAfterLast('.').toIntOrNull() ?: 42) % 200) + 10
        val newIp = "197.102.44.$nextOctet"
        state = state.copy(
            status = state.status.copy(
                wanIp = newIp,
                wanIpMasked = ZteH188aParser.maskIp(newIp),
            ),
        )
        Result.success(Unit)
    }

    override suspend fun reboot(): Result<Unit> = Result.success(Unit)

    private companion object {
        const val MAX_SSID_LENGTH = 32
        const val MIN_WIFI_PASSWORD = 8
        const val MAX_WIFI_PASSWORD = 63
    }
}
