package com.ahmedsameh.routerh188a

import com.ahmedsameh.routerh188a.data.ZteH188aClient
import com.ahmedsameh.routerh188a.data.ZteH188aParser
import com.ahmedsameh.routerh188a.data.ZteRouterSession
import com.ahmedsameh.routerh188a.data.WifiUpdate
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.URLDecoder
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.util.Base64
import java.util.concurrent.atomic.AtomicInteger
import javax.crypto.Cipher

/**
 * End-to-end logic tests against a synthetic fake of the router web UI.
 * All credentials/tokens/values here are invented for tests; the fake
 * mirrors only the captured protocol structure (see parser tests).
 */
class FakeRouterServerTest {

    private lateinit var serverSocket: ServerSocket
    private lateinit var keyPair: KeyPair
    private lateinit var baseUrl: String
    @Volatile private var serverRunning = false

    private data class FakeRequest(
        val method: String,
        val path: String,
        val query: Map<String, String>,
        val headers: Map<String, String>,
        val body: String,
    )

    private data class FakeResponse(
        val body: String,
        val contentType: String = "text/xml; charset=utf-8",
        val extraHeaders: Map<String, String> = emptyMap(),
        val statusCode: Int = 200,
    )

    private val loginPosts = AtomicInteger(0)
    private val logoutPosts = AtomicInteger(0)
    private val totalRequests = AtomicInteger(0)
    private val menuDataPosts = AtomicInteger(0)
    @Volatile private var lastPostBody: String? = null
    @Volatile private var lastCheckHeader: String? = null

    @Volatile private var lockout = false
    @Volatile private var lockoutAfterFirstLogin = false
    @Volatile private var lockoutSeconds = 30
    @Volatile private var ignoreDnsWrites = false
    @Volatile private var refuseClearingSecondaryDns = false
    @Volatile private var dhcpInstId = "DEV.DHCP"
    @Volatile private var dhcpServerEnable = "1"
    @Volatile private var dhcpDnsSource = "1"
    @Volatile private var returnBlankDsl = false
    @Volatile private var returnUnexpectedPostHtml = false
    @Volatile private var applyDnsBeforeUnexpectedHtml = false
    @Volatile private var httpErrorStatusCode: Int? = null
    @Volatile private var softwareVer = "H188A V2.1.1P9N3_VDF"
    @Volatile private var expireFirstDataTag: String? = null
    @Volatile private var expireFirstViewTag: String? = null
    @Volatile private var sendClearingCookieOnDsl = false
    @Volatile private var clearingCookieHeader = "sess=; Max-Age=0; Path=/"
    @Volatile private var lastCookieHeaderAfterClear: String? = null
    @Volatile private var sawDslRequestAfterClear = false
    @Volatile private var customMenuDataResponses: Map<String, String> = emptyMap()
    @Volatile private var menuDataDelaysMs: Map<String, Long> = emptyMap()
    private enum class GateMode {
        NONE,
        CHANGE_PWD_WITH_SKIP_AND_CANCEL,
        CHANGE_PWD_NO_CANCEL,
        WIZARD_WITH_SKIP,
        ANOTHER_USER,
    }

    @Volatile private var requireWebUiLoginSequence = false
    @Volatile private var sawLoginPost = false
    @Volatile private var sawRootGetAfterLoginPost = false
    @Volatile private var rootReturnsLoginFormOnTimeout = false
    @Volatile private var sessionCurrentlyExpired = false
    @Volatile private var postLoginGateMode = GateMode.NONE
    @Volatile private var gateCleared = false
    @Volatile private var notFoundViewTags: Set<String> = emptySet()
    @Volatile private var discoveredMenuTreeIds: List<String> = emptyList()
    @Volatile private var customMenuViewHtml: Map<String, String> = emptyMap()
    @Volatile private var enforceStrictViewBinding = false
    @Volatile private var lastOpenedViewTag: String? = null
    private var expiredOnce = false
    private var expiredViewOnce = false

    @Volatile private var dnsPrimary = "1.1.1.1"
    @Volatile private var dnsSecondary = "1.0.0.1"

    private val viewsOpened = mutableSetOf<String>()
    private val requestSequence = java.util.Collections.synchronizedList(mutableListOf<String>())
    private val dnsPosts = mutableListOf<Map<String, String>>()
    private val skipWizardPosts = java.util.Collections.synchronizedList(mutableListOf<FakeRequest>())
    private val changePwdPosts = java.util.Collections.synchronizedList(mutableListOf<FakeRequest>())

    private val correctPassword = "synthetic-router-pass"
    private val preLoginToken = "111111"
    private val sessionToken = "222222"
    private val loginToken = "987654321"
    private val viewToken = "5555"

    @Before
    fun setUp() {
        keyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.genKeyPair()
        serverSocket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        baseUrl = "http://127.0.0.1:${serverSocket.localPort}"
        serverRunning = true
        Thread { acceptLoop() }.apply { isDaemon = true }.start()
    }

    @After
    fun tearDown() {
        serverRunning = false
        ZteRouterSession.clearGatewayLockoutForTest(baseUrl)
        runCatching { serverSocket.close() }
    }

    private fun acceptLoop() {
        while (serverRunning) {
            try {
                val socket = serverSocket.accept()
                Thread { serveConnection(socket) }.apply { isDaemon = true }.start()
            } catch (e: Exception) {
                if (serverRunning) System.err.println("fake accept error: ${e.message}")
                return
            }
        }
    }

