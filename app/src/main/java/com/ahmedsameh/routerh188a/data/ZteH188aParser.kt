package com.ahmedsameh.routerh188a.data

import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Pure Kotlin parsers and helpers for ZTE ZXHN H188A (V2.1.1P9N3_VDF)
 * Lua httpd XML/HTML responses.
 */
object ZteH188aParser {

    private val xmlTagRegexCache = ConcurrentHashMap<String, Regex>()
    private val xmlEntityRegex = Regex("""&(amp|lt|gt|quot|apos|#x[0-9A-Fa-f]+|#[0-9]+);""")
    private val wifiQrSpecialRegex = Regex("""([\\;,:"])""")

    private val paraPairRegex = Regex(
        """<ParaName>\s*([^<]+?)\s*</ParaName>\s*<ParaValue>\s*([^<]*?)\s*</ParaValue>""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
    )

    private val instanceRegex = Regex(
        """<Instance>(.*?)</Instance>""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
    )

    private val sessionTokenPatterns = listOf(
        Regex("""_sessionTmpToken\s*=\s*["']([^"']+)["']"""),
        Regex("""name=["']_sessionTmpToken["'][^>]*value=["']([^"']+)["']"""),
        Regex("""<ParaName>_sessionTmpToken</ParaName>\s*<ParaValue>([^<]+)</ParaValue>"""),
        Regex("""Frm_Logintoken["']?\s*(?:value\s*=|:)\s*["']([^"']+)["']"""),
        Regex("""getObj\(["']Frm_Logintoken["']\)\.value\s*=\s*["']([^"']+)["']"""),
        Regex("""<loginToken>([^<]+)</loginToken>"""),
        Regex("""["']login_token["']\s*[:=]\s*["']([^"']+)["']"""),
    )

    sealed interface LoginResult {
        data object Success : LoginResult
        data object InvalidCredentials : LoginResult
        data object Locked : LoginResult
        data class Error(val message: String) : LoginResult
    }

    sealed interface ActionResult {
        data object Success : ActionResult
        data object SessionExpired : ActionResult
        data class Error(val message: String) : ActionResult
    }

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

    private fun extractXmlTag(xml: String, tag: String): String? {
        val regex = xmlTagRegexCache.getOrPut(tag.lowercase(Locale.US)) {
            Regex("""<${Regex.escape(tag)}>\s*([^<]*?)\s*</${Regex.escape(tag)}>""", RegexOption.IGNORE_CASE)
        }
        return regex.find(xml)?.groupValues?.get(1)?.trim()
    }

    fun parseLoginResult(body: String): LoginResult {
        if (body.isBlank()) {
            return LoginResult.Error("الراوتر لم يُرجع استجابة لتسجيل الدخول.")
        }
        val params = parseFlatParams(body)
        val needRefresh = params["login_need_refresh"]?.trim() ?: extractXmlTag(body, "login_need_refresh")
        val loginLock = params["login_lock"]?.trim()
            ?: params["LockTime"]?.trim()
            ?: extractXmlTag(body, "login_lock")
            ?: extractXmlTag(body, "LockTime")
        if (loginLock == "1" || (needRefresh == "1" && body.contains("lock", ignoreCase = true))) {
            return LoginResult.Locked
        }

        val loginErr = params["login_error"]?.trim() ?: extractXmlTag(body, "login_error")
        val errLogin = params["ErrLogin"]?.trim() ?: extractXmlTag(body, "ErrLogin")
        val errMsg = params["login_error_msg"]?.trim() ?: extractXmlTag(body, "login_error_msg")
        if ((loginErr != null && loginErr != "0" && loginErr.isNotEmpty()) ||
            (errLogin != null && errLogin != "0" && errLogin.isNotEmpty()) ||
            (!errMsg.isNullOrEmpty() && errMsg != "0")
        ) {
            return LoginResult.InvalidCredentials
        }

        val ifErrorStr = params["IF_ERRORSTR"]?.trim() ?: extractXmlTag(body, "IF_ERRORSTR")
        if (!ifErrorStr.isNullOrEmpty() && !ifErrorStr.equals("SUCC", ignoreCase = true)) {
            return LoginResult.Error(ifErrorStr)
        }

        // Fallback for non-XML responses
        if (params.isEmpty() && loginErr == null && errLogin == null && ifErrorStr == null) {
            if (body.contains("ErrLogin", ignoreCase = true) ||
                body.contains("login_error", ignoreCase = true)
            ) {
                return LoginResult.InvalidCredentials
            }
            if (body.contains("lock", ignoreCase = true) &&
                body.contains("login_need_refresh", ignoreCase = true)
            ) {
                return LoginResult.Locked
            }
        }

        return LoginResult.Success
    }

