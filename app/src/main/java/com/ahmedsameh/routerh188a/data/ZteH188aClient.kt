package com.ahmedsameh.routerh188a.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap

/**
 * Real HTTP client for Vodafone ZTE ZXHN H188A (firmware H188A V2.1.1P9N3_VDF).
 *
 * Security & correctness guarantees:
 * - Never sends a raw/plaintext password over HTTP (aborts if login token is missing).
 * - Requires positive confirmation on login and actions (unknown responses are errors).
 * - Verifies Wi-Fi, DNS, and MAC filter writes by re-reading the router state.
 * - Preserves all untouched Wi-Fi/security fields and sends only changed parameters.
 * - Refuses redirects outside the configured gateway host/port/scheme.
 * - Session cookies remain strictly in memory and are cleared on logout or expiry.
 */
class ZteH188aClient(
    private val gatewayIp: String,
    private val username: String,
    private val password: String,
) : RouterClient {

    init {
        val cleanIp = gatewayIp.trim()
        require(RouterConnectionSettings.isPrivateGatewayIp(cleanIp)) {
            "عنوان البوابة يجب أن يكون عنوان شبكة محلية خاص (مثل 192.168.1.1 أو 10.0.0.1)."
        }
        require(RouterConnectionSettings.isSupportedGatewayIp(cleanIp)) {
            "العنوان $cleanIp عنوان LAN خاص لكنه غير مُضاف بعد في network_security_config.xml. " +
                "لأسباب أمنية لا يسمح أندرويد بالاتصال HTTP بدون إدراج العنوان صراحةً في ملف الأمان (لا يدعم CIDR)."
        }
    }

    private val authMutex = Mutex()
    private val cookies = ConcurrentHashMap<String, String>()
    @Volatile
    private var isLoggedIn = false

    private val cleanGatewayIp: String
        get() = gatewayIp.trim()

    private val baseUrl: String
        get() = "http://$cleanGatewayIp"

    override suspend fun snapshot(): RouterSnapshot = withContext(Dispatchers.IO) {
        withTimeout(SNAPSHOT_OVERALL_TIMEOUT_MS) {
            authMutex.withLock {
                ensureLoggedInLocked()
            }

            val sectionErrors = ConcurrentHashMap<String, String>()
            val semaphore = Semaphore(2)

            suspend fun fetchSection(key: String, tag: String): String? = semaphore.withPermit {
                try {
                    fetchMenuData(tag)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    sectionErrors[key] = describeNetworkError(e, cleanGatewayIp)
                    null
                }
            }

            val raw = supervisorScope {
                val dev = async { fetchSection("status", "status_dev_info_t.lua") }
                val wan = async { fetchSection("wan", "status_wan_info_t.lua") }
                val dsl = async { fetchSection("dsl", "dsl_status_t.lua") }
                val wifi = async { fetchSection("wifi", "wlan_basic_adconf_t.lua") }
                val devices = async { fetchSection("devices", "home_lan_devices_t.lua") }
                val dhcp = async { fetchSection("dns", "lan_dhcp_t.lua") }
                val macFilter = async { fetchSection("mac_filter", "wlan_mac_filter_t.lua") }
                RawSnapshotXml(
                    devXml = dev.await(),
                    wanXml = wan.await(),
                    dslXml = dsl.await(),
                    wifiXml = wifi.await(),
                    devListXml = devices.await(),
                    dhcpXml = dhcp.await(),
                    macFilterXml = macFilter.await(),
                )
            }
            val devXml = raw.devXml
            val wanXml = raw.wanXml
            val dslXml = raw.dslXml
            val wifiXml = raw.wifiXml
            val devListXml = raw.devListXml
            val dhcpXml = raw.dhcpXml
            val macFilterXml = raw.macFilterXml

            val loadedCount = listOf(devXml, wanXml, dslXml, wifiXml, devListXml, dhcpXml).count { it != null }
            if (loadedCount == 0) {
                val firstError = sectionErrors.values.firstOrNull() ?: "تعذر قراءة أي بيانات من الراوتر."
                throw IOException(firstError)
            }

            val status = ZteH188aParser.parseStatus(
                devXml = devXml.orEmpty(),
                wanXml = wanXml.orEmpty(),
                gatewayIp = cleanGatewayIp,
            )
            val dsl = if (dslXml != null) {
                ZteH188aParser.parseDslInfo(dslXml)
            } else {
                DslInfo(
                    lineStatus = "غير متاح",
                    downstreamMbps = 0.0,
                    upstreamMbps = 0.0,
                    attenuationDb = 0.0,
                    noiseMarginDb = 0.0,
                    modulation = "--",
                )
            }
            val wifi = if (wifiXml != null) {
                ZteH188aParser.parseWifiSettings(wifiXml)
            } else {
                WifiSettings(
                    ssid = "غير متاح",
                    band = "--",
                    maxDevices = 0,
                    signalPercent = 0,
                    speedLimitMbps = null,
                    enabled = false,
                )
            }
            val blockedMacs = if (macFilterXml != null) {
                ZteH188aParser.parseBlockedMacs(macFilterXml)
            } else {
                emptySet()
            }
            val devices = if (devListXml != null || blockedMacs.isNotEmpty()) {
                ZteH188aParser.parseConnectedDevices(devListXml.orEmpty(), blockedMacs)
            } else {
                emptyList()
            }
            val (primaryDns, secondaryDns) = if (dhcpXml != null) {
                ZteH188aParser.parseDns(dhcpXml)
            } else {
                "غير متاح" to "—"
            }
            val (rxMb, txMb) = if (wanXml != null) {
                ZteH188aParser.parseUsageRxTxMb(wanXml)
            } else {
                0 to 0
            }

            RouterSnapshot(
                status = status,
                wifi = wifi,
                devices = devices,
                dsl = dsl,
                primaryDns = primaryDns,
                secondaryDns = secondaryDns,
                usageTodayMb = (rxMb.toLong() + txMb.toLong()).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt(),
                isMockData = false,
                rxMb = rxMb,
                txMb = txMb,
                sectionErrors = sectionErrors.toMap(),
            )
        }
    }

    override suspend fun testConnection(): Result<RouterStatus> = withContext(Dispatchers.IO) {
        safeResult {
            authMutex.withLock {
                isLoggedIn = false
                cookies.clear()
                ensureLoggedInLocked()
            }
            val devXml = fetchMenuData("status_dev_info_t.lua")
            val wanXml = runCatching { fetchMenuData("status_wan_info_t.lua") }
                .rethrowCancellation()
                .getOrDefault("")
            ZteH188aParser.parseStatus(devXml = devXml, wanXml = wanXml, gatewayIp = cleanGatewayIp)
        }
    }

    override suspend fun updateWifi(update: WifiUpdate): Result<Unit> =
        updateWifiWithReport(update).map { Unit }

    override suspend fun updateWifiWithReport(update: WifiUpdate): Result<WifiSaveOutcome> =
        withContext(Dispatchers.IO) {
            safeResult {
                val cleanSsid = update.ssid.trim()
                if (!NetworkValidators.isValidSsid(cleanSsid)) {
                    throw IllegalArgumentException("اسم الشبكة يجب أن يكون بين 1 و32 بايت UTF-8.")
                }
                if (!update.password.isNullOrEmpty() && !NetworkValidators.isValidWifiPassword(update.password)) {
                    throw IllegalArgumentException("كلمة سر الواي فاي يجب أن تكون بين 8 و63 حرفًا.")
                }
                val cleanSsid5g = update.ssid5g?.trim()?.takeIf { it.isNotEmpty() }
                if (cleanSsid5g != null && !NetworkValidators.isValidSsid(cleanSsid5g)) {
                    throw IllegalArgumentException("اسم شبكة 5G يجب أن يكون بين 1 و32 بايت UTF-8.")
                }
                if (!update.password5g.isNullOrEmpty() && !NetworkValidators.isValidWifiPassword(update.password5g)) {
                    throw IllegalArgumentException("كلمة سر شبكة 5G يجب أن تكون بين 8 و63 حرفًا.")
                }

                authMutex.withLock { ensureLoggedInLocked() }

                val currentXml = fetchMenuData("wlan_basic_adconf_t.lua")
                val (current24, current5) = ZteH188aParser.findWifiBandInstances(currentXml)
                val base24 = current24
                    ?: throw IOException("تعذر تحديد إعدادات شبكة 2.4 GHz الحالية في الراوتر — تم إلغاء التعديل لتجنب الكتابة على شبكة خاطئة.")

                val desired24 = buildDiffWifiFields(
                    current = base24,
                    desiredSsid = cleanSsid,
                    desiredEnabled = update.enabled,
                    desiredHidden = update.hidden,
                    desiredChannel = update.channel,
                    desiredMaxDevices = update.maxDevices.coerceIn(1, 64),
                    desiredTxPower = update.signalPercent.coerceIn(20, 100),
                    desiredRateLimit = update.speedLimitMbps ?: 0,
                    newPassword = update.password?.takeIf { it.isNotEmpty() },
                )

                var applied24 = false
                var verified24 = false
                var changed24 = desired24 != null
                if (desired24 != null) {
                    postMenuDataWithRetry("wlan_basic_adconf_t.lua", desired24)
                    applied24 = true
                }

                val wants5g = cleanSsid5g != null || !update.password5g.isNullOrEmpty()
                var applied5: Boolean? = null
                var verified5: Boolean? = null
                var error5: String? = null
                var changed5 = false

                if (wants5g) {
                    if (current5 == null) {
                        applied5 = false
                        verified5 = false
                        error5 = "تعذر تحديد شبكة 5 GHz بدقة — لحماية شبكات الضيوف لم يتم تعديلها."
                    } else {
                        val effectiveSsid5 = cleanSsid5g ?: current5["ESSID"] ?: current5["SSID"].orEmpty()
                        val desired5 = buildDiffWifiFields(
                            current = current5,
                            desiredSsid = effectiveSsid5,
                            desiredEnabled = update.enabled5g,
                            desiredHidden = update.hidden5g,
                            desiredChannel = update.channel5g,
                            desiredMaxDevices = update.maxDevices.coerceIn(1, 64),
                            desiredTxPower = update.signalPercent.coerceIn(20, 100),
                            desiredRateLimit = update.speedLimitMbps ?: 0,
                            newPassword = update.password5g?.takeIf { it.isNotEmpty() },
                        )
                        if (desired5 != null) {
                            changed5 = true
                            try {
                                postMenuDataWithRetry("wlan_basic_adconf_t.lua", desired5)
                                applied5 = true
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                applied5 = false
                                verified5 = false
                                error5 = describeNetworkError(e, cleanGatewayIp)
                            }
                        } else {
                            applied5 = true
                            verified5 = true
                        }
                    }
                }

                // Mandatory post-write verification by re-reading router config.
                if (changed24 || (changed5 && applied5 == true)) {
                    val afterXml = fetchMenuData("wlan_basic_adconf_t.lua")
                    val (after24, after5) = ZteH188aParser.findWifiBandInstances(afterXml)

                    if (changed24) {
                        verified24 = after24 != null && verifyWifiInstance(
                            actual = after24,
                            expectedSsid = cleanSsid,
                            expectedEnabled = update.enabled,
                            expectedHidden = update.hidden,
                            expectedChannel = update.channel,
                            expectedMaxDevices = update.maxDevices.coerceIn(1, 64),
                            expectedTxPower = update.signalPercent.coerceIn(20, 100),
                            expectedRateLimit = update.speedLimitMbps ?: 0,
                        )
                    } else {
                        verified24 = true
                    }

                    if (changed5 && applied5 == true && current5 != null) {
                        val effectiveSsid5 = cleanSsid5g ?: current5["ESSID"] ?: current5["SSID"].orEmpty()
                        verified5 = after5 != null && verifyWifiInstance(
                            actual = after5,
                            expectedSsid = effectiveSsid5,
                            expectedEnabled = update.enabled5g,
                            expectedHidden = update.hidden5g,
                            expectedChannel = update.channel5g,
                            expectedMaxDevices = update.maxDevices.coerceIn(1, 64),
                            expectedTxPower = update.signalPercent.coerceIn(20, 100),
                            expectedRateLimit = update.speedLimitMbps ?: 0,
                        )
                    }
                } else {
                    verified24 = true
                }

                val passwordNote = if (!update.password.isNullOrEmpty() || !update.password5g.isNullOrEmpty()) {
                    " (ملاحظة: الراوتر لا يعيد إظهار كلمة السر للتحقق منها)."
                } else {
                    ""
                }

                when {
                    !changed24 && !changed5 && error5 == null -> WifiSaveOutcome(
                        message = "لا توجد تغييرات لحفظها.",
                        applied24g = true,
                        verified24g = true,
                        applied5g = if (wants5g) true else null,
                        verified5g = if (wants5g) true else null,
                    )
                    verified24 && (applied5 == null || (applied5 && verified5 == true)) -> WifiSaveOutcome(
                        message = "تم تطبيق إعدادات الواي فاي وتأكيدها من الراوتر$passwordNote",
                        applied24g = applied24,
                        verified24g = true,
                        applied5g = applied5,
                        verified5g = verified5,
                    )
                    (applied24 && verified24) && (applied5 == false || verified5 == false) -> WifiSaveOutcome(
                        message = "تحديث جزئي: تم تأكيد 2.4 GHz، لكن 5 GHz لم تُؤكَّد (${error5 ?: "القيم بعد إعادة القراءة لم تطابق المطلوب"}).$passwordNote",
                        applied24g = true,
                        verified24g = true,
                        applied5g = applied5,
                        verified5g = false,
                        isPartial = true,
                    )
                    else -> throw IOException(
                        "لم يتم تأكيد تطابق إعدادات الواي فاي بعد الحفظ من الراوتر — أعد قراءة الإعدادات للتحقق.",
                    )
                }
            }
        }

    override suspend fun updateDns(primary: String, secondary: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            safeResult {
                val p = primary.trim()
                val s = secondary.trim()
                if (!NetworkValidators.isValidIpv4(p) || (s.isNotEmpty() && !NetworkValidators.isValidIpv4(s))) {
                    throw IllegalArgumentException("عنوان DNS غير صالح. استخدم صيغة IPv4 مثل 1.1.1.1")
                }
                authMutex.withLock { ensureLoggedInLocked() }
                val currentDhcpXml = fetchMenuData("lan_dhcp_t.lua")
                val fields = linkedMapOf(
                    "IF_ACTION" to "Apply",
                    "DNSServer1" to p,
                    "DNSServer2" to s,
                )
                ZteH188aParser.parseDnsViewName(currentDhcpXml)?.let { fields["ViewName"] = it }
                postMenuDataWithRetry("lan_dhcp_t.lua", fields)

                // Post-write readback verification
                val afterXml = fetchMenuData("lan_dhcp_t.lua")
                val (actualPrimary, actualSecondary) = ZteH188aParser.parseDns(afterXml)
                val primaryMatches = actualPrimary.trim() == p
                val secondaryMatches = s.isEmpty() || actualSecondary.trim() == s
                if (!primaryMatches || !secondaryMatches) {
                    throw IOException(
                        "أرسلنا DNS ($p)، لكن الراوتر يعرض حاليًا ($actualPrimary / $actualSecondary) — لم يتم تأكيد التغيير.",
                    )
                }
                Unit
            }
        }

    override suspend fun setDeviceBlocked(macAddress: String, blocked: Boolean): Result<Unit> =
        withContext(Dispatchers.IO) {
            safeResult {
                if (!NetworkValidators.isValidMac(macAddress)) {
                    throw IllegalArgumentException("صيغة MAC Address غير صالحة (مثال: AA:BB:CC:DD:EE:FF).")
                }
                val normalizedMac = NetworkValidators.normalizeMac(macAddress)
                authMutex.withLock { ensureLoggedInLocked() }
                val macFilterXml = fetchMenuData("wlan_mac_filter_t.lua")
                val existingViews = ZteH188aParser.findAllMacFilterViewNames(macFilterXml, normalizedMac)
                if (blocked) {
                    val fields = linkedMapOf(
                        "IF_ACTION" to "Apply",
                        "MACAddress" to normalizedMac,
                        "Enable" to "1",
                    )
                    existingViews.firstOrNull()?.let { viewName ->
                        fields["ViewName"] = viewName
                        fields["_InstID"] = viewName
                    }
                    postMenuDataWithRetry("wlan_mac_filter_t.lua", fields)
                } else if (existingViews.isNotEmpty()) {
                    for (viewName in existingViews) {
                        val fields = linkedMapOf(
                            "IF_ACTION" to "Delete",
                            "MACAddress" to normalizedMac,
                            "Enable" to "0",
                            "ViewName" to viewName,
                            "_InstID" to viewName,
                        )
                        postMenuDataWithRetry("wlan_mac_filter_t.lua", fields)
                    }
                } else {
                    val fields = linkedMapOf(
                        "IF_ACTION" to "Delete",
                        "MACAddress" to normalizedMac,
                        "Enable" to "0",
                    )
                    postMenuDataWithRetry("wlan_mac_filter_t.lua", fields)
                }

                // Post-write readback verification
                val afterXml = fetchMenuData("wlan_mac_filter_t.lua")
                val afterBlocked = ZteH188aParser.parseBlockedMacs(afterXml)
                val isNowBlocked = afterBlocked.contains(normalizedMac)
                if (blocked && !isNowBlocked) {
                    throw IOException("لم يؤكد الراوتر إضافة $normalizedMac إلى قائمة الحظر.")
                }
                if (!blocked && isNowBlocked) {
                    throw IOException("لم يؤكد الراوتر إزالة $normalizedMac من قائمة الحظر.")
                }
                Unit
            }
        }

    override suspend fun reconnectWan(): Result<Unit> = withContext(Dispatchers.IO) {
        safeResult {
            authMutex.withLock { ensureLoggedInLocked() }
            val wanXml = runCatching { fetchMenuData("status_wan_info_t.lua") }
                .rethrowCancellation()
                .getOrDefault("")
            val fields = linkedMapOf("IF_ACTION" to "Restart")
            ZteH188aParser.parseWanViewName(wanXml)?.let { fields["ViewName"] = it }
            val primaryTry = runCatching {
                postMenuDataWithRetry("status_wan_info_t.lua", fields)
            }.rethrowCancellation()
            if (primaryTry.isFailure) {
                val fallbackFields = linkedMapOf("IF_ACTION" to "Restart")
                fields["ViewName"]?.let { fallbackFields["ViewName"] = it }
                postMenuDataWithRetry("internet_wan_ppp_t.lua", fallbackFields)
            }
            Unit
        }
    }

    override suspend fun reboot(): Result<Unit> = withContext(Dispatchers.IO) {
        safeResult {
            authMutex.withLock { ensureLoggedInLocked() }
            val fields = linkedMapOf("IF_ACTION" to "Reboot")
            postMenuDataWithRetry("mgr_dev_reboot_t.lua", fields)
            authMutex.withLock {
                isLoggedIn = false
                cookies.clear()
            }
        }
    }

    override suspend fun logout(): Result<Unit> = withContext(Dispatchers.IO) {
        safeResult {
            authMutex.withLock {
                if (isLoggedIn && cookies.isNotEmpty()) {
                    runCatching {
                        httpPost(
                            "/?_type=loginData&_tag=logout_entry",
                            mapOf("IF_LogOff" to "1"),
                        )
                    }.rethrowCancellation()
                }
                isLoggedIn = false
                cookies.clear()
            }
        }
    }

    private fun buildDiffWifiFields(
        current: Map<String, String>,
        desiredSsid: String,
        desiredEnabled: Boolean,
        desiredHidden: Boolean,
        desiredChannel: String,
        desiredMaxDevices: Int,
        desiredTxPower: Int,
        desiredRateLimit: Int,
        newPassword: String?,
    ): MutableMap<String, String>? {
        val currentSsid = current["ESSID"] ?: current["SSID"]
        val currentEnabled = (current["Enable"] ?: "1") == "1"
        val currentHidden = (current["ESSIDHideEnable"] ?: current["Hidden"] ?: "0") == "1"
        val rawCurrentChannel = current["Channel"]?.trim().orEmpty()
        val normalizedCurrentChannel = if (rawCurrentChannel.isEmpty() || rawCurrentChannel == "0") "Auto" else rawCurrentChannel
        val normalizedDesiredChannel = if (desiredChannel.equals("Auto", ignoreCase = true)) "Auto" else desiredChannel.trim()
        val currentMaxDevices = current["MaxUserNum"]?.toIntOrNull()
            ?: current["MaxAssociations"]?.toIntOrNull()
        val currentTxPower = current["TxPower"]?.toIntOrNull()
            ?: current["TransmitPower"]?.toIntOrNull()
        val currentRateLimit = current["RateLimit"]?.toIntOrNull()

        val diff = linkedMapOf<String, String>()
        if (desiredSsid != currentSsid) diff["ESSID"] = desiredSsid
        if (desiredEnabled != currentEnabled) diff["Enable"] = if (desiredEnabled) "1" else "0"
        if (desiredHidden != currentHidden) diff["ESSIDHideEnable"] = if (desiredHidden) "1" else "0"
        if (!normalizedDesiredChannel.equals(normalizedCurrentChannel, ignoreCase = true)) {
            diff["Channel"] = if (normalizedDesiredChannel == "Auto") "0" else normalizedDesiredChannel
        }
        if (currentMaxDevices == null || desiredMaxDevices != currentMaxDevices) {
            if (current.containsKey("MaxUserNum") || currentMaxDevices != desiredMaxDevices) {
                if (desiredMaxDevices != currentMaxDevices) diff["MaxUserNum"] = desiredMaxDevices.toString()
            }
        }
        if (currentTxPower != null && desiredTxPower != currentTxPower) {
            diff["TxPower"] = desiredTxPower.toString()
        }
        if (currentRateLimit != null && desiredRateLimit != currentRateLimit) {
            diff["RateLimit"] = desiredRateLimit.toString()
        } else if (currentRateLimit == null && desiredRateLimit > 0) {
            diff["RateLimit"] = desiredRateLimit.toString()
        }
        if (!newPassword.isNullOrEmpty()) {
            diff["KeyPassphrase"] = newPassword
        }

        if (diff.isEmpty()) return null

        // Preserve all existing non-secret fields (encryption/security mode, standard, view identity).
        val payload = linkedMapOf<String, String>()
        payload["IF_ACTION"] = "Apply"
        for ((k, v) in current) {
            if (k.equals("KeyPassphrase", ignoreCase = true) ||
                k.equals("PreSharedKey", ignoreCase = true) ||
                k.equals("WEPKey", ignoreCase = true) ||
                k.equals("IF_ERRORSTR", ignoreCase = true) ||
                k.equals("IF_ERRORID", ignoreCase = true)
            ) {
                continue
            }
            payload[k] = v
        }
        for ((k, v) in diff) {
            payload[k] = v
        }
        return payload
    }

    private fun verifyWifiInstance(
        actual: Map<String, String>,
        expectedSsid: String,
        expectedEnabled: Boolean,
        expectedHidden: Boolean,
        expectedChannel: String,
        expectedMaxDevices: Int,
        expectedTxPower: Int,
        expectedRateLimit: Int,
    ): Boolean {
        val actualSsid = actual["ESSID"] ?: actual["SSID"]
        if (actualSsid != null && actualSsid != expectedSsid) return false
        val actualEnabled = actual["Enable"]?.let { it == "1" }
        if (actualEnabled != null && actualEnabled != expectedEnabled) return false
        val actualHidden = (actual["ESSIDHideEnable"] ?: actual["Hidden"])?.let { it == "1" }
        if (actualHidden != null && actualHidden != expectedHidden) return false
        val rawCh = actual["Channel"]?.trim()
        if (rawCh != null) {
            val actualCh = if (rawCh.isEmpty() || rawCh == "0") "Auto" else rawCh
            val expCh = if (expectedChannel.equals("Auto", ignoreCase = true)) "Auto" else expectedChannel.trim()
            if (!actualCh.equals(expCh, ignoreCase = true)) return false
        }
        val actualMax = (actual["MaxUserNum"] ?: actual["MaxAssociations"])?.toIntOrNull()
        if (actualMax != null && actualMax != expectedMaxDevices) return false
        val actualPower = (actual["TxPower"] ?: actual["TransmitPower"])?.toIntOrNull()
        if (actualPower != null && actualPower != expectedTxPower) return false
        val actualRate = actual["RateLimit"]?.toIntOrNull()
        if (actualRate != null && actualRate != expectedRateLimit) return false
        return true
    }

    private fun ensureLoggedInLocked() {
        if (isLoggedIn && cookies.isNotEmpty()) return
        if (password.isBlank()) {
            throw IOException("لم يتم إدخال كلمة سر الراوتر في الإعدادات.")
        }

        val entryBody = httpGet("/?_type=loginData&_tag=login_entry")
        val loginToken = ZteH188aParser.extractToken(entryBody)
            ?: ZteH188aParser.extractToken(httpGet("/"))
            ?: throw IOException(
                "تعذر استخراج رمز الأمان (login token) من الراوتر. تم إلغاء تسجيل الدخول لمنع إرسال كلمة المرور بدون تشفير.",
            )

        val hashedPassword = ZteH188aParser.sha256Hex(password + loginToken)
        val loginParams = linkedMapOf(
            "action" to "login",
            "Username" to username.trim(),
            "Password" to hashedPassword,
            "Frm_Logintoken" to loginToken,
        )

        val cookiesBefore = cookies.toMap()
        val loginResp = httpPost("/?_type=loginData&_tag=login_entry", loginParams)
        val receivedNewCookie = cookies.any { (k, v) -> cookiesBefore[k] != v }

        when (val result = ZteH188aParser.parseLoginResult(loginResp, receivedNewCookie)) {
            ZteH188aParser.LoginResult.Success -> {
                isLoggedIn = true
            }
            ZteH188aParser.LoginResult.InvalidCredentials -> {
                isLoggedIn = false
                cookies.clear()
                throw IOException("اسم المستخدم أو كلمة سر الراوتر غير صحيحة.")
            }
            ZteH188aParser.LoginResult.Locked -> {
                isLoggedIn = false
                cookies.clear()
                throw IOException("الراوتر مقفل مؤقتًا بسبب محاولات دخول متكررة. انتظر قليلًا.")
            }
            is ZteH188aParser.LoginResult.Error -> {
                isLoggedIn = false
                cookies.clear()
                throw IOException("تعذر تسجيل الدخول: ${result.message}")
            }
        }
    }

    private suspend fun fetchMenuData(tag: String): String {
        val ts = System.currentTimeMillis()
        val body = httpGet("/?_type=menuData&_tag=$tag&_=$ts")
        if (ZteH188aParser.isSessionExpiredResponse(body, expectXmlParams = true)) {
            authMutex.withLock {
                isLoggedIn = false
                cookies.clear()
                ensureLoggedInLocked()
            }
            val retryBody = httpGet("/?_type=menuData&_tag=$tag&_=${System.currentTimeMillis()}")
            if (ZteH188aParser.isSessionExpiredResponse(retryBody, expectXmlParams = true)) {
                throw IOException("انتهت جلسة الراوتر وتعذر إعادة تسجيل الدخول.")
            }
            return retryBody
        }
        return body
    }

    private fun fetchSessionToken(tag: String): String? {
        val pageBody = httpGet("/?_type=menuView&_tag=$tag")
        return ZteH188aParser.extractToken(pageBody)
    }

    private suspend fun postMenuDataWithRetry(tag: String, fields: MutableMap<String, String>): String {
        fetchSessionToken(tag)?.let { fields["_sessionTmpToken"] = it }
        val response = httpPost("/?_type=menuData&_tag=$tag", fields)
        return when (val result = ZteH188aParser.parseActionResult(response)) {
            ZteH188aParser.ActionResult.Success -> response
            ZteH188aParser.ActionResult.SessionExpired -> {
                authMutex.withLock {
                    isLoggedIn = false
                    cookies.clear()
                    ensureLoggedInLocked()
                }
                fetchSessionToken(tag)?.let { fields["_sessionTmpToken"] = it }
                val retryResp = httpPost("/?_type=menuData&_tag=$tag", fields)
                when (val retryResult = ZteH188aParser.parseActionResult(retryResp)) {
                    ZteH188aParser.ActionResult.Success -> retryResp
                    ZteH188aParser.ActionResult.SessionExpired ->
                        throw IOException("انتهت جلسة الراوتر. حاول مرة أخرى.")
                    is ZteH188aParser.ActionResult.Error ->
                        throw IOException(retryResult.message)
                }
            }
            is ZteH188aParser.ActionResult.Error ->
                throw IOException(result.message)
        }
    }

    private fun httpGet(path: String, redirectDepth: Int = 0): String {
        val conn = (URL("$baseUrl$path").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = false
            setRequestProperty("Accept", "application/xml, text/html, */*")
            attachCookies(this)
        }
        return execute(conn, isPost = false, redirectDepth = redirectDepth)
    }

    private fun httpPost(path: String, form: Map<String, String>): String {
        val encoded = form.entries.joinToString("&") { (k, v) ->
            "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
        }
        val bytes = encoded.toByteArray(Charsets.UTF_8)
        val conn = (URL("$baseUrl$path").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = false
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
            setRequestProperty("X-Requested-With", "XMLHttpRequest")
            setFixedLengthStreamingMode(bytes.size)
            attachCookies(this)
        }
        conn.outputStream.use { it.write(bytes) }
        return execute(conn, isPost = true, redirectDepth = 0)
    }

    private fun attachCookies(conn: HttpURLConnection) {
        if (cookies.isNotEmpty()) {
            conn.setRequestProperty(
                "Cookie",
                cookies.entries.joinToString("; ") { "${it.key}=${it.value}" },
            )
        }
    }

    private fun execute(conn: HttpURLConnection, isPost: Boolean, redirectDepth: Int): String {
        return try {
            val code = conn.responseCode
            conn.headerFields["Set-Cookie"]?.forEach { rawCookie ->
                val pair = rawCookie.substringBefore(";").split("=", limit = 2)
                if (pair.size == 2) {
                    val name = pair[0].trim()
                    val value = pair[1].trim()
                    val expired = rawCookie.contains("Max-Age=0", ignoreCase = true) || value.isEmpty()
                    if (expired) {
                        cookies.remove(name)
                    } else if (name.isNotEmpty()) {
                        cookies[name] = value
                    }
                }
            }

            if (code in 300..399) {
                val location = conn.getHeaderField("Location")?.trim()
                if (isPost || location.isNullOrEmpty() || redirectDepth >= MAX_REDIRECTS) {
                    throw IOException(
                        "أرسل الراوتر إعادة توجيه غير متوقعة (HTTP $code). قد تكون الجلسة انتهت أو توجد صفحة دخول وسيطة.",
                    )
                }
                val resolved = runCatching { URI(baseUrl).resolve(location) }.getOrNull()
                    ?: throw IOException("أرسل الراوتر رابط إعادة توجيه غير صالح (HTTP $code).")
                val targetHost = resolved.host?.trim().orEmpty()
                val targetScheme = resolved.scheme?.lowercase().orEmpty()
                val targetPort = if (resolved.port == -1) 80 else resolved.port
                if (targetScheme != "http" || targetHost != cleanGatewayIp || targetPort != 80) {
                    throw IOException(
                        "تم رفض إعادة توجيه خارج الراوتر ($code → $targetHost) لأسباب أمنية.",
                    )
                }
                val nextPath = buildString {
                    append(resolved.rawPath?.ifEmpty { "/" } ?: "/")
                    if (!resolved.rawQuery.isNullOrEmpty()) {
                        append('?').append(resolved.rawQuery)
                    }
                }
                conn.disconnect()
                return httpGet(nextPath, redirectDepth = redirectDepth + 1)
            }

            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.use { readBoundedUtf8(it, MAX_RESPONSE_BYTES) }.orEmpty()
            if (code >= 400) {
                throw IOException("استجابة خطأ من الراوتر (HTTP $code)")
            }
            body
        } finally {
            conn.disconnect()
        }
    }

    private fun readBoundedUtf8(stream: java.io.InputStream, maxBytes: Int): String {
        val buffer = ByteArray(8 * 1024)
        val out = ByteArrayOutputStream()
        var total = 0
        while (true) {
            val read = stream.read(buffer)
            if (read == -1) break
            total += read
            if (total > maxBytes) {
                throw IOException("حجم استجابة الراوتر أكبر من الحد المسموح.")
            }
            out.write(buffer, 0, read)
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private inline fun <T> safeResult(block: () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(IOException(describeNetworkError(e, cleanGatewayIp), e))
    }

    private fun <T> Result<T>.rethrowCancellation(): Result<T> {
        val ex = exceptionOrNull()
        if (ex is CancellationException) throw ex
        return this
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 4_000
        private const val READ_TIMEOUT_MS = 6_000
        private const val SNAPSHOT_OVERALL_TIMEOUT_MS = 25_000L
        private const val MAX_RESPONSE_BYTES = 2 * 1024 * 1024
        private const val MAX_REDIRECTS = 2

        fun describeNetworkError(error: Throwable, gatewayIp: String): String = when (error) {
            is SocketTimeoutException -> "الراوتر ($gatewayIp) لا يستجيب — انتهت مهلة الاتصال. تأكد من اتصالك بشبكة الواي فاي."
            is NoRouteToHostException, is UnknownHostException -> "تعذر الوصول للشبكة المحلية ($gatewayIp). تأكد أن الهاتف متصل بواي فاي الراوتر وليس بيانات الموبايل."
            is ConnectException -> "تم رفض الاتصال من ($gatewayIp). تأكد من صحة عنوان البوابة وأن واجهة الويب مفعّلة."
            is IllegalArgumentException -> error.message ?: "قيمة غير صالحة."
            else -> error.message?.takeIf { it.isNotBlank() } ?: "خطأ غير متوقع أثناء الاتصال بالراوتر."
        }
    }

    private data class RawSnapshotXml(
        val devXml: String?,
        val wanXml: String?,
        val dslXml: String?,
        val wifiXml: String?,
        val devListXml: String?,
        val dhcpXml: String?,
        val macFilterXml: String?,
    )
}
