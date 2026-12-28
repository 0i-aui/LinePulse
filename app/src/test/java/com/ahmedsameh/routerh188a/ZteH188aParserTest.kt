package com.ahmedsameh.routerh188a

import com.ahmedsameh.routerh188a.data.RouterConnectionSettings
import com.ahmedsameh.routerh188a.data.ZteH188aParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ZteH188aParserTest {

    @Test
    fun sha256Hex_computesExpectedDigest() {
        assertEquals(
            "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824",
            ZteH188aParser.sha256Hex("hello"),
        )
    }

    @Test
    fun extractToken_handlesSessionAndLoginTokenFormats() {
        assertEquals(
            "abc123token",
            ZteH188aParser.extractToken("""<script>var _sessionTmpToken = "abc123token";</script>"""),
        )
        assertEquals(
            "42",
            ZteH188aParser.extractToken("""getObj("Frm_Logintoken").value = "42";"""),
        )
        assertEquals(
            "tok99",
            ZteH188aParser.extractToken("""<ParaName>_sessionTmpToken</ParaName><ParaValue>tok99</ParaValue>"""),
        )
    }

    @Test
    fun parseDslInfo_scalesRateAndTenthDbMetrics() {
        val xml = """
            <ajax_response_xml_root>
                <OBJ_DSL_ID>
                    <Instance>
                        <ParaName>Status</ParaName><ParaValue>Up</ParaValue>
                        <ParaName>DownstreamCurrRate</ParaName><ParaValue>35840</ParaValue>
                        <ParaName>UpstreamCurrRate</ParaName><ParaValue>5120</ParaValue>
                        <ParaName>DownstreamMaxRate</ParaName><ParaValue>52000</ParaValue>
                        <ParaName>UpstreamMaxRate</ParaName><ParaValue>9500</ParaValue>
                        <ParaName>DownstreamNoiseMargin</ParaName><ParaValue>145</ParaValue>
                        <ParaName>DownstreamAttenuation</ParaName><ParaValue>112</ParaValue>
                        <ParaName>ModulationType</ParaName><ParaValue>VDSL2</ParaValue>
                    </Instance>
                </OBJ_DSL_ID>
            </ajax_response_xml_root>
        """.trimIndent()

        val dsl = ZteH188aParser.parseDslInfo(xml)
        assertEquals("Up", dsl.lineStatus)
        assertEquals(35.8, dsl.downstreamMbps, 0.01)
        assertEquals(5.1, dsl.upstreamMbps, 0.01)
        assertEquals(52.0, dsl.maxDownstreamMbps, 0.01)
        assertEquals(14.5, dsl.noiseMarginDb, 0.01)
        assertEquals(11.2, dsl.attenuationDb, 0.01)
        assertEquals("VDSL2", dsl.modulation)
    }

    @Test
    fun parseConnectedDevices_filtersInactiveAndMasksMac() {
        val xml = """
            <OBJ_ACCESSDEV_ID>
                <Instance>
                    <ParaName>HostName</ParaName><ParaValue>Pixel-8</ParaValue>
                    <ParaName>MACAddress</ParaName><ParaValue>11:22:33:44:55:66</ParaValue>
                    <ParaName>IPAddress</ParaName><ParaValue>192.168.1.20</ParaValue>
                    <ParaName>InterfaceType</ParaName><ParaValue>Wi-Fi</ParaValue>
                    <ParaName>Active</ParaName><ParaValue>1</ParaValue>
                </Instance>
                <Instance>
                    <ParaName>HostName</ParaName><ParaValue>Offline-PC</ParaValue>
                    <ParaName>MACAddress</ParaName><ParaValue>AA:BB:CC:DD:EE:FF</ParaValue>
                    <ParaName>IPAddress</ParaName><ParaValue>192.168.1.21</ParaValue>
                    <ParaName>Active</ParaName><ParaValue>0</ParaValue>
                </Instance>
            </OBJ_ACCESSDEV_ID>
        """.trimIndent()

        val devices = ZteH188aParser.parseConnectedDevices(xml)
        assertEquals(1, devices.size)
        assertEquals("Pixel-8", devices[0].name)
        assertEquals("11:22:••:••:••:66", devices[0].macMasked)
        assertEquals("11:22:33:44:55:66", devices[0].macAddress)
        assertEquals("192.168.1.20", devices[0].ipAddress)
        assertEquals("192.•••.•••.20", devices[0].ipMasked)
    }

    @Test
    fun parseStatusAndUsage_formatsUptimeAndUsageMb() {
        val xml = """
            <ParaName>ModelName</ParaName><ParaValue>ZXHN H188A</ParaValue>
            <ParaName>SoftwareVer</ParaName><ParaValue>H188A V2.1.1P9N3_VDF</ParaValue>
            <ParaName>PowerOnTime</ParaName><ParaValue>90060</ParaValue>
            <ParaName>BytesReceived</ParaName><ParaValue>1048576000</ParaValue>
            <ParaName>BytesSent</ParaName><ParaValue>209715200</ParaValue>
        """.trimIndent()

        val status = ZteH188aParser.parseStatus(xml, "192.168.1.1")
        assertEquals("ZXHN H188A", status.model)
        assertEquals("1d 1h 1m", status.uptime)
        assertEquals(1200, ZteH188aParser.parseUsageTodayMb(xml))
    }

    @Test
    fun parseLoginResult_handlesZeroErrorAsSuccessAndNonZeroAsFailure() {
        val succXml = """
            <ajax_response_xml_root>
                <login_error>0</login_error>
                <login_need_refresh>0</login_need_refresh>
            </ajax_response_xml_root>
        """.trimIndent()
        assertEquals(ZteH188aParser.LoginResult.Success, ZteH188aParser.parseLoginResult(succXml))

        val badXml = """
            <ajax_response_xml_root>
                <login_error>1</login_error>
            </ajax_response_xml_root>
        """.trimIndent()
        assertEquals(ZteH188aParser.LoginResult.InvalidCredentials, ZteH188aParser.parseLoginResult(badXml))

        val lockedXml = """
            <ajax_response_xml_root>
                <login_lock>1</login_lock>
                <login_need_refresh>1</login_need_refresh>
            </ajax_response_xml_root>
        """.trimIndent()
        assertEquals(ZteH188aParser.LoginResult.Locked, ZteH188aParser.parseLoginResult(lockedXml))
    }

    @Test
    fun parseLoginResult_rejectsEmptyAndUnrecognizedResponses() {
        assertTrue(ZteH188aParser.parseLoginResult("   ") is ZteH188aParser.LoginResult.Error)
        assertTrue(
            ZteH188aParser.parseLoginResult("<html><body>Captive Portal</body></html>") is ZteH188aParser.LoginResult.Error,
        )
        assertEquals(
            ZteH188aParser.LoginResult.Success,
            ZteH188aParser.parseLoginResult("<html><body>Redirecting</body></html>", receivedNewSessionCookie = true),
        )
        assertEquals(
            ZteH188aParser.LoginResult.Success,
            ZteH188aParser.parseLoginResult("<ajax_response_xml_root><IF_ERRORSTR>SUCC</IF_ERRORSTR></ajax_response_xml_root>"),
        )
    }

    @Test
    fun supportedGatewayIp_distinguishesPrivateLanFromAllowlist() {
        assertTrue(RouterConnectionSettings.isSupportedGatewayIp("192.168.1.1"))
        assertTrue(RouterConnectionSettings.isSupportedGatewayIp("10.0.0.1"))
        assertTrue(RouterConnectionSettings.isPrivateGatewayIp("192.168.1.99"))
        assertFalse(RouterConnectionSettings.isSupportedGatewayIp("192.168.1.99"))
        assertFalse(RouterConnectionSettings.isPrivateGatewayIp("8.8.8.8"))
        assertFalse(RouterConnectionSettings.isPrivateGatewayIp("127.0.0.1"))
        assertFalse(RouterConnectionSettings.isSupportedGatewayIp("router.local"))
    }

    @Test
    fun parseActionResult_detectsSuccErrorSessionTimeoutAndRejectsUnknown() {
        val succ = "<ajax_response_xml_root><IF_ERRORSTR>SUCC</IF_ERRORSTR></ajax_response_xml_root>"
        assertEquals(ZteH188aParser.ActionResult.Success, ZteH188aParser.parseActionResult(succ))

        val succId = "<ajax_response_xml_root><IF_ERRORID>0</IF_ERRORID></ajax_response_xml_root>"
        assertEquals(ZteH188aParser.ActionResult.Success, ZteH188aParser.parseActionResult(succId))

        val err = "<ajax_response_xml_root><IF_ERRORSTR>InvalidParam</IF_ERRORSTR></ajax_response_xml_root>"
        val errResult = ZteH188aParser.parseActionResult(err)
        assertTrue(errResult is ZteH188aParser.ActionResult.Error)
        assertTrue((errResult as ZteH188aParser.ActionResult.Error).message.isNotBlank())

        val expired = "<html><title>login_entry</title></html>"
        assertEquals(ZteH188aParser.ActionResult.SessionExpired, ZteH188aParser.parseActionResult(expired))

        val unknown = "<ajax_response_xml_root><Foo>Bar</Foo></ajax_response_xml_root>"
        assertTrue(ZteH188aParser.parseActionResult(unknown) is ZteH188aParser.ActionResult.Error)
    }

    @Test
    fun parseActionResult_rejectsEmptyResponse() {
        assertTrue(ZteH188aParser.parseActionResult(" \n") is ZteH188aParser.ActionResult.Error)
    }

    @Test
    fun parseXmlInstances_acceptsCaseDifferencesAndDecodesNumericEntities() {
        val xml = "<instance><paraname>ESSID</paraname><paravalue>Caf&#xE9;</paravalue></instance>"
        assertEquals("Café", ZteH188aParser.parseXmlInstances(xml).single()["ESSID"])
    }

    @Test
    fun wifiValidators_enforceRouterLimits() {
        assertTrue(com.ahmedsameh.routerh188a.data.NetworkValidators.isValidSsid("Home-5G"))
        assertTrue(!com.ahmedsameh.routerh188a.data.NetworkValidators.isValidSsid("أ".repeat(33)))
        assertTrue(com.ahmedsameh.routerh188a.data.NetworkValidators.isValidWifiPassword("12345678"))
        assertTrue(!com.ahmedsameh.routerh188a.data.NetworkValidators.isValidWifiPassword("short"))
        assertTrue(!com.ahmedsameh.routerh188a.data.NetworkValidators.isValidWifiPassword("x".repeat(64)))
    }

    @Test
    fun parseConnectedDevices_includesOfflineBlockedMacsFromFilter() {
        val macFilterXml = """
            <OBJ_MACFILTER_ID>
                <Instance>
                    <ParaName>MACAddress</ParaName><ParaValue>aa:bb:cc:dd:ee:ff</ParaValue>
                    <ParaName>Enable</ParaName><ParaValue>1</ParaValue>
                </Instance>
            </OBJ_MACFILTER_ID>
        """.trimIndent()
        val blocked = ZteH188aParser.parseBlockedMacs(macFilterXml)
        assertTrue(blocked.contains("AA:BB:CC:DD:EE:FF"))

        val devices = ZteH188aParser.parseConnectedDevices("", blocked)
        assertEquals(1, devices.size)
        assertTrue(devices[0].isBlocked)
        assertEquals("AA:BB:CC:DD:EE:FF", devices[0].macAddress)
    }

    @Test
    fun parseWifiSettings_extractsDualBandAndHiddenFlag() {
        val wifiXml = """
            <OBJ_WLANAP_ID>
                <Instance>
                    <ParaName>ViewName</ParaName><ParaValue>IGD.LD1.WLAN1</ParaValue>
                    <ParaName>ESSID</ParaName><ParaValue>Home-2.4G</ParaValue>
                    <ParaName>Enable</ParaName><ParaValue>1</ParaValue>
                    <ParaName>Channel</ParaName><ParaValue>6</ParaValue>
                    <ParaName>TxPower</ParaName><ParaValue>80</ParaValue>
                    <ParaName>ESSIDHideEnable</ParaName><ParaValue>1</ParaValue>
                </Instance>
                <Instance>
                    <ParaName>ViewName</ParaName><ParaValue>IGD.LD1.WLAN5</ParaValue>
                    <ParaName>ESSID</ParaName><ParaValue>Home-5G</ParaValue>
                    <ParaName>Enable</ParaName><ParaValue>1</ParaValue>
                </Instance>
            </OBJ_WLANAP_ID>
        """.trimIndent()
        val wifi = ZteH188aParser.parseWifiSettings(wifiXml)
        assertEquals("Home-2.4G", wifi.ssid)
        assertEquals("6", wifi.channel)
        assertEquals(80, wifi.signalPercent)
        assertTrue(wifi.hidden)
        assertEquals("Home-5G", wifi.ssid5g)
        assertTrue(wifi.enabled5g)
        assertEquals("IGD.LD1.WLAN1", wifi.viewName24g)
        assertEquals("IGD.LD1.WLAN5", wifi.viewName5g)
    }

    @Test
    fun parseWifiSettings_preserves5gWhenSameSsidAndExtracts5gChannel() {
        val wifiXml = """
            <OBJ_WLANAP_ID>
                <Instance>
                    <ParaName>ViewName</ParaName><ParaValue>IGD.LD1.WLAN1</ParaValue>
                    <ParaName>ESSID</ParaName><ParaValue>MyHome</ParaValue>
                    <ParaName>Enable</ParaName><ParaValue>1</ParaValue>
                    <ParaName>Channel</ParaName><ParaValue>11</ParaValue>
                </Instance>
                <Instance>
                    <ParaName>ViewName</ParaName><ParaValue>IGD.LD1.WLAN5</ParaValue>
                    <ParaName>ESSID</ParaName><ParaValue>MyHome</ParaValue>
                    <ParaName>Enable</ParaName><ParaValue>1</ParaValue>
                    <ParaName>Channel</ParaName><ParaValue>44</ParaValue>
                </Instance>
            </OBJ_WLANAP_ID>
        """.trimIndent()
        val wifi = ZteH188aParser.parseWifiSettings(wifiXml)
        assertEquals("MyHome", wifi.ssid)
        assertEquals("MyHome", wifi.ssid5g)
        assertEquals("44", wifi.channel5g)
        assertEquals("2.4 GHz + 5 GHz", wifi.band)
    }

    @Test
    fun findMacFilterViewName_matchesNormalizedMacAddress() {
        val xml = """
            <OBJ_MACFILTER_ID>
                <Instance>
                    <ParaName>ViewName</ParaName><ParaValue>IGD.LD1.WLAN1.MACFilter2</ParaValue>
                    <ParaName>MACAddress</ParaName><ParaValue>aa:bb:cc:dd:ee:ff</ParaValue>
                    <ParaName>Enable</ParaName><ParaValue>1</ParaValue>
                </Instance>
            </OBJ_MACFILTER_ID>
        """.trimIndent()
        assertEquals(
            "IGD.LD1.WLAN1.MACFilter2",
            ZteH188aParser.findMacFilterViewName(xml, "AA-BB-CC-DD-EE-FF"),
        )
    }

    @Test
    fun parseUsageRxTxMb_splitsDownloadAndUpload() {
        val xml = """
            <ParaName>BytesReceived</ParaName><ParaValue>1048576000</ParaValue>
            <ParaName>BytesSent</ParaName><ParaValue>209715200</ParaValue>
        """.trimIndent()
        val (rx, tx) = ZteH188aParser.parseUsageRxTxMb(xml)
        assertEquals(1000, rx)
        assertEquals(200, tx)
    }

    @Test
    fun dslHealthReport_flagsLowSnrAndHighCrc() {
        val weakDsl = com.ahmedsameh.routerh188a.data.DslInfo(
            lineStatus = "Up",
            downstreamMbps = 18.0,
            upstreamMbps = 2.0,
            attenuationDb = 36.0,
            noiseMarginDb = 5.2,
            maxDownstreamMbps = 20.0,
            crcErrors = 250,
        )
        val report = weakDsl.evaluateHealth()
        assertEquals("ضعيف", report.snrLabel)
        assertTrue(report.score < 50)
        assertTrue(report.notes.any { it.contains("CRC") })
    }

    @Test
    fun parseConnectedDevices_deduplicatesSameMacAcrossInstances() {
        val xml = """
            <OBJ_ACCESSDEV_ID>
                <Instance>
                    <ParaName>HostName</ParaName><ParaValue>Galaxy-A15</ParaValue>
                    <ParaName>MACAddress</ParaName><ParaValue>aa-bb-cc-dd-ee-01</ParaValue>
                    <ParaName>IPAddress</ParaName><ParaValue>192.168.1.10</ParaValue>
                    <ParaName>Active</ParaName><ParaValue>1</ParaValue>
                </Instance>
                <Instance>
                    <ParaName>HostName</ParaName><ParaValue>Galaxy-A15</ParaValue>
                    <ParaName>MACAddress</ParaName><ParaValue>AA:BB:CC:DD:EE:01</ParaValue>
                    <ParaName>IPAddress</ParaName><ParaValue>192.168.1.10</ParaValue>
                    <ParaName>Active</ParaName><ParaValue>1</ParaValue>
                </Instance>
            </OBJ_ACCESSDEV_ID>
        """.trimIndent()
        val devices = ZteH188aParser.parseConnectedDevices(xml)
        assertEquals(1, devices.size)
        assertEquals("AA:BB:CC:DD:EE:01", devices[0].macAddress)
    }

    @Test
    fun parseWifiSettings_extractsHidden5gAndFindAllMacFilterViewNames() {
        val wifiXml = """
            <OBJ_WLANAP_ID>
                <Instance>
                    <ParaName>ViewName</ParaName><ParaValue>IGD.LD1.WLAN1</ParaValue>
                    <ParaName>ESSID</ParaName><ParaValue>Net24</ParaValue>
                </Instance>
                <Instance>
                    <ParaName>ViewName</ParaName><ParaValue>IGD.LD1.WLAN5</ParaValue>
                    <ParaName>ESSID</ParaName><ParaValue>Net5G</ParaValue>
                    <ParaName>Enable</ParaName><ParaValue>1</ParaValue>
                    <ParaName>ESSIDHideEnable</ParaName><ParaValue>1</ParaValue>
                </Instance>
            </OBJ_WLANAP_ID>
        """.trimIndent()
        val wifi = ZteH188aParser.parseWifiSettings(wifiXml)
        assertTrue(wifi.hidden5g)

        val macXml = """
            <OBJ_MACFILTER_ID>
                <Instance>
                    <ParaName>ViewName</ParaName><ParaValue>IGD.LD1.WLAN1.MACFilter1</ParaValue>
                    <ParaName>MACAddress</ParaName><ParaValue>11:22:33:44:55:66</ParaValue>
                </Instance>
                <Instance>
                    <ParaName>ViewName</ParaName><ParaValue>IGD.LD1.WLAN5.MACFilter1</ParaValue>
                    <ParaName>MACAddress</ParaName><ParaValue>11-22-33-44-55-66</ParaValue>
                </Instance>
            </OBJ_MACFILTER_ID>
        """.trimIndent()
        val views = ZteH188aParser.findAllMacFilterViewNames(macXml, "11:22:33:44:55:66")
        assertEquals(listOf("IGD.LD1.WLAN1.MACFilter1", "IGD.LD1.WLAN5.MACFilter1"), views)
    }

    @Test
    fun decodeXmlEntities_doesNotDoubleUnescapeAmpLt() {
        val xml = """
            <Instance>
                <ParaName>ESSID</ParaName><ParaValue>A&amp;lt;B&amp;amp;C</ParaValue>
            </Instance>
        """.trimIndent()
        assertEquals("A&lt;B&amp;C", ZteH188aParser.parseXmlInstances(xml).single()["ESSID"])
    }

    @Test
    fun escapeWifiQrField_escapesSpecialCharacters() {
        assertEquals("""My\;Net\:1\,2\\3\"4""", ZteH188aParser.escapeWifiQrField("""My;Net:1,2\3"4"""))
    }

    @Test
    fun parseDslInfo_clampsNegativeMetricsToZero() {
        val xml = """
            <ParaName>DownstreamNoiseMargin</ParaName><ParaValue>-12</ParaValue>
            <ParaName>DownstreamAttenuation</ParaName><ParaValue>-5</ParaValue>
        """.trimIndent()
        val dsl = ZteH188aParser.parseDslInfo(xml)
        assertEquals(0.0, dsl.noiseMarginDb, 0.001)
        assertEquals(0.0, dsl.attenuationDb, 0.001)
    }

    @Test
    fun parseUsageTodayMb_ignoresNegativeValuesAndAvoidsOverflow() {
        val negXml = """
            <ParaName>BytesReceived</ParaName><ParaValue>-9999999</ParaValue>
            <ParaName>BytesSent</ParaName><ParaValue>10485760</ParaValue>
        """.trimIndent()
        assertEquals(10, ZteH188aParser.parseUsageTodayMb(negXml))
    }

    @Test
    fun isSessionExpiredResponse_detectsMissingParaNameAndLoginMarkers() {
        assertTrue(ZteH188aParser.isSessionExpiredResponse("<html><body>Sign in</body></html>", expectXmlParams = true))
        assertFalse(
            ZteH188aParser.isSessionExpiredResponse(
                "<ajax_response_xml_root><ParaName>ModelName</ParaName><ParaValue>H188A</ParaValue></ajax_response_xml_root>",
                expectXmlParams = true,
            ),
        )
        assertTrue(
            ZteH188aParser.isSessionExpiredResponse(
                "<ajax_response_xml_root><ParaName>Frm_Logintoken</ParaName><ParaValue>9</ParaValue></ajax_response_xml_root>",
                expectXmlParams = true,
            ),
        )
    }

    @Test
    fun parseStatus_keepsDevAndWanMapsSeparate() {
        val devXml = """
            <ParaName>ModelName</ParaName><ParaValue>ZXHN H188A</ParaValue>
            <ParaName>UpTime</ParaName><ParaValue>3600</ParaValue>
            <ParaName>Status</ParaName><ParaValue>DeviceOK</ParaValue>
        """.trimIndent()
        val wanXml = """
            <ParaName>Status</ParaName><ParaValue>Connected</ParaValue>
            <ParaName>ExternalIPAddress</ParaName><ParaValue>197.45.10.20</ParaValue>
            <ParaName>UpTime</ParaName><ParaValue>120</ParaValue>
        """.trimIndent()

        val status = ZteH188aParser.parseStatus(devXml = devXml, wanXml = wanXml, gatewayIp = "192.168.1.1")
        assertEquals("ZXHN H188A", status.model)
        assertEquals("1h 0m", status.uptime)
        assertEquals("197.45.10.20", status.wanIp)
        assertTrue(status.wanIpMasked.contains("•••"))
        assertEquals("متصل (192.168.1.1)", status.connectionState)
    }

    @Test
    fun findWifiBandInstances_excludesGuestNetworksAndDoesNotGuessIndexFour() {
        val xmlWithGuestOnly = """
            <OBJ_WLANAP_ID>
                <Instance>
                    <ParaName>ViewName</ParaName><ParaValue>IGD.LD1.WLAN1</ParaValue>
                    <ParaName>ESSID</ParaName><ParaValue>Main-2.4G</ParaValue>
                </Instance>
                <Instance>
                    <ParaName>ViewName</ParaName><ParaValue>IGD.LD1.WLAN2</ParaValue>
                    <ParaName>ESSID</ParaName><ParaValue>Guest-2.4G</ParaValue>
                </Instance>
                <Instance>
                    <ParaName>ViewName</ParaName><ParaValue>IGD.LD1.WLAN3</ParaValue>
                    <ParaName>ESSID</ParaName><ParaValue>Extra-3</ParaValue>
                </Instance>
                <Instance>
                    <ParaName>ViewName</ParaName><ParaValue>IGD.LD1.WLAN4</ParaValue>
                    <ParaName>ESSID</ParaName><ParaValue>Extra-4</ParaValue>
                </Instance>
                <Instance>
                    <ParaName>ViewName</ParaName><ParaValue>IGD.LD1.WLAN6</ParaValue>
                    <ParaName>ESSID</ParaName><ParaValue>Guest-5G</ParaValue>
                </Instance>
            </OBJ_WLANAP_ID>
        """.trimIndent()

        val (band24, band5) = ZteH188aParser.findWifiBandInstances(xmlWithGuestOnly)
        assertEquals("IGD.LD1.WLAN1", band24?.get("ViewName"))
        assertNull(band5)
    }

    @Test
    fun translateRouterError_returnsClearArabicMessage() {
        val msg = ZteH188aParser.translateRouterError("SessionTimeout")
        assertTrue(msg.contains("جلسة"))
    }
}
