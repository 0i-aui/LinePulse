package com.ahmedsameh.routerh188a.data

/**
 * Plain models describing what the dashboard and control tabs show.
 *
 * These are intentionally independent of any router protocol so [ZteH188aClient]
 * maps captured router responses into stable domain types.
 */
enum class ThemeMode(val label: String) {
    SYSTEM("تلقائي"),
    LIGHT("فاتح"),
    DARK("داكن"),
}

data class RouterStatus(
    val model: String,
    val firmware: String,
    /** Raw line/connection state as reported by the router. */
    val connectionState: String,
    val uptime: String,
    val serialNumber: String = "--",
    val wanIpMasked: String = "--",
    val wanIp: String = wanIpMasked,
)

data class WifiSettings(
    val ssid: String,
    val band: String,
    val enabled: Boolean = true,
    val channel: String = "--",
    val security: String? = null,
    val ssid5g: String? = null,
    val enabled5g: Boolean = false,
    val channel5g: String? = null,
    val security5g: String? = null,
    val viewName24g: String? = null,
    val viewName5g: String? = null,
)

data class WifiUpdate(
    val ssid: String,
    val password: String?,
    val enabled: Boolean,
    val ssid5g: String? = null,
    val password5g: String? = null,
    val enabled5g: Boolean = false,
)

data class WifiSaveOutcome(
    val message: String,
    val applied24g: Boolean = true,
    val verified24g: Boolean = true,
    val applied5g: Boolean? = null,
    val verified5g: Boolean? = null,
    val isPartial: Boolean = false,
)

data class ConnectedDevice(
    val name: String,
    val macMasked: String,
    val ipMasked: String,
    val connectionType: String,
    val macAddress: String = macMasked,
    val ipAddress: String = ipMasked,
    val isBlocked: Boolean = false,
    val isOnline: Boolean = true,
)

data class DslInfo(
    val lineStatus: String,
    val downstreamMbps: Double,
    val upstreamMbps: Double,
    val attenuationDb: Double,
    val noiseMarginDb: Double,
    val maxDownstreamMbps: Double = 0.0,
    val maxUpstreamMbps: Double = 0.0,
    val modulation: String = "--",
    val upstreamAttenuationDb: Double = 0.0,
    val upstreamNoiseMarginDb: Double = 0.0,
    val crcErrors: Int = 0,
    val hasDownstreamRate: Boolean = true,
    val hasUpstreamRate: Boolean = true,
    val hasMaxDownstreamRate: Boolean = true,
    val hasMaxUpstreamRate: Boolean = true,
    val hasAttenuation: Boolean = true,
    val hasUpstreamAttenuation: Boolean = true,
    val hasNoiseMargin: Boolean = true,
    val hasUpstreamNoiseMargin: Boolean = true,
    val hasCrcErrors: Boolean = true,
    val scalingNote: String? = null,
    val noiseMarginIsRaw: Boolean = false,
    val upstreamNoiseMarginIsRaw: Boolean = false,
    val attenuationIsRaw: Boolean = false,
    val upstreamAttenuationIsRaw: Boolean = false,
)


data class DnsPreset(
    val id: String,
    val name: String,
    val primary: String,
    val secondary: String,
    val description: String,
)

object DnsPresets {
    val all: List<DnsPreset> = listOf(
        DnsPreset(
            id = "cloudflare",
            name = "Cloudflare",
            primary = "1.1.1.1",
            secondary = "1.0.0.1",
            description = "سريع جدًا وخصوصية عالية",
        ),
        DnsPreset(
            id = "google",
            name = "Google DNS",
            primary = "8.8.8.8",
            secondary = "8.8.4.4",
            description = "ثابت وموثوق للألعاب والتصفح",
        ),
        DnsPreset(
            id = "cloudflare_family",
            name = "Cloudflare Family",
            primary = "1.1.1.3",
            secondary = "1.0.0.3",
            description = "حجب المواقع الضارة والإباحية",
        ),
        DnsPreset(
            id = "opendns_family",
            name = "OpenDNS FamilyShield",
            primary = "208.67.222.123",
            secondary = "208.67.220.123",
            description = "حماية العائلة وحجب المحتوى غير اللائق",
        ),
        DnsPreset(
            id = "adguard",
            name = "AdGuard DNS",
            primary = "94.140.14.14",
            secondary = "94.140.15.15",
            description = "تقليل الإعلانات والتتبع",
        ),
        DnsPreset(
            id = "quad9",
            name = "Quad9 Security",
            primary = "9.9.9.9",
            secondary = "149.112.112.112",
            description = "حماية من التصيد والبرمجيات الخبيثة",
        ),
    )
}

