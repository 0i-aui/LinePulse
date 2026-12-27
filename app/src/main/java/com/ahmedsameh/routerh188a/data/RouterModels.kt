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
    val fecErrors: Int = 0,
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

    fun recommendedVodafoneTier(): String {
        val capacity = if (maxDownstreamMbps > 0.0) maxDownstreamMbps else downstreamMbps
        return when {
            capacity >= 95.0 -> "باقة 100+ Mbps"
            capacity >= 65.0 -> "باقة 70 Mbps"
            capacity >= 28.0 -> "باقة 30 Mbps"
            capacity > 0.0 -> "أقصى سرعة ${capacity.toInt()} Mbps"
            else -> "غير محدد"
        }
    }
}

data class DslHealthReport(
    val score: Int,
    val overallLabel: String,
    val snrLabel: String,
    val attenuationLabel: String,
    val notes: List<String>,
)

data class LineHistoryPoint(
    val downstreamMbps: Double,
    val upstreamMbps: Double,
    val noiseMarginDb: Double,
    val timestampMs: Long,
)

data class DnsPreset(
    val id: String,
    val name: String,
    val primary: String,
    val secondary: String,
    val description: String,
    val badge: String = "",
)

object DnsPresets {
    val all: List<DnsPreset> = listOf(
        DnsPreset(
            id = "cloudflare",
            name = "Cloudflare",
            primary = "1.1.1.1",
            secondary = "1.0.0.1",
            description = "سريع جدًا وخصوصية عالية",
            badge = "الأسرع",
        ),
        DnsPreset(
            id = "google",
            name = "Google DNS",
            primary = "8.8.8.8",
            secondary = "8.8.4.4",
            description = "ثابت وموثوق للألعاب والتصفح",
            badge = "ألعاب",
        ),
        DnsPreset(
            id = "cloudflare_family",
            name = "Cloudflare Family",
            primary = "1.1.1.3",
            secondary = "1.0.0.3",
            description = "حجب المواقع الضارة والإباحية",
            badge = "عائلي",
        ),
        DnsPreset(
            id = "opendns_family",
            name = "OpenDNS Family",
            primary = "208.67.222.123",
            secondary = "208.67.220.123",
            description = "حماية العائلة والمحتوى الآمن",
            badge = "عائلي",
        ),
        DnsPreset(
            id = "adguard",
            name = "AdGuard DNS",
            primary = "94.140.14.14",
            secondary = "94.140.15.15",
            description = "تقليل الإعلانات والتتبع",
            badge = "إعلانات",
        ),
        DnsPreset(
            id = "quad9",
            name = "Quad9 Security",
            primary = "9.9.9.9",
            secondary = "149.112.112.112",
            description = "حماية من التصيد والبرمجيات",
            badge = "أمان",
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
    val capturedAtMs: Long = System.currentTimeMillis(),
) {
    fun buildSupportReport(hideSensitiveInfo: Boolean): String = buildString {
        appendLine("تقرير حالة خط Vodafone Home DSL")
        appendLine("الموديل: ${status.model}")
        appendLine("الفيرموير: ${status.firmware}")
        appendLine("حالة الخط: ${dsl.lineStatus} (${dsl.modulation})")
        appendLine("وقت التشغيل: ${status.uptime}")
        appendLine("التنزيل: ${dsl.downstreamMbps} Mbps (أقصى: ${dsl.maxDownstreamMbps} Mbps)")
        appendLine("الرفع: ${dsl.upstreamMbps} Mbps (أقصى: ${dsl.maxUpstreamMbps} Mbps)")
        appendLine("SNR Down/Up: ${dsl.noiseMarginDb} / ${dsl.upstreamNoiseMarginDb} dB")
        appendLine("Attenuation Down/Up: ${dsl.attenuationDb} / ${dsl.upstreamAttenuationDb} dB")
        appendLine("CRC / FEC: ${dsl.crcErrors} / ${dsl.fecErrors}")
        appendLine("DNS: $primaryDns / $secondaryDns")
        appendLine("WAN IP: ${if (hideSensitiveInfo) status.wanIpMasked else status.wanIp}")
        val online = devices.count { it.isOnline && !it.isBlocked }
        val blocked = devices.count { it.isBlocked }
        append("الأجهزة: $online متصل • $blocked محظور")
    }
}

data class QuotaConfig(
    val totalGb: Int = 250,
    val remainingGb: Double = 142.0,
    val daysLeftInCycle: Int = 14,
) {
    val usedGb: Double get() = (totalGb - remainingGb).coerceAtLeast(0.0)
    val usedFraction: Float get() = if (totalGb <= 0) 0f else (usedGb / totalGb).toFloat().coerceIn(0f, 1f)
    val dailyBudgetGb: Double get() = if (daysLeftInCycle <= 0) remainingGb else (remainingGb / daysLeftInCycle).coerceAtLeast(0.0)

    companion object {
        val VODAFONE_PLANS_GB: List<Int> = listOf(140, 200, 250, 400, 600, 1000)
    }
}

data class RouterConnectionSettings(
    val gatewayIp: String = DEFAULT_GATEWAY_IP,
    val username: String = DEFAULT_USERNAME,
    val hasSavedPassword: Boolean = false,
    val useDemoMode: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val amoledBlack: Boolean = false,
    val autoRefreshSeconds: Int = 0,
    val quota: QuotaConfig = QuotaConfig(),
) {
    companion object {
        const val DEFAULT_GATEWAY_IP = "192.168.1.1"
        const val DEFAULT_USERNAME = "vodafone"

        val AUTO_REFRESH_OPTIONS_SECONDS: List<Int> = listOf(0, 15, 30, 60)

        /** Addresses allowed by network_security_config.xml for local HTTP. */
        val SUPPORTED_GATEWAY_IPS: List<String> = listOf(
            "192.168.1.1",
            "192.168.0.1",
            "192.168.1.254",
            "192.168.2.1",
            "192.168.8.1",
            "192.168.100.1",
            "10.0.0.1",
        )

        fun isSupportedGatewayIp(ip: String): Boolean =
            NetworkValidators.isValidIpv4(ip) && SUPPORTED_GATEWAY_IPS.contains(ip.trim())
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

    fun isValidMac(mac: String): Boolean = macRegex.matches(mac.trim())

    fun normalizeMac(mac: String): String =
        mac.trim().replace('-', ':').uppercase(java.util.Locale.US)
}