    fun parseActionResult(body: String): ActionResult {
        if (body.isBlank()) {
            return ActionResult.Error("الراوتر لم يُرجع استجابة للتعديل.")
        }
        val params = parseFlatParams(body)
        val errStr = params["IF_ERRORSTR"]?.trim() ?: extractXmlTag(body, "IF_ERRORSTR")
        if (body.contains("login_entry", ignoreCase = true) &&
            errStr == null &&
            !body.contains("<ParaName>")
        ) {
            return ActionResult.SessionExpired
        }
        if (!errStr.isNullOrEmpty() && !errStr.equals("SUCC", ignoreCase = true)) {
            if (errStr.contains("session", ignoreCase = true) ||
                errStr.contains("timeout", ignoreCase = true)
            ) {
                return ActionResult.SessionExpired
            }
            return ActionResult.Error(errStr)
        }
        val errId = params["IF_ERRORID"]?.trim() ?: extractXmlTag(body, "IF_ERRORID")
        if (!errId.isNullOrEmpty() && errId != "0") {
            return ActionResult.Error("خطأ من الراوتر (رمز $errId)")
        }
        return ActionResult.Success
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
        val rawWanIp = params["ExternalIPAddress"]?.takeIf { it.isNotBlank() } ?: "--"
        val wanIpMasked = if (rawWanIp == "--") "--" else maskIp(rawWanIp)

        return RouterStatus(
            model = model,
            firmware = firmware,
            connectionState = "متصل ($gatewayIp)",
            uptime = uptime,
            serialNumber = serial,
            wanIpMasked = wanIpMasked,
            wanIp = rawWanIp,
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

        val snrDb = scaleTenthDb(params["DownstreamNoiseMargin"] ?: params["NoiseMargin"])
        val attDb = scaleTenthDb(params["DownstreamAttenuation"] ?: params["Attenuation"])
        val upSnrDb = scaleTenthDb(params["UpstreamNoiseMargin"])
        val upAttDb = scaleTenthDb(params["UpstreamAttenuation"])
        val crcErrors = params["DownstreamCRCErrors"]?.toIntOrNull()
            ?: params["CRCErrors"]?.toIntOrNull()
            ?: params["ATUCCRCErrors"]?.toIntOrNull()
            ?: 0
        val fecErrors = params["DownstreamFECErrors"]?.toIntOrNull()
            ?: params["FECErrors"]?.toIntOrNull()
            ?: params["ATUCFECErrors"]?.toIntOrNull()
            ?: 0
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
            upstreamAttenuationDb = round1(upAttDb),
            upstreamNoiseMarginDb = round1(upSnrDb),
            crcErrors = crcErrors.coerceAtLeast(0),
            fecErrors = fecErrors.coerceAtLeast(0),
        )
    }

