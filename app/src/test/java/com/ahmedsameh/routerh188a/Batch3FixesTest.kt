package com.ahmedsameh.routerh188a

import com.ahmedsameh.routerh188a.data.ZteH188aParser
import com.ahmedsameh.routerh188a.ui.SectionStateLabels
import com.ahmedsameh.routerh188a.ui.validateSaveConnectionSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Batch3FixesTest {

    private fun xml(vararg pairs: Pair<String, String>): String =
        pairs.joinToString("") { (n, v) -> "<ParaName>$n</ParaName><ParaValue>$v</ParaValue>" }

    private fun instance(id: String, vararg pairs: Pair<String, String>): String =
        "<Instance>" + xml("_InstID" to id, *pairs) + "</Instance>"

    @Test
    fun saveConnectionSettings_rejectsChangedGatewayWithoutTypedPassword() {
        val errNull = validateSaveConnectionSettings("192.168.1.1", "192.168.1.254", null)
        assertNotNull(errNull)
        assertTrue(errNull!!.contains("البوابة"))

        val errEmpty = validateSaveConnectionSettings("192.168.1.1", "10.0.0.1", "")
        assertNotNull(errEmpty)

        // Blank gateway normalizes to DEFAULT_GATEWAY_IP (192.168.1.1); changing from 10.0.0.1 must also require password.
        val errBlankToDefault = validateSaveConnectionSettings("10.0.0.1", "  ", "")
        assertNotNull(errBlankToDefault)
    }

    @Test
    fun saveConnectionSettings_allowsSameGatewayOrNewGatewayWithTypedPassword() {
        assertNull(validateSaveConnectionSettings("192.168.1.1", " 192.168.1.1 ", null))
        assertNull(validateSaveConnectionSettings("192.168.1.1", "192.168.1.1", ""))
        assertNull(validateSaveConnectionSettings("192.168.1.1", "192.168.1.254", "new-synthetic-pass"))
    }

    @Test
    fun c15_ambiguousDslValues_displayRawWithoutDbUnit() {
        val body = instance(
            "DEV.DSL",
            "Downstream_noise_margin" to "20",
            "Upstream_noise_margin" to "120",
            "Downstream_attenuation" to "15",
            "Upstream_attenuation" to "180",
        )
        val dsl = ZteH188aParser.parseDslInfo(body)
        assertTrue(dsl.noiseMarginIsRaw)
        assertFalse(dsl.upstreamNoiseMarginIsRaw)
        assertTrue(dsl.attenuationIsRaw)
        assertFalse(dsl.upstreamAttenuationIsRaw)

        assertEquals("20 (raw)", SectionStateLabels.formatDslDb(dsl.hasNoiseMargin, dsl.noiseMarginDb, dsl.noiseMarginIsRaw))
        assertEquals("12.0 dB", SectionStateLabels.formatDslDb(dsl.hasUpstreamNoiseMargin, dsl.upstreamNoiseMarginDb, dsl.upstreamNoiseMarginIsRaw))
        assertEquals(
            "15 (raw) / 18.0 dB",
            SectionStateLabels.formatDslDbPair(
                dsl.hasAttenuation,
                dsl.attenuationDb,
                dsl.attenuationIsRaw,
                dsl.hasUpstreamAttenuation,
                dsl.upstreamAttenuationDb,
                dsl.upstreamAttenuationIsRaw,
            ),
        )
        assertEquals(
            "2.5 / 18.0 dB",
            SectionStateLabels.formatDslDbPair(true, 2.5, false, true, 18.0, false),
        )
        assertEquals("--", SectionStateLabels.formatDslDb(false, 0.0, false))
    }

    @Test
    fun c20_parseWifiSettings_requiresBothRadioAndApnEnable() {
        val statusXml = buildString {
            append(instance("DEV.WIFI.APN1", "Band" to "2.4GHz", "ESSID" to "Home24", "Enable" to "0"))
            append(instance("DEV.WIFI.APN2", "Band" to "5GHz", "ESSID" to "Home5G", "Enable" to "1"))
        }
        val radioXml = instance("DEV.WIFI.RDN1", "Band" to "2.4GHz", "RadioStatus" to "1") +
            instance("DEV.WIFI.RDN2", "Band" to "5GHz", "RadioStatus" to "0")
        val wifi = ZteH188aParser.parseWifiSettings(statusXml, radioXml)
        assertFalse("APN disabled with radio on must report disabled", wifi.enabled)
        assertFalse("Radio off with APN enabled must report disabled", wifi.enabled5g)

        val bothOnStatus = instance("DEV.WIFI.APN1", "Band" to "2.4GHz", "ESSID" to "Home24", "Enable" to "1")
        val bothOnRadio = instance("DEV.WIFI.RDN1", "Band" to "2.4GHz", "RadioStatus" to "1")
        assertTrue(ZteH188aParser.parseWifiSettings(bothOnStatus, bothOnRadio).enabled)

        val apnOffNoRadio = instance("DEV.WIFI.APN1", "Band" to "2.4GHz", "ESSID" to "Home24", "Enable" to "0")
        assertFalse(ZteH188aParser.parseWifiSettings(apnOffNoRadio, "").enabled)
    }
}
