package com.ahmedsameh.routerh188a.data

/**
 * Plain models describing what the dashboard and control tabs show.
 *
 * These are intentionally independent of any router protocol so [ZteH188aClient]
 * and [MockRouterClient] map into the exact same domain types.
 */
enum class ThemeMode(val label: String) {
    SYSTEM("تلقائي"),
    LIGHT("فاتح"),
    DARK("داكن"),
}

data class RouterStatus(
    val model: String,
    val firmware: String,
    /** Human-readable connection state, e.g. mock preview vs. live router. */
    val connectionState: String,
    val uptime: String,
    val serialNumber: String = "--",
    val wanIpMasked: String = "--",
    val wanIp: String = wanIpMasked,
)

data class WifiSettings(
    val ssid: String,
    val band: String,
    val maxDevices: Int,
    val signalPercent: Int,
    val speedLimitMbps: Int?,
    val enabled: Boolean = true,
    val channel: String = "Auto",
    val hidden: Boolean = false,
    val ssid5g: String? = null,
    val enabled5g: Boolean = false,
    val channel5g: String = "Auto",
    val hidden5g: Boolean = false,
    val viewName24g: String? = null,
    val viewName5g: String? = null,
)

data class WifiUpdate(
    val ssid: String,
    val password: String?,
    val maxDevices: Int,
    val speedLimitMbps: Int?,
    val enabled: Boolean,
    val signalPercent: Int = 100,
    val channel: String = "Auto",
    val hidden: Boolean = false,
    val ssid5g: String? = null,
    val password5g: String? = null,
    val enabled5g: Boolean = false,
    val channel5g: String = "Auto",
    val hidden5g: Boolean = false,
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
    val modulation: String = "VDSL2",
    val upstreamAttenuationDb: Double = 0.0,
    val upstreamNoiseMarginDb: Double = 0.0,
    val crcErrors: Int = 0,
) {
    fun evaluateHealth(): DslHealthReport {
        val notes = mutableListOf<String>()
        var score = 100

        val snrStatus = when {
            noiseMarginDb <= 0.0 -> {
                score -= 20
                "غير متاح"
            }
            noiseMarginDb >= 12.0 -> "ممتاز"
            noiseMarginDb >= 8.0 -> {
                score -= 10
                "جيد"
            }
            noiseMarginDb >= 6.0 -> {
                score -= 25
                notes.add("هامش الضوضاء (SNR) على الحافة (${noiseMarginDb} dB) — قد يحدث تقطيع بسيط عند الذروة.")
                "مقبول"
            }
            else -> {
                score -= 45
                notes.add("هامش الضوضاء منخفض جدًا (${noiseMarginDb} dB) — راجع سلك التليفون والسبليتر.")
                "ضعيف"
            }
        }

        val attStatus = when {
            attenuationDb <= 0.0 -> "غير متاح"
            attenuationDb <= 15.0 -> "ممتاز (قريب من الكابينة)"
            attenuationDb <= 25.0 -> {
                score -= 10
                "جيد"
            }
            attenuationDb <= 35.0 -> {
                score -= 20
                notes.add("التوهين متوسط إلى مرتفع (${attenuationDb} dB) بسبب المسافة عن الكابينة.")
                "متوسط"
            }
            else -> {
                score -= 35
                notes.add("التوهين مرتفع (${attenuationDb} dB) — تأكد من سلامة اللحامات والسلك الأرضي.")
                "مرتفع"
            }
        }

        if (crcErrors >= 100) {
            score -= 20
            notes.add("أخطاء CRC مرتفعة ($crcErrors) — يشير لتشويش على الخط أو وصلة رديئة.")
        } else if (crcErrors > 0) {
            score -= 5
        }

        if (maxDownstreamMbps > 0.0 && downstreamMbps > 0.0) {
            val headroom = maxDownstreamMbps - downstreamMbps
            if (headroom >= 15.0 && noiseMarginDb >= 10.0) {
                notes.add("الخط يتحمل سرعة أعلى (الحد الأقصى النظري ${maxDownstreamMbps} Mbps).")
            } else if (downstreamMbps >= maxDownstreamMbps * 0.95) {
                notes.add("الخط يعمل قرب أقصى قدرة متاحة حاليًا (${maxDownstreamMbps} Mbps).")
            }
        }

        if (notes.isEmpty()) {
            notes.add("حالة الخط مستقرة ولا توجد مشاكل ظاهرة.")
        }

        val clampedScore = score.coerceIn(0, 100)
        val overallLabel = when {
            clampedScore >= 85 -> "ممتاز"
            clampedScore >= 65 -> "جيد"
            clampedScore >= 45 -> "متوسط"
            else -> "يحتاج فحص"
        }

        return DslHealthReport(
            score = clampedScore,
            overallLabel = overallLabel,
            snrLabel = snrStatus,
            attenuationLabel = attStatus,
            notes = notes,
        )
    }
}

data class DslHealthReport(
    val score: Int,
    val overallLabel: String,
    val snrLabel: String,
    val attenuationLabel: String,
    val notes: List<String>,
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
    val rxMb: Int = usageTodayMb,
    val txMb: Int = 0,
    /** Non-empty when one or more router endpoints failed during partial fetch. */
    val sectionErrors: Map<String, String> = emptyMap(),
)

data class RouterConnectionSettings(
    val gatewayIp: String = DEFAULT_GATEWAY_IP,
    val username: String = DEFAULT_USERNAME,
    val hasSavedPassword: Boolean = false,
    val useDemoMode: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val onboardingCompleted: Boolean = false,
    val requireLockForSensitiveActions: Boolean = false,
    val enableScreenProtection: Boolean = false,
) {
    companion object {
        const val DEFAULT_GATEWAY_IP = "192.168.1.1"
        const val DEFAULT_USERNAME = "vodafone"

        /**
         * Explicit private LAN hosts allowed by network_security_config.xml for cleartext HTTP.
         * Android's network_security_config.xml does not support CIDR ranges or wildcards,
         * so any other RFC 1918 gateway IP requires adding its host entry in XML.
         */
        val SUPPORTED_GATEWAY_IPS: List<String> = listOf(
            "192.168.1.1",
            "192.168.0.1",
            "192.168.1.254",
            "192.168.2.1",
            "192.168.8.1",
            "192.168.10.1",
            "192.168.31.1",
            "192.168.43.1",
            "192.168.100.1",
            "192.168.178.1",
            "10.0.0.1",
            "10.0.1.1",
            "172.16.0.1",
        )

        fun isSupportedGatewayIp(ip: String): Boolean =
            NetworkValidators.isPrivateLanIpv4(ip) && SUPPORTED_GATEWAY_IPS.contains(ip.trim())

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
