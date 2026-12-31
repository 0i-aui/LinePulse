package com.ahmedsameh.routerh188a.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.IOException

/**
 * Real client for Vodafone Egypt ZTE ZXHN H188A (firmware
 * H188A V2.1.1P9N3_VDF), rebuilt on the protocol proven by the owner's
 * browser capture. See ZteRouterSession for transport/session rules and
 * docs/COMPATIBILITY.md for what is/isn't proven.
 *
 * Read-only policy (0.9.1): read-only for router configuration. Firmware gate
 * first — a missing or different SoftwareVer/HardwareVer means "unsupported",
 * and router writes stay disabled until verified on the real router.
 */
class ZteH188aClient(
    private val gatewayIp: String,
    private val username: String,
    passwordProvider: () -> String,
    pinProvider: () -> String? = { null },
    pinSaver: (String) -> Unit = {},
    writesEnabledFlag: Boolean = false,
    sessionOverride: ZteRouterSession? = null,
    private val snapshotTimeoutMs: Long = SNAPSHOT_OVERALL_TIMEOUT_MS,
) : RouterClient {

    private val cleanGatewayIp: String = gatewayIp.trim()

    private val session: ZteRouterSession = sessionOverride ?: ZteRouterSession(
        baseUrl = "https://$cleanGatewayIp",
        username = username,
        passwordProvider = passwordProvider,
        pinProvider = pinProvider,
        pinSaver = pinSaver,
        enforcePinning = true,
    )

    override val writesEnabled: Boolean = writesEnabledFlag

    init {
        require(sessionOverride != null || RouterConnectionSettings.isPrivateGatewayIp(cleanGatewayIp)) {
            "عنوان البوابة يجب أن يكون عنوان شبكة محلية خاص (مثل 192.168.1.1 أو 10.0.0.1)."
        }
    }

    /** Clears a latched auth failure on explicit user action (respects active router lockout timer). */
    fun resetAuthFailure() {
        session.resetAuthFailure()
    }

    /** Returns a names-only LTR diagnostics report (no secrets, tokens, MACs, SSIDs, or IPs). */
    fun diagnosticsReport(): String = session.formatDiagnosticsReport()

    override suspend fun snapshot(): RouterSnapshot = withContext(Dispatchers.IO) {
        session.serialized {
            session.withSnapshotReloginBudget {
                val sectionErrors = linkedMapOf<String, String>()
                val sectionStates = linkedMapOf(
                    "dsl" to SectionState.UNKNOWN,
                    "wanConfig" to SectionState.UNKNOWN,
                    "wifi_status" to SectionState.UNKNOWN,
                    "wifi_radio" to SectionState.UNKNOWN,
                    "devices" to SectionState.UNKNOWN,
                    "dns" to SectionState.UNKNOWN,
                )

                var info: Map<String, String> = emptyMap()
                var dslXml: String? = null
                var wanCfgXml: String? = null
                var wifiXml: String? = null
                var radioXml: String? = null
                var devicesXml: String? = null
                var dhcpXml: String? = null
                var firewallXml: String? = null
                var aclPolicyXml: String? = null
                var aclRulesXml: String? = null
                var currentSectionKey: String? = null
                var timedOut = false

                session.resetSectionDiagnostics()
                val unsupportedViews = mutableSetOf<String>()

                suspend fun section(key: String, block: suspend () -> String): String? {
                    currentSectionKey = key
                    return try {
                        val value = block()
                        sectionStates[key] = SectionState.LOADED
                        value
                    } catch (e: ZteRouterSession.ViewUnsupportedException) {
                        sectionStates[key] = SectionState.UNSUPPORTED
                        sectionErrors[key] = e.message ?: "هذا القسم غير مدعوم على إصدار الفيرموير الحالي."
                        null
                    } catch (e: ZteRouterSession.RouterAuthException) {
                        sectionStates[key] = SectionState.FAILED
                        if (e.shouldLatch) {
                            throw e
                        }
                        sectionErrors[key] = "انتهت جلسة الراوتر مجددًا؛ تعذرت قراءة هذا القسم."
                        null
                    } catch (e: TimeoutCancellationException) {
                        sectionStates[key] = SectionState.FAILED
                        sectionErrors[key] = formatSnapshotTimeoutMessage(snapshotTimeoutMs)
                        throw e
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        sectionStates[key] = SectionState.FAILED
                        sectionErrors[key] = describeNetworkError(e, cleanGatewayIp)
                        null
                    } finally {
                        currentSectionKey = null
                    }
                }

                suspend fun fetchWithFallbacks(
                    candidates: List<Pair<String, String>>,
                ): String {
                    val discoveredViews = session.getDiscoveredViewIds().toSet()
                    val tried = mutableSetOf<Pair<String, String>>()
                    var firstError: Exception? = null
                    var sawUnsupported: ZteRouterSession.ViewUnsupportedException? = null

                    // Primary candidate is always tried first.
                    val ordered = buildList {
                        if (candidates.isNotEmpty()) add(candidates.first())
                        for (candidate in candidates.drop(1)) {
                            val (viewTag, dataTag) = candidate
                            if (discoveredViews.isEmpty() || viewTag in discoveredViews) {
                                add(candidate)
                            } else {
                                // Also include if the primary view itself exposes the data tag.
                                val primaryView = candidates.firstOrNull()?.first
                                if (primaryView != null) {
                                    val luaTags = session.getDiscoveredLuaTags(primaryView)
                                    if (luaTags.any { it == dataTag || it.startsWith("${dataTag.substringBefore('&')}&") }) {
                                        add(primaryView to dataTag)
                                    }
                                }
                            }
                        }
                    }

                    for ((idx, pair) in ordered.withIndex()) {
                        if (!tried.add(pair)) continue
                        val (viewTag, dataTag) = pair
                        if (viewTag in unsupportedViews) continue
                        // Only try fallbacks when the primary returned ViewUnsupportedException (404 / alive-timeout),
                        // or when the router itself listed this exact view/data tag in discovery.
                        if (idx > 0 && sawUnsupported == null) break
                        try {
                            return session.fetchSection(viewTag, dataTag)
                        } catch (e: ZteRouterSession.ViewUnsupportedException) {
                            if (e.message?.contains("غير مدعوم") == true || e.message?.contains("404") == true) {
                                unsupportedViews += viewTag
                            }
                            if (sawUnsupported == null) sawUnsupported = e
                            if (firstError == null) firstError = e
                        } catch (e: ZteRouterSession.RouterAuthException) {
                            throw e
                        } catch (e: TimeoutCancellationException) {
                            throw e
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            if (firstError == null) firstError = e
                            if (idx == 0) throw e
                        }
                    }
                    throw firstError ?: ZteRouterSession.ViewUnsupportedException(
                        candidates.firstOrNull()?.first.orEmpty(),
                    )
                }

                try {
                    withTimeout(snapshotTimeoutMs) {
                        info = requireSupportedInfo()
                        session.ensureLoggedIn()

                        // Sequential on purpose: the router Lua httpd handles one
                        // slow page at a time; parallelism caused session drops.
                        dslXml = section("dsl") {
                            fetchWithFallbacks(
                                listOf(
                                    "dslWanStatus" to "dsl_interface_status_lua.lua",
                                    "dslWanStatus" to "wan_internetstatus_lua.lua&TypeUplink=1&pageType=1",
                                    "ethWanStatus" to "wan_internetstatus_lua.lua&TypeUplink=2&pageType=1",
                                    "statusMgr" to "devmgr_statusmgr_lua.lua",
                                ),
                            )
                        }
                        wanCfgXml = section("wanConfig") {
                            fetchWithFallbacks(
                                listOf(
                                    "wan_dsluser_config" to "wan_dsluser_config_lua.lua",
                                    "dslWanStatus" to "wan_internetstatus_lua.lua&TypeUplink=1&pageType=1",
                                    "ethWanStatus" to "wan_internetstatus_lua.lua&TypeUplink=2&pageType=1",
                                ),
                            )
                        }
                        wifiXml = section("wifi_status") {
                            fetchWithFallbacks(
                                listOf(
                                    "localNetStatus" to "wlan_status_lua.lua",
                                    "wlanBasic" to "wlan_sssidconf_lua.lua",
                                    "wlanBasic" to "wlan_wlansssidconf_lua.lua",
                                    "wlanBasic" to "wlan_wlanssidconf_lua.lua",
                                    "wlanConfig" to "wlan_status_lua.lua",
                                    "wlanConfig" to "wlan_wlansssidconf_lua.lua",
                                    "wlanConfig" to "wlan_wlanssidconf_lua.lua",
                                ),
                            )
                        }
                        radioXml = section("wifi_radio") {
                            fetchWithFallbacks(
                                listOf(
                                    "wlanBasic" to "wlan_basiconoff_lua.lua",
                                    "wlanBasic" to "wlan_wlanbasiconoff_lua.lua",
                                    "wlanConfig" to "wlan_basiconoff_lua.lua",
                                    "wlanConfig" to "wlan_wlanbasiconoff_lua.lua",
                                ),
                            )
                        }
                        devicesXml = section("devices") {
                            fetchWithFallbacks(
                                listOf(
                                    "lanMgrIpv4" to "dhcp4s_dhcphostinfo_m.lua",
                                    "localNetStatus" to "accessdev_ssiddev_lua.lua",
                                    "localNetStatus" to "accessdev_landevs_lua.lua",
                                    "homePage" to "wlan_homepage_lua.lua&InstNum=5",
                                    "homePage" to "accessdev_homepage_lua.lua&InstNum=6",
                                ),
                            )
                        }
                        dhcpXml = section("dns") {
                            fetchWithFallbacks(
                                listOf(
                                    "lanMgrIpv4" to "dhcp4s_dhcpbasiccfg_lua.lua",
                                    "lanMgrIpv4" to "Localnet_LanMgrIpv4_DHCPBasicCfg_lua.lua",
                                ),
                            )
                        }

                        // Optional HAR-verified read-only extras: never fail or trigger
                        // partial-error banners on firmware variants lacking these views.
                        suspend fun optionalSection(viewTag: String, dataTag: String): String? = try {
                            session.fetchSection(viewTag, dataTag)
                        } catch (e: ZteRouterSession.RouterAuthException) {
                            if (e.shouldLatch) throw e
                            null
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            null
                        }

                        val discoveredViews = session.getDiscoveredViewIds().toSet()
                        if (discoveredViews.isEmpty() || "homePage" in discoveredViews) {
                            firewallXml = optionalSection("homePage", "firewall_homepage_lua.lua")
                        }
                        if (discoveredViews.isEmpty() || "wlanAdvanced" in discoveredViews) {
                            aclPolicyXml = optionalSection("wlanAdvanced", "wlan_macfilteraclpolicy_lua.lua")
                            aclRulesXml = optionalSection("wlanAdvanced", "wlanadvanced_aclrule_lua.lua")
                        }
                    }
                } catch (_: TimeoutCancellationException) {
                    timedOut = true
                    val timeoutMessage = formatSnapshotTimeoutMessage(snapshotTimeoutMs)
                    currentSectionKey?.let { key ->
                        if (sectionStates[key] != SectionState.LOADED) {
                            sectionStates[key] = SectionState.FAILED
                            sectionErrors[key] = timeoutMessage
                        }
                    }
                    sectionErrors[TIMEOUT_SECTION_KEY] = timeoutMessage
                }

                val loaded = listOf(dslXml, wifiXml, devicesXml, dhcpXml).count { it != null }
                if (loaded == 0) {
                    val first = if (timedOut) {
                        formatSnapshotTimeoutMessage(snapshotTimeoutMs)
                    } else {
                        sectionErrors.values.firstOrNull()
                            ?: "تعذر قراءة أي بيانات من الراوتر."
                    }
                    val failedKeys = sectionErrors.keys.filter { it != TIMEOUT_SECTION_KEY }
                    val suffix = if (failedKeys.isNotEmpty()) {
                        " [${failedKeys.joinToString(", ")}]"
                    } else {
                        ""
                    }
                    throw IOException(first + suffix)
                }

                val dslRawStatus = dslXml?.let { ZteH188aParser.parseFlatParams(it)["Status"] }
                val status = ZteH188aParser.parseStatus(info, cleanGatewayIp, dslRawStatus)
                val dsl = if (dslXml != null) {
                    ZteH188aParser.parseDslInfo(
                        dslXml!!,
                        wanCfgXml?.let { ZteH188aParser.parseXdslMode(it) },
                    )
                } else {
                    DslInfo(
                        lineStatus = RouterSnapshot.ABSENT_VALUE,
                        downstreamMbps = 0.0,
                        upstreamMbps = 0.0,
                        attenuationDb = 0.0,
                        noiseMarginDb = 0.0,
                        modulation = RouterSnapshot.ABSENT_VALUE,
                        hasDownstreamRate = false,
                        hasUpstreamRate = false,
                        hasMaxDownstreamRate = false,
                        hasMaxUpstreamRate = false,
                        hasAttenuation = false,
                        hasUpstreamAttenuation = false,
                        hasNoiseMargin = false,
                        hasUpstreamNoiseMargin = false,
                        hasCrcErrors = false,
                    )
                }
                val wifi = if (wifiXml != null) {
                    ZteH188aParser.parseWifiSettings(wifiXml!!, radioXml.orEmpty())
                } else {
                    WifiSettings(ssid = "--", band = "--", enabled = false)
                }
                val devices = devicesXml?.let { ZteH188aParser.parseDevices(it) } ?: emptyList()
                val dnsInfo = dhcpXml?.let { ZteH188aParser.parseDnsInfo(it) }
                val firewallInfo = firewallXml?.let { ZteH188aParser.parseFirewallInfo(it) }
                val wifiAclPolicies = aclPolicyXml?.let { ZteH188aParser.parseWifiAclPolicies(it) }.orEmpty()
                val wifiAclRules = aclRulesXml?.let { ZteH188aParser.parseWifiAclRules(it) }.orEmpty()

                RouterSnapshot(
                    status = status,
                    wifi = wifi,
                    devices = devices,
                    dsl = dsl,
                    primaryDns = dnsInfo?.primary ?: "--",
                    secondaryDns = dnsInfo?.secondary ?: "--",
                    dnsSource = dnsInfo?.source,
                    firewall = firewallInfo,
                    wifiAclPolicies = wifiAclPolicies,
                    wifiAclRules = wifiAclRules,
                    sectionErrors = sectionErrors.toMap(),
                    sectionStates = sectionStates.toMap(),
                )
            }
        }
    }

    override suspend fun testConnection(): Result<RouterStatus> = withContext(Dispatchers.IO) {
        safeResult {
            session.serialized {
                val info = requireSupportedInfo()
                session.ensureLoggedIn()
                ZteH188aParser.parseStatus(info, cleanGatewayIp, dslStatusRaw = null)
            }
        }
    }

    override suspend fun updateWifi(update: WifiUpdate): Result<Unit> =
        updateWifiWithReport(update).map { Unit }

    override suspend fun updateWifiWithReport(update: WifiUpdate): Result<WifiSaveOutcome> =
        withContext(Dispatchers.IO) {
            safeResult {
                // Validation first — before any network traffic (tested).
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
                throw IOException(WIFI_WRITE_UNPROVEN_MESSAGE)
            }
        }

    override suspend fun updateDns(primary: String, secondary: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            safeResult {
                applyDnsInternal(primary, secondary)
                Unit
            }
        }

    /**
     * Prepared DNS write used by the NextDNS apply/restore flow: applies
     * the given servers and returns the previously reported DNS info so
     * the caller can restore it. In the beta it always fails closed with
     * [BETA_WRITES_MESSAGE]; the logic itself is fake-server tested.
     */
    suspend fun applyDnsAndGetPrevious(primary: String, secondary: String): Result<ZteH188aParser.DnsInfo> =
        withContext(Dispatchers.IO) {
            safeResult { applyDnsInternal(primary, secondary) }
        }

    suspend fun restoreDns(previousPrimary: String, previousSecondary: String): Result<Unit> =
        updateDns(previousPrimary, previousSecondary)

    private suspend fun applyDnsInternal(primary: String, secondary: String): ZteH188aParser.DnsInfo {
        val p = primary.trim()
        val s = secondary.trim()
        if (!NetworkValidators.isValidIpv4(p) || (s.isNotEmpty() && !NetworkValidators.isValidIpv4(s))) {
            throw IllegalArgumentException("عنوان DNS غير صالح. استخدم صيغة IPv4 مثل 1.1.1.1")
        }
        return session.serialized {
            if (!writesEnabled) throw IOException(BETA_WRITES_MESSAGE)
            requireSupportedInfo()
            session.ensureLoggedIn()

            val current = ZteH188aParser.parseDnsInfo(
                session.fetchSection("lanMgrIpv4", "dhcp4s_dhcpbasiccfg_lua.lua"),
            )
            val instId = current.instId?.takeIf { it.isNotBlank() }
                ?: throw IOException("تعذر قراءة معرّف إعدادات DHCP (_InstID) من الراوتر؛ تم إيقاف التعديل للأمان.")
            // Prepared body shape (UI fields from lanMgrIpv4 + IF_ACTION).
            // The exact POST was NOT captured, so this path stays disabled
            // in the beta and is only exercised against the fake server.
            val fields = linkedMapOf(
                "IF_ACTION" to "Apply",
                "_InstID" to instId,
                "ServerEnable" to if (current.serverEnabled == false) "0" else "1",
                "DNSServer1" to p,
                "DNSServer2" to s,
                "DnsServerSource" to (current.source ?: "0"),
            )
            val after = try {
                session.postSection(
                    viewTag = "lanMgrIpv4",
                    dataTag = "dhcp4s_dhcpbasiccfg_lua.lua",
                    params = fields,
                    resendOnExpired = false,
                )
                ZteH188aParser.parseDnsInfo(
                    session.fetchSection("lanMgrIpv4", "dhcp4s_dhcpbasiccfg_lua.lua"),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val reread = runCatching {
                    ZteH188aParser.parseDnsInfo(
                        session.fetchSection("lanMgrIpv4", "dhcp4s_dhcpbasiccfg_lua.lua"),
                    )
                }.getOrNull()
                if (reread == null) {
                    throw IOException(
                        "تعذر التحقق من حالة DNS بعد إرسال التعديل (${e.message ?: "خطأ غير معروف"}). " +
                            "حالة الراوتر غير معروفة — تحقق من صفحة الراوتر يدويًا.",
                        e,
                    )
                }
                val prevSec = current.secondary.takeUnless { it == RouterSnapshot.ABSENT_VALUE }.orEmpty()
                val rereadSec = reread.secondary.takeUnless { it == RouterSnapshot.ABSENT_VALUE }.orEmpty()
                if (reread.primary != current.primary || rereadSec != prevSec) {
                    val rollbackNote = attemptDnsRollback(instId, current)
                    throw IOException(
                        "حدث خطأ بعد إرسال DNS (${e.message ?: "خطأ غير معروف"})، لكن الراوتر غيّر القيم إلى " +
                            "(${reread.primary} / ${reread.secondary}). $rollbackNote",
                        e,
                    )
                }
                throw IOException(
                    "فشل تعديل DNS (${e.message ?: "خطأ غير معروف"}). أعدنا القراءة ولم تتغير إعدادات الراوتر.",
                    e,
                )
            }
            val primaryMatches = after.primary == p
            val secondaryMatches = if (s.isEmpty()) {
                after.secondary.isEmpty() || after.secondary == RouterSnapshot.ABSENT_VALUE
            } else {
                after.secondary == s
            }
            if (!primaryMatches || !secondaryMatches) {
                val rollbackNote = attemptDnsRollback(instId, current)
                throw IOException(
                    "أرسلنا DNS ($p / ${s.ifEmpty { "--" }})، لكن الراوتر يعرض حاليًا " +
                        "(${after.primary} / ${after.secondary}) — لم يتم تأكيد التغيير. $rollbackNote",
                )
            }
            current
        }
    }

    private suspend fun attemptDnsRollback(instId: String, previous: ZteH188aParser.DnsInfo): String {
        if (!NetworkValidators.isValidIpv4(previous.primary)) {
            return "تعذرت الاستعادة التلقائية لعدم توفر قيمة سابقة صالحة."
        }
        val prevSecondary = previous.secondary.takeUnless { it == RouterSnapshot.ABSENT_VALUE }.orEmpty()
        return runCatching {
            val rollbackFields = linkedMapOf(
                "IF_ACTION" to "Apply",
                "_InstID" to instId,
                "ServerEnable" to if (previous.serverEnabled == false) "0" else "1",
                "DNSServer1" to previous.primary,
                "DNSServer2" to prevSecondary,
                "DnsServerSource" to (previous.source ?: "0"),
            )
            session.postSection(
                viewTag = "lanMgrIpv4",
                dataTag = "dhcp4s_dhcpbasiccfg_lua.lua",
                params = rollbackFields,
                resendOnExpired = false,
            )
            val verified = ZteH188aParser.parseDnsInfo(
                session.fetchSection("lanMgrIpv4", "dhcp4s_dhcpbasiccfg_lua.lua"),
            )
            val verifiedPrevSecondary = verified.secondary.takeUnless { it == RouterSnapshot.ABSENT_VALUE }.orEmpty()
            if (verified.primary == previous.primary && verifiedPrevSecondary == prevSecondary) {
                "تمت استعادة DNS السابق (${previous.primary}) وتأكيده."
            } else {
                "فشل تأكيد الاستعادة التلقائية؛ تحقق من صفحة الراوتر يدويًا."
            }
        }.getOrElse {
            "تعذرت الاستعادة التلقائية؛ تحقق من صفحة الراوتر يدويًا."
        }
    }

    override suspend fun setDeviceBlocked(macAddress: String, blocked: Boolean): Result<Unit> =
        withContext(Dispatchers.IO) {
            safeResult {
                if (!NetworkValidators.isValidMac(macAddress)) {
                    throw IllegalArgumentException("صيغة MAC Address غير صالحة (مثال: AA:BB:CC:DD:EE:FF).")
                }
                // The capture proves the policy POST shape but not the
                // slot-to-MAC mapping inside Alias, and the current
                // phone must never be blocked by a guess. Fail closed locally.
                throw IOException(
                    if (writesEnabled) MAC_WRITE_UNPROVEN_MESSAGE else BETA_WRITES_MESSAGE,
                )
            }
        }

    override suspend fun reboot(): Result<Unit> = withContext(Dispatchers.IO) {
        safeResult {
            throw IOException(REBOOT_UNPROVEN_MESSAGE)
        }
    }

    override suspend fun logout(): Result<Unit> = withContext(Dispatchers.IO) {
        safeResult {
            session.serialized { session.logout() }
        }
    }

    // ------------------------------------------------------------------ gate

    private suspend fun requireSupportedInfo(): Map<String, String> {
        val info = try {
            session.fetchGateInfo()
        } catch (e: CancellationException) {
            session.discardPendingPin()
            throw e
        } catch (e: Exception) {
            session.discardPendingPin()
            throw e
        }
        if (!ZteH188aParser.isSupportedDevice(info)) {
            session.discardPendingPin()
            throw IOException(UNSUPPORTED_MESSAGE)
        }
        session.commitPendingPin()
        return info
    }

    // ------------------------------------------------------------------ misc

    private inline fun <T> safeResult(block: () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(IOException(describeNetworkError(e, cleanGatewayIp), e))
    }

    companion object {
        const val SNAPSHOT_OVERALL_TIMEOUT_MS = 90_000L
        const val TIMEOUT_SECTION_KEY = "timeout"

        fun formatSnapshotTimeoutMessage(timeoutMs: Long = SNAPSHOT_OVERALL_TIMEOUT_MS): String {
            val seconds = (timeoutMs / 1000L).coerceAtLeast(1L)
            return "انتهت مهلة قراءة بيانات الراوتر ($seconds ثانية)."
        }

        const val UNSUPPORTED_MESSAGE =
            "هذا التطبيق يدعم راوتر Vodafone ZTE ZXHN H188A بفيرموير H188A V2.1.1P9N3_VDF فقط. " +
                "الراوتر المتصل به مختلف أو لم يرجع بيانات الفيرموير، لذلك التطبيق في وضع القراءة فقط ولن يكتب أي إعدادات."

        const val BETA_WRITES_MESSAGE =
            "التعديلات على الراوتر غير مفعّلة في نسخة البيتا (قراءة فقط). " +
                "ستُفعّل الكتابات المثبتة في الإصدار المستقر بعد تأكيدها على جهازك."

        const val WIFI_WRITE_UNPROVEN_MESSAGE =
            "حفظ إعدادات الواي فاي غير مفعّل بعد: لم يتم إثبات طريقة الحفظ من واجهة الراوتر بعد. " +
                "البيتا تعرض الإعدادات الحالية كما يقرأها الراوتر فقط."

        const val MAC_WRITE_UNPROVEN_MESSAGE =
            "حظر الأجهزة غير مفعّل بعد: لم يتم إثبات ربط خانات السياسة بعناوين MAC بما يكفي للأمان. " +
                "لن يتم حظر أي جهاز بالتخمين."

        const val REBOOT_UNPROVEN_MESSAGE =
            "إعادة تشغيل الراوتر من التطبيق غير مفعّلة في البيتا لأن طلبها لم يثبت بعد من الالتقاط. " +
                "أعد التشغيل من صفحة الراوتر في المتصفح عند الحاجة."

        /** Kept for existing call sites; delegates to the session mapping. */
        fun describeNetworkError(error: Throwable, gatewayIp: String): String =
            ZteRouterSession.describeNetworkError(error, gatewayIp)

        /**
         * Test-only factory: plain HTTP to a local fake router, pinning
         * off. Production code must use the primary constructor.
         */
        internal fun forTest(
            baseUrl: String,
            username: String,
            password: String,
            writesEnabled: Boolean = false,
            snapshotTimeoutMs: Long = SNAPSHOT_OVERALL_TIMEOUT_MS,
            nowMsProvider: () -> Long = { System.currentTimeMillis() },
        ): ZteH188aClient {
            val host = java.net.URI(baseUrl.trim()).host
            require(host == "127.0.0.1" || host == "localhost") {
                "forTest only allows loopback hosts."
            }
            val session = ZteRouterSession(
                baseUrl = baseUrl,
                username = username,
                passwordProvider = { password },
                enforcePinning = false,
                nowMsProvider = nowMsProvider,
            )
            return ZteH188aClient(
                gatewayIp = "127.0.0.1",
                username = username,
                passwordProvider = { password },
                writesEnabledFlag = writesEnabled,
                sessionOverride = session,
                snapshotTimeoutMs = snapshotTimeoutMs,
            )
        }
    }
}