enum class SectionState {
    LOADED,
    UNKNOWN,
    FAILED,
    UNSUPPORTED,
}

data class FirewallInfo(
    val level: String,
    val antiAttackEnabled: Boolean?,
)

data class WifiAclPolicy(
    val instId: String,
    val alias: String,
    val policy: String,
)

data class WifiAclRule(
    val instId: String,
    val name: String,
    val macAddress: String,
    val iface: String,
    val macMasked: String,
)

data class RouterSnapshot(
    val status: RouterStatus,
    val wifi: WifiSettings,
    val devices: List<ConnectedDevice>,
    val dsl: DslInfo,
    val primaryDns: String,
    val secondaryDns: String,
    val dnsSource: String? = null,
    val firewall: FirewallInfo? = null,
    val wifiAclPolicies: List<WifiAclPolicy> = emptyList(),
    val wifiAclRules: List<WifiAclRule> = emptyList(),
    /** Non-empty when one or more router endpoints failed during partial fetch. */
    val sectionErrors: Map<String, String> = emptyMap(),
    /** Explicit per-section read outcome so failed/unattempted sections never look like real data. */
    val sectionStates: Map<String, SectionState> = emptyMap(),
) {
    fun sectionState(key: String): SectionState =
        sectionStates[key] ?: when {
            sectionErrors.containsKey(key) -> SectionState.FAILED
            sectionStates.isEmpty() -> SectionState.LOADED
            else -> SectionState.UNKNOWN
        }

    companion object {
        const val ABSENT_VALUE = "--"
    }
}

data class RouterConnectionSettings(
    val gatewayIp: String = DEFAULT_GATEWAY_IP,
    val username: String = DEFAULT_USERNAME,
    val hasSavedPassword: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val onboardingCompleted: Boolean = false,
    val requireLockForSensitiveActions: Boolean = false,
    val enableScreenProtection: Boolean = false,
) {
    companion object {
        const val DEFAULT_GATEWAY_IP = "192.168.1.1"
        const val DEFAULT_USERNAME = "vodafone"


        fun isPrivateGatewayIp(ip: String): Boolean =
            NetworkValidators.isPrivateLanIpv4(ip)
    }
}

object NetworkValidators {
    private val macRegex = Regex("^([0-9A-Fa-f]{2}[:-]){5}[0-9A-Fa-f]{2}$")

    /** IEEE 802.11 SSIDs are at most 32 UTF-8 bytes and cannot be blank. */
    fun isValidSsid(ssid: String): Boolean {
        val value = ssid.trim()
        return value.isNotEmpty() && value.toByteArray(Charsets.UTF_8).size <= 32
    }

    /** WPA2/WPA3 passphrases accepted by the router web UI. */
    fun isValidWifiPassword(password: String): Boolean =
        password.length in 8..63

    fun isValidIpv4(ip: String): Boolean {
        val parts = ip.trim().split(".")
        if (parts.size != 4) return false
        return parts.all { part ->
            val num = part.toIntOrNull() ?: return@all false
            num in 0..255 && part == num.toString()
        }
    }

    /** Returns true only for RFC 1918 private LAN IPv4 addresses (excluding loopback/link-local). */
    fun isPrivateLanIpv4(ip: String): Boolean {
        if (!isValidIpv4(ip)) return false
        val octets = ip.trim().split(".").map { it.toInt() }
        val a = octets[0]
        val b = octets[1]
        return (a == 10) ||
            (a == 172 && b in 16..31) ||
            (a == 192 && b == 168)
    }

    fun isValidMac(mac: String): Boolean = macRegex.matches(mac.trim())

    fun normalizeMac(mac: String): String =
        mac.trim().replace('-', ':').uppercase(java.util.Locale.US)
}
