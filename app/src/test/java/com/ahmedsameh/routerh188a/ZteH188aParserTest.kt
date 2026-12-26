package com.ahmedsameh.routerh188a

import com.ahmedsameh.routerh188a.data.ZteH188aParser
import org.junit.Assert.assertEquals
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
        assertTrue(devices[0].ipMasked == "192.168.1.20")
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
}
