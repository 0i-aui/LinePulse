package com.ahmedsameh.routerh188a.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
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
    private val passwordProvider: () -> String,
) : RouterClient {

    constructor(
        gatewayIp: String,
        username: String,
        password: String,
    ) : this(gatewayIp, username, { password })

    init {
        require(RouterConnectionSettings.isSupportedGatewayIp(gatewayIp)) {
            "عنوان الراوتر غير مدعوم. اختر عنوانًا من العناوين المتاحة في الإعدادات."
        }
    }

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
            val macFilterXml = runCatching { fetchMenuData("wlan_mac_filter_t.lua") }
                .rethrowCancellation()
                .getOrDefault("")

            val status = ZteH188aParser.parseStatus(devXml + "\n" + wanXml, gatewayIp)
            val dsl = ZteH188aParser.parseDslInfo(dslXml)
            val wifi = ZteH188aParser.parseWifiSettings(wifiXml)
            val blockedMacs = ZteH188aParser.parseBlockedMacs(macFilterXml)
            val devices = ZteH188aParser.parseConnectedDevices(devListXml, blockedMacs)
            val (primaryDns, secondaryDns) = ZteH188aParser.parseDns(dhcpXml)
            val (rxMb, txMb) = ZteH188aParser.parseUsageRxTxMb(wanXml)

            RouterSnapshot(
                status = status,
                wifi = wifi,
                devices = devices,
                dsl = dsl,
                primaryDns = primaryDns,
                secondaryDns = secondaryDns,
                usageTodayMb = rxMb + txMb,
                isMockData = false,
                rxMb = rxMb,
                txMb = txMb,
            )
        }
    }

    override suspend fun testConnection(): Result<RouterStatus> = withContext(Dispatchers.IO) {
        safeResult {
            mutex.withLock {
                isLoggedIn = false
                cookies.clear()
                ensureLoggedInLocked()
                val devXml = fetchMenuData("status_dev_info_t.lua")
                val wanXml = runCatching { fetchMenuData("status_wan_info_t.lua") }
                    .rethrowCancellation()
                    .getOrDefault("")
                ZteH188aParser.parseStatus(devXml + "\n" + wanXml, gatewayIp)
            }
        }
    }

    override suspend fun updateWifi(update: WifiUpdate): Result<Unit> = withContext(Dispatchers.IO) {
        safeResult {
            mutex.withLock {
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
                ensureLoggedInLocked()

                val currentWifiXml = runCatching { fetchMenuData("wlan_basic_adconf_t.lua") }
                    .rethrowCancellation()
                    .getOrDefault("")
                val currentWifi = ZteH188aParser.parseWifiSettings(currentWifiXml)

                val fields24g = linkedMapOf(
                    "IF_ACTION" to "Apply",
                    "Enable" to if (update.enabled) "1" else "0",
                    "ESSID" to cleanSsid,
                    "MaxUserNum" to update.maxDevices.coerceIn(1, 64).toString(),
                    "TxPower" to update.signalPercent.coerceIn(20, 100).toString(),
                    "ESSIDHideEnable" to if (update.hidden) "1" else "0",
                    "Channel" to if (update.channel.equals("Auto", ignoreCase = true)) "0" else update.channel,
                    "RateLimit" to (update.speedLimitMbps ?: 0).toString(),
                )
                currentWifi.viewName24g?.let { fields24g["ViewName"] = it }
                if (!update.password.isNullOrEmpty()) {
                    fields24g["KeyPassphrase"] = update.password
                }
                postMenuDataWithRetry("wlan_basic_adconf_t.lua", fields24g)

                if (cleanSsid5g != null && currentWifi.viewName5g != null) {
                    val fields5g = linkedMapOf(
                        "IF_ACTION" to "Apply",
                        "ViewName" to currentWifi.viewName5g,
                        "Enable" to if (update.enabled5g) "1" else "0",
                        "ESSID" to cleanSsid5g,
                        "MaxUserNum" to update.maxDevices.coerceIn(1, 64).toString(),
                        "TxPower" to update.signalPercent.coerceIn(20, 100).toString(),
                        "ESSIDHideEnable" to if (update.hidden5g) "1" else "0",
                        "Channel" to if (update.channel5g.equals("Auto", ignoreCase = true)) "0" else update.channel5g,
                        "RateLimit" to (update.speedLimitMbps ?: 0).toString(),
                    )
                    if (!update.password5g.isNullOrEmpty()) {
                        fields5g["KeyPassphrase"] = update.password5g
                    }
                    postMenuDataWithRetry("wlan_basic_adconf_t.lua", fields5g)
                }
                Unit
            }
        }
    }

    override suspend fun updateDns(primary: String, secondary: String): Result<Unit> = withContext(Dispatchers.IO) {
        safeResult {
            mutex.withLock {
                val p = primary.trim()
                val s = secondary.trim()
                if (!NetworkValidators.isValidIpv4(p) || (s.isNotEmpty() && !NetworkValidators.isValidIpv4(s))) {
                    throw IllegalArgumentException("عنوان DNS غير صالح. استخدم صيغة IPv4 مثل 1.1.1.1")
                }
                ensureLoggedInLocked()
                val currentDhcpXml = runCatching { fetchMenuData("lan_dhcp_t.lua") }
                    .rethrowCancellation()
                    .getOrDefault("")
                val fields = linkedMapOf(
                    "IF_ACTION" to "Apply",
                    "DNSServer1" to p,
                    "DNSServer2" to s,
                )
                ZteH188aParser.parseDnsViewName(currentDhcpXml)?.let { fields["ViewName"] = it }
                postMenuDataWithRetry("lan_dhcp_t.lua", fields)
                Unit
            }
        }
    }

    override suspend fun setDeviceBlocked(macAddress: String, blocked: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        safeResult {
            mutex.withLock {
                if (!NetworkValidators.isValidMac(macAddress)) {
                    throw IllegalArgumentException("صيغة MAC Address غير صالحة (مثال: AA:BB:CC:DD:EE:FF).")
                }
                val normalizedMac = NetworkValidators.normalizeMac(macAddress)
                ensureLoggedInLocked()
                val macFilterXml = runCatching { fetchMenuData("wlan_mac_filter_t.lua") }
                    .rethrowCancellation()
                    .getOrDefault("")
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
                    // Device is already absent from the router's MAC filter list.
                    return@withLock
                }
                Unit
            }
        }
    }

    override suspend fun reconnectWan(): Result<Unit> = withContext(Dispatchers.IO) {
        safeResult {
            mutex.withLock {
                ensureLoggedInLocked()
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
    }

    override suspend fun reboot(): Result<Unit> = withContext(Dispatchers.IO) {
        safeResult {
            mutex.withLock {
                ensureLoggedInLocked()
                val fields = linkedMapOf("IF_ACTION" to "Reboot")
                postMenuDataWithRetry("mgr_dev_reboot_t.lua", fields)
                isLoggedIn = false
                cookies.clear()
            }
        }
    }

    private fun ensureLoggedInLocked() {
        if (isLoggedIn && cookies.isNotEmpty()) return
        val resolvedPassword = passwordProvider()
        if (resolvedPassword.isBlank()) {
            throw IOException("لم يتم إدخال كلمة سر الراوتر في الإعدادات.")
        }

        val entryBody = httpGet("/?_type=loginData&_tag=login_entry")
        val loginToken = ZteH188aParser.extractToken(entryBody)
            ?: ZteH188aParser.extractToken(httpGet("/"))

        val hashedPassword = if (loginToken != null) {
            ZteH188aParser.sha256Hex(resolvedPassword + loginToken)
        } else {
            resolvedPassword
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
        when (val result = ZteH188aParser.parseLoginResult(loginResp)) {
            ZteH188aParser.LoginResult.Success -> {
                isLoggedIn = true
            }
            ZteH188aParser.LoginResult.InvalidCredentials -> {
                isLoggedIn = false
                throw IOException("بيانات تسجيل الدخول للراوتر غير صحيحة.")
            }
            ZteH188aParser.LoginResult.Locked -> {
                isLoggedIn = false
                throw IOException("الراوتر مقفل مؤقتًا بسبب محاولات دخول متكررة. انتظر قليلًا.")
            }
            is ZteH188aParser.LoginResult.Error -> {
                isLoggedIn = false
                throw IOException("تعذر تسجيل الدخول: ${result.message}")
            }
        }
    }

    private fun fetchMenuData(tag: String): String {
        val ts = System.currentTimeMillis()
        val body = httpGet("/?_type=menuData&_tag=$tag&_=$ts")
        if (body.contains("login_entry", ignoreCase = true) && !body.contains("<ParaName>")) {
            isLoggedIn = false
            cookies.clear()
            ensureLoggedInLocked()
            return httpGet("/?_type=menuData&_tag=$tag&_=${System.currentTimeMillis()}")
        }
        return body
    }

    private fun fetchSessionToken(tag: String): String? {
        val pageBody = httpGet("/?_type=menuView&_tag=$tag")
        return ZteH188aParser.extractToken(pageBody)
    }

    private fun postMenuDataWithRetry(tag: String, fields: MutableMap<String, String>): String {
        fetchSessionToken(tag)?.let { fields["_sessionTmpToken"] = it }
        val response = httpPost("/?_type=menuData&_tag=$tag", fields)
        return when (val result = ZteH188aParser.parseActionResult(response)) {
            ZteH188aParser.ActionResult.Success -> response
            ZteH188aParser.ActionResult.SessionExpired -> {
                isLoggedIn = false
                cookies.clear()
                ensureLoggedInLocked()
                fetchSessionToken(tag)?.let { fields["_sessionTmpToken"] = it }
                val retryResp = httpPost("/?_type=menuData&_tag=$tag", fields)
                when (val retryResult = ZteH188aParser.parseActionResult(retryResp)) {
                    ZteH188aParser.ActionResult.Success -> retryResp
                    ZteH188aParser.ActionResult.SessionExpired ->
                        throw IOException("انتهت جلسة الراوتر. حاول مرة أخرى.")
                    is ZteH188aParser.ActionResult.Error ->
                        throw IOException("رفض الراوتر التعديل: ${retryResult.message}")
                }
            }
            is ZteH188aParser.ActionResult.Error ->
                throw IOException("رفض الراوتر التعديل: ${result.message}")
        }
    }

    private fun httpGet(path: String): String {
        val conn = (URL("$baseUrl$path").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            // Never forward the in-memory router session cookie to a redirect target.
            instanceFollowRedirects = false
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
            // Never forward the in-memory router session cookie to a redirect target.
            instanceFollowRedirects = false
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
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.use { readBoundedUtf8(it, MAX_RESPONSE_BYTES) }.orEmpty()
            if (code >= 400) {
                throw IOException("استجابة غير متوقعة من الراوتر (HTTP $code)")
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
        Result.failure(e)
    }

    private fun <T> Result<T>.rethrowCancellation(): Result<T> {
        val ex = exceptionOrNull()
        if (ex is CancellationException) throw ex
        return this
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 5_000
        private const val READ_TIMEOUT_MS = 8_000
        private const val MAX_RESPONSE_BYTES = 2 * 1024 * 1024
    }
}
