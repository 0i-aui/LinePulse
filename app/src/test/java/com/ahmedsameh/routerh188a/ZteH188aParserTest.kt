package com.ahmedsameh.routerh188a

import com.ahmedsameh.routerh188a.data.NetworkDiagnostics
import com.ahmedsameh.routerh188a.data.SecureCredentialsStore
import com.ahmedsameh.routerh188a.data.ZteH188aParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Parser tests use synthetic fixtures that mirror the *structure* of the
 * owner's router capture. Every value here is invented; no captured
 * secret (passwords, tokens, serials, keys) appears in this file.
 */
class ZteH188aParserTest {

    private fun xml(vararg pairs: Pair<String, String>): String =
        pairs.joinToString("") { (n, v) -> "<ParaName>$n</ParaName><ParaValue>$v</ParaValue>" }

    private fun instance(id: String, vararg pairs: Pair<String, String>): String =
        "<Instance>" + xml("_InstID" to id, *pairs) + "</Instance>"

    @Test
    fun sha256Hex_matchesKnownVector() {
        assertEquals(
            "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824",
            ZteH188aParser.sha256Hex("hello"),
        )
    }

    @Test
    fun sha256Hex_ofEmptyString() {
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            ZteH188aParser.sha256Hex(""),
        )
    }

    @Test
    fun extractAjaxRootToken_readsXmlToken() {
        val body = "<ajax_response_xml_root>123456789</ajax_response_xml_root>"
        assertEquals("123456789", ZteH188aParser.extractAjaxRootToken(body))
        assertNull(ZteH188aParser.extractAjaxRootToken("<other/>"))
    }

    @Test
    fun extractSessionTmpToken_decodesHexEscapes() {
        // "\x31\x32\x33" encodes "123"
        val html = """<script>var _sessionTmpToken = "\x31\x32\x33\x34";</script>"""
        assertEquals("1234", ZteH188aParser.extractSessionTmpToken(html))
    }

    @Test
    fun extractSessionTmpToken_plainFallback() {
        val html = """<script>_sessionTmpToken = "987654321";</script>"""
        assertEquals("987654321", ZteH188aParser.extractSessionTmpToken(html))
    }

    @Test
    fun extractSessionTmpToken_absentReturnsNull() {
        assertNull(ZteH188aParser.extractSessionTmpToken("<html>no token here</html>"))
    }

    @Test
    fun extractPublicKeyPem_normalizesLiteralBackslashN() {
        val js = """var key = "-----BEGIN PUBLIC KEY-----\nMIIBIjANBg==\n-----END PUBLIC KEY-----";"""
        val pem = ZteH188aParser.extractPublicKeyPem(js)
        assertTrue(pem != null)
        assertTrue(pem!!.contains("\nMIIBIjANBg==\n"))
        assertNull(ZteH188aParser.extractPublicKeyPem("no key here"))
    }

    @Test
    fun parseLoginJson_readsStringsNumbersAndBooleans() {
        val json = """{"sess_token":"424242","login_need_refresh":true,"lockingTime":0}"""
        val parsed = ZteH188aParser.parseLoginJson(json)
        assertEquals("424242", parsed["sess_token"])
        assertEquals("true", parsed["login_need_refresh"])
        assertEquals("0", parsed["lockingTime"])
    }

    @Test
    fun parseFlatParams_firstOccurrenceWinsAndDecodesEntities() {
        val body = xml("ESSID" to "First&amp;One", "ESSID" to "Second")
        val flat = ZteH188aParser.parseFlatParams(body)
        assertEquals("First&One", flat["ESSID"])
    }

    @Test
    fun firmwareGate_requiresBothMarkers() {
        val ok = mapOf(
            "SoftwareVer" to "xxx H188A V2.1.1P9N3_VDF yyy",
            "HardwareVer" to "V2.1.1",
        )
        assertTrue(ZteH188aParser.isSupportedDevice(ok))
        assertFalse(
            ZteH188aParser.isSupportedDevice(ok + ("SoftwareVer" to "something else")),
        )
        assertFalse(ZteH188aParser.isSupportedDevice(emptyMap()))
        assertFalse(
            ZteH188aParser.isSupportedDevice(ok - "HardwareVer"),
        )
    }

    @Test
    fun parseStatus_zeroWanIpShownAsAbsent() {
        val info = mapOf(
            "SoftwareVer" to "H188A V2.1.1P9N3_VDF",
            "IPAddress" to "0.0.0.0",
            "SysUpTime" to "3723",
            "SerialNumber" to "SYNTH123456",
        )
        val status = ZteH188aParser.parseStatus(info, "192.168.1.1", dslStatusRaw = "Showtime")
        assertEquals("--", status.wanIp)
        assertEquals("--", status.wanIpMasked)
        assertEquals("Showtime", status.connectionState)
        assertEquals("1h 2m", status.uptime)
    }

    @Test
    fun maskIp_onlyMasksValidIpv4() {
        assertEquals("192.•••.•••.7", ZteH188aParser.maskIp("192.168.1.7"))
        assertEquals("not-an-ip", ZteH188aParser.maskIp("not-an-ip"))
        assertEquals("999.1.1.1", ZteH188aParser.maskIp("999.1.1.1"))
        assertEquals("1.2.3", ZteH188aParser.maskIp("1.2.3"))
    }

    @Test
    fun parseDslInfo_convertsUnitsAndKeepsRawModulation() {
        val body = instance(
            "DEV.DSL",
            "Status" to "Showtime",
            "Downstream_current_rate" to "51234",
            "Upstream_current_rate" to "10240",
            "Downstream_max_rate" to "80000",
            "Upstream_max_rate" to "20000",
            "Downstream_noise_margin" to "145",
            "Upstream_noise_margin" to "120",
            "Downstream_attenuation" to "25",
            "Upstream_attenuation" to "180",
            "DownCrc_errors" to "7",
        )
        val dsl = ZteH188aParser.parseDslInfo(body, modulationRaw = "VDSL2 Annex B")
        assertEquals("Showtime", dsl.lineStatus)
        assertEquals(51.2, dsl.downstreamMbps, 0.001)
        assertEquals(10.2, dsl.upstreamMbps, 0.001)
        assertEquals(80.0, dsl.maxDownstreamMbps, 0.001)
        assertEquals(14.5, dsl.noiseMarginDb, 0.001)
        assertEquals(2.5, dsl.attenuationDb, 0.001)
        assertEquals(18.0, dsl.upstreamAttenuationDb, 0.001)
        assertEquals(7, dsl.crcErrors)
        assertEquals("VDSL2 Annex B", dsl.modulation)
    }

    @Test
    fun parseStatus_doesNotInventModel() {
        val info = mapOf("SoftwareVer" to "H188A V2.1.1P9N3_VDF")
        val status = ZteH188aParser.parseStatus(info, "192.168.1.1", dslStatusRaw = null)
        assertEquals("--", status.model)
    }

    @Test
    fun parseDslInfo_missingFieldsAreFlaggedNotInvented() {
        val dsl = ZteH188aParser.parseDslInfo("<Instance></Instance>")
        assertEquals("--", dsl.lineStatus)
        assertEquals("--", dsl.modulation)
        assertFalse(dsl.hasDownstreamRate)
        assertFalse(dsl.hasUpstreamRate)
        assertFalse(dsl.hasMaxDownstreamRate)
        assertFalse(dsl.hasMaxUpstreamRate)
        assertFalse(dsl.hasNoiseMargin)
        assertFalse(dsl.hasUpstreamNoiseMargin)
        assertFalse(dsl.hasAttenuation)
        assertFalse(dsl.hasUpstreamAttenuation)
        assertFalse(dsl.hasCrcErrors)
        assertEquals(0.0, dsl.downstreamMbps, 0.001)
    }

    @Test
    fun parseDslInfo_ambiguousSmallIntegerDbKeptRawWithNote() {
        val body = instance(
            "DEV.DSL",
            "Downstream_noise_margin" to "12",
            "Upstream_attenuation" to "24",
            "Downstream_current_rate" to "50000",
        )
        val dsl = ZteH188aParser.parseDslInfo(body)
        assertEquals(12.0, dsl.noiseMarginDb, 0.001)
        assertEquals(24.0, dsl.upstreamAttenuationDb, 0.001)
        assertTrue(dsl.scalingNote != null && dsl.scalingNote!!.contains("12"))
        assertTrue(dsl.scalingNote!!.contains("24"))
    }

    @Test
    fun parseDslInfo_negativeRateFlaggedRawWithNote() {
        val body = instance("DEV.DSL", "Downstream_current_rate" to "-500")
        val dsl = ZteH188aParser.parseDslInfo(body)
        assertFalse(dsl.hasDownstreamRate)
        assertTrue(dsl.scalingNote != null && dsl.scalingNote!!.contains("-500"))
    }

    @Test
    fun parseWifiSettings_unknownBandNotGuessedAs24g() {
        val statusXml = instance(
            "DEV.WIFI.APN1",
            "ESSID" to "UnknownBandNet",
            "Enable" to "1",
        )
        val wifi = ZteH188aParser.parseWifiSettings(statusXml, "")
        assertEquals("--", wifi.ssid)
        assertNull(wifi.ssid5g)
        assertEquals("--", wifi.band)
    }

    @Test
    fun maskSsid_masksCharactersAndPreservesAbsent() {
        assertEquals("--", ZteH188aParser.maskSsid("--"))
        assertEquals("••", ZteH188aParser.maskSsid("AB"))
        assertEquals("My••••k", ZteH188aParser.maskSsid("MyNetwork"))
    }

    @Test
    fun parseWifiSettings_primaryPerBandAndGuestIgnored() {
        val statusXml = buildString {
            append(
                instance(
                    "DEV.WIFI.APN1",
                    "Band" to "2.4GHz", "ESSID" to "Home24", "Enable" to "1",
                    "ChannelInUsed" to "6", "WPAAuthMode" to "WPA2PSK",
                    "WPAEncryptType" to "AES", "WLANViewName" to "WLAN1",
                ),
            )
            append(
                instance(
                    "DEV.WIFI.APN2",
                    "Band" to "2.4GHz", "ESSID" to "Guest24", "Enable" to "1",
                    "ChannelInUsed" to "6", "WLANViewName" to "WLAN1_GUEST",
                ),
            )
            append(
                instance(
                    "DEV.WIFI.APN9",
                    "Band" to "5GHz", "ESSID" to "Home5G", "Enable" to "1",
                    "ChannelInUsed" to "36", "WPAAuthMode" to "WPA2PSK",
                    "WPAEncryptType" to "AES", "WLANViewName" to "WLAN5",
                ),
            )
        }
        val radioXml = instance("DEV.WIFI.RDN1", "Band" to "2.4GHz", "RadioStatus" to "1") +
            instance("DEV.WIFI.RDN2", "Band" to "5GHz", "RadioStatus" to "0")
        val wifi = ZteH188aParser.parseWifiSettings(statusXml, radioXml)
        assertEquals("Home24", wifi.ssid)
        assertEquals("Home5G", wifi.ssid5g)
        assertTrue(wifi.enabled)
        assertFalse(wifi.enabled5g)
        assertEquals("6", wifi.channel)
        assertEquals("36", wifi.channel5g)
        assertEquals("WPA2PSK / AES", wifi.security)
        assertEquals("2.4 GHz + 5 GHz", wifi.band)
    }

    @Test
    fun parseWifiSettings_absent5gStaysAbsent() {
        val statusXml = instance(
            "DEV.WIFI.APN1",
            "Band" to "2.4GHz", "ESSID" to "Only24", "Enable" to "1",
        )
        val wifi = ZteH188aParser.parseWifiSettings(statusXml, "")
        assertEquals("Only24", wifi.ssid)
        assertNull(wifi.ssid5g)
        assertNull(wifi.channel5g)
        assertEquals("2.4 GHz", wifi.band)
    }

    @Test
    fun parseDevices_dedupesAndSkipsInvalidMac() {
        val body = buildString {
            append(
                instance(
                    "DEV.HOST1",
                    "OBJ_DHCPHOSTINFO_ID.MACAddr" to "AA:BB:CC:DD:EE:01",
                    "OBJ_DHCPHOSTINFO_ID.IPAddr" to "192.168.1.10",
                    "OBJ_DHCPHOSTINFO_ID.HostName" to "Laptop",
                    "OBJ_DHCPHOSTINFO_ID.PhyPortName" to "wlan0",
                ),
            )
            append(
                instance(
                    "DEV.HOST2",
                    "OBJ_DHCPHOSTINFO_ID.MACAddr" to "aa:bb:cc:dd:ee:01",
                    "OBJ_DHCPHOSTINFO_ID.IPAddr" to "192.168.1.10",
                ),
            )
            append(
                instance(
                    "DEV.HOST3",
                    "OBJ_DHCPHOSTINFO_ID.MACAddr" to "not-a-mac",
                ),
            )
        }
        val devices = ZteH188aParser.parseDevices(body)
        assertEquals(1, devices.size)
        assertEquals("Laptop", devices[0].name)
        assertEquals("AA:BB:CC:DD:EE:01", devices[0].macAddress)
        assertFalse(devices[0].isBlocked)
        assertTrue(devices[0].isOnline)
    }

    @Test
    fun parseDnsInfo_readsCapturedFieldNames() {
        val body = instance(
            "DEV.DHCP",
            "DNSServer1" to "1.1.1.1",
            "DNSServer2" to "1.0.0.1",
            "DnsServerSource" to "1",
            "ServerEnable" to "1",
        )
        val dns = ZteH188aParser.parseDnsInfo(body)
        assertEquals("1.1.1.1", dns.primary)
        assertEquals("1.0.0.1", dns.secondary)
        assertEquals("1", dns.source)
        assertEquals(true, dns.serverEnabled)
        assertEquals("DEV.DHCP", dns.instId)
    }

    @Test
    fun macFilterBody_usesCapturedShape() {
        val slots = listOf(
            mapOf("_InstID" to "DEV.ACL1", "ACLPolicy" to "Allow"),
            mapOf("_InstID" to "DEV.ACL2", "ACLPolicy" to "Allow"),
        )
        val body = ZteH188aParser.buildMacFilterPolicyBody(slots, "DenyXX")
        assertEquals("Apply", body["IF_ACTION"])
        assertEquals("2", body["_InstNum"])
        assertEquals("DEV.ACL1", body["_InstID_0"])
        assertEquals("DenyXX", body["ACLPolicy_0"])
        assertEquals("DEV.ACL2", body["_InstID_1"])
        assertEquals("", body["_InstID"])
        assertEquals("", body["Btn_apply_MACFilterACLPolicy"])
    }

    @Test
    fun actionResult_successAndArabicErrorTranslation() {
        val ok = xml("IF_ERRORID" to "0", "IF_ERRORSTR" to "SUCC")
        assertEquals(ZteH188aParser.ActionResult.Success, ZteH188aParser.parseActionResult(ok))

        val bad = xml("IF_ERRORID" to "5", "IF_ERRORSTR" to "InvalidParam")
        val result = ZteH188aParser.parseActionResult(bad)
        assertTrue(result is ZteH188aParser.ActionResult.Error)
        assertTrue((result as ZteH188aParser.ActionResult.Error).message.contains("غير مقبولة"))
    }

    @Test
    fun actionResult_nonzeroErrorIdOverridesSuccString() {
        val bad = xml("IF_ERRORID" to "-1", "IF_ERRORSTR" to "SUCC")
        val result = ZteH188aParser.parseActionResult(bad)
        assertTrue(result is ZteH188aParser.ActionResult.Error)
    }

    @Test
    fun actionResult_strictWriteExpiryRejectsUnexpectedHtmlWithoutRetrying() {
        val randomHtml = "<html><body>OK saved</body></html>"
        val result = ZteH188aParser.parseActionResult(randomHtml, strictWriteExpiry = true)
        assertTrue(result is ZteH188aParser.ActionResult.Error)
        val loginHtml = "<html><input name=\"Frm_Password\"></html>"
        assertEquals(
            ZteH188aParser.ActionResult.SessionExpired,
            ZteH188aParser.parseActionResult(loginHtml, strictWriteExpiry = true),
        )
    }

    @Test
    fun sessionExpiryDetection_loginHtmlVersusData() {
        val loginHtml = "<html><input name=\"Frm_Password\"></html>"
        assertTrue(ZteH188aParser.isSessionExpiredResponse(loginHtml))
        assertEquals(
            ZteH188aParser.ActionResult.SessionExpired,
            ZteH188aParser.parseActionResult(loginHtml),
        )
        val data = xml("ESSID" to "Home")
        assertFalse(ZteH188aParser.isSessionExpiredResponse(data))
        val json = """{"sess_token":"1"}"""
        assertTrue(ZteH188aParser.isSessionExpiredResponse(json))
        assertFalse(ZteH188aParser.isSessionExpiredResponse(""))
    }

    @Test
    fun networkDiagnostics_routerProbeUsesHttpsPort443() {
        val targets = NetworkDiagnostics.defaultTargets(" 192.168.1.1 ")
        val routerTarget = targets.first()
        assertEquals("الراوتر (HTTPS)", routerTarget.first)
        assertEquals("192.168.1.1", routerTarget.second)
        assertEquals(443, routerTarget.third)
        assertTrue(targets.all { it.third == 443 })
    }

    @Test
    fun networkDiagnostics_invalidOrPublicGatewayFallsBackToDefault() {
        assertEquals("192.168.1.1", NetworkDiagnostics.defaultTargets("8.8.8.8").first().second)
        assertEquals("192.168.1.1", NetworkDiagnostics.defaultTargets("evil.example.com").first().second)
        assertEquals("10.0.0.1", NetworkDiagnostics.defaultTargets("10.0.0.1").first().second)
    }

    @Test
    fun pinHostMatch_scopesPinToConfiguredHostAndRestrictsLegacyBlankToDefault() {
        assertTrue(SecureCredentialsStore.isPinHostMatch("192.168.1.1", "192.168.1.1"))
        assertTrue(SecureCredentialsStore.isPinHostMatch("192.168.1.1 ", " 192.168.1.1"))
        assertTrue(SecureCredentialsStore.isPinHostMatch("Router.Local", "router.local"))
        assertFalse(SecureCredentialsStore.isPinHostMatch("192.168.1.1", "192.168.1.254"))
        // Legacy pre-scoping pins only match the default gateway IP, never arbitrary hosts.
        assertTrue(SecureCredentialsStore.isPinHostMatch(null, "192.168.1.1"))
        assertTrue(SecureCredentialsStore.isPinHostMatch("", "192.168.1.1"))
        assertFalse(SecureCredentialsStore.isPinHostMatch(null, "192.168.1.254"))
        assertFalse(SecureCredentialsStore.isPinHostMatch("", "10.0.0.1"))
    }

    @Test
    fun c05_extractReadError_detectsParaPairsAndDirectTags() {
        val directErr = "<ajax_response_xml_root><IF_ERRORID>-1</IF_ERRORID></ajax_response_xml_root>"
        assertTrue(ZteH188aParser.extractReadError(directErr) is ZteH188aParser.ActionResult.Error)

        val directErrWithSucc = "<ajax_response_xml_root><IF_ERRORID>2</IF_ERRORID><IF_ERRORSTR>SUCC</IF_ERRORSTR></ajax_response_xml_root>"
        assertTrue(ZteH188aParser.extractReadError(directErrWithSucc) is ZteH188aParser.ActionResult.Error)

        val directTimeout = "<ajax_response_xml_root><IF_ERRORID>0</IF_ERRORID><IF_ERRORSTR>SessionTimeout</IF_ERRORSTR></ajax_response_xml_root>"
        assertEquals(
            ZteH188aParser.ActionResult.SessionExpired,
            ZteH188aParser.extractReadError(directTimeout),
        )

        val pairErr = xml("IF_ERRORID" to "5", "IF_ERRORSTR" to "InvalidParam")
        val pairResult = ZteH188aParser.extractReadError(pairErr)
        assertTrue(pairResult is ZteH188aParser.ActionResult.Error)
        assertTrue((pairResult as ZteH188aParser.ActionResult.Error).message.contains("غير مقبولة"))

        val pairOk = xml("IF_ERRORID" to "0", "IF_ERRORSTR" to "SUCC")
        assertNull(ZteH188aParser.extractReadError(pairOk))

        val normalData = instance("DEV.DSL", "Status" to "Showtime")
        assertNull(ZteH188aParser.extractReadError(normalData))

        // Write acceptance in parseActionResult remains unchanged (direct <IF_ERRORID>0</IF_ERRORID> is NOT accepted as write success).
        val directZero = "<ajax_response_xml_root><IF_ERRORID>0</IF_ERRORID></ajax_response_xml_root>"
        assertTrue(ZteH188aParser.parseActionResult(directZero, strictWriteExpiry = true) is ZteH188aParser.ActionResult.Error)
    }

    @Test
    fun c21_firmwareGate_rejectsSuffixExtendedVersions() {
        val good = mapOf(
            "SoftwareVer" to "H188A V2.1.1P9N3_VDF",
            "HardwareVer" to "V2.1.1",
        )
        assertTrue(ZteH188aParser.isSupportedDevice(good))
        assertFalse(
            ZteH188aParser.isSupportedDevice(good + ("SoftwareVer" to "H188A V2.1.1P9N3_VDFT9")),
        )
        assertFalse(
            ZteH188aParser.isSupportedDevice(good + ("HardwareVer" to "V2.1.10")),
        )
        assertFalse(
            ZteH188aParser.isSupportedDevice(good + ("HardwareVer" to "V2.1.1.2")),
        )
    }

    @Test
    fun classifyPostLoginPage_identifiesAllGateTypes() {
        val loginHtml = "<html><title>Login</title><form id=\"fLogin\"><input id=\"Frm_Username\"><input id=\"Frm_Password\"></form></html>"
        assertEquals(ZteH188aParser.PageType.LOGIN, ZteH188aParser.classifyPostLoginPage(loginHtml).pageType)

        val mainHtml = "<html><title>ZXHN H188A</title><div id=\"homeWrapper\"></div>" +
            "<script>var menuTreeJSON = [{\"id\":\"homePage\"},{\"id\":\"dslWanStatus\"}];</script></html>"
        val mainCls = ZteH188aParser.classifyPostLoginPage(mainHtml)
        assertEquals(ZteH188aParser.PageType.MAIN, mainCls.pageType)
        assertEquals(listOf("homePage", "dslWanStatus"), mainCls.discoveredViewIds)

        val changePwdCancelHtml = "<html><title>ZXHN H188A</title><form id=\"fLogin\">" +
            "<input id=\"action\" name=\"action\"><input id=\"_sessionTOKEN\" name=\"_sessionTOKEN\" value=\"tok\">" +
            "<input id=\"Username\" name=\"Username\" value=\"vodafone\">" +
            "<input id=\"Password\" name=\"Password\"><input id=\"NewPassword\" name=\"NewPassword\">" +
            "<button id=\"Btn_custom_skip\"></button><button id=\"Btn_cancel\"></button></form>" +
            "<script>skipWizard_data IF_ACTION=skip; login_changepwd changepwd_cancel; attr(\"encode\", \"1\");</script></html>"
        val cpCls = ZteH188aParser.classifyPostLoginPage(changePwdCancelHtml)
        assertEquals(ZteH188aParser.PageType.CHANGE_PASSWORD, cpCls.pageType)
        assertTrue(cpCls.hasSkipWizardAction)
        assertTrue(cpCls.hasChangePwdCancel)
        assertTrue(cpCls.hasEncodeAttrInJs)
        assertEquals("tok", cpCls.sessionTokenField)
        assertEquals("vodafone", cpCls.usernameField)

        val changePwdNoCancelHtml = "<html><form id=\"fLogin\"><input id=\"Password\"><input id=\"NewPassword\"></form>" +
            "<script>login_changepwd</script></html>"
        val cpNoCancel = ZteH188aParser.classifyPostLoginPage(changePwdNoCancelHtml)
        assertEquals(ZteH188aParser.PageType.CHANGE_PASSWORD, cpNoCancel.pageType)
        assertFalse(cpNoCancel.hasChangePwdCancel)

        val wizardHtml = "<html><div id=\"wizard_wrapper\"><button id=\"Btn_custom_skip\"></button></div>" +
            "<script>skipWizard_data IF_ACTION=skip</script></html>"
        val wizCls = ZteH188aParser.classifyPostLoginPage(wizardHtml)
        assertEquals(ZteH188aParser.PageType.WIZARD, wizCls.pageType)
        assertTrue(wizCls.hasSkipWizardAction)

        val anotherUserHtml = "<html><div id=\"confirmLayer\"><span id=\"confirmMsg\">Another user is already logged in.</span></div></html>"
        assertEquals(ZteH188aParser.PageType.ANOTHER_USER, ZteH188aParser.classifyPostLoginPage(anotherUserHtml).pageType)
    }

    @Test
    fun isViewNotFoundPage_detects404WithoutFalsePositives() {
        val page404 = "<html><body><div id=\"blackMask\"></div><div id=\"tipLayer\">404 Not Found</div></body></html>"
        assertTrue(ZteH188aParser.isViewNotFoundPage(page404))

        val normalWithToken = "<html><div id=\"blackMask\"></div><div id=\"tipLayer\">404</div>" +
            "<script>var _sessionTmpToken = \"\\x31\\x32\\x33\\x34\";</script></html>"
        assertFalse(ZteH188aParser.isViewNotFoundPage(normalWithToken))

        val normalWithLua = "<html><div id=\"tipLayer\"></div><script>/_type=menuData&_tag=dsl_interface_status_lua.lua</script></html>"
        assertFalse(ZteH188aParser.isViewNotFoundPage(normalWithLua))
    }

    @Test
    fun discoveryHelpers_extractMenuViewIdsAndLuaTags() {
        val homeHtml = "<script>var menuTreeJSON = [{\"id\":\"homePage\"}];</script>" +
            "<script>var menuTreeJSON = [{\"id\":\"homePage\"},{\"id\":\"wlanBasic\"},{\"id\":\"localNetStatus\"}];</script>" +
            "<script>menuTreeObj = new MenuTreeClass([{\"id\":\"ethWanStatus\"}]);</script>" +
            "<a href=\"/?_type=menuView&_tag=statusMgr\">Status</a>"
        assertEquals(
            listOf("homePage", "wlanBasic", "localNetStatus", "ethWanStatus", "statusMgr"),
            ZteH188aParser.discoverMenuViewIds(homeHtml),
        )

        val viewHtml = "<script>var u='/?_type=menuData&_tag=wan_internet_lua.lua&TypeUplink=1&pageType=1';" +
            "var v='dsl_interface_status_lua.lua';</script>"
        val tags = ZteH188aParser.extractLuaDataTags(viewHtml)
        assertTrue(tags.contains("wan_internet_lua.lua&TypeUplink=1&pageType=1"))
        assertTrue(tags.contains("dsl_interface_status_lua.lua"))
    }

    @Test
    fun parseWifiSettings_joinsHarWlanStatusObjects() {
        val statusXml = "<ajax_response_xml_root>" +
            "<OBJ_WLANSETTING_ID>" +
            instance("DEV.WIFI.RD1", "Band" to "2.4GHz") +
            instance("DEV.WIFI.RD2", "Band" to "5GHz") +
            "</OBJ_WLANSETTING_ID>" +
            "<OBJ_WLANCONFIGDRV_ID>" +
            instance("DEV.WIFI.AP1", "ChannelInUsed" to "8", "RealRF" to "1") +
            instance("DEV.WIFI.AP5", "ChannelInUsed" to "36", "RealRF" to "1") +
            "</OBJ_WLANCONFIGDRV_ID>" +
            "<OBJ_WLANAP_ID>" +
            instance("DEV.WIFI.AP1", "WLANViewName" to "DEV.WIFI.RD1", "ESSID" to "Har24", "Enable" to "1", "WPAAuthMode" to "WPA2PSK", "WPAEncryptType" to "AES") +
            instance("DEV.WIFI.AP5", "WLANViewName" to "DEV.WIFI.RD2", "ESSID" to "Har5", "Enable" to "1", "WPAAuthMode" to "WPA2PSK", "WPAEncryptType" to "AES") +
            "</OBJ_WLANAP_ID>" +
            "</ajax_response_xml_root>"
        val wifi = ZteH188aParser.parseWifiSettings(statusXml, "")
        assertEquals("Har24", wifi.ssid)
        assertEquals("8", wifi.channel)
        assertEquals("Har5", wifi.ssid5g)
        assertEquals("36", wifi.channel5g)
        assertEquals("2.4 GHz + 5 GHz", wifi.band)
        assertTrue(wifi.enabled)
        assertTrue(wifi.enabled5g)
    }

    @Test
    fun parseDevices_supportsAccessDevAndWlanAdObjects() {
        val xmlBody = "<ajax_response_xml_root>" +
            "<OBJ_ACCESSDEV_ID>" +
            instance("DEV.AD1", "HostName" to "Phone", "AliasName" to "MyPhone", "IPAddress" to "192.168.1.5", "MACAddress" to "AA:BB:CC:DD:EE:11") +
            "</OBJ_ACCESSDEV_ID>" +
            "<OBJ_WLAN_AD_ID>" +
            instance("DEV.WAD1", "AliasName" to "Tablet", "IPAddress" to "192.168.1.6", "MACAddress" to "AA:BB:CC:DD:EE:22", "SSID" to "Home24") +
            "</OBJ_WLAN_AD_ID>" +
            "</ajax_response_xml_root>"
        val devices = ZteH188aParser.parseDevices(xmlBody)
        assertEquals(2, devices.size)
        assertEquals("Phone", devices[0].name)
        assertEquals("AA:BB:CC:DD:EE:11", devices[0].macAddress)
        assertEquals("Tablet", devices[1].name)
        assertEquals("AA:BB:CC:DD:EE:22", devices[1].macAddress)
        assertEquals(listOf("OBJ_ACCESSDEV_ID", "OBJ_WLAN_AD_ID"), ZteH188aParser.extractXmlObjectNames(xmlBody))
    }

    @Test
    fun parseDslInfo_prefersModuleTypeAndProfileOverModulationFallback() {
        val body = instance(
            "IGD.WD1.LINE0",
            "Status" to "Up",
            "Module_type" to "VDSL2",
            "CurrentProfile" to "17a",
            "Downstream_current_rate" to "36861",
            "Upstream_current_rate" to "6143",
            "Downstream_noise_margin" to "67",
            "Downstream_attenuation" to "207",
        )
        val dsl = ZteH188aParser.parseDslInfo(body, modulationRaw = "atm")
        assertEquals("VDSL2 (17a)", dsl.modulation)
        assertEquals("Up", dsl.lineStatus)
        assertEquals(6.7, dsl.noiseMarginDb, 0.001)
        assertEquals(20.7, dsl.attenuationDb, 0.001)
    }

    @Test
    fun parseXdslMode_prefersPtmOverAtmAcrossMultipleWanInstances() {
        val wanXml = buildString {
            append(instance("IGD.WD1.WCD2.WCPPP1", "WANCName" to "tr069_atm1", "XdslMode" to "atm"))
            append(instance("IGD.WD1.WCD3.WCPPP1", "WANCName" to "tr069_atm2", "XdslMode" to "atm"))
            append(instance("IGD.WD1.WCD1.WCPPP1", "WANCName" to "internet_ptm", "XdslMode" to "ptm"))
        }
        assertEquals("ptm", ZteH188aParser.parseXdslMode(wanXml))
    }

    @Test
    fun parseFirewallInfo_readsLevelAndAntiAttackFlag() {
        val fwXml = "<ajax_response_xml_root><OBJ_FWLEVEL_ID>" +
            instance("IGD", "AntiAttack" to "1", "Level" to "Middle") +
            "</OBJ_FWLEVEL_ID></ajax_response_xml_root>"
        val fw = ZteH188aParser.parseFirewallInfo(fwXml)
        assertEquals("Middle", fw?.level)
        assertEquals(true, fw?.antiAttackEnabled)

        val disabledXml = "<OBJ_FWLEVEL_ID>" + instance("IGD", "AntiAttack" to "0", "Level" to "Low") + "</OBJ_FWLEVEL_ID>"
        val disabled = ZteH188aParser.parseFirewallInfo(disabledXml)
        assertEquals("Low", disabled?.level)
        assertEquals(false, disabled?.antiAttackEnabled)

        assertNull(ZteH188aParser.parseFirewallInfo("<ajax_response_xml_root/>"))
    }

    @Test
    fun parseWifiAclPolicies_readsAliasAndPolicyPerSlot() {
        val xmlBody = "<ajax_response_xml_root><OBJ_WLANACL_ID>" +
            instance("DEV.WIFI.AP1", "Alias" to "SSID1", "ACLPolicy" to "Allow") +
            instance("DEV.WIFI.AP6", "Alias" to "SSID6", "ACLPolicy" to "Disabled") +
            "</OBJ_WLANACL_ID></ajax_response_xml_root>"
        val policies = ZteH188aParser.parseWifiAclPolicies(xmlBody)
        assertEquals(2, policies.size)
        assertEquals("DEV.WIFI.AP1", policies[0].instId)
        assertEquals("SSID1", policies[0].alias)
        assertEquals("Allow", policies[0].policy)
        assertEquals("SSID6", policies[1].alias)
        assertEquals("Disabled", policies[1].policy)
    }

    @Test
    fun parseWifiAclRules_decodesEntitiesMasksMacAndSkipsInvalidEntries() {
        val xmlBody = "<ajax_response_xml_root><OBJ_ACL_MACCFG_ID>" +
            instance("DEV.ACL1", "Name" to "Test&#32;Phone", "MACAddress" to "aa:bb:cc:dd:ee:11", "Interface" to "DEV.WIFI.AP1") +
            instance("DEV.ACL2", "Name" to "BadEntry", "MACAddress" to "not-a-mac", "Interface" to "DEV.WIFI.AP6") +
            "</OBJ_ACL_MACCFG_ID></ajax_response_xml_root>"
        val rules = ZteH188aParser.parseWifiAclRules(xmlBody)
        assertEquals(1, rules.size)
        assertEquals("Test Phone", rules[0].name)
        assertEquals("AA:BB:CC:DD:EE:11", rules[0].macAddress)
        assertEquals("AA:BB:••:••:••:11", rules[0].macMasked)
        assertEquals("DEV.WIFI.AP1", rules[0].iface)
    }
}