    fun parseWifiSettings(xml: String): WifiSettings {
        val instances = parseXmlInstances(xml)
        val primary = instances.firstOrNull { inst ->
            val vn = inst["ViewName"].orEmpty()
            vn.endsWith("WLAN1", ignoreCase = true) || inst["RFBand"]?.contains("2.4") == true
        } ?: instances.firstOrNull() ?: emptyMap()

        val secondary = instances.firstOrNull { inst ->
            inst !== primary && (
                inst["ViewName"].orEmpty().endsWith("WLAN5", ignoreCase = true) ||
                    inst["ViewName"].orEmpty().contains("WLAN5", ignoreCase = true) ||
                    inst["RFBand"]?.contains("5") == true ||
                    inst["Standard"]?.contains("ac", ignoreCase = true) == true ||
                    inst["Standard"]?.contains("ax", ignoreCase = true) == true
                )
        } ?: instances.getOrNull(4) ?: instances.takeIf { it.size == 2 }?.getOrNull(1)

        val ssid = primary["ESSID"] ?: primary["SSID"] ?: "Vodafone-WiFi"
        val enabled = (primary["Enable"] ?: "1") == "1"
        val maxUsers = primary["MaxUserNum"]?.toIntOrNull()
            ?: primary["MaxAssociations"]?.toIntOrNull() ?: 32
        val rawChannel = primary["Channel"]?.trim()
        val channel = if (rawChannel.isNullOrEmpty() || rawChannel == "0") "Auto" else rawChannel
        val txPower = primary["TxPower"]?.toIntOrNull()
            ?: primary["TransmitPower"]?.toIntOrNull() ?: 100
        val hidden = (primary["ESSIDHideEnable"] ?: primary["Hidden"] ?: "0") == "1"
        val speedLimit = primary["RateLimit"]?.toIntOrNull()?.takeIf { it > 0 }
        val ssid5g = secondary?.get("ESSID") ?: secondary?.get("SSID")
        val enabled5g = secondary?.get("Enable") == "1"
        val rawChannel5g = secondary?.get("Channel")?.trim()
        val channel5g = if (rawChannel5g.isNullOrEmpty() || rawChannel5g == "0") "Auto" else rawChannel5g
        val hidden5g = (secondary?.get("ESSIDHideEnable") ?: secondary?.get("Hidden") ?: "0") == "1"
        val band = if (secondary != null) "2.4 GHz + 5 GHz" else "2.4 GHz"

        return WifiSettings(
            ssid = ssid,
            band = band,
            maxDevices = maxUsers,
            signalPercent = txPower.coerceIn(0, 100),
            speedLimitMbps = speedLimit,
            enabled = enabled,
            channel = channel,
            hidden = hidden,
            ssid5g = ssid5g,
            enabled5g = enabled5g,
            channel5g = channel5g,
            hidden5g = hidden5g,
            viewName24g = primary["ViewName"],
            viewName5g = secondary?.get("ViewName"),
        )
    }

    fun parseBlockedMacs(xml: String): Set<String> {
        return parseXmlInstances(xml).mapNotNull { inst ->
            val enabled = inst["Enable"]
            if (enabled == "0") return@mapNotNull null
            (inst["MACAddress"] ?: inst["MacAddr"])?.trim()?.let { raw ->
                if (raw.isEmpty()) null else NetworkValidators.normalizeMac(raw)
            }
        }.toSet()
    }

    fun findMacFilterViewName(xml: String, macAddress: String): String? =
        findAllMacFilterViewNames(xml, macAddress).firstOrNull()

    fun findAllMacFilterViewNames(xml: String, macAddress: String): List<String> {
        val target = NetworkValidators.normalizeMac(macAddress)
        return parseXmlInstances(xml).mapNotNull { inst ->
            val mac = (inst["MACAddress"] ?: inst["MacAddr"])?.trim() ?: return@mapNotNull null
            if (NetworkValidators.normalizeMac(mac) == target) {
                inst["ViewName"] ?: inst["_InstID"]
            } else {
                null
            }
        }
    }

    fun parseConnectedDevices(
        xml: String,
        blockedMacs: Set<String> = emptySet(),
    ): List<ConnectedDevice> {
        val normalizedBlocked = blockedMacs.map { NetworkValidators.normalizeMac(it) }.toSet()
        val seenMacs = mutableSetOf<String>()

        val devices = parseXmlInstances(xml).mapNotNull { inst ->
            val rawMac = (inst["MACAddress"] ?: inst["MacAddr"])?.trim() ?: return@mapNotNull null
            if (rawMac.isEmpty()) return@mapNotNull null
            val macUpper = NetworkValidators.normalizeMac(rawMac)
            val isBlocked = normalizedBlocked.contains(macUpper) || inst["Blocked"] == "1"
            val isOnline = inst["Active"] != "0"
            if (!isOnline && !isBlocked) return@mapNotNull null
            if (!seenMacs.add(macUpper)) return@mapNotNull null

            val ip = inst["IPAddress"] ?: inst["IpAddr"] ?: "--"
            val name = inst["HostName"]?.takeIf { it.isNotBlank() && it != "*" }
                ?: "Device (${macUpper.takeLast(5)})"
            val type = inst["InterfaceType"] ?: inst["LinkType"] ?: "Wi-Fi"
            ConnectedDevice(
                name = name,
                macMasked = maskMac(macUpper),
                ipMasked = ip,
                connectionType = type,
                macAddress = macUpper,
                ipAddress = ip,
                isBlocked = isBlocked,
                isOnline = isOnline,
            )
        }.toMutableList()

        // Ensure blocked MACs from MAC filter remain visible so user can unblock them
        for (macUpper in normalizedBlocked) {
            if (seenMacs.add(macUpper)) {
                devices.add(
                    ConnectedDevice(
                        name = "جهاز محظور (${macUpper.takeLast(5)})",
                        macMasked = maskMac(macUpper),
                        ipMasked = "--",
                        connectionType = "MAC Filter",
                        macAddress = macUpper,
                        ipAddress = "--",
                        isBlocked = true,
                        isOnline = false,
                    ),
                )
            }
        }

        return devices
    }