    private fun serveConnection(socket: Socket) {
        try {
            socket.soTimeout = 10_000
            val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.ISO_8859_1))
            val requestLine = reader.readLine() ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) return
            val method = parts[0]
            val target = parts[1]
            val headers = mutableMapOf<String, String>()
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) break
                val idx = line.indexOf(':')
                if (idx > 0) headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
            }
            val bodyText: String = when {
                headers["transfer-encoding"]?.contains("chunked") == true -> readChunked(reader)
                headers.containsKey("content-length") -> {
                    val len = headers["content-length"]!!.toInt()
                    val buf = CharArray(len)
                    var read = 0
                    while (read < len) {
                        val n = reader.read(buf, read, len - read)
                        if (n == -1) break
                        read += n
                    }
                    String(buf, 0, read)
                }
                else -> ""
            }
            val path = target.substringBefore("?")
            val query = target.substringAfter("?", "")
                .split("&").filter { it.isNotEmpty() }.associate { part ->
                    val kv = part.split("=", limit = 2)
                    URLDecoder.decode(kv[0], "UTF-8") to URLDecoder.decode(kv.getOrElse(1) { "" }, "UTF-8")
                }
            val response = handle(FakeRequest(method, path, query, headers, bodyText))
            writeResponse(socket.getOutputStream(), response)
        } catch (e: Exception) {
            System.err.println("fake serve error: ${e.message}")
        } finally {
            runCatching { socket.close() }
        }
    }

    private fun readChunked(reader: BufferedReader): String {
        val sb = StringBuilder()
        while (true) {
            val sizeLine = reader.readLine() ?: break
            val size = sizeLine.trim().toIntOrNull(16) ?: 0
            if (size == 0) {
                while (true) {
                    val t = reader.readLine()
                    if (t.isNullOrEmpty()) break
                }
                break
            }
            val buf = CharArray(size)
            var read = 0
            while (read < size) {
                val n = reader.read(buf, read, size - read)
                if (n == -1) break
                read += n
            }
            sb.append(buf, 0, read)
            reader.readLine()
        }
        return sb.toString()
    }

    private fun writeResponse(out: OutputStream, response: FakeResponse) {
        val bodyBytes = response.body.toByteArray(Charsets.UTF_8)
        val head = buildString {
            val reason = when (response.statusCode) {
                401 -> "Unauthorized"
                403 -> "Forbidden"
                404 -> "Not Found"
                else -> "OK"
            }
            append("HTTP/1.1 ${response.statusCode} $reason\r\n")
            append("Content-Type: ${response.contentType}\r\n")
            append("Content-Length: ${bodyBytes.size}\r\n")
            response.extraHeaders.forEach { (k, v) -> append("$k: $v\r\n") }
            append("Connection: close\r\n\r\n")
        }
        out.write(head.toByteArray(Charsets.ISO_8859_1))
        out.write(bodyBytes)
        out.flush()
    }

    private fun client(password: String = correctPassword, writes: Boolean = false) =
        ZteH188aClient.forTest(baseUrl, "vodafone", password, writesEnabled = writes)

    // ------------------------------------------------------------- fake router

    private fun pemWithLiteralNewlines(): String {
        val b64 = Base64.getMimeEncoder(64, "\n".toByteArray()).encodeToString(keyPair.public.encoded)
        val inner = b64.replace("\n", "\\n")
        return "-----BEGIN PUBLIC KEY-----\\n$inner\\n-----END PUBLIC KEY-----"
    }

    private fun xml(vararg pairs: Pair<String, String>): String =
        "<ajax_response_xml_root>" + pairs.joinToString("") { (n, v) ->
            "<Instance><ParaName>_InstID</ParaName><ParaValue>DEV.X</ParaValue>" +
                "<ParaName>$n</ParaName><ParaValue>$v</ParaValue></Instance>"
        } + "</ajax_response_xml_root>"

    private fun instance(id: String, vararg pairs: Pair<String, String>): String =
        "<Instance>" + xmlPairs(id, *pairs) + "</Instance>"

    private fun xmlPairs(id: String, vararg pairs: Pair<String, String>): String =
        pairs.joinToString("") { (n, v) -> "<ParaName>$n</ParaName><ParaValue>$v</ParaValue>" }

    private fun fullInstance(id: String, vararg pairs: Pair<String, String>): String =
        "<Instance><ParaName>_InstID</ParaName><ParaValue>$id</ParaValue>" +
            pairs.joinToString("") { (n, v) -> "<ParaName>$n</ParaName><ParaValue>$v</ParaValue>" } +
            "</Instance>"

    private fun parseForm(body: String): Map<String, String> =
        body.split("&").filter { it.isNotEmpty() }.associate { part ->
            val kv = part.split("=", limit = 2)
            URLDecoder.decode(kv[0], "UTF-8") to URLDecoder.decode(kv.getOrElse(1) { "" }, "UTF-8")
        }

    private fun respond(
        body: String,
        contentType: String = "text/xml; charset=utf-8",
        extraHeaders: Map<String, String> = emptyMap(),
    ): FakeResponse = FakeResponse(body, contentType, extraHeaders)

    @Volatile private var viewPagesMentionPasswordField = false

    private fun handle(req: FakeRequest): FakeResponse {
        totalRequests.incrementAndGet()
        return try {
            val forcedStatus = httpErrorStatusCode
            if (forcedStatus != null) {
                return FakeResponse(
                    body = "denied",
                    contentType = "text/plain; charset=utf-8",
                    statusCode = forcedStatus,
                )
            }
            val type = req.query["_type"]
            val tag = req.query["_tag"].orEmpty()
            val path = req.path
            val method = req.method
            when {
                path == "/" && method == "GET" && type == null -> {
                    // Like the real web UI, only a page navigation counts, not an AJAX GET.
                    if (sawLoginPost && req.headers["x-requested-with"] == null &&
                        req.headers["user-agent"].orEmpty().startsWith("Mozilla/")
                    ) {
                        sawRootGetAfterLoginPost = true
                    }
                    if (sessionCurrentlyExpired) {
                        return respond(
                            "<html><title>ZXHN H188A</title>" +
                                "<script>var pub = \"${pemWithLiteralNewlines()}\";</script>" +
                                "<form id=\"fLogin\"><input id=\"Frm_Username\" name=\"Username\">" +
                                "<input id=\"Frm_Password\" name=\"Password\" type=\"password\"></form></html>",
                            "text/html; charset=utf-8",
                        )
                    }
                    if (sawLoginPost && !gateCleared && postLoginGateMode != GateMode.NONE) {
                        return respond(gatePageHtml(postLoginGateMode), "text/html; charset=utf-8")
                    }
                    val menuJson = if (sawLoginPost && discoveredMenuTreeIds.isNotEmpty()) {
                        val items = discoveredMenuTreeIds.joinToString(",") { """{"id":"$it"}""" }
                        "var menuTreeJSON = [$items];"
                    } else {
                        ""
                    }
                    val mainChrome = if (sawLoginPost) """<div id="homeWrapper"></div>""" else ""
                    respond(
                        "<html><title>ZXHN H188A</title>" +
                            "<script>var pub = \"${pemWithLiteralNewlines()}\";$menuJson</script>" +
                            "$mainChrome<input type=\"hidden\" name=\"_sessionTOKEN\" value=\"\"></html>",
                        "text/html; charset=utf-8",
                    )
                }
                type == "loginData" && tag == "login_entry" && method == "GET" ->
                    respond("""{"sess_token":"$preLoginToken"}""", "application/json")
                type == "loginData" && tag == "login_token" ->
                    respond("<ajax_response_xml_root>$loginToken</ajax_response_xml_root>")
                type == "loginData" && tag == "login_entry" && method == "POST" -> {
                    sawLoginPost = true
                    val attemptNumber = loginPosts.incrementAndGet()
                    val form = parseForm(req.body)
                    val expectedHash = ZteH188aParser.sha256Hex(correctPassword + loginToken)
                    val ok = form["Password"] == expectedHash &&
                        form["_sessionTOKEN"] == preLoginToken &&
                        form["action"] == "login"
                    if (lockout || (lockoutAfterFirstLogin && attemptNumber >= 2)) {
                        respond(
                            """{"lockingTime":$lockoutSeconds,"sess_token":"","loginErrType":"lock"}""",
                            "application/json",
                        )
                    } else if (ok) {
                        sessionCurrentlyExpired = false
                        // Deliberately lowercase header name: cookie handling
                        // must be case-insensitive (PR #1 port).
                        respond(
                            """{"login_need_refresh":true,"sess_token":"$sessionToken","loginErrType":""}""",
                            "application/json",
                            mapOf("set-cookie" to "sess=abc123; Path=/"),
                        )
                    } else {
                        respond(
                            """{"sess_token":"","loginErrType":"auth","login_need_refresh":false}""",
                            "application/json",
                        )
                    }
                }
                type == "hiddenData" && tag == "skipWizard_data" && method == "POST" -> {
                    skipWizardPosts.add(req)
                    val form = parseForm(req.body)
                    if (form["IF_ACTION"] == "skip") {
                        if (postLoginGateMode == GateMode.WIZARD_WITH_SKIP) {
                            gateCleared = true
                        }
                        respond(
                            "<ajax_response_xml_root><IF_ERRORSTR>SUCC</IF_ERRORSTR>" +
                                "<IF_ERRORID>0</IF_ERRORID></ajax_response_xml_root>",
                        )
                    } else {
                        respond(
                            "<ajax_response_xml_root><IF_ERRORSTR>InvalidParam</IF_ERRORSTR>" +
                                "<IF_ERRORID>-1</IF_ERRORID></ajax_response_xml_root>",
                        )
                    }
                }
                type == "loginData" && tag == "login_changepwd" && method == "POST" -> {
                    changePwdPosts.add(req)
                    val form = parseForm(req.body)
                    if (form["action"] == "changepwd_cancel" &&
                        form["Password"].isNullOrEmpty() &&
                        form["NewPassword"].isNullOrEmpty()
                    ) {
                        gateCleared = true
                        respond("""{"login_need_refresh":true,"loginErrType":""}""", "application/json")
                    } else {
                        respond("""{"login_need_refresh":false,"loginErrType":"auth"}""", "application/json")
                    }
                }
                type == "loginData" && tag == "logout_entry" -> {
                    logoutPosts.incrementAndGet()
                    respond("""{"sess_token":""}""", "application/json")
                }
                type == "hiddenData" && tag == "msgShow_beforeLogin" -> {
                    val body = fullInstance(
                        "", "SoftwareVer" to softwareVer, "HardwareVer" to "V2.1.1",
                        "IPAddress" to "203.0.113.7", "SerialNumber" to "SYNTHSER123",
                        "dwV4AddrUpTime" to "7200",
                    )
                    respond(body)
                }
                type == "menuView" -> {
                    if (tag in notFoundViewTags) {
                        requestSequence.add("menuView:$tag:404")
                        return FakeResponse(
                            body = "<html><title>404 Not Found</title><body>" +
                                "<div id=\"blackMask\"></div><div id=\"tipLayer\">404 Not Found</div>" +
                                "</body></html>",
                            contentType = "text/html; charset=utf-8",
                            statusCode = 404,
                        )
                    }
                    if (viewPagesMentionPasswordField) {
                        viewsOpened.add(tag)
                        requestSequence.add("menuView:$tag")
                        return respond(
                            "<html><input id=\"Frm_Password\"></html>",
                            "text/html; charset=utf-8",
                        )
                    }
                    if (tag == expireFirstViewTag && !expiredViewOnce) {
                        expiredViewOnce = true
                        requestSequence.add("menuView:$tag:EXPIRED")
                        return respond(
                            "<html><input name=\"Frm_Password\" type=\"password\"></html>",
                            "text/html; charset=utf-8",
                        )
                    }
                    viewsOpened.add(tag)
                    lastOpenedViewTag = tag
                    requestSequence.add("menuView:$tag")
                    customMenuViewHtml[tag]?.let { custom ->
                        return respond(custom, "text/html; charset=utf-8")
                    }
                    val escaped = viewToken.map { "\\x%02x".format(it.code) }.joinToString("")
                    respond(
                        "<html><script>var _sessionTmpToken = \"$escaped\";</script></html>",
                        "text/html; charset=utf-8",
                    )
                }
                type == "menuData" && method == "GET" -> handleMenuDataGet(req, tag)
                type == "menuData" && method == "POST" -> handleMenuDataPost(req, tag)
                else -> respond(xml("IF_ERRORID" to "0", "IF_ERRORSTR" to "SUCC"))
            }
        } catch (e: Exception) {
            FakeResponse("fake error: ${e.message}")
        }
    }

    private fun handleMenuDataGet(req: FakeRequest, tag: String): FakeResponse {
        requestSequence.add("menuData:$tag")
        if (enforceStrictViewBinding) {
            val allowedView = when (tag) {
                "dsl_interface_status_lua.lua" -> "dslWanStatus"
                "wan_dsluser_config_lua.lua" -> "wan_dsluser_config"
                "wlan_status_lua.lua" -> "localNetStatus"
                "wlan_basiconoff_lua.lua" -> "wlanBasic"
                "dhcp4s_dhcphostinfo_m.lua" -> "lanMgrIpv4"
                "dhcp4s_dhcpbasiccfg_lua.lua" -> "lanMgrIpv4"
                else -> null
            }
            if (allowedView != null && lastOpenedViewTag != allowedView) {
                return respond(
                    "<ajax_response_xml_root><IF_ERRORID>-1</IF_ERRORID><IF_ERRORSTR>SessionTimeout</IF_ERRORSTR></ajax_response_xml_root>",
                )
            }
        }
        if (requireWebUiLoginSequence) {
            val cookieHeader = req.headers["cookie"].orEmpty()
            val refererHeader = req.headers["referer"].orEmpty()
            val hasCookie = cookieHeader.split(";").any { it.trim() == "_TESTCOOKIESUPPORT=1" }
            val hasReferer = refererHeader.isNotBlank()
            if (!hasCookie || !hasReferer || !sawRootGetAfterLoginPost) {
                return respond(
                    "<ajax_response_xml_root><IF_ERRORID>-1</IF_ERRORID><IF_ERRORSTR>SessionTimeout</IF_ERRORSTR></ajax_response_xml_root>",
                )
            }
        }
        if (sendClearingCookieOnDsl && tag == "wan_dsluser_config_lua.lua") {
            sawDslRequestAfterClear = true
            lastCookieHeaderAfterClear = req.headers["cookie"]
        }
        if (tag == expireFirstDataTag && !expiredOnce) {
            expiredOnce = true
            sessionCurrentlyExpired = true
            viewsOpened.remove(tag)
            return respond(
                "<html><input name=\"Frm_Password\" type=\"password\"></html>",
                "text/html; charset=utf-8",
            )
        }
        menuDataDelaysMs[tag]?.let { delayMs ->
            Thread.sleep(delayMs)
        }
        customMenuDataResponses[tag]?.let { customBody ->
            if (rootReturnsLoginFormOnTimeout && customBody.contains("SessionTimeout", ignoreCase = true)) {
                sessionCurrentlyExpired = true
            }
            return respond(customBody)
        }
        if (returnBlankDsl && tag == "dsl_interface_status_lua.lua") {
            return respond("")
        }
        val body = when (tag) {
            "dsl_interface_status_lua.lua" -> fullInstance(
                "DEV.DSL", "Status" to "Showtime",
                "Downstream_current_rate" to "51234", "Upstream_current_rate" to "10240",
                "Downstream_max_rate" to "80000", "Upstream_max_rate" to "20000",
                "Downstream_noise_margin" to "145", "Upstream_noise_margin" to "120",
                "Downstream_attenuation" to "25", "Upstream_attenuation" to "180",
                "DownCrc_errors" to "3",
            )
            "wan_dsluser_config_lua.lua" -> fullInstance("DEV.WAN", "XdslMode" to "VDSL2")
            "wlan_status_lua.lua" -> fullInstance(
                "DEV.WIFI.APN", "Band" to "2.4GHz", "ESSID" to "FakeHome",
                "Enable" to "1", "ChannelInUsed" to "6",
                "WPAAuthMode" to "WPA2PSK", "WPAEncryptType" to "AES",
                "WLANViewName" to "WLAN1",
            )
            "wlan_basiconoff_lua.lua" -> fullInstance(
                "DEV.WIFI.RDN", "Band" to "2.4GHz", "RadioStatus" to "1",
            )
            "dhcp4s_dhcphostinfo_m.lua" -> fullInstance(
                "DEV.HOST",
                "OBJ_DHCPHOSTINFO_ID.MACAddr" to "AA:BB:CC:DD:EE:99",
                "OBJ_DHCPHOSTINFO_ID.IPAddr" to "192.168.1.20",
                "OBJ_DHCPHOSTINFO_ID.HostName" to "FakeDevice",
                "OBJ_DHCPHOSTINFO_ID.PhyPortName" to "wlan0",
            )
            "dhcp4s_dhcpbasiccfg_lua.lua" -> fullInstance(
                dhcpInstId, "DNSServer1" to dnsPrimary, "DNSServer2" to dnsSecondary,
                "DnsServerSource" to dhcpDnsSource, "ServerEnable" to dhcpServerEnable,
            )
            else -> xml("IF_ERRORID" to "0", "IF_ERRORSTR" to "SUCC")
        }
        val extra = if (sendClearingCookieOnDsl && tag == "dsl_interface_status_lua.lua") {
            mapOf("set-cookie" to clearingCookieHeader)
        } else {
            emptyMap()
        }
        return respond(body, extraHeaders = extra)
    }

    private fun handleMenuDataPost(req: FakeRequest, tag: String): FakeResponse {
        menuDataPosts.incrementAndGet()
        val bodyText = req.body
        lastPostBody = bodyText
        lastCheckHeader = req.headers["check"]
        if (returnUnexpectedPostHtml) {
            if (applyDnsBeforeUnexpectedHtml && tag == "dhcp4s_dhcpbasiccfg_lua.lua") {
                val form = parseForm(bodyText)
                form["DNSServer1"]?.takeIf { it.isNotEmpty() }?.let { dnsPrimary = it }
                form["DNSServer2"]?.let { dnsSecondary = it }
            }
            return respond("<html><body>Unexpected confirmation</body></html>", "text/html; charset=utf-8")
        }
        if (tag == "dhcp4s_dhcpbasiccfg_lua.lua") {
            val form = parseForm(bodyText)
            synchronized(dnsPosts) { dnsPosts.add(form) }
            if (!ignoreDnsWrites) {
                form["DNSServer1"]?.takeIf { it.isNotEmpty() }?.let { dnsPrimary = it }
                form["DNSServer2"]?.let { newSec ->
                    if (!refuseClearingSecondaryDns || newSec.isNotEmpty()) {
                        dnsSecondary = newSec
                    }
                }
            }
        }
        return respond(xml("IF_ERRORID" to "0", "IF_ERRORSTR" to "SUCC"))
    }

    // ------------------------------------------------------------------- tests

    @Test
    fun snapshot_happyPath_singleLogin_andViewBeforeDataOrder() = runBlocking {
        val snap = client().snapshot()
        assertEquals("FakeHome", snap.wifi.ssid)
        assertEquals(51.2, snap.dsl.downstreamMbps, 0.001)
        assertEquals("1.1.1.1", snap.primaryDns)
        assertEquals(1, snap.devices.size)
        assertEquals(1, loginPosts.get())
        // Verify every menuData read was immediately preceded by its menuView.
        val expectedPairs = listOf(
            "menuView:dslWanStatus" to "menuData:dsl_interface_status_lua.lua",
            "menuView:wan_dsluser_config" to "menuData:wan_dsluser_config_lua.lua",
            "menuView:localNetStatus" to "menuData:wlan_status_lua.lua",
            "menuView:wlanBasic" to "menuData:wlan_basiconoff_lua.lua",
            "menuView:lanMgrIpv4" to "menuData:dhcp4s_dhcphostinfo_m.lua",
            "menuView:lanMgrIpv4" to "menuData:dhcp4s_dhcpbasiccfg_lua.lua",
        )
        for ((viewEntry, dataEntry) in expectedPairs) {
            val vIdx = requestSequence.indexOf(viewEntry)
            val dIdx = requestSequence.indexOf(dataEntry)
            assertTrue("Expected $viewEntry before $dataEntry in $requestSequence", vIdx in 0 until dIdx)
        }
    }

    @Test
    fun snapshot_concurrentShareOneLogin() = runBlocking {
        val c = client()
        val results = (1..3).map { async(Dispatchers.Default) { c.snapshot() } }.awaitAll()
        assertEquals(3, results.size)
        assertEquals(1, loginPosts.get())
    }

    @Test
    fun wrongPassword_exactlyOneAttempt() = runBlocking {
        val result = client(password = "wrong-pass").testConnection()
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()!!.message!!.contains("غير صحيحة"))
        assertEquals(1, loginPosts.get())
    }

    @Test
    fun lockout_noRetry() = runBlocking {
        lockout = true
        val result = client().testConnection()
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()!!.message!!.contains("مقفل"))
        assertEquals(1, loginPosts.get())
    }

    @Test
    fun expiredData_reloginAndRetryOnce() = runBlocking {
        expireFirstDataTag = "dsl_interface_status_lua.lua"
        val snap = client().snapshot()
        assertEquals("FakeHome", snap.wifi.ssid)
        // initial login + exactly one re-login
        assertEquals(2, loginPosts.get())
    }

    @Test
    fun expiredLookingMenuView_withValidData_needsNoRelogin() = runBlocking {
        expireFirstViewTag = "dslWanStatus"
        val snap = client().snapshot()
        assertEquals("FakeHome", snap.wifi.ssid)
        // The data response is authoritative: valid data means the session is alive.
        assertEquals(1, loginPosts.get())
    }

    @Test
    fun blankDslRead_recordedAsSectionErrorInsteadOfSilentSuccess() = runBlocking {
        returnBlankDsl = true
        val snap = client().snapshot()
        assertTrue(snap.sectionErrors.containsKey("dsl"))
        assertFalse(snap.dsl.hasDownstreamRate)
    }

    @Test
    fun lowercaseSetCookie_withMaxAgeNegative_clearsCookie() = runBlocking {
        sendClearingCookieOnDsl = true
        clearingCookieHeader = "sess=abc123; Max-Age = -1; Path=/"
        client().snapshot()
        assertTrue(sawDslRequestAfterClear)
        assertEquals("_TESTCOOKIESUPPORT=1", lastCookieHeaderAfterClear)
    }

    @Test
    fun lowercaseSetCookie_withPastExpires_clearsCookie() = runBlocking {
        sendClearingCookieOnDsl = true
        clearingCookieHeader = "sess=abc123; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Path=/"
        client().snapshot()
        assertTrue(sawDslRequestAfterClear)
        assertEquals("_TESTCOOKIESUPPORT=1", lastCookieHeaderAfterClear)
    }

    @Test
    fun webUiLoginSequence_sendsCookieRefererAndGetRootAfterLoginPost() = runBlocking {
        requireWebUiLoginSequence = true
        val snap = client().snapshot()
        assertEquals("FakeHome", snap.wifi.ssid)
        assertEquals("1.1.1.1", snap.primaryDns)
        assertEquals(1, loginPosts.get())
        assertTrue(sawRootGetAfterLoginPost)
    }

    @Test
    fun firmwareGate_blocksUnsupportedBeforeSendingPassword() = runBlocking {
        softwareVer = "SOME-OTHER-FIRMWARE"
        val result = client(writes = true).updateDns("9.9.9.9", "")
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()!!.message!!.contains("غير مدعوم") ||
            result.exceptionOrNull()!!.message!!.contains("يدعم"))
        assertEquals(0, loginPosts.get())
        assertEquals(0, menuDataPosts.get())
    }

    @Test
    fun dnsApplyAndRestore_withCheckHeaderVerified_andPreservesSourceAndEnable() = runBlocking {
        dhcpServerEnable = "0"
        dhcpDnsSource = "2"
        val c = client(writes = true)
        val applied = c.applyDnsAndGetPrevious("9.9.9.9", "149.112.112.112")
        assertTrue(applied.isSuccess)
        assertEquals("1.1.1.1", applied.getOrThrow().primary)
        assertEquals("9.9.9.9", dnsPrimary)
        // Check header must be RSA encryption of sha256(post body)
        val body = lastPostBody!!
        val check = lastCheckHeader!!
        val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
        cipher.init(Cipher.DECRYPT_MODE, keyPair.private)
        val decrypted = cipher.doFinal(Base64.getDecoder().decode(check)).toString(Charsets.UTF_8)
        assertEquals(ZteH188aParser.sha256Hex(body), decrypted)
        assertTrue(body.endsWith("&_sessionTOKEN=$viewToken"))
        assertEquals("0", dnsPosts.first()["ServerEnable"])
        assertEquals("2", dnsPosts.first()["DnsServerSource"])

        val restored = c.restoreDns("1.1.1.1", "1.0.0.1")
        assertTrue(restored.isSuccess)
        assertEquals("1.1.1.1", dnsPrimary)
    }

    @Test
    fun dnsIgnoredWrite_countsAsFailure_andAttemptsRollback() = runBlocking {
        ignoreDnsWrites = true
        val result = client(writes = true).updateDns("9.9.9.9", "")
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()!!.message!!.contains("لم يتم تأكيد"))
        assertEquals(2, menuDataPosts.get())
    }

    @Test
    fun dnsClearSecondaryRefused_failsAndRollsBack() = runBlocking {
        refuseClearingSecondaryDns = true
        val result = client(writes = true).updateDns("9.9.9.9", "")
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()!!.message!!.contains("لم يتم تأكيد"))
        assertEquals("1.1.1.1", dnsPrimary)
        assertEquals("1.0.0.1", dnsSecondary)
    }

    @Test
    fun dnsWrite_missingInstId_abortsWithoutPosting() = runBlocking {
        dhcpInstId = ""
        val result = client(writes = true).updateDns("9.9.9.9", "")
        assertTrue(result.isFailure)
        assertEquals(0, menuDataPosts.get())
    }

    @Test
    fun postSection_doesNotRetryOnUnexpectedNonXmlResponse() = runBlocking {
        returnUnexpectedPostHtml = true
        val result = client(writes = true).updateDns("9.9.9.9", "")
        assertTrue(result.isFailure)
        assertEquals(1, menuDataPosts.get())
    }

    @Test
    fun betaWrites_failClosedWithoutAnyNetworkCall() = runBlocking {
        val c = client(writes = false)
        assertTrue(c.updateDns("9.9.9.9", "").isFailure)
        assertTrue(c.reboot().isFailure)
        assertTrue(c.setDeviceBlocked("AA:BB:CC:DD:EE:11", true).isFailure)
        assertEquals(0, totalRequests.get())
        assertEquals(0, menuDataPosts.get())
    }

    @Test
    fun wifiValidation_happensBeforeAnyNetwork() = runBlocking {
        val c = client()
        val ssidTooLong = "x".repeat(33)
        val bad = c.updateWifi(WifiUpdate(ssid = ssidTooLong, password = "valid-password", enabled = true))
        assertTrue(bad.isFailure)
        assertEquals(0, totalRequests.get())

        val badPass = c.updateWifi(WifiUpdate(ssid = "ValidName", password = "short", enabled = true))
        assertTrue(badPass.isFailure)
        assertEquals(0, totalRequests.get())
    }

    @Test
    fun wifiValidInput_failsClosedLocallyInBeta() = runBlocking {
        val result = client().updateWifi(
            WifiUpdate(ssid = "ValidName", password = "valid-password", enabled = true),
        )
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()!!.message!!.contains("البيتا") ||
            result.exceptionOrNull()!!.message!!.contains("غير مفعّل"))
        assertEquals(0, totalRequests.get())
    }

    @Test
    fun passwordProvider_isLazy() = runBlocking {
        val calls = AtomicInteger(0)
        val session = ZteRouterSession(
            baseUrl = baseUrl,
            username = "vodafone",
            passwordProvider = { calls.incrementAndGet(); correctPassword },
            enforcePinning = false,
        )
        val c = ZteH188aClient(
            gatewayIp = "127.0.0.1",
            username = "vodafone",
            passwordProvider = { calls.incrementAndGet(); correctPassword },
            writesEnabledFlag = false,
            sessionOverride = session,
        )
        assertEquals(0, calls.get())
        assertTrue(c.testConnection().isSuccess)
        assertTrue(calls.get() >= 1)
    }

    @Test
    fun cleartextBlocked_hasDedicatedArabicMessage() {
        val msg = ZteRouterSession.describeNetworkError(
            java.net.UnknownServiceException("CLEARTEXT communication not permitted"),
            "192.168.1.1",
        )
        assertTrue(msg.contains("غير مشفر"))
        assertFalse(msg.contains("CLEARTEXT"))
    }

    @Test
    fun http401And403_returnDedicatedArabicError() = runBlocking {
        for (code in listOf(401, 403)) {
            httpErrorStatusCode = code
            val res = client().testConnection()
            assertTrue("Expected failure for HTTP $code", res.isFailure)
            val msg = res.exceptionOrNull()!!.message.orEmpty()
            assertTrue("Unexpected message for HTTP $code: $msg", msg.contains("HTTP $code") && msg.contains("رفض الراوتر"))
        }
        httpErrorStatusCode = null
    }

    @Test
    fun logout_clearsSessionAndRequiresRelogin() = runBlocking {
        val c = client()
        val first = c.snapshot()
        assertEquals("FakeHome", first.wifi.ssid)
        assertEquals(1, loginPosts.get())

        c.logout()

        val second = c.snapshot()
        assertEquals("FakeHome", second.wifi.ssid)
        assertEquals(2, loginPosts.get())
    }

    @Test
    fun c02_wrongPasswordAcrossThreeSnapshots_sendsOnlyOneLoginPost() = runBlocking {
        val c = client(password = "wrong-pass")
        repeat(3) {
            val res = runCatching { c.snapshot() }
            assertTrue("Expected auth failure", res.isFailure)
        }
        assertEquals(1, loginPosts.get())
    }

    @Test
    fun c02_lockoutAcrossMultipleSnapshots_sendsOnlyOneLoginPost() = runBlocking {
        lockout = true
        lockoutSeconds = 30
        val c = client()
        repeat(3) {
            val res = runCatching { c.snapshot() }
            assertTrue("Expected lockout failure", res.isFailure)
            assertTrue(res.exceptionOrNull()!!.message!!.contains("مقفل"))
        }
        assertEquals(1, loginPosts.get())
    }

    @Test
    fun c03_sessionExpiryFollowedByLockout_abortsAndSendsAtMostTwoLoginPosts() = runBlocking {
        expireFirstDataTag = "dsl_interface_status_lua.lua"
        lockoutAfterFirstLogin = true
        val res = runCatching { client().snapshot() }
        assertTrue("Expected auth failure after expiry+lockout", res.isFailure)
        assertTrue(
            "Expected at most 2 login POSTs, got ${loginPosts.get()}",
            loginPosts.get() <= 2,
        )
    }

    @Test
    fun c05_readWithDirectIfErrorIdTag_recordedAsSectionError() = runBlocking {
        customMenuDataResponses = mapOf(
            "dhcp4s_dhcphostinfo_m.lua" to "<ajax_response_xml_root><IF_ERRORID>-1</IF_ERRORID></ajax_response_xml_root>",
        )
        val snap = client().snapshot()
        assertTrue(
            "Expected devices section error for direct IF_ERRORID=-1",
            snap.sectionErrors.containsKey("devices"),
        )
    }

    @Test
    fun c05_readWithParaNameSessionTimeout_triggersReloginInsteadOfEmptyDevices() = runBlocking {
        rootReturnsLoginFormOnTimeout = true
        val timeoutBody = "<ajax_response_xml_root><Instance>" +
            "<ParaName>IF_ERRORID</ParaName><ParaValue>-1</ParaValue>" +
            "<ParaName>IF_ERRORSTR</ParaName><ParaValue>SessionTimeout</ParaValue>" +
            "</Instance></ajax_response_xml_root>"
        customMenuDataResponses = mapOf("dhcp4s_dhcphostinfo_m.lua" to timeoutBody)
        val snap = client().snapshot()
        assertEquals("Expected initial login + 1 re-login", 2, loginPosts.get())
        assertTrue("Expected devices section error after persistent SessionTimeout", snap.sectionErrors.containsKey("devices"))
        assertEquals(com.ahmedsameh.routerh188a.data.SectionState.FAILED, snap.sectionState("devices"))
    }

    @Test
    fun c02_lockoutTimer_honorsLockingTimeEvenAcrossManualReset() = runBlocking {
        lockout = true
        lockoutSeconds = 30
        var nowMs = 1_000_000L
        val c = ZteH188aClient.forTest(
            baseUrl = baseUrl,
            username = "vodafone",
            password = correctPassword,
            nowMsProvider = { nowMs },
        )
        val first = runCatching { c.snapshot() }
        assertTrue(first.isFailure)
        assertTrue(first.exceptionOrNull()!!.message!!.contains("30 ثانية"))
        assertEquals(1, loginPosts.get())

        // User retries after only 10 seconds: lockout must still hold (no POST).
        nowMs += 10_000L
        c.resetAuthFailure()
        val duringLockout = runCatching { c.snapshot() }
        assertTrue(duringLockout.isFailure)
        assertTrue(duringLockout.exceptionOrNull()!!.message!!.contains("20 ثانية"))
        assertEquals(1, loginPosts.get())

        // After lockingTime expires and user explicitly retries, allow one attempt.
        nowMs += 25_000L
        lockout = false
        c.resetAuthFailure()
        val afterLockout = c.snapshot()
        assertEquals("FakeHome", afterLockout.wifi.ssid)
        assertEquals(2, loginPosts.get())
    }

    @Test
    fun c03_multipleExpiredSectionsInOneSnapshot_reloginAtMostOnce() = runBlocking {
        rootReturnsLoginFormOnTimeout = true
        val timeoutBody = "<ajax_response_xml_root>" +
            "<IF_ERRORID>-1</IF_ERRORID><IF_ERRORSTR>SessionTimeout</IF_ERRORSTR>" +
            "</ajax_response_xml_root>"
        customMenuDataResponses = mapOf(
            "dsl_interface_status_lua.lua" to timeoutBody,
            "wlan_status_lua.lua" to timeoutBody,
        )
        val res = runCatching { client().snapshot() }
        // First section fails after 1 re-login; second section hits snapshot budget and aborts without a 3rd login POST.
        assertTrue("Expected snapshot to fail or abort on repeated expiry", res.isFailure || loginPosts.get() <= 2)
        assertTrue("Expected at most 2 login POSTs, got ${loginPosts.get()}", loginPosts.get() <= 2)
    }

    @Test
    fun c03_twoSessionTimeoutSections_keepsOtherSectionsAndSendsExactlyTwoLogins() = runBlocking {
        rootReturnsLoginFormOnTimeout = true
        val timeoutBody = "<ajax_response_xml_root>" +
            "<IF_ERRORID>-1</IF_ERRORID><IF_ERRORSTR>SessionTimeout</IF_ERRORSTR>" +
            "</ajax_response_xml_root>"
        customMenuDataResponses = mapOf(
            "dsl_interface_status_lua.lua" to timeoutBody,
            "wlan_status_lua.lua" to timeoutBody,
        )
        val snap = client().snapshot()
        assertEquals(2, loginPosts.get())
        assertEquals(com.ahmedsameh.routerh188a.data.SectionState.FAILED, snap.sectionState("dsl"))
        assertEquals(com.ahmedsameh.routerh188a.data.SectionState.FAILED, snap.sectionState("wifi_status"))
        assertEquals(
            "انتهت جلسة الراوتر مجددًا؛ تعذرت قراءة هذا القسم.",
            snap.sectionErrors["wifi_status"],
        )
        assertEquals(com.ahmedsameh.routerh188a.data.SectionState.LOADED, snap.sectionState("wanConfig"))
        assertEquals(com.ahmedsameh.routerh188a.data.SectionState.LOADED, snap.sectionState("wifi_radio"))
        assertEquals(com.ahmedsameh.routerh188a.data.SectionState.LOADED, snap.sectionState("devices"))
        assertEquals(com.ahmedsameh.routerh188a.data.SectionState.LOADED, snap.sectionState("dns"))
        assertEquals(1, snap.devices.size)
        assertEquals("1.1.1.1", snap.primaryDns)
    }

    @Test
    fun snapshot_allCoreSectionsFail_appendsFailedKeysInBrackets() = runBlocking {
        rootReturnsLoginFormOnTimeout = true
        val timeoutBody = "<ajax_response_xml_root>" +
            "<IF_ERRORID>-1</IF_ERRORID><IF_ERRORSTR>SessionTimeout</IF_ERRORSTR>" +
            "</ajax_response_xml_root>"
        customMenuDataResponses = mapOf(
            "dsl_interface_status_lua.lua" to timeoutBody,
            "wlan_status_lua.lua" to timeoutBody,
            "dhcp4s_dhcphostinfo_m.lua" to timeoutBody,
            "dhcp4s_dhcpbasiccfg_lua.lua" to timeoutBody,
        )
        val res = runCatching { client().snapshot() }
        assertTrue(res.isFailure)
        val msg = res.exceptionOrNull()!!.message.orEmpty()
        assertTrue("Expected failed keys in brackets, got: $msg", msg.contains("[dsl, wifi_status, devices, dns]"))
        assertEquals(2, loginPosts.get())
    }

    @Test
    fun viewPageContainingPasswordField_doesNotHideValidData() = runBlocking {
        viewPagesMentionPasswordField = true
        val snapshot = client().snapshot()
        assertTrue(snapshot.sectionErrors.toString(), snapshot.sectionErrors.isEmpty())
        assertEquals(1, loginPosts.get())
    }

    @Test
    fun rejectedReads_reportDiagnosticWithoutSecrets() = runBlocking {
        rootReturnsLoginFormOnTimeout = true
        val timeoutBody = "<ajax_response_xml_root>" +
            "<IF_ERRORSTR>SessionTimeout</IF_ERRORSTR></ajax_response_xml_root>"
        customMenuDataResponses = listOf(
            "dsl_interface_status_lua.lua", "wlan_status_lua.lua",
            "dhcp4s_dhcphostinfo_m.lua", "dhcp4s_dhcpbasiccfg_lua.lua",
        ).associateWith { timeoutBody }
        val message = runCatching { client().snapshot() }.exceptionOrNull()?.message.orEmpty()
        assertTrue(message, message.contains("[d3 dsl_interface_status"))
        assertTrue(message, message.contains("err=SessionTimeout"))
        assertTrue(message, !message.contains(correctPassword) && !message.contains(preLoginToken))
    }

    @Test
    fun c04_snapshotTimeoutAfterFirstSection_preservesLoadedAndReportsArabicTimeout() = runBlocking {
        menuDataDelaysMs = mapOf("wan_dsluser_config_lua.lua" to 250L)
        val c = ZteH188aClient.forTest(
            baseUrl = baseUrl,
            username = "vodafone",
            password = correctPassword,
            snapshotTimeoutMs = 120L,
        )
        val snap = c.snapshot()
        assertEquals(com.ahmedsameh.routerh188a.data.SectionState.LOADED, snap.sectionState("dsl"))
        assertEquals(com.ahmedsameh.routerh188a.data.SectionState.FAILED, snap.sectionState("wanConfig"))
        assertEquals(com.ahmedsameh.routerh188a.data.SectionState.UNKNOWN, snap.sectionState("wifi_status"))
        assertEquals(com.ahmedsameh.routerh188a.data.SectionState.UNKNOWN, snap.sectionState("devices"))
        assertTrue(snap.sectionErrors["timeout"].orEmpty().contains("انتهت مهلة"))
    }

    @Test
    fun c04_snapshotTimeoutBeforeAnyCoreSection_throwsIoExceptionNotTimeoutCancellation() = runBlocking {
        menuDataDelaysMs = mapOf("dsl_interface_status_lua.lua" to 250L)
        val c = ZteH188aClient.forTest(
            baseUrl = baseUrl,
            username = "vodafone",
            password = correctPassword,
            snapshotTimeoutMs = 120L,
        )
        val res = runCatching { c.snapshot() }
        assertTrue(res.isFailure)
        val err = res.exceptionOrNull()!!
        assertFalse("Must not leak TimeoutCancellationException", err is kotlinx.coroutines.TimeoutCancellationException)
        assertTrue(err is java.io.IOException)
        assertTrue(err.message.orEmpty().contains("انتهت مهلة"))
    }

    @Test
    fun c06_snapshotPopulatesSectionStatesForLoadedAndFailedSections() = runBlocking {
        customMenuDataResponses = mapOf(
            "wlan_status_lua.lua" to "<ajax_response_xml_root><IF_ERRORID>-1</IF_ERRORID></ajax_response_xml_root>",
            "dhcp4s_dhcphostinfo_m.lua" to "<ajax_response_xml_root><IF_ERRORID>5</IF_ERRORID></ajax_response_xml_root>",
        )
        val snap = client().snapshot()
        assertEquals(com.ahmedsameh.routerh188a.data.SectionState.LOADED, snap.sectionState("dsl"))
        assertEquals(com.ahmedsameh.routerh188a.data.SectionState.FAILED, snap.sectionState("wifi_status"))
        assertEquals(com.ahmedsameh.routerh188a.data.SectionState.FAILED, snap.sectionState("devices"))
        assertEquals(com.ahmedsameh.routerh188a.data.SectionState.LOADED, snap.sectionState("dns"))
    }

    @Test
    fun c02_lockoutDeadline_persistsAcrossTwoClientInstancesForSameGateway() = runBlocking {
        lockout = true
        lockoutSeconds = 30
        var nowMs = 2_000_000L

        val firstClient = ZteH188aClient.forTest(
            baseUrl = baseUrl,
            username = "vodafone",
            password = correctPassword,
            nowMsProvider = { nowMs },
        )
        val firstResult = runCatching { firstClient.snapshot() }
        assertTrue(firstResult.isFailure)
        assertTrue(firstResult.exceptionOrNull()!!.message!!.contains("30 ثانية"))
        assertEquals(1, loginPosts.get())

        // Simulate rebuildClient / connection-test client creating a brand-new instance for the same gateway.
        nowMs += 10_000L
        val secondClient = ZteH188aClient.forTest(
            baseUrl = baseUrl,
            username = "vodafone",
            password = correctPassword,
            nowMsProvider = { nowMs },
        )
        val duringLockout = secondClient.testConnection()
        assertTrue(duringLockout.isFailure)
        assertTrue(duringLockout.exceptionOrNull()!!.message!!.contains("20 ثانية"))
        assertEquals("Second client must honor shared gateway lockingTime without sending a login POST", 1, loginPosts.get())

        // After lockingTime expires, the second client is allowed one attempt.
        nowMs += 25_000L
        lockout = false
        val afterLockout = secondClient.testConnection()
        assertTrue(afterLockout.isSuccess)
        assertEquals(2, loginPosts.get())
    }

    @Test
    fun c09_dnsUnexpectedResponseAfterRouterApplied_rereadsAndRollsBack() = runBlocking {
        returnUnexpectedPostHtml = true
        applyDnsBeforeUnexpectedHtml = true
        val res = client(writes = true).updateDns("9.9.9.9", "149.112.112.112")
        assertTrue(res.isFailure)
        val msg = res.exceptionOrNull()!!.message.orEmpty()
        assertTrue("Expected rollback confirmation or error after unexpected reply, got: $msg", msg.contains("استعادة") || msg.contains("غيّر"))
        // Rollback sends a second POST restoring original DNS.
        assertEquals("1.1.1.1", dnsPrimary)
        assertEquals("1.0.0.1", dnsSecondary)
    }

    @Test
    fun c09_dnsUnexpectedResponseWithoutChange_confirmsSettingsUnchanged() = runBlocking {
        returnUnexpectedPostHtml = true
        applyDnsBeforeUnexpectedHtml = false
        val c = client(writes = true)
        val res = c.updateDns("9.9.9.9", "149.112.112.112")
        assertTrue(res.isFailure)
        val msg = res.exceptionOrNull()!!.message.orEmpty()
        assertTrue("Expected confirmation that DNS did not change, got: $msg", msg.contains("لم تتغير") || msg.contains("تأكيد"))
        assertEquals("1.1.1.1", dnsPrimary)
        assertEquals("1.0.0.1", dnsSecondary)
    }

    @Test
    fun c08_draftConnectionTest_logsOutSessionOnRouter() = runBlocking {
        val c = client()
        val res = com.ahmedsameh.routerh188a.ui.runDraftConnectionTest(c)
        assertTrue("Expected draft test success, got: ${res.exceptionOrNull()}", res.isSuccess)
        assertEquals("Draft test must log out its router session", 1, logoutPosts.get())
    }

    @Test
    fun c12_pendingPin_notSavedUntilCommitAfterFirmwareGate() {
        var savedPin: String? = null
        val session = ZteRouterSession(
            baseUrl = "https://192.168.1.1",
            username = "vodafone",
            passwordProvider = { correctPassword },
            pinProvider = { savedPin },
            pinSaver = { savedPin = it },
            enforcePinning = true,
        )
        val certA = syntheticCert(byteArrayOf(1, 2, 3, 4))
        val certB = syntheticCert(byteArrayOf(5, 6, 7, 8))

        // First handshake holds pin in memory only; pinSaver must NOT run before firmware gate.
        session.verifyServerPinForTest(arrayOf(certA))
        assertEquals(null, savedPin)

        // Switching certs mid-session before commit must still be rejected.
        val mismatch = runCatching { session.verifyServerPinForTest(arrayOf(certB)) }
        assertTrue(mismatch.isFailure)
        assertTrue(mismatch.exceptionOrNull() is java.security.cert.CertificateException)
        assertEquals(null, savedPin)

        // After firmware gate passes, commitPendingPin persists the pin.
        session.commitPendingPin()
        assertTrue(!savedPin.isNullOrBlank())
    }

    @Test
    fun pendingPin_discardedWhenFirmwareGateFails() = runBlocking {
        var savedPin: String? = null
        val session = ZteRouterSession(
            baseUrl = baseUrl,
            username = "vodafone",
            passwordProvider = { correctPassword },
            pinProvider = { savedPin },
            pinSaver = { savedPin = it },
            enforcePinning = false,
        )
        val certA = syntheticCert(byteArrayOf(10, 20, 30, 40))
        val certB = syntheticCert(byteArrayOf(50, 60, 70, 80))

        // Simulate handshake holding certA as pending before firmware gate check.
        session.verifyServerPinForTest(arrayOf(certA))
        assertEquals(null, savedPin)

        // Firmware gate rejects unsupported router -> client must discard pendingPin.
        softwareVer = "UNSUPPORTED_ROUTER"
        val c = ZteH188aClient(
            gatewayIp = "127.0.0.1",
            username = "vodafone",
            passwordProvider = { correctPassword },
            sessionOverride = session,
        )
        val res = runCatching { c.snapshot() }
        assertTrue(res.isFailure)
        assertEquals(null, savedPin)

        // Because pendingPin was discarded, a subsequent handshake with certB is NOT rejected against certA.
        session.verifyServerPinForTest(arrayOf(certB))
        assertEquals(null, savedPin)
    }

    @Test
    fun c28_concurrentEnsureLoggedIn_sharesSingleLoginInsideAuthMutex() = runBlocking {
        val session = ZteRouterSession(
            baseUrl = baseUrl,
            username = "vodafone",
            passwordProvider = { correctPassword },
            enforcePinning = false,
        )
        (1..5).map {
            async(Dispatchers.Default) { session.ensureLoggedIn() }
        }.awaitAll()
        assertEquals("authMutex single-flight must send exactly 1 login POST", 1, loginPosts.get())
    }

    @Test
    fun view404_marksSectionUnsupported_singleLogin_andLoadsOtherSections() = runBlocking {
        notFoundViewTags = setOf("lanMgrIpv4")
        customMenuDataResponses = mapOf(
            "dhcp4s_dhcpbasiccfg_lua.lua" to "<ajax_response_xml_root><IF_ERRORSTR>SessionTimeout</IF_ERRORSTR></ajax_response_xml_root>",
        )
        val snap = client().snapshot()
        assertEquals(1, loginPosts.get())
        assertEquals(com.ahmedsameh.routerh188a.data.SectionState.UNSUPPORTED, snap.sectionState("dns"))
        assertEquals(com.ahmedsameh.routerh188a.data.SectionState.LOADED, snap.sectionState("dsl"))
        assertEquals(com.ahmedsameh.routerh188a.data.SectionState.LOADED, snap.sectionState("wifi_status"))
        assertEquals(com.ahmedsameh.routerh188a.data.SectionState.LOADED, snap.sectionState("devices"))
        assertFalse(
            "Must not call menuData after its menuView returned 404",
            requestSequence.contains("menuData:dhcp4s_dhcpbasiccfg_lua.lua"),
        )
    }

    @Test
    fun sessionTimeoutWhileSessionAlive_doesNotRelogin_marksSectionUnsupported() = runBlocking {
        rootReturnsLoginFormOnTimeout = false
        val timeoutBody = "<ajax_response_xml_root><IF_ERRORSTR>SessionTimeout</IF_ERRORSTR></ajax_response_xml_root>"
        customMenuDataResponses = mapOf(
            "dhcp4s_dhcpbasiccfg_lua.lua" to timeoutBody,
            "Localnet_LanMgrIpv4_DHCPBasicCfg_lua.lua" to timeoutBody,
        )
        val snap = client().snapshot()
        assertEquals(1, loginPosts.get())
        assertEquals(com.ahmedsameh.routerh188a.data.SectionState.UNSUPPORTED, snap.sectionState("dns"))
        assertEquals(com.ahmedsameh.routerh188a.data.SectionState.LOADED, snap.sectionState("dsl"))
        assertEquals(com.ahmedsameh.routerh188a.data.SectionState.LOADED, snap.sectionState("wifi_status"))
    }

    @Test
    fun postLoginChangePwdGate_withSkipAndCancel_skipsSafelyWithEmptyPasswords() = runBlocking {
        postLoginGateMode = GateMode.CHANGE_PWD_WITH_SKIP_AND_CANCEL
        discoveredMenuTreeIds = listOf("homePage", "dslWanStatus", "wan_dsluser_config", "wlanBasic", "localNetStatus", "lanMgrIpv4")
        val snap = client().snapshot()
        assertEquals(1, loginPosts.get())
        assertEquals(1, skipWizardPosts.size)
        assertEquals("IF_ACTION=skip", skipWizardPosts[0].body)
        assertEquals(null, skipWizardPosts[0].headers["check"])
        assertEquals(1, changePwdPosts.size)
        assertEquals(null, changePwdPosts[0].headers["check"])
        val cancelForm = parseForm(changePwdPosts[0].body)
        assertEquals("changepwd_cancel", cancelForm["action"])
        assertEquals("", cancelForm["Password"])
        assertEquals("", cancelForm["NewPassword"])
        assertEquals("", cancelForm["FakePasPassword"])
        assertEquals("", cancelForm["FakePasNewPassword"])
        assertEquals(sessionToken, cancelForm["_sessionTOKEN"])
        assertFalse("encode RSA header should be populated when JS sets encode=1", cancelForm["encode"].isNullOrBlank())
        assertEquals("FakeHome", snap.wifi.ssid)
        assertEquals("1.1.1.1", snap.primaryDns)
    }

    @Test
    fun postLoginWizardGate_withSkip_sendsExactIfActionSkip() = runBlocking {
        postLoginGateMode = GateMode.WIZARD_WITH_SKIP
        val snap = client().snapshot()
        assertEquals(1, loginPosts.get())
        assertEquals(1, skipWizardPosts.size)
        assertEquals("IF_ACTION=skip", skipWizardPosts[0].body)
        assertEquals(0, changePwdPosts.size)
        assertEquals("FakeHome", snap.wifi.ssid)
    }

    @Test
    fun postLoginChangePwdGate_withoutCancel_failsWithBrowserMessage_noPasswordSent() = runBlocking {
        postLoginGateMode = GateMode.CHANGE_PWD_NO_CANCEL
        val res = runCatching { client().snapshot() }
        assertTrue(res.isFailure)
        val msg = res.exceptionOrNull()!!.message.orEmpty()
        assertTrue("Expected Arabic browser guidance, got: $msg", msg.contains("المتصفح"))
        assertEquals(1, loginPosts.get())
        assertEquals(0, changePwdPosts.size)
    }

    @Test
    fun postLoginAnotherUserGate_failsWithCloseOtherSessionMessage() = runBlocking {
        postLoginGateMode = GateMode.ANOTHER_USER
        val res = runCatching { client().snapshot() }
        assertTrue(res.isFailure)
        val msg = res.exceptionOrNull()!!.message.orEmpty()
        assertTrue("Expected another-user message, got: $msg", msg.contains("مستخدم آخر"))
        assertEquals(1, loginPosts.get())
    }

    @Test
    fun fallbackDiscovery_whenPrimaryView404_usesDiscoveredFallbackView() = runBlocking {
        notFoundViewTags = setOf("localNetStatus")
        discoveredMenuTreeIds = listOf("homePage", "dslWanStatus", "wan_dsluser_config", "wlanConfig", "wlanBasic", "lanMgrIpv4")
        val timeoutBody = "<ajax_response_xml_root><IF_ERRORSTR>SessionTimeout</IF_ERRORSTR></ajax_response_xml_root>"
        customMenuDataResponses = mapOf(
            "wlan_sssidconf_lua.lua" to timeoutBody,
            "wlan_wlansssidconf_lua.lua" to timeoutBody,
            "wlan_wlanssidconf_lua.lua" to timeoutBody,
        )
        val snap = client().snapshot()
        assertEquals(1, loginPosts.get())
        assertEquals(com.ahmedsameh.routerh188a.data.SectionState.LOADED, snap.sectionState("wifi_status"))
        assertEquals("FakeHome", snap.wifi.ssid)
    }

    @Test
    fun strictViewBinding_matchesRealRouterHar_loadsAllSectionsZeroSessionTimeouts() = runBlocking {
        enforceStrictViewBinding = true
        val snap = client().snapshot()
        assertEquals(1, loginPosts.get())
        assertTrue("Expected no section errors, got: ${snap.sectionErrors}", snap.sectionErrors.isEmpty())
        assertEquals("FakeHome", snap.wifi.ssid)
        assertEquals(1, snap.devices.size)
        assertEquals("1.1.1.1", snap.primaryDns)
        assertEquals(51.2, snap.dsl.downstreamMbps, 0.001)
    }

    @Test
    fun diagnosticsReport_containsStructureNamesOnly_neverSecretsOrValues() = runBlocking {
        postLoginGateMode = GateMode.CHANGE_PWD_WITH_SKIP_AND_CANCEL
        notFoundViewTags = setOf("lanMgrIpv4")
        discoveredMenuTreeIds = listOf("homePage", "dslWanStatus", "wan_dsluser_config", "wlanBasic", "localNetStatus")
        customMenuDataResponses = mapOf(
            "accessdev_ssiddev_lua.lua" to "<ajax_response_xml_root><OBJ_ACCESSDEV_ID>" +
                "<Instance><ParaName>HostName</ParaName><ParaValue>SecretLaptop</ParaValue>" +
                "<ParaName>MACAddress</ParaName><ParaValue>AA:BB:CC:DD:EE:99</ParaValue>" +
                "<ParaName>IPAddress</ParaName><ParaValue>192.168.1.20</ParaValue></Instance>" +
                "</OBJ_ACCESSDEV_ID></ajax_response_xml_root>",
        )
        val c = client()
        c.snapshot()
        val report = c.diagnosticsReport()
        assertTrue(report, report.contains("pageType: CHANGE_PASSWORD -> MAIN"))
        assertTrue(report, report.contains("title: ZXHN H188A"))
        assertTrue(report, report.contains("elementIds:"))
        assertTrue(report, report.contains("discoveredViewIds:"))
        assertTrue(report, report.contains("dslWanStatus: ok"))
        assertTrue(report, report.contains("lanMgrIpv4: 404"))
        assertTrue(report, report.contains("OBJ_ACCESSDEV_ID"))
        // Strict privacy checks: no password, tokens, cookie values, MACs, SSIDs, or IPs.
        val forbidden = listOf(
            correctPassword,
            preLoginToken,
            sessionToken,
            loginToken,
            viewToken,
            "abc123",
            "AA:BB:CC:DD:EE:99",
            "FakeHome",
            "192.168.1.20",
            "1.1.1.1",
            "SecretLaptop",
        )
        for (secret in forbidden) {
            assertFalse("Diagnostics report leaked '$secret':\n$report", report.contains(secret))
        }
    }

    private fun gatePageHtml(mode: GateMode): String = when (mode) {
        GateMode.CHANGE_PWD_WITH_SKIP_AND_CANCEL ->
            "<html><title>ZXHN H188A</title>" +
                "<form id=\"fLogin\">" +
                "<span id=\"login_warn_span\">Note: For security, please modify the initial password.</span>" +
                "<input type=\"hidden\" id=\"action\" name=\"action\" value=\"\">" +
                "<input type=\"hidden\" name=\"_sessionTOKEN\" value=\"$sessionToken\">" +
                "<input type=\"hidden\" id=\"encode\" name=\"encode\" value=\"\">" +
                "<input id=\"Username\" name=\"Username\" value=\"vodafone\" readonly>" +
                "<input id=\"Password\" name=\"Password\" type=\"password\">" +
                "<input id=\"NewPassword\" name=\"NewPassword\" type=\"password\">" +
                "<button id=\"Btn_custom_skip\" type=\"button\">Skip</button>" +
                "<button id=\"Btn_cancel\" type=\"button\">Cancel</button>" +
                "<button id=\"Btn_apply\" type=\"button\">Apply</button>" +
                "</form>" +
                "<script>" +
                "var pub = \"${pemWithLiteralNewlines()}\";" +
                "\$(\"#Btn_custom_skip\").click(function(){\$.post(\"/?_type=hiddenData&_tag=skipWizard_data\",\"IF_ACTION=skip\",undefined,\"xml\");\$(\"#Btn_cancel\").click();});" +
                "\$(\"#Btn_cancel\").click(function(){\$(\"#Password\").attr(\"encode\",\"1\");\$(\"#action\").val(\"changepwd_cancel\");\$.post(\"/?_type=loginData&_tag=login_changepwd\",{},undefined,\"json\");});" +
                "</script></html>"
        GateMode.CHANGE_PWD_NO_CANCEL ->
            "<html><title>ZXHN H188A</title>" +
                "<form id=\"fLogin\">" +
                "<span id=\"login_warn_span\">Please modify the initial password.</span>" +
                "<input type=\"hidden\" id=\"action\" name=\"action\" value=\"\">" +
                "<input id=\"Password\" name=\"Password\" type=\"password\">" +
                "<input id=\"NewPassword\" name=\"NewPassword\" type=\"password\">" +
                "<button id=\"Btn_apply\" type=\"button\">Apply</button>" +
                "</form>" +
                "<script>\$.post(\"/?_type=loginData&_tag=login_changepwd\",{});</script></html>"
        GateMode.WIZARD_WITH_SKIP ->
            "<html><title>ZXHN H188A</title>" +
                "<div id=\"wizard_wrapper\"><button id=\"Btn_custom_skip\" type=\"button\">Skip</button></div>" +
                "<script>\$(\"#Btn_custom_skip\").click(function(){\$.post(\"/?_type=hiddenData&_tag=skipWizard_data\",\"IF_ACTION=skip\",undefined,\"xml\");});</script></html>"
        GateMode.ANOTHER_USER ->
            "<html><title>ZXHN H188A</title>" +
                "<div id=\"confirmLayer\"><span id=\"confirmMsg\">Another user has already logged in.</span></div>" +
                "</html>"
        GateMode.NONE -> ""
    }

    private fun syntheticCert(encodedBytes: ByteArray): java.security.cert.X509Certificate =
        object : java.security.cert.X509Certificate() {
            override fun getEncoded(): ByteArray = encodedBytes
            override fun checkValidity() = Unit
            override fun checkValidity(date: java.util.Date?) = Unit
            override fun getVersion(): Int = 3
            override fun getSerialNumber(): java.math.BigInteger = java.math.BigInteger.ONE
            override fun getIssuerDN(): java.security.Principal = java.security.Principal { "CN=Synthetic" }
            override fun getSubjectDN(): java.security.Principal = java.security.Principal { "CN=Synthetic" }
            override fun getNotBefore(): java.util.Date = java.util.Date(0)
            override fun getNotAfter(): java.util.Date = java.util.Date(Long.MAX_VALUE / 2)
            override fun getTBSCertificate(): ByteArray = encodedBytes
            override fun getSignature(): ByteArray = encodedBytes
            override fun getSigAlgName(): String = "SHA256withRSA"
            override fun getSigAlgOID(): String = "1.2.840.113549.1.1.11"
            override fun getSigAlgParams(): ByteArray? = null
            override fun getIssuerUniqueID(): BooleanArray? = null
            override fun getSubjectUniqueID(): BooleanArray? = null
            override fun getKeyUsage(): BooleanArray? = null
            override fun getBasicConstraints(): Int = -1
            override fun verify(key: java.security.PublicKey?) = Unit
            override fun verify(key: java.security.PublicKey?, sigProvider: String?) = Unit
            override fun toString(): String = "SyntheticX509"
            override fun getPublicKey(): java.security.PublicKey = keyPair.public
            override fun hasUnsupportedCriticalExtension(): Boolean = false
            override fun getCriticalExtensionOIDs(): MutableSet<String> = mutableSetOf()
            override fun getNonCriticalExtensionOIDs(): MutableSet<String> = mutableSetOf()
            override fun getExtensionValue(oid: String?): ByteArray? = null
        }
}
