package com.ahmedsameh.routerh188a.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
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
    private val passwordProvider: () -> String,
) : RouterClient {

    /**
     * Decrypted on first use, on an IO thread, so app start does not wait for
     * the Keystore on the main thread.
     */
    private var cachedPassword: String? = null

    private fun password(): String = cachedPassword ?: passwordProvider().also { cachedPassword = it }

    private val mutex = Mutex()
    private val cookies = linkedMapOf<String, String>()
    private var isLoggedIn = false

    private val baseUrl: String
        get() = "http://${gatewayIp.trim()}"

    override suspend fun snapshot(): RouterSnapshot = withContext(Dispatchers.IO) {
        mutex.withLock {
            ensureLoggedInLocked()

            val pages = fetchPagesInParallel(SNAPSHOT_PAGES)
            val devXml = pages["status_dev_info_t.lua"].orEmpty()
            val dslXml = pages["dsl_status_t.lua"].orEmpty()
            val wifiXml = pages["wlan_basic_adconf_t.lua"].orEmpty()
            val devListXml = pages["home_lan_devices_t.lua"].orEmpty()
            val dhcpXml = pages["lan_dhcp_t.lua"].orEmpty()
            val wanXml = pages["status_wan_info_t.lua"].orEmpty()
            val macFilterXml = pages["wlan_mac_filter_t.lua"].orEmpty()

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
        runCatching {
            mutex.withLock {
                isLoggedIn = false
                cookies.clear()
                ensureLoggedInLocked()
                val devXml = fetchMenuData("status_dev_info_t.lua")
                val wanXml = runCatching { fetchMenuData("status_wan_info_t.lua") }.getOrDefault("")
                ZteH188aParser.parseStatus(devXml + "\n" + wanXml, gatewayIp)
            }
        }
    }

    override suspend fun updateWifi(update: WifiUpdate): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            mutex.withLock {
                ensureLoggedInLocked()
                val cleanSsid = update.ssid.trim()
                if (cleanSsid.isEmpty()) {
                    throw IllegalArgumentException("اسم الشبكة (SSID) لا يمكن أن يكون فارغًا.")
                }
                if (cleanSsid.length > MAX_SSID_LENGTH) {
                    throw IllegalArgumentException("اسم الشبكة (SSID) يجب ألا يزيد عن $MAX_SSID_LENGTH حرفًا.")
                }
                if (!update.password.isNullOrEmpty() && update.password.length !in MIN_WIFI_PASSWORD..MAX_WIFI_PASSWORD) {
                    throw IllegalArgumentException("كلمة سر الواي فاي يجب أن تكون من 8 إلى 63 حرفًا.")
                }
                if (!update.password5g.isNullOrEmpty() && update.password5g.length !in MIN_WIFI_PASSWORD..MAX_WIFI_PASSWORD) {
                    throw IllegalArgumentException("كلمة سر شبكة 5G يجب أن تكون من 8 إلى 63 حرفًا.")
                }

                val currentWifiXml = runCatching { fetchMenuData("wlan_basic_adconf_t.lua") }.getOrDefault("")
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

                val ssid5g = update.ssid5g?.trim()
                if (!ssid5g.isNullOrEmpty() && currentWifi.viewName5g == null) {
                    throw IllegalArgumentException("لم يتم العثور على شبكة 5 GHz على هذا الراوتر، لم يتم حفظ إعدادات 5 GHz.")
                }
                if (!ssid5g.isNullOrEmpty() && ssid5g.length > MAX_SSID_LENGTH) {
                    throw IllegalArgumentException("اسم شبكة 5 GHz يجب ألا يزيد عن $MAX_SSID_LENGTH حرفًا.")
                }
                if (!ssid5g.isNullOrEmpty()) {
                    val viewName5g = currentWifi.viewName5g
                        ?: throw IllegalArgumentException("لم يتم العثور على شبكة 5 GHz على هذا الراوتر.")
                    val fields5g = linkedMapOf(
                        "IF_ACTION" to "Apply",
                        "ViewName" to viewName5g,
                        "Enable" to if (update.enabled5g) "1" else "0",
                        "ESSID" to ssid5g,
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
        runCatching {
            mutex.withLock {
                val p = primary.trim()
                val s = secondary.trim()
                if (!NetworkValidators.isValidIpv4(p) || (s.isNotEmpty() && !NetworkValidators.isValidIpv4(s))) {
                    throw IllegalArgumentException("عنوان DNS غير صالح. استخدم صيغة IPv4 مثل 1.1.1.1")
                }
                ensureLoggedInLocked()
                val currentDhcpXml = runCatching { fetchMenuData("lan_dhcp_t.lua") }.getOrDefault("")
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
        runCatching {
            mutex.withLock {
                if (!NetworkValidators.isValidMac(macAddress)) {
                    throw IllegalArgumentException("صيغة MAC Address غير صالحة (مثال: AA:BB:CC:DD:EE:FF).")
                }
                val normalizedMac = NetworkValidators.normalizeMac(macAddress)
                ensureLoggedInLocked()
                val macFilterXml = runCatching { fetchMenuData("wlan_mac_filter_t.lua") }.getOrDefault("")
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
                Unit
            }
        }
    }

    override suspend fun reconnectWan(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            mutex.withLock {
                ensureLoggedInLocked()
                val wanXml = runCatching { fetchMenuData("status_wan_info_t.lua") }.getOrDefault("")
                val fields = linkedMapOf("IF_ACTION" to "Restart")
                ZteH188aParser.parseWanViewName(wanXml)?.let { fields["ViewName"] = it }
                val primaryTry = runCatching {
                    postMenuDataWithRetry("status_wan_info_t.lua", fields)
                }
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
        runCatching {
            mutex.withLock {
                ensureLoggedInLocked()
                val fields = linkedMapOf("IF_ACTION" to "Reboot")
                postMenuDataWithRetry("mgr_dev_reboot_t.lua", fields)
                isLoggedIn = false
                cookies.clear()
            }
        }
    }

    /**
     * Fetches several router pages at once. One page at a time keeps the cheap
     * router CPU waiting; four in flight cuts a refresh from ~7 round trips
     * down to ~2 while staying inside what the LAN HTTP server accepts.
     */
    private suspend fun fetchPagesInParallel(tags: List<String>): Map<String, String> = coroutineScope {
        val gate = Semaphore(MAX_PARALLEL_FETCHES)
        val bodies = tags.map { tag ->
            async(Dispatchers.IO) {
                gate.withPermit {
                    runCatching { httpGet(menuDataPath(tag)) }.getOrDefault("")
                }
            }
        }.awaitAll()
        val pages = tags.zip(bodies).toMap()
        if (pages.values.none(::isLoginPage)) return@coroutineScope pages

        // Session dropped mid-refresh: log in again, then retry one by one.
        isLoggedIn = false
        cookies.clear()
        ensureLoggedInLocked()
        tags.associateWith { tag -> runCatching { fetchMenuData(tag) }.getOrDefault("") }
    }

    private fun menuDataPath(tag: String): String =
        "/?_type=menuData&_tag=$tag&_=${System.currentTimeMillis()}"

    private fun isLoginPage(body: String): Boolean =
        body.contains("login_entry", ignoreCase = true) && !body.contains("<ParaName>")

    private fun ensureLoggedInLocked() {
        if (isLoggedIn && cookies.isNotEmpty()) return
        val password = password()
        if (password.isBlank()) {
            throw IOException("لم يتم إدخال كلمة سر الراوتر في الإعدادات.")
        }

        val entryBody = httpGet("/?_type=loginData&_tag=login_entry")
        val loginToken = ZteH188aParser.extractToken(entryBody)
            ?: ZteH188aParser.extractToken(httpGet("/"))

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
        val body = httpGet(menuDataPath(tag))
        if (isLoginPage(body)) {
            isLoggedIn = false
            ensureLoggedInLocked()
            return httpGet(menuDataPath(tag))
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
            captureCookies(conn)
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                val buffer = CharArray(8_192)
                val out = StringBuilder()
                while (out.length < MAX_BODY_CHARS) {
                    val read = reader.read(buffer)
                    if (read <= 0) break
                    out.append(buffer, 0, read)
                }
                out.toString()
            }.orEmpty()
            if (code >= 400) {
                throw IOException("استجابة غير متوقعة من الراوتر (HTTP $code)")
            }
            body
        } catch (e: java.net.UnknownServiceException) {
            throw IOException(
                "التطبيق غير مسموح له بالاتصال غير المشفر بهذا العنوان. استخدم 192.168.1.1 أو عنوانًا من إعدادات الأمان.",
                e,
            )
        } catch (e: java.net.ConnectException) {
            throw IOException("تعذر الوصول إلى الراوتر. تأكد أن الهاتف متصل بواي فاي الراوتر وأن العنوان صحيح.", e)
        } catch (e: java.net.SocketTimeoutException) {
            throw IOException("انتهت مهلة الاتصال بالراوتر. حاول مرة أخرى.", e)
        } finally {
            conn.disconnect()
        }
    }

    /**
     * Stores session cookies. Header names are matched case-insensitively
     * because Android's HttpURLConnection reports them in lowercase, so a
     * direct "Set-Cookie" lookup silently misses every cookie.
     */
    private fun captureCookies(conn: HttpURLConnection) {
        val fields = runCatching { conn.headerFields }.getOrNull() ?: return
        for ((name, values) in fields) {
            if (!name.equals("Set-Cookie", ignoreCase = true)) continue
            values?.forEach { rawCookie ->
                val pair = rawCookie.substringBefore(";").split("=", limit = 2)
                if (pair.size == 2) {
                    val key = pair[0].trim()
                    if (key.isNotEmpty()) cookies[key] = pair[1].trim()
                }
            }
        }
    }

    companion object {
        private val SNAPSHOT_PAGES = listOf(
            "status_dev_info_t.lua",
            "dsl_status_t.lua",
            "wlan_basic_adconf_t.lua",
            "home_lan_devices_t.lua",
            "lan_dhcp_t.lua",
            "status_wan_info_t.lua",
            "wlan_mac_filter_t.lua",
        )

        private const val MAX_PARALLEL_FETCHES = 4
        private const val CONNECT_TIMEOUT_MS = 5_000
        private const val READ_TIMEOUT_MS = 8_000
        private const val MAX_BODY_CHARS = 4 * 1024 * 1024
        private const val MAX_SSID_LENGTH = 32
        private const val MIN_WIFI_PASSWORD = 8
        private const val MAX_WIFI_PASSWORD = 63
    }
}