    fun parseDns(xml: String): Pair<String, String> {
        val params = parseFlatParams(xml)
        val p = params["DNSServer1"] ?: params["PrimaryDNS"] ?: "—"
        val s = params["DNSServer2"] ?: params["SecondaryDNS"] ?: "—"
        return p to s
    }

    fun parseDnsViewName(xml: String): String? {
        return parseXmlInstances(xml).firstOrNull()?.get("ViewName")
    }

    fun parseWanViewName(xml: String): String? {
        val instances = parseXmlInstances(xml)
        return (instances.firstOrNull { !it["ExternalIPAddress"].isNullOrBlank() }
            ?: instances.firstOrNull())?.get("ViewName")
    }

    fun parseUsageRxTxMb(xml: String): Pair<Int, Int> {
        val params = parseFlatParams(xml)
        val rx = params["BytesReceived"]?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
        val tx = params["BytesSent"]?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
        val rxMb = (rx / (1024L * 1024L)).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
        val txMb = (tx / (1024L * 1024L)).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
        return rxMb to txMb
    }

    fun parseUsageTodayMb(xml: String): Int {
        val (rxMb, txMb) = parseUsageRxTxMb(xml)
        return (rxMb.toLong() + txMb.toLong()).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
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

    private fun scaleTenthDb(raw: String?): Double {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return 0.0
        val value = trimmed.toDoubleOrNull() ?: return 0.0
        if (!value.isFinite() || value <= 0.0) return 0.0
        // ZTE reports integer tenths of dB (e.g. 55 -> 5.5 dB, 145 -> 14.5 dB)
        return if (!trimmed.contains('.') && value >= 25.0) value / 10.0 else value
    }

    private fun maskSerial(serial: String): String {
        if (serial.length <= 6) return "••••••"
        return "${serial.take(3)}••••••${serial.takeLast(3)}"
    }

    private fun round1(value: Double): Double =
        kotlin.math.round(value * 10.0) / 10.0

    /**
     * Escapes special characters per the Wi-Fi QR code specification (`WIFI:T:WPA;S:...;P:...;;`).
     */
    fun escapeWifiQrField(value: String): String =
        wifiQrSpecialRegex.replace(value) { "\\${it.groupValues[1]}" }

    /**
     * Single-pass XML entity decoder preventing double-unescaping (e.g. `&amp;lt;` stays `&lt;`).
     */
    private fun decodeXmlEntities(value: String): String {
        if (!value.contains('&')) return value
        return xmlEntityRegex.replace(value) { match ->
            when (val token = match.groupValues[1]) {
                "amp" -> "&"
                "lt" -> "<"
                "gt" -> ">"
                "quot" -> "\""
                "apos" -> "'"
                else -> {
                    val codePoint = if (token.startsWith("#x", ignoreCase = true)) {
                        token.substring(2).toIntOrNull(16)
                    } else {
                        token.substring(1).toIntOrNull(10)
                    }
                    if (codePoint != null && Character.isValidCodePoint(codePoint) && codePoint > 0) {
                        String(Character.toChars(codePoint))
                    } else {
                        match.value
                    }
                }
            }
        }
    }
}
