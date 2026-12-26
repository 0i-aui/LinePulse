package com.ahmedsameh.routerh188a.data

import java.security.MessageDigest
import java.util.Locale

/**
 * Pure Kotlin parsers and helpers for ZTE ZXHN H188A (V2.1.1P9N3_VDF)
 * Lua httpd XML/HTML responses.
 */
object ZteH188aParser {

    private val paraPairRegex = Regex(
        """<ParaName>\s*([^<]+?)\s*</ParaName>\s*<ParaValue>\s*([^<]*?)\s*</ParaValue>""",
        setOf(RegexOption.DOT_MATCHES_ALL),
    )

    private val instanceRegex = Regex(
        """<Instance>(.*?)</Instance>""",
        setOf(RegexOption.DOT_MATCHES_ALL),
    )

    private val sessionTokenPatterns = listOf(
        Regex("""_sessionTmpToken\s*=\s*["']([^"']+)["']"""),
        Regex("""name=["']_sessionTmpToken["'][^>]*value=["']([^"']+)["']"""),
        Regex("""<ParaName>_sessionTmpToken</ParaName>\s*<ParaValue>([^<]+)</ParaValue>"""),
        Regex("""Frm_Logintoken["']?\s*(?:value\s*=|:)\s*["']([^"']+)["']"""),
        Regex("""getObj\(["']Frm_Logintoken["']\)\.value\s*=\s*["']([^"']+)["']"""),
        Regex("""<loginToken>([^<]+)</loginToken>"""),
    )

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(Locale.US, it) }
    }

    fun extractToken(body: String): String? {
        for (pattern in sessionTokenPatterns) {
            val match = pattern.find(body)
            if (match != null) {
                val token = match.groupValues[1].trim()
                if (token.isNotEmpty()) return token
            }
        }
        return null
    }

    /**
     * Parses ZTE XML `<Instance>` blocks into a list of key-value maps.
     * Falls back to a single flat map if `<Instance>` tags are omitted.
     */
    fun parseXmlInstances(xml: String): List<Map<String, String>> {
        val instances = instanceRegex.findAll(xml).map { instanceMatch ->
            val block = instanceMatch.groupValues[1]
            buildMap {
                for (pair in paraPairRegex.findAll(block)) {
                    put(pair.groupValues[1].trim(), decodeXmlEntities(pair.groupValues[2].trim()))
                }
            }
        }.filter { it.isNotEmpty() }.toList()

        if (instances.isNotEmpty()) return instances

        val flat = buildMap {
            for (pair in paraPairRegex.findAll(xml)) {
                put(pair.groupValues[1].trim(), decodeXmlEntities(pair.groupValues[2].trim()))
            }
        }
        return if (flat.isEmpty()) emptyList() else listOf(flat)
    }

    fun parseFlatParams(xml: String): Map<String, String> {
        val merged = linkedMapOf<String, String>()
        for (pair in paraPairRegex.findAll(xml)) {
            merged[pair.groupValues[1].trim()] = decodeXmlEntities(pair.groupValues[2].trim())
        }
        return merged
    }

    fun parseStatus(xml: String, gatewayIp: String): RouterStatus {
        val params = parseFlatParams(xml)
        val model = params["ModelName"]
            ?: params["ProductClass"]
            ?: "ZTE ZXHN H188A"
        val firmware = params["SoftwareVer"]
            ?: params["SoftwareVersion"]
            ?: "H188A V2.1.1P9N3_VDF"
        val uptimeSec = params["PowerOnTime"]?.toLongOrNull()
            ?: params["UpTime"]?.toLongOrNull()
        val uptime = uptimeSec?.let(::formatUptime) ?: "--"
        val serial = params["SerialNumber"]?.let(::maskSerial) ?: "--"
        val wanIp = params["ExternalIPAddress"]?.let(::maskIp) ?: "--"

        return RouterStatus(
            model = model,
            firmware = firmware,
            connectionState = "متصل ($gatewayIp)",
            uptime = uptime,
            serialNumber = serial,
            wanIpMasked = wanIp,
        )
    }

    fun parseDslInfo(xml: String): DslInfo {
        val params = parseFlatParams(xml)
        val status = params["Status"] ?: params["LinkStatus"] ?: "Unknown"
        val downKbps = params["DownstreamCurrRate"]?.toDoubleOrNull()
            ?: params["DownstreamRate"]?.toDoubleOrNull() ?: 0.0
        val upKbps = params["UpstreamCurrRate"]?.toDoubleOrNull()
            ?: params["UpstreamRate"]?.toDoubleOrNull() ?: 0.0
        val maxDownKbps = params["DownstreamMaxRate"]?.toDoubleOrNull() ?: 0.0
        val maxUpKbps = params["UpstreamMaxRate"]?.toDoubleOrNull() ?: 0.0

        // ZTE often reports SNR/Attenuation in 0.1 dB units (e.g. 145 = 14.5 dB)
        val snrRaw = params["DownstreamNoiseMargin"]?.toDoubleOrNull()
            ?: params["NoiseMargin"]?.toDoubleOrNull() ?: 0.0
        val attRaw = params["DownstreamAttenuation"]?.toDoubleOrNull()
            ?: params["Attenuation"]?.toDoubleOrNull() ?: 0.0

        val snrDb = if (snrRaw > 60.0) snrRaw / 10.0 else snrRaw
        val attDb = if (attRaw > 80.0) attRaw / 10.0 else attRaw
        val modulation = params["ModulationType"] ?: params["StandardUsed"] ?: "VDSL2"

        return DslInfo(
            lineStatus = status,
            downstreamMbps = round1(downKbps / 1000.0),
            upstreamMbps = round1(upKbps / 1000.0),
            attenuationDb = round1(attDb),
            noiseMarginDb = round1(snrDb),
            maxDownstreamMbps = round1(maxDownKbps / 1000.0),
            maxUpstreamMbps = round1(maxUpKbps / 1000.0),
            modulation = modulation,
        )
    }

    fun parseWifiSettings(xml: String): WifiSettings {
        val instances = parseXmlInstances(xml)
        val primary = instances.firstOrNull() ?: emptyMap()
        val secondary = instances.getOrNull(4) ?: instances.getOrNull(1)

        val ssid = primary["ESSID"] ?: primary["SSID"] ?: "Vodafone-WiFi"
        val enabled = (primary["Enable"] ?: "1") == "1"
        val maxUsers = primary["MaxUserNum"]?.toIntOrNull()
            ?: primary["MaxAssociations"]?.toIntOrNull() ?: 32
        val channel = primary["Channel"]?.let { if (it == "0") "Auto" else "Ch $it" } ?: "Auto"
        val txPower = primary["TxPower"]?.toIntOrNull()
            ?: primary["TransmitPower"]?.toIntOrNull() ?: 100
        val speedLimit = primary["RateLimit"]?.toIntOrNull()?.takeIf { it > 0 }
        val ssid5g = secondary?.get("ESSID")?.takeIf { it != ssid }
        val enabled5g = secondary?.get("Enable") == "1"
        val band = if (ssid5g != null) "2.4 GHz + 5 GHz" else "2.4 GHz"

        return WifiSettings(
            ssid = ssid,
            band = band,
            maxDevices = maxUsers,
            signalPercent = txPower.coerceIn(0, 100),
            speedLimitMbps = speedLimit,
            enabled = enabled,
            channel = channel,
            ssid5g = ssid5g,
            enabled5g = enabled5g,
        )
    }

    fun parseConnectedDevices(xml: String): List<ConnectedDevice> {
        return parseXmlInstances(xml).mapNotNull { inst ->
            val mac = inst["MACAddress"] ?: inst["MacAddr"] ?: return@mapNotNull null
            val ip = inst["IPAddress"] ?: inst["IpAddr"] ?: "--"
            val active = inst["Active"]
            if (active == "0") return@mapNotNull null
            val name = inst["HostName"]?.takeIf { it.isNotBlank() && it != "*" }
                ?: "Device (${mac.takeLast(5)})"
            val type = inst["InterfaceType"] ?: inst["LinkType"] ?: "Wi-Fi"
            ConnectedDevice(
                name = name,
                macMasked = maskMac(mac),
                ipMasked = ip,
                connectionType = type,
                macAddress = mac,
                ipAddress = ip,
                isBlocked = inst["Blocked"] == "1",
            )
        }
    }

    fun parseDns(xml: String): Pair<String, String> {
        val params = parseFlatParams(xml)
        val p = params["DNSServer1"] ?: params["PrimaryDNS"] ?: "—"
        val s = params["DNSServer2"] ?: params["SecondaryDNS"] ?: "—"
        return p to s
    }

    fun parseUsageTodayMb(xml: String): Int {
        val params = parseFlatParams(xml)
        val rx = params["BytesReceived"]?.toLongOrNull() ?: 0L
        val tx = params["BytesSent"]?.toLongOrNull() ?: 0L
        return ((rx + tx) / (1024L * 1024L)).toInt().coerceAtLeast(0)
    }

    fun formatUptime(totalSeconds: Long): String {
        if (totalSeconds <= 0) return "--"
        val days = totalSeconds / 86400
        val hours = (totalSeconds % 86400) / 3600
        val minutes = (totalSeconds % 3600) / 60
        return buildString {
            if (days > 0) append("${days}d ")
            if (hours > 0 || days > 0) append("${hours}h ")
            append("${minutes}m")
        }.trim()
    }

    fun maskMac(mac: String): String {
        val parts = mac.split(":")
        return if (parts.size == 6) {
            "${parts[0]}:${parts[1]}:••:••:••:${parts[5]}"
        } else {
            mac
        }
    }

    fun maskIp(ip: String): String {
        val parts = ip.split(".")
        return if (parts.size == 4) {
            "${parts[0]}.•••.•••.${parts[3]}"
        } else {
            ip
        }
    }

    private fun maskSerial(serial: String): String {
        if (serial.length <= 6) return "••••••"
        return "${serial.take(3)}••••••${serial.takeLast(3)}"
    }

    private fun round1(value: Double): Double =
        kotlin.math.round(value * 10.0) / 10.0

    private fun decodeXmlEntities(value: String): String = value
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
}
