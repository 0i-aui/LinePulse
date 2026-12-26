package com.ahmedsameh.routerh188a.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Real HTTP client for Vodafone ZTE ZXHN H188A (firmware H188A V2.1.1P9N3_VDF).
 *
 * Uses the router's local Lua HTTP interface over LAN (`http://192.168.1.1`).
 * Session cookies and tokens are kept strictly in memory.
 */
class ZteH188aClient(
    private val gatewayIp: String,
    private val username: String,
    private val password: String,
) : RouterClient {

    private val mutex = Mutex()
    private val cookies = linkedMapOf<String, String>()
    private var isLoggedIn = false

    private val baseUrl: String
        get() = "http://${gatewayIp.trim()}"

    override suspend fun snapshot(): RouterSnapshot = withContext(Dispatchers.IO) {
        mutex.withLock {
            ensureLoggedInLocked()

            val devXml = fetchMenuData("status_dev_info_t.lua")
            val dslXml = fetchMenuData("dsl_status_t.lua")
            val wifiXml = fetchMenuData("wlan_basic_adconf_t.lua")
            val devListXml = fetchMenuData("home_lan_devices_t.lua")
            val dhcpXml = fetchMenuData("lan_dhcp_t.lua")
            val wanXml = fetchMenuData("status_wan_info_t.lua")

            val status = ZteH188aParser.parseStatus(devXml + "\n" + wanXml, gatewayIp)
            val dsl = ZteH188aParser.parseDslInfo(dslXml)
            val wifi = ZteH188aParser.parseWifiSettings(wifiXml)
            val devices = ZteH188aParser.parseConnectedDevices(devListXml)
            val (primaryDns, secondaryDns) = ZteH188aParser.parseDns(dhcpXml)
            val usageMb = ZteH188aParser.parseUsageTodayMb(wanXml)

            RouterSnapshot(
                status = status,
                wifi = wifi,
                devices = devices,
                dsl = dsl,
                primaryDns = primaryDns,
                secondaryDns = secondaryDns,
                usageTodayMb = usageMb,
                isMockData = false,
            )
        }
    }

    override suspend fun testConnection(): Result<RouterStatus> = withContext(Dispatchers.IO) {
        runCatching {
            mutex.withLock {
                isLoggedIn = false
                cookies.clear()
                ensureLoggedInLocked()
                val devXml = fetchMenuData("status_dev_info_t.lua")
                ZteH188aParser.parseStatus(devXml, gatewayIp)
            }
        }
    }

    override suspend fun updateWifi(update: WifiUpdate): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            mutex.withLock {
                ensureLoggedInLocked()
                val token = fetchSessionToken("wlan_basic_adconf_t.lua")
                val fields = linkedMapOf(
                    "IF_ACTION" to "Apply",
                    "Enable" to if (update.enabled) "1" else "0",
                    "ESSID" to update.ssid.trim(),
                    "MaxUserNum" to update.maxDevices.coerceIn(1, 64).toString(),
                )
                if (!update.password.isNullOrEmpty()) {
                    fields["KeyPassphrase"] = update.password
                }
                if (update.speedLimitMbps != null) {
                    fields["RateLimit"] = update.speedLimitMbps.toString()
                }
                if (token != null) {
                    fields["_sessionTmpToken"] = token
                }
                postMenuData("wlan_basic_adconf_t.lua", fields)
                Unit
            }
        }
    }

    override suspend fun updateDns(primary: String, secondary: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            mutex.withLock {
                ensureLoggedInLocked()
                val token = fetchSessionToken("lan_dhcp_t.lua")
                val fields = linkedMapOf(
                    "IF_ACTION" to "Apply",
                    "DNSServer1" to primary.trim(),
                    "DNSServer2" to secondary.trim(),
                )
                if (token != null) {
                    fields["_sessionTmpToken"] = token
                }
                postMenuData("lan_dhcp_t.lua", fields)
                Unit
            }
        }
    }

    override suspend fun setDeviceBlocked(macAddress: String, blocked: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            mutex.withLock {
                ensureLoggedInLocked()
                val token = fetchSessionToken("wlan_mac_filter_t.lua")
                val fields = linkedMapOf(
                    "IF_ACTION" to if (blocked) "Apply" else "Delete",
                    "MACAddress" to macAddress.trim(),
                    "Enable" to if (blocked) "1" else "0",
                )
                if (token != null) {
                    fields["_sessionTmpToken"] = token
                }
                postMenuData("wlan_mac_filter_t.lua", fields)
                Unit
            }
        }
    }

    override suspend fun reboot(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            mutex.withLock {
                ensureLoggedInLocked()
                val token = fetchSessionToken("mgr_dev_reboot_t.lua")
                val fields = linkedMapOf("IF_ACTION" to "Reboot")
                if (token != null) {
                    fields["_sessionTmpToken"] = token
                }
                postMenuData("mgr_dev_reboot_t.lua", fields)
                isLoggedIn = false
                cookies.clear()
            }
        }
    }

    private fun ensureLoggedInLocked() {
        if (isLoggedIn && cookies.isNotEmpty()) return
        if (password.isBlank()) {
            throw IOException("لم يتم إدخال كلمة سر الراوتر في الإعدادات.")
        }

        val entryBody = httpGet("/?_type=loginData&_tag=login_entry")
            .ifBlank { httpGet("/") }
        val loginToken = ZteH188aParser.extractToken(entryBody)

        val hashedPassword = if (loginToken != null) {
            ZteH188aParser.sha256Hex(password + loginToken)
        } else {
            password
        }

        val loginParams = linkedMapOf(
            "action" to "login",
            "Username" to username.trim(),
            "Password" to hashedPassword,
        )
        if (loginToken != null) {
            loginParams["Frm_Logintoken"] = loginToken
        }

        val loginResp = httpPost("/?_type=loginData&_tag=login_entry", loginParams)
        if (loginResp.contains("login_error", ignoreCase = true) ||
            loginResp.contains("ErrLogin", ignoreCase = true)
        ) {
            isLoggedIn = false
            throw IOException("بيانات تسجيل الدخول للراوتر غير صحيحة.")
        }
        if (loginResp.contains("lock", ignoreCase = true) &&
            loginResp.contains("login_need_refresh", ignoreCase = true)
        ) {
            isLoggedIn = false
            throw IOException("الراوتر مقفل مؤقتًا بسبب محاولات دخول متكررة. انتظر قليلًا.")
        }
        isLoggedIn = true
    }

    private fun fetchMenuData(tag: String): String {
        val ts = System.currentTimeMillis()
        val body = httpGet("/?_type=menuData&_tag=$tag&_=$ts")
        if (body.contains("login_entry", ignoreCase = true) && !body.contains("<ParaName>")) {
            isLoggedIn = false
            ensureLoggedInLocked()
            return httpGet("/?_type=menuData&_tag=$tag&_=${System.currentTimeMillis()}")
        }
        return body
    }

    private fun fetchSessionToken(tag: String): String? {
        val pageBody = httpGet("/?_type=menuView&_tag=$tag")
        return ZteH188aParser.extractToken(pageBody)
    }

    private fun postMenuData(tag: String, fields: Map<String, String>): String {
        return httpPost("/?_type=menuData&_tag=$tag", fields)
    }

    private fun httpGet(path: String): String {
        val conn = (URL("$baseUrl$path").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/xml, text/html, */*")
            attachCookies(this)
        }
        return execute(conn)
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
            instanceFollowRedirects = true
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
            setRequestProperty("X-Requested-With", "XMLHttpRequest")
            setFixedLengthStreamingMode(bytes.size)
            attachCookies(this)
        }
        conn.outputStream.use { it.write(bytes) }
        return execute(conn)
    }

    private fun attachCookies(conn: HttpURLConnection) {
        if (cookies.isNotEmpty()) {
            conn.setRequestProperty(
                "Cookie",
                cookies.entries.joinToString("; ") { "${it.key}=${it.value}" },
            )
        }
    }

    private fun execute(conn: HttpURLConnection): String {
        return try {
            val code = conn.responseCode
            conn.headerFields["Set-Cookie"]?.forEach { rawCookie ->
                val pair = rawCookie.substringBefore(";").split("=", limit = 2)
                if (pair.size == 2) {
                    cookies[pair[0].trim()] = pair[1].trim()
                }
            }
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code >= 400) {
                throw IOException("استجابة غير متوقعة من الراوتر (HTTP $code)")
            }
            body
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 5_000
        private const val READ_TIMEOUT_MS = 8_000
    }
}
