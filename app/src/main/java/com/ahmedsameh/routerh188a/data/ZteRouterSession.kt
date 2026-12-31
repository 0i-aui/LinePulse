package com.ahmedsameh.routerh188a.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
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
import java.net.UnknownServiceException
import java.security.KeyFactory
import java.security.PublicKey
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * Serialized HTTPS session for the ZTE ZXHN H188A web interface.
 *
 * Protocol (proven by owner browser capture, see docs/COMPATIBILITY.md):
 * 1. GET  /?_type=loginData&_tag=login_entry  -> JSON with pre-login sess_token
 * 2. GET  /?_type=loginData&_tag=login_token  -> XML one-time token
 * 3. POST /?_type=loginData&_tag=login_entry  Password=sha256(password+token),
 *    Username, _sessionTOKEN=sess_token, action=login -> JSON sess_token.
 *    No Check header on login. Wrong password / lockout never retries.
 * 4. Reads: GET menuView (embeds _sessionTmpToken) then GET menuData.
 * 5. Writes: POST menuData with body + "&_sessionTOKEN=" + view token and
 *    header Check = JSEncrypt-style RSA PKCS#1 v1.5 encryption (base64) of
 *    sha256hex(body), using the router public key served in the login page.
 *
 * Guarantees:
 * - All requests serialized through one queue; login is single-flight
 *   with a generation counter (concurrent callers share one login).
 * - HTTPS only in production with first-use certificate pinning for the
 *   router host (TOFU). No trust-all manager, no redirects off the
 *   configured host/scheme/port, POST redirects never followed.
 * - The router password is obtained lazily inside login on IO via
 *   passwordProvider (PR #1 port) — never at construction, never logged.
 * - Response size capped; explicit Arabic errors; no blind write resends
 *   (a write is resent at most once, only after the router explicitly
 *   answered session-expired, a login, and a fresh view fetch).
 */
class ZteRouterSession(
    private val baseUrl: String,
    private val username: String,
    private val passwordProvider: () -> String,
    private val pinProvider: () -> String? = { null },
    private val pinSaver: (String) -> Unit = {},
    private val enforcePinning: Boolean = true,
    private val nowMsProvider: () -> Long = { System.currentTimeMillis() },
) {
    /**
     * Typed authentication or lockout failure. Once latched, no further login
     * POST is sent until [resetAuthFailure] is called by an explicit user action.
     */
    class RouterAuthException(
        message: String,
        val isLockout: Boolean = false,
        val lockingTimeSeconds: Int = 0,
        val shouldLatch: Boolean = true,
    ) : IOException(message)

    /**
     * Raised when a menuView returns a 404 page or a section is rejected by the
     * router while the session itself is still alive. Never triggers a relogin.
     */
    class ViewUnsupportedException(
        val viewTag: String,
        message: String = "هذا القسم ($viewTag) غير مدعوم على إصدار الفيرموير الحالي.",
    ) : IOException(message)
    private val queueMutex = Mutex()
    private val authMutex = Mutex()
    private val cookies = ConcurrentHashMap<String, String>()

    @Volatile
    private var loggedIn = false

    @Volatile
    private var loginGeneration: Long = 0

    @Volatile
    private var lastSessToken: String? = null

    @Volatile
    private var rsaPublicKey: PublicKey? = null

    @Volatile
    private var sessionPin: String? = null

    @Volatile
    private var pendingPin: String? = null

    @Volatile
    private var authFailure: RouterAuthException? = null

    @Volatile
    private var inSnapshot: Boolean = false

    @Volatile
    private var snapshotReloginUsed: Boolean = false

    private val cleanBaseUrl: String = baseUrl.trim().trimEnd('/')

    private val baseUri: URI? = runCatching { URI(cleanBaseUrl) }.getOrNull()

    private val baseHost: String = baseUri?.host.orEmpty()

    private val gatewayKey: String = normalizeGatewayKey(cleanBaseUrl)

    init {
        if (enforcePinning) {
            require(cleanBaseUrl.startsWith("https://", ignoreCase = true) && baseHost.isNotBlank()) {
                "يجب أن يكون عنوان الراوتر عبر HTTPS فقط."
            }
        }
    }

    /** Runs [block] alone against the router (the Lua httpd is single-threaded in practice). */
    suspend fun <T> serialized(block: suspend () -> T): T = queueMutex.withLock { block() }

    fun isLoggedIn(): Boolean = loggedIn

    fun invalidateSession() {
        loggedIn = false
        lastSessToken = null
        rsaPublicKey = null
        cookies.clear()
    }

    /**
     * Clears a latched auth failure only on explicit user action (retry, save
     * settings, etc.). If a router-reported lockout window has not elapsed,
     * the lockout remains enforced until the timer expires.
     */
    fun resetAuthFailure() {
        val until = activeLockoutDeadlineMs()
        if (until > 0L) {
            val remainingSec = remainingLockoutSeconds(until)
            authFailure = RouterAuthException(
                message = formatLockoutMessage(remainingSec),
                isLockout = true,
                lockingTimeSeconds = remainingSec,
            )
            return
        }
        authFailure = null
    }

    /** Scopes a snapshot read so at most one re-login attempt runs across all sections. */
    internal suspend fun <T> withSnapshotReloginBudget(block: suspend () -> T): T {
        inSnapshot = true
        snapshotReloginUsed = false
        return try {
            block()
        } finally {
            inSnapshot = false
            snapshotReloginUsed = false
        }
    }

    // ------------------------------------------------------------------ login

    suspend fun ensureLoggedIn(): Unit = withContext(Dispatchers.IO) {
        throwIfAuthLatched()
        if (loggedIn) return@withContext
        authMutex.withLock {
            throwIfAuthLatched()
            if (loggedIn) return@withLock
            loginLocked()
        }
    }

    private fun activeLockoutDeadlineMs(): Long {
        val now = nowMsProvider()
        val until = gatewayLockoutDeadlinesMs[gatewayKey] ?: return 0L
        if (until <= now) {
            gatewayLockoutDeadlinesMs.remove(gatewayKey, until)
            return 0L
        }
        return until
    }

    private fun remainingLockoutSeconds(deadlineMs: Long): Int =
        ((deadlineMs - nowMsProvider() + 999L) / 1000L).toInt().coerceAtLeast(1)

    private fun throwIfAuthLatched() {
        val until = activeLockoutDeadlineMs()
        if (until > 0L) {
            val remainingSec = remainingLockoutSeconds(until)
            throw RouterAuthException(
                message = formatLockoutMessage(remainingSec),
                isLockout = true,
                lockingTimeSeconds = remainingSec,
            )
        }
        val failure = authFailure ?: return
        throw failure
    }

    /** Field names (never values) of the last login response, for diagnose(). */
    @Volatile private var lastLoginShape = "-"
    @Volatile private var lastHomeShape = "-"
    @Volatile private var lastPageType = "UNKNOWN"
    @Volatile private var lastPageTitle = ""
    @Volatile private var lastElementIds: List<String> = emptyList()
    @Volatile private var lastGateAction = "none"
    @Volatile private var discoveredViewIds: List<String> = emptyList()
    private val discoveredLuaTagsByView = ConcurrentHashMap<String, List<String>>()
    private val viewResults = java.util.Collections.synchronizedMap(linkedMapOf<String, String>())
    private val dataResults = java.util.Collections.synchronizedMap(linkedMapOf<String, String>())

    fun resetSectionDiagnostics() {
        viewResults.clear()
        dataResults.clear()
    }

    fun getDiscoveredViewIds(): List<String> = discoveredViewIds

    fun getDiscoveredLuaTags(viewTag: String): List<String> =
        discoveredLuaTagsByView[viewTag].orEmpty()

    /**
     * Names-only LTR diagnostics report suitable for copying to clipboard.
     * Strictly excludes passwords, tokens, cookie values, MACs, SSIDs, IPs,
     * and XML/JSON field values.
     */
    fun formatDiagnosticsReport(): String = buildString {
        appendLine("LinePulse Diagnostics (names only)")
        appendLine("pageType: $lastPageType")
        if (lastPageTitle.isNotEmpty()) {
            appendLine("title: $lastPageTitle")
        }
        appendLine("gateAction: $lastGateAction")
        appendLine("loginShape: $lastLoginShape")
        val cookieNames = cookies.keys.sorted().joinToString("+").ifEmpty { "none" }
        appendLine("cookieNames: $cookieNames")
        appendLine("elementIds: ${lastElementIds.joinToString(",").ifEmpty { "none" }}")
        appendLine("discoveredViewIds: ${discoveredViewIds.joinToString(",").ifEmpty { "none" }}")
        appendLine("views:")
        synchronized(viewResults) {
            if (viewResults.isEmpty()) {
                appendLine("  (none)")
            } else {
                for ((view, status) in viewResults) {
                    appendLine("  $view: $status")
                }
            }
        }
        appendLine("data:")
        synchronized(dataResults) {
            if (dataResults.isEmpty()) {
                appendLine("  (none)")
            } else {
                for ((tag, status) in dataResults) {
                    appendLine("  $tag: $status")
                }
            }
        }
    }.trimEnd()

    /** Length and known keywords of a page; never its content. */
    private fun describePage(text: String): String {
        val flags = PAGE_KEYWORDS.filter { text.contains(it, ignoreCase = true) }
        return "${text.length}(${flags.joinToString("+")})"
    }

    private fun recordDataDiag(dataTag: String, status: String, body: String = "") {
        val objs = if (body.isNotBlank()) ZteH188aParser.extractXmlObjectNames(body) else emptyList()
        val entry = if (objs.isNotEmpty()) "$status [${objs.joinToString(",")}]" else status
        dataResults[dataTag] = entry
    }

    private fun loginLocked() {
        val password = passwordProvider()
        if (password.isBlank()) {
            throw IOException("لم يتم إدخال كلمة سر الراوتر في الإعدادات.")
        }
        cookies.clear()
        lastSessToken = null
        cookies["_TESTCOOKIESUPPORT"] = "1"
        httpGet("/")
        // Step 1: pre-login sess_token (also harvests the RSA public key
        // from the login page HTML served at GET /).
        val entryJson = parseLoginJsonOrThrow(
            httpGet("/?_type=loginData&_tag=login_entry"),
            "تعذر قراءة رد الدخول الأولي من الراوتر.",
        )
        val preToken = entryJson["sess_token"]?.takeIf { it.isNotBlank() }
            ?: throw IOException("تعذر الحصول على رمز جلسة الدخول من الراوتر. أعد المحاولة.")
        harvestPublicKey()

        // Step 2: one-time login token.
        val loginToken = ZteH188aParser.extractAjaxRootToken(
            httpGet("/?_type=loginData&_tag=login_token&_=${System.currentTimeMillis()}"),
        ) ?: throw IOException("تعذر الحصول على رمز الأمان المؤقت من الراوتر.")

        // Step 3: POST login_entry (captured parameter order; no Check header).
        val hashed = ZteH188aParser.sha256Hex(password + loginToken)
        val params = linkedMapOf(
            "Password" to hashed,
            "Username" to username.trim(),
            "_sessionTOKEN" to preToken,
            "action" to "login",
        )
        val body = httpPost("/?_type=loginData&_tag=login_entry", params, checkHeader = null)
        val resp = parseLoginJsonOrThrow(body, "تعذر قراءة رد تسجيل الدخول من الراوتر.")

        lastLoginShape = resp.keys.sorted().joinToString("+") { key ->
            if (key == "login_need_refresh") "$key:${resp[key].orEmpty().take(5)}" else key
        }
        val lockingTime = resp["lockingTime"]?.toIntOrNull() ?: 0
        if (lockingTime > 0) {
            loggedIn = false
            lastSessToken = null
            val ex = RouterAuthException(
                message = formatLockoutMessage(lockingTime),
                isLockout = true,
                lockingTimeSeconds = lockingTime,
            )
            gatewayLockoutDeadlinesMs[gatewayKey] = nowMsProvider() + lockingTime * 1000L
            authFailure = ex
            throw ex
        }
        val errType = resp["loginErrType"]?.trim().orEmpty()
        val newToken = resp["sess_token"]?.takeIf { it.isNotBlank() }
        if (newToken == null || errType.isNotEmpty()) {
            loggedIn = false
            lastSessToken = null
            // Exactly one attempt: wrong credentials are never resubmitted until explicit user action.
            val ex = RouterAuthException(
                message = "اسم المستخدم أو كلمة سر الراوتر غير صحيحة.",
                isLockout = false,
            )
            authFailure = ex
            throw ex
        }
        gatewayLockoutDeadlinesMs.remove(gatewayKey)
        authFailure = null
        lastSessToken = newToken
        lastGateAction = "none"
        var homeHtml = httpGet("/")
        harvestPublicKeyFrom(homeHtml)
        homeHtml = resolvePostLoginGate(homeHtml, fallbackSessToken = newToken)
        lastHomeShape = describePage(homeHtml)
        // The web UI opens its home view before any other menu.
        runCatching { fetchViewPageInternal("homePage") }
        loggedIn = true
        loginGeneration++
    }

    /**
     * Classifies post-login GET / and applies only proven, safe gate-skipping
     * requests (never sends a new password, never preempts another user).
     */
    private fun resolvePostLoginGate(initialHtml: String, fallbackSessToken: String): String {
        var currentHtml = initialHtml
        var classification = ZteH188aParser.classifyPostLoginPage(currentHtml)
        val transitions = mutableListOf(classification.pageType.name)
        val gateActions = mutableListOf<String>()

        fun captureMeta(cls: ZteH188aParser.GatePageClassification) {
            if (cls.title.isNotEmpty()) lastPageTitle = cls.title
            if (cls.elementIds.isNotEmpty()) lastElementIds = cls.elementIds
            if (cls.discoveredViewIds.isNotEmpty()) discoveredViewIds = cls.discoveredViewIds
        }
        captureMeta(classification)

        var steps = 0
        while (steps < MAX_GATE_SKIP_STEPS) {
            when (classification.pageType) {
                ZteH188aParser.PageType.MAIN -> break
                ZteH188aParser.PageType.UNKNOWN -> break
                ZteH188aParser.PageType.LOGIN -> {
                    gateActions += "blocked:login_after_auth"
                    lastGateAction = gateActions.joinToString(", ")
                    lastPageType = transitions.joinToString(" -> ")
                    val ex = RouterAuthException(
                        message = "أعاد الراوتر صفحة تسجيل الدخول بعد المصادقة. تأكد من عدم وجود جلسة أخرى مفتوحة ثم أعد المحاولة.",
                        shouldLatch = true,
                    )
                    authFailure = ex
                    throw ex
                }
                ZteH188aParser.PageType.ANOTHER_USER -> {
                    gateActions += "blocked:another_user"
                    lastGateAction = gateActions.joinToString(", ")
                    lastPageType = transitions.joinToString(" -> ")
                    val ex = RouterAuthException(
                        message = "يوجد مستخدم آخر مسجّل الدخول حاليًا على الراوتر. أغلق الجلسة الأخرى من المتصفح ثم أعد المحاولة.",
                        shouldLatch = true,
                    )
                    authFailure = ex
                    throw ex
                }
                ZteH188aParser.PageType.CHANGE_PASSWORD -> {
                    if (!classification.hasChangePwdCancel) {
                        gateActions += "blocked:changepwd_no_cancel"
                        lastGateAction = gateActions.joinToString(", ")
                        lastPageType = transitions.joinToString(" -> ")
                        val ex = RouterAuthException(
                            message = "يطلب الراوتر تغيير كلمة السر الأولية ولا يوفر خيار إلغاء. افتح صفحة الراوتر في المتصفح لتغيير كلمة السر ثم أعد المحاولة.",
                            shouldLatch = true,
                        )
                        authFailure = ex
                        throw ex
                    }
                    // Exact sequence from HAR entries 18 -> 19 and the page's own JS:
                    // 1) If Btn_custom_skip exists and JS binds skipWizard_data, POST IF_ACTION=skip.
                    if (classification.hasSkipWizardAction) {
                        val skipOk = sendSkipWizardPost(classification.skipWizardActionParam ?: "skip")
                        gateActions += if (skipOk) "skipWizard_data:ok" else "skipWizard_data:err"
                    }
                    // 2) Click Btn_cancel -> POST login_changepwd with action=changepwd_cancel
                    //    and EMPTY Password/NewPassword (never sends a new password).
                    val cancelOk = sendChangePwdCancelPost(
                        sessionToken = classification.sessionTokenField ?: fallbackSessToken,
                        pageUsername = classification.usernameField ?: username.trim(),
                        needsEncode = classification.hasEncodeAttrInJs,
                    )
                    gateActions += if (cancelOk) "login_changepwd(cancel):ok" else "login_changepwd(cancel):err"
                    if (!cancelOk) {
                        lastGateAction = gateActions.joinToString(", ")
                        lastPageType = transitions.joinToString(" -> ")
                        val ex = RouterAuthException(
                            message = "تعذر تخطي شاشة تغيير كلمة السر الأولية تلقائيًا. افتح صفحة الراوتر في المتصفح وأكمل أو ألغِ الخطوة ثم أعد المحاولة.",
                            shouldLatch = true,
                        )
                        authFailure = ex
                        throw ex
                    }
                    steps++
                    currentHtml = httpGet("/")
                    harvestPublicKeyFrom(currentHtml)
                    classification = ZteH188aParser.classifyPostLoginPage(currentHtml)
                    transitions += classification.pageType.name
                    captureMeta(classification)
                }
                ZteH188aParser.PageType.WIZARD -> {
                    if (!classification.hasSkipWizardAction) {
                        gateActions += "blocked:wizard_no_skip"
                        lastGateAction = gateActions.joinToString(", ")
                        lastPageType = transitions.joinToString(" -> ")
                        val ex = RouterAuthException(
                            message = "الراوتر متوقف عند معالج الإعداد الأولي ولا يوفر زر تخطٍ معروف. أكمل أو تخطَّ المعالج من المتصفح ثم أعد المحاولة.",
                            shouldLatch = true,
                        )
                        authFailure = ex
                        throw ex
                    }
                    val skipOk = sendSkipWizardPost(classification.skipWizardActionParam ?: "skip")
                    gateActions += if (skipOk) "skipWizard_data:ok" else "skipWizard_data:err"
                    if (!skipOk) {
                        lastGateAction = gateActions.joinToString(", ")
                        lastPageType = transitions.joinToString(" -> ")
                        val ex = RouterAuthException(
                            message = "تعذر تخطي معالج الإعداد الأولي تلقائيًا. افتح صفحة الراوتر في المتصفح وتخطَّ المعالج ثم أعد المحاولة.",
                            shouldLatch = true,
                        )
                        authFailure = ex
                        throw ex
                    }
                    steps++
                    currentHtml = httpGet("/")
                    harvestPublicKeyFrom(currentHtml)
                    classification = ZteH188aParser.classifyPostLoginPage(currentHtml)
                    transitions += classification.pageType.name
                    captureMeta(classification)
                }
            }
        }

        lastGateAction = if (gateActions.isEmpty()) "none" else gateActions.joinToString(", ")
        lastPageType = transitions.joinToString(" -> ")

        if (classification.pageType == ZteH188aParser.PageType.CHANGE_PASSWORD ||
            classification.pageType == ZteH188aParser.PageType.WIZARD
        ) {
            val ex = RouterAuthException(
                message = "ما زال الراوتر يعرض شاشة البوابة بعد محاولة التخطي. افتح صفحة الراوتر في المتصفح وأكمل الخطوة ثم أعد المحاولة.",
                shouldLatch = true,
            )
            authFailure = ex
            throw ex
        }
        return currentHtml
    }

    /** Exact HAR Entry 18 request: POST /?_type=hiddenData&_tag=skipWizard_data, body IF_ACTION=skip. */
    private fun sendSkipWizardPost(actionValue: String): Boolean {
        val resp = runCatching {
            httpPost(
                path = "/?_type=hiddenData&_tag=skipWizard_data",
                params = linkedMapOf("IF_ACTION" to actionValue),
                checkHeader = null,
            )
        }.getOrNull() ?: return false
        val flat = ZteH188aParser.parseFlatParams(resp)
        val errId = flat["IF_ERRORID"]?.trim()
            ?: DIRECT_ERROR_ID_REGEX.find(resp)?.groupValues?.get(1)?.trim()
        return errId == "0" || ZteH188aParser.extractReadError(resp) == null && resp.contains("SUCC", ignoreCase = true)
    }

    /**
     * Exact HAR Entry 19 cancel request: POST /?_type=loginData&_tag=login_changepwd
     * with action=changepwd_cancel and EMPTY password fields. Never sends a new password.
     */
    private fun sendChangePwdCancelPost(
        sessionToken: String,
        pageUsername: String,
        needsEncode: Boolean,
    ): Boolean {
        val encodedKey = if (needsEncode) {
            computeEncodeKeyHeader()
        } else {
            ""
        }
        val params = linkedMapOf(
            "action" to "changepwd_cancel",
            "_sessionTOKEN" to sessionToken,
            "encode" to encodedKey,
            "Username" to pageUsername,
            "Password" to "",
            "FakePasPassword" to "",
            "NewPassword" to "",
            "FakePasNewPassword" to "",
            "_stopFormAutoSubmit" to "",
            "_triggerButton" to "",
        )
        val resp = runCatching {
            httpPost(
                path = "/?_type=loginData&_tag=login_changepwd",
                params = params,
                checkHeader = null,
            )
        }.getOrNull() ?: return false
        val parsed = ZteH188aParser.parseLoginJson(resp)
        val errType = parsed["loginErrType"]?.trim().orEmpty()
        return parsed.isNotEmpty() && errType.isEmpty() &&
            (parsed["login_need_refresh"] == "true" || parsed.containsKey("login_need_refresh"))
    }

    private fun computeEncodeKeyHeader(): String {
        val key = rsaPublicKey ?: return ""
        return runCatching {
            val rng = java.security.SecureRandom()
            val cryptoKey = buildString { repeat(16) { append(rng.nextInt(10)) } }
            val cryptoIv = buildString { repeat(16) { append(rng.nextInt(10)) } }
            val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val encrypted = cipher.doFinal("$cryptoKey+$cryptoIv".toByteArray(Charsets.UTF_8))
            Base64.getEncoder().encodeToString(encrypted)
        }.getOrDefault("")
    }

    private fun harvestPublicKeyFrom(page: String) {
        if (rsaPublicKey != null) return
        val pem = ZteH188aParser.extractPublicKeyPem(page) ?: return
        rsaPublicKey = runCatching {
            val der = Base64.getDecoder().decode(
                pem.lines().filter { !it.startsWith("-----") }.joinToString(""),
            )
            KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(der))
        }.getOrNull()
    }

    private fun harvestPublicKey() {
        if (rsaPublicKey != null) return
        val page = runCatching { httpGet("/") }.getOrNull() ?: return
        harvestPublicKeyFrom(page)
    }

    private fun parseLoginJsonOrThrow(body: String, errorMessage: String): Map<String, String> {
        if (body.isBlank()) throw IOException(errorMessage)
        val parsed = ZteH188aParser.parseLoginJson(body)
        if (parsed.isEmpty()) throw IOException(errorMessage)
        return parsed
    }

    // ------------------------------------------------------------- fetch/post

    /** Device/firmware info (works pre-login too, as captured). */
    suspend fun fetchGateInfo(): Map<String, String> = withContext(Dispatchers.IO) {
        val body = httpGet("/?_type=hiddenData&_tag=msgShow_beforeLogin")
        ZteH188aParser.parseFlatParams(body)
    }

    /**
     * View-then-data read. Opens the menuView page first (as the browser
     * does). If menuView returns 404, throws [ViewUnsupportedException]
     * without relogin. If menuData returns SessionTimeout, checks GET /
     * first and only relogins when the login form (Frm_Username) is returned.
     */
    suspend fun fetchSection(viewTag: String, dataTag: String): String = withContext(Dispatchers.IO) {
        ensureLoggedIn()
        val generationAtStart = loginGeneration
        val viewPage = fetchViewPageChecked(viewTag)
        val body = httpGet(menuDataPath(dataTag))
        validateReadBody(
            body = body,
            viewPage = viewPage,
            generationAtStart = generationAtStart,
            viewTag = viewTag,
            dataTag = dataTag,
        )
    }

    /**
     * Opens a menuView page once, records diagnostics, caches discovered `.lua`
     * tags, and throws [ViewUnsupportedException] if the router returns 404.
     */
    suspend fun openView(viewTag: String): String = withContext(Dispatchers.IO) {
        ensureLoggedIn()
        fetchViewPageChecked(viewTag)
    }

    /**
     * Fetches a menuData tag after its parent view has already been opened.
     */
    suspend fun fetchDataFromOpenedView(viewTag: String, viewPage: String, dataTag: String): String =
        withContext(Dispatchers.IO) {
            ensureLoggedIn()
            val generationAtStart = loginGeneration
            val body = httpGet(menuDataPath(dataTag))
            validateReadBody(
                body = body,
                viewPage = viewPage,
                generationAtStart = generationAtStart,
                viewTag = viewTag,
                dataTag = dataTag,
            )
        }

    /**
     * Short support code for a read the router rejected twice. Contains only
     * flags, names and the router error word: no values, tokens or addresses.
     */
    private fun diagnose(dataTag: String, view: String, body: String): String {
        val routerError = ERROR_STR_WORD_REGEX
            .find(body)?.groupValues?.get(1) ?: "none"
        fun page(text: String): String = when {
            text.isBlank() -> "empty"
            text.contains("Frm_Username") -> "login"
            text.contains("Frm_Password") -> "pwdField"
            text.contains("<ParaName>") -> "data"
            text.contains("ajax_response_xml_root") -> "xml"
            text.trimStart().startsWith("{") -> "json"
            else -> "html"
        }
        return "[d3 ${dataTag.substringBefore("_lua")} data=${page(body)}/${body.length} " +
            "err=$routerError home=$lastHomeShape view=${page(view)}:${describePage(view)} " +
            "cookies=${cookies.keys.sorted().joinToString("+")} login=$lastLoginShape]"
    }

    private suspend fun validateReadBody(
        body: String,
        viewPage: String,
        generationAtStart: Long,
        viewTag: String,
        dataTag: String,
    ): String {
        if (body.isBlank()) {
            recordDataDiag(dataTag, "empty")
            throw IOException("أعاد الراوتر استجابة فارغة غير متوقعة.")
        }
        return when (val readError = ZteH188aParser.extractReadError(body)) {
            null, is ZteH188aParser.ActionResult.Success -> {
                recordDataDiag(dataTag, "ok", body)
                body
            }
            is ZteH188aParser.ActionResult.Error -> {
                val errWord = ERROR_STR_DIAG_REGEX
                    .find(body)?.groupValues?.get(1) ?: "error"
                recordDataDiag(dataTag, "error:$errWord", body)
                throw IOException(readError.message)
            }
            is ZteH188aParser.ActionResult.SessionExpired -> {
                // Verify GET / before assuming the session actually expired!
                val probeHtml = runCatching { httpGet("/") }.getOrDefault("")
                val probe = ZteH188aParser.classifyPostLoginPage(probeHtml)
                if (probe.pageType != ZteH188aParser.PageType.LOGIN) {
                    if (probe.pageType == ZteH188aParser.PageType.CHANGE_PASSWORD ||
                        probe.pageType == ZteH188aParser.PageType.WIZARD
                    ) {
                        lastHomeShape = describePage(resolvePostLoginGate(probeHtml, lastSessToken.orEmpty()))
                        val retryView = fetchViewPageChecked(viewTag)
                        val retryBody = httpGet(menuDataPath(dataTag))
                        if (retryBody.isNotBlank() && ZteH188aParser.extractReadError(retryBody) == null) {
                            recordDataDiag(dataTag, "ok", retryBody)
                            return retryBody
                        }
                        recordDataDiag(dataTag, "SessionTimeout(after_gate)", retryBody)
                        throw ViewUnsupportedException(
                            viewTag,
                            "رفض الراوتر قراءة هذا القسم ($dataTag). " + diagnose(dataTag, retryView, retryBody),
                        )
                    }
                    if (probe.pageType == ZteH188aParser.PageType.ANOTHER_USER) {
                        recordDataDiag(dataTag, "another_user", body)
                        val ex = RouterAuthException(
                            message = "يوجد مستخدم آخر مسجّل الدخول حاليًا على الراوتر. أغلق الجلسة الأخرى من المتصفح ثم أعد المحاولة.",
                            shouldLatch = true,
                        )
                        authFailure = ex
                        throw ex
                    }
                    // Session is still alive on GET / -> do NOT relogin or burn the budget!
                    recordDataDiag(dataTag, "SessionTimeout(session_alive)", body)
                    throw ViewUnsupportedException(
                        viewTag,
                        "رفض الراوتر قراءة هذا القسم ($dataTag) رغم أن الجلسة نشطة. " +
                            diagnose(dataTag, viewPage, body),
                    )
                }

                // GET / actually returned the login form (Frm_Username): real expiry.
                reloginOnceIfGenerationUnchanged(generationAtStart)
                val retryViewPage = fetchViewPageChecked(viewTag)
                val retryBody = httpGet(menuDataPath(dataTag))
                if (retryBody.isBlank()) {
                    recordDataDiag(dataTag, "empty(after_relogin)")
                    throw IOException("أعاد الراوتر استجابة فارغة غير متوقعة.")
                }
                when (val retryError = ZteH188aParser.extractReadError(retryBody)) {
                    null, is ZteH188aParser.ActionResult.Success -> {
                        recordDataDiag(dataTag, "ok(after_relogin)", retryBody)
                        retryBody
                    }
                    is ZteH188aParser.ActionResult.Error -> {
                        recordDataDiag(dataTag, "error(after_relogin)", retryBody)
                        throw IOException(retryError.message)
                    }
                    is ZteH188aParser.ActionResult.SessionExpired -> {
                        recordDataDiag(dataTag, "SessionTimeout(after_relogin)", retryBody)
                        throw IOException(
                            "انتهت جلسة الراوتر وتعذر استعادتها. " +
                                diagnose(dataTag, retryViewPage, retryBody),
                        )
                    }
                }
            }
        }
    }

    /**
     * Token+Check protected POST. The session token is appended to the
     * body exactly as the router JS does ("&_sessionTOKEN=" + token) and
     * Check encrypts sha256hex of that final body.
     */
    suspend fun postSection(
        viewTag: String,
        dataTag: String,
        params: LinkedHashMap<String, String>,
        resendOnExpired: Boolean = false,
    ): String = withContext(Dispatchers.IO) {
        ensureLoggedIn()
        val generationAtStart = loginGeneration
        var attempt = 0
        var outcome: String? = null
        while (outcome == null) {
            attempt++
            val token = fetchViewToken(viewTag)
                ?: throw IOException("تعذر قراءة رمز الجلسة من صفحة الراوتر ($viewTag).")
            val bodyParams = LinkedHashMap(params)
            val encoded = encodeForm(bodyParams)
            val encodedToken = URLEncoder.encode(token, "UTF-8")
            val finalBody = if (encoded.isEmpty()) "_sessionTOKEN=$encodedToken" else "$encoded&_sessionTOKEN=$encodedToken"
            val response = httpPostRaw(
                path = menuDataPath(dataTag, withTimestamp = false),
                body = finalBody,
                checkHeader = computeCheckHeader(finalBody),
            )
            when (val result = ZteH188aParser.parseActionResult(response, strictWriteExpiry = true)) {
                is ZteH188aParser.ActionResult.Success -> outcome = response
                is ZteH188aParser.ActionResult.Error -> throw IOException(result.message)
                is ZteH188aParser.ActionResult.SessionExpired -> {
                    if (!resendOnExpired || attempt >= 2) {
                        throw IOException("انتهت جلسة الراوتر أثناء التنفيذ. لم يتم إعادة إرسال التعديل تلقائيًا — حاول مرة أخرى يدويًا.")
                    }
                    // The router explicitly refused this attempt as expired,
                    // so nothing was applied; one resend after fresh login
                    // + view is allowed only when the caller opts in.
                    reloginOnceIfGenerationUnchanged(generationAtStart)
                }
            }
        }
        outcome ?: throw IOException("تعذر تنفيذ طلب الراوتر.")
    }

    suspend fun logout() = withContext(Dispatchers.IO) {
        if (!loggedIn && cookies.isEmpty()) {
            rsaPublicKey = null
            return@withContext
        }
        try {
            val token = lastSessToken
            val params = linkedMapOf("IF_LogOff" to "1")
            if (token != null) params["_sessionTOKEN"] = token
            httpPost("/?_type=loginData&_tag=logout_entry", params, checkHeader = null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Best-effort: local session is dropped either way.
        } finally {
            loggedIn = false
            cookies.clear()
            lastSessToken = null
            rsaPublicKey = null
        }
    }

    private fun menuDataPath(dataTag: String, withTimestamp: Boolean = true): String {
        val ts = if (withTimestamp) "&_=${System.currentTimeMillis()}" else ""
        return "/?_type=menuData&_tag=$dataTag$ts"
    }

    private fun fetchViewPage(viewTag: String): String =
        httpGet("/?_type=menuView&_tag=$viewTag&Menu3Location=0&_=${System.currentTimeMillis()}", allowNotFound = true)

    private fun fetchViewPageInternal(viewTag: String): String {
        val (code, body) = httpGetWithStatus(
            "/?_type=menuView&_tag=$viewTag&Menu3Location=0&_=${System.currentTimeMillis()}",
            allowNotFound = true,
        )
        val is404 = code == 404 || ZteH188aParser.isViewNotFoundPage(body)
        viewResults[viewTag] = when {
            is404 -> "404"
            body.isBlank() -> "empty"
            code >= 400 -> "http:$code"
            else -> "ok"
        }
        if (!is404 && code in 200..299 && body.isNotBlank()) {
            discoveredLuaTagsByView[viewTag] = ZteH188aParser.extractLuaDataTags(body)
        }
        return body
    }

    private fun fetchViewPageChecked(viewTag: String): String {
        val (code, body) = httpGetWithStatus(
            "/?_type=menuView&_tag=$viewTag&Menu3Location=0&_=${System.currentTimeMillis()}",
            allowNotFound = true,
        )
        if (code == 404 || ZteH188aParser.isViewNotFoundPage(body)) {
            viewResults[viewTag] = "404"
            throw ViewUnsupportedException(viewTag)
        }
        viewResults[viewTag] = when {
            body.isBlank() -> "empty"
            body.contains("Frm_Username") -> "login"
            else -> "ok"
        }
        if (body.isNotBlank()) {
            discoveredLuaTagsByView[viewTag] = ZteH188aParser.extractLuaDataTags(body)
        }
        return body
    }

    private fun fetchViewToken(viewTag: String): String? =
        ZteH188aParser.extractSessionTmpToken(fetchViewPageChecked(viewTag))

    private suspend fun reloginOnceIfGenerationUnchanged(generationAtStart: Long) {
        authMutex.withLock {
            throwIfAuthLatched()
            if (loginGeneration == generationAtStart) {
                if (inSnapshot && snapshotReloginUsed) {
                    throw RouterAuthException(
                        message = "انتهت جلسة الراوتر مجددًا بعد إعادة تسجيل الدخول. تم إيقاف بقية القراءة لتجنب قفل الحساب.",
                        shouldLatch = false,
                    )
                }
                if (inSnapshot) {
                    snapshotReloginUsed = true
                }
                loggedIn = false
                loginLocked()
            }
        }
    }

    private fun computeCheckHeader(body: String): String {
        val key = rsaPublicKey ?: run {
            harvestPublicKey()
            rsaPublicKey
        } ?: throw IOException("تعذر قراءة المفتاح العام للراوتر. لا يمكن تأمين التعديلات.")
        val sha = ZteH188aParser.sha256Hex(body)
        val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val encrypted = cipher.doFinal(sha.toByteArray(Charsets.UTF_8))
        return Base64.getEncoder().encodeToString(encrypted)
    }

    private fun encodeForm(params: Map<String, String>): String =
        params.entries.joinToString("&") { (k, v) ->
            "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
        }

    // --------------------------------------------------------------- HTTP core

    private fun httpGet(path: String, redirectDepth: Int = 0, allowNotFound: Boolean = false): String =
        httpGetWithStatus(path, redirectDepth, allowNotFound).second

    private fun httpGetWithStatus(
        path: String,
        redirectDepth: Int = 0,
        allowNotFound: Boolean = false,
    ): Pair<Int, String> {
        val conn = openConnection(path, method = "GET")
        if (path.contains("_type=")) {
            conn.setRequestProperty("Accept", "application/xml, text/html, */*")
            conn.setRequestProperty("X-Requested-With", "XMLHttpRequest")
        } else {
            // A real page load: the web UI does not send X-Requested-With here.
            conn.setRequestProperty("Accept", "text/html,application/xhtml+xml,*/*;q=0.8")
        }
        return executeWithStatus(conn, isPost = false, redirectDepth = redirectDepth, allowNotFound = allowNotFound)
    }

    private fun httpPost(
        path: String,
        params: Map<String, String>,
        checkHeader: String?,
    ): String = httpPostRaw(path, encodeForm(params), checkHeader)

    private fun httpPostRaw(path: String, body: String, checkHeader: String?): String {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val conn = openConnection(path, method = "POST")
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
        conn.setRequestProperty("X-Requested-With", "XMLHttpRequest")
        if (!checkHeader.isNullOrEmpty()) {
            conn.setRequestProperty("Check", checkHeader)
        }
        conn.setFixedLengthStreamingMode(bytes.size)
        conn.outputStream.use { it.write(bytes) }
        return execute(conn, isPost = true, redirectDepth = 0)
    }

    private fun openConnection(path: String, method: String): HttpURLConnection {
        require(path.startsWith("/")) { "Invalid router path." }
        val url = URL("$cleanBaseUrl$path")
        val conn = url.openConnection() as HttpURLConnection
        conn.requestMethod = method
        conn.connectTimeout = CONNECT_TIMEOUT_MS
        conn.readTimeout = READ_TIMEOUT_MS
        conn.instanceFollowRedirects = false
        if (enforcePinning && conn is HttpsURLConnection) {
            conn.sslSocketFactory = pinnedSslContext().socketFactory
            conn.hostnameVerifier = HostnameVerifier { hostname, _ ->
                hostname.equals(baseHost, ignoreCase = true)
            }
        }
        conn.setRequestProperty("Referer", "$cleanBaseUrl/")
        conn.setRequestProperty("User-Agent", BROWSER_USER_AGENT)
        if (method == "POST") conn.setRequestProperty("Origin", cleanBaseUrl)
        attachCookies(conn)
        return conn
    }

    private fun attachCookies(conn: HttpURLConnection) {
        if (cookies.isNotEmpty()) {
            conn.setRequestProperty(
                "Cookie",
                cookies.entries.joinToString("; ") { "${it.key}=${it.value}" },
            )
        }
    }

    /**
     * Case-insensitive Set-Cookie handling (PR #1 port) while preserving
     * the existing expiry semantics: empty value or Max-Age=0 removes.
     */
    private fun absorbCookies(conn: HttpURLConnection) {
        val fields = runCatching { conn.headerFields }.getOrNull() ?: return
        for ((name, values) in fields) {
            if (name == null || !name.equals("Set-Cookie", ignoreCase = true)) continue
            for (rawCookie in values.orEmpty()) {
                val segments = rawCookie.split(";")
                val pair = segments[0].split("=", limit = 2)
                if (pair.size != 2) continue
                val cookieName = pair[0].trim()
                val value = pair[1].trim()
                if (!isSafeCookieToken(cookieName) || !isSafeCookieValue(value)) continue
                val expired = value.isEmpty() || isCookieExpired(segments.drop(1))
                if (expired) {
                    cookies.remove(cookieName)
                } else if (cookieName.isNotEmpty()) {
                    cookies[cookieName] = value
                }
            }
        }
    }

    private fun isCookieExpired(attributes: List<String>): Boolean {
        for (attr in attributes) {
            val kv = attr.split("=", limit = 2)
            val attrName = kv[0].trim()
            val attrValue = kv.getOrElse(1) { "" }.trim()
            if (attrName.equals("Max-Age", ignoreCase = true)) {
                val maxAge = attrValue.toLongOrNull()
                if (maxAge != null && maxAge <= 0L) return true
            } else if (attrName.equals("Expires", ignoreCase = true) && attrValue.isNotEmpty()) {
                val expiresAt = runCatching {
                    java.time.ZonedDateTime.parse(attrValue, java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME)
                        .toInstant()
                }.getOrNull()
                if (expiresAt != null && !expiresAt.isAfter(java.time.Instant.now())) {
                    return true
                }
            }
        }
        return false
    }

    private fun execute(
        conn: HttpURLConnection,
        isPost: Boolean,
        redirectDepth: Int,
        allowNotFound: Boolean = false,
    ): String = executeWithStatus(conn, isPost, redirectDepth, allowNotFound).second

    private fun executeWithStatus(
        conn: HttpURLConnection,
        isPost: Boolean,
        redirectDepth: Int,
        allowNotFound: Boolean = false,
    ): Pair<Int, String> {
        try {
            val code = conn.responseCode
            absorbCookies(conn)

            if (code in 300..399) {
                val location = conn.getHeaderField("Location")?.trim()
                if (isPost || location.isNullOrEmpty() || redirectDepth >= MAX_REDIRECTS) {
                    throw IOException(
                        "أرسل الراوتر إعادة توجيه غير متوقعة (HTTP $code). قد تكون الجلسة انتهت.",
                    )
                }
                val resolved = baseUri?.let { runCatching { it.resolve(location) }.getOrNull() }
                    ?: runCatching { URI(cleanBaseUrl).resolve(location) }.getOrNull()
                    ?: throw IOException("أرسل الراوتر رابط إعادة توجيه غير صالح (HTTP $code).")
                val sameHost = resolved.host.equals(baseUri?.host, ignoreCase = true)
                val sameScheme = resolved.scheme.equals(baseUri?.scheme, ignoreCase = true)
                val samePort = effectivePort(resolved) == effectivePort(baseUri)
                if (!sameHost || !sameScheme || !samePort) {
                    throw IOException("تم رفض إعادة توجيه خارج الراوتر ($code → ${resolved.host}) لأسباب أمنية.")
                }
                val nextPath = buildString {
                    append(resolved.rawPath?.ifEmpty { "/" } ?: "/")
                    if (!resolved.rawQuery.isNullOrEmpty()) append('?').append(resolved.rawQuery)
                }
                conn.disconnect()
                return httpGetWithStatus(nextPath, redirectDepth = redirectDepth + 1, allowNotFound = allowNotFound)
            }

            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val sizeHint = conn.contentLengthLong
                .takeIf { it in 1..MAX_BUFFER_PREALLOC_BYTES.toLong() }
                ?.toInt()
                ?: DEFAULT_BUFFER_SIZE_BYTES
            val body = stream?.use { readBoundedUtf8(it, MAX_RESPONSE_BYTES, sizeHint) }.orEmpty()
            if (code == 404 && allowNotFound) {
                return code to body
            }
            if (code == 401 || code == 403) {
                throw IOException("رفض الراوتر الوصول أو انتهت صلاحية الجلسة (HTTP $code). أعد تسجيل الدخول.")
            }
            if (code >= 400) {
                throw IOException("استجابة خطأ من الراوتر (HTTP $code)")
            }
            return code to body
        } finally {
            conn.disconnect()
        }
    }

    private fun effectivePort(uri: URI?): Int {
        if (uri == null) return -1
        if (uri.port != -1) return uri.port
        return when (uri.scheme?.lowercase()) {
            "https" -> 443
            "http" -> 80
            else -> -1
        }
    }

    private fun readBoundedUtf8(
        stream: java.io.InputStream,
        maxBytes: Int,
        initialCapacity: Int = DEFAULT_BUFFER_SIZE_BYTES,
    ): String {
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE_BYTES)
        val out = ByteArrayOutputStream(initialCapacity.coerceIn(DEFAULT_BUFFER_SIZE_BYTES, MAX_BUFFER_PREALLOC_BYTES))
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

    // ----------------------------------------------------------------- pinning

    private val pinnedContext: SSLContext by lazy {
        SSLContext.getInstance("TLS").apply {
            init(null, arrayOf(PinningTrustManager()), java.security.SecureRandom())
        }
    }

    private fun pinnedSslContext(): SSLContext = pinnedContext

    /**
     * Persists a newly observed TOFU certificate pin only after the firmware
     * gate confirms the remote device is the supported router model/version.
     */
    fun commitPendingPin() {
        val pin = pendingPin ?: return
        pendingPin = null
        sessionPin = pin
        pinSaver(pin)
    }

    /** Discards a held TOFU certificate pin when the firmware gate rejects or fails. */
    fun discardPendingPin() {
        pendingPin = null
    }

    internal fun verifyServerPinForTest(chain: Array<out X509Certificate>) {
        PinningTrustManager().checkServerTrusted(chain, "RSA")
    }

    /**
     * First-use (TOFU) pinning for the router host only: the first
     * certificate seen is held in memory until [commitPendingPin] runs after
     * the firmware gate succeeds; any later change is a hard error.
     * There is deliberately no trust-all path.
     */
    private inner class PinningTrustManager : X509TrustManager {
        override fun checkClientTrusted(chain: Array<out X509Certificate>, authType: String) {
            throw CertificateException("جهاز العميل غير موثوق.")
        }

        override fun checkServerTrusted(chain: Array<out X509Certificate>, authType: String) {
            if (chain.isEmpty()) throw CertificateException("لم يقدم الراوتر شهادة.")
            val digest = java.security.MessageDigest.getInstance("SHA-256")
                .digest(chain[0].encoded)
            val pin = digest.joinToString("") { "%02x".format(java.util.Locale.US, it) }
            val saved = pinProvider()?.takeIf { it.isNotBlank() } ?: sessionPin ?: pendingPin
            if (saved.isNullOrBlank()) {
                pendingPin = pin
            } else if (!saved.equals(pin, ignoreCase = true)) {
                throw CertificateException(
                    "تغيرت شهادة الراوتر عن أول اتصال. تم رفض الاتصال لحمايتك؛ " +
                        "إن كان الراوتر جديدًا أو استُبدل، امسح تثبيت الشهادة من الإعدادات ثم أعد المحاولة.",
                )
            }
        }

        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }

    private fun isSafeCookieToken(name: String): Boolean =
        name.isNotEmpty() && name.none { it <= ' ' || it == '\u007F' || it == ';' || it == '=' }

    private fun isSafeCookieValue(value: String): Boolean =
        value.none { it < ' ' || it == '\u007F' || it == ';' }

    companion object {
        private const val BROWSER_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 10) AppleWebKit/537.36 (KHTML, like Gecko) " +
                "Chrome/120.0 Mobile Safari/537.36"
        private val PAGE_KEYWORDS = listOf(
            "Frm_Username", "menuView", "logout", "SessionTimeout", "location.",
            "skipWizard", "wizard", "changepwd", "preempt", "another user", "404",
        )
        private val DIRECT_ERROR_ID_REGEX = Regex(
            """<IF_ERRORID>\s*([^<]+?)\s*</IF_ERRORID>""",
            RegexOption.IGNORE_CASE,
        )
        private val ERROR_STR_WORD_REGEX = Regex("""<IF_ERRORSTR>\s*([A-Za-z_]{1,40})\s*</IF_ERRORSTR>""")
        private val ERROR_STR_DIAG_REGEX = Regex(
            """<IF_ERRORSTR>\s*([A-Za-z0-9_]{1,40})\s*</IF_ERRORSTR>""",
            RegexOption.IGNORE_CASE,
        )
        private const val CONNECT_TIMEOUT_MS = 5_000
        private const val READ_TIMEOUT_MS = 10_000
        private const val MAX_RESPONSE_BYTES = 2 * 1024 * 1024
        private const val DEFAULT_BUFFER_SIZE_BYTES = 8 * 1024
        private const val MAX_BUFFER_PREALLOC_BYTES = 256 * 1024
        private const val MAX_REDIRECTS = 2
        private const val MAX_GATE_SKIP_STEPS = 2

        /**
         * In-memory per-gateway lockout deadlines shared across all session
         * instances so rebuildClient() and draft connection tests still honor
         * an active router-reported lockingTime.
         */
        private val gatewayLockoutDeadlinesMs = ConcurrentHashMap<String, Long>()

        private fun normalizeGatewayKey(baseUrl: String): String {
            val uri = runCatching { URI(baseUrl.trim()) }.getOrNull()
            val host = uri?.host?.trim()?.lowercase(java.util.Locale.US).orEmpty()
            val port = when {
                uri == null -> -1
                uri.port != -1 -> uri.port
                uri.scheme.equals("https", ignoreCase = true) -> 443
                uri.scheme.equals("http", ignoreCase = true) -> 80
                else -> -1
            }
            return when {
                host.isEmpty() -> baseUrl.trim().trimEnd('/').lowercase(java.util.Locale.US)
                port > 0 -> "$host:$port"
                else -> host
            }
        }

        internal fun clearGatewayLockoutForTest(baseUrl: String) {
            gatewayLockoutDeadlinesMs.remove(normalizeGatewayKey(baseUrl))
        }

        internal fun formatLockoutMessage(seconds: Int): String =
            if (seconds > 0) {
                "الراوتر مقفل مؤقتًا بسبب محاولات دخول متكررة. انتظر $seconds ثانية ثم حاول مرة واحدة."
            } else {
                "الراوتر مقفل مؤقتًا بسبب محاولات دخول متكررة. انتظر قليلًا ثم حاول مرة واحدة."
            }

        /**
         * Arabic error mapping. Includes the PR #1 port: a dedicated
         * message when Android blocks the connection (cleartext policy),
         * instead of leaking the raw platform exception text.
         */
        fun describeNetworkError(error: Throwable, gatewayLabel: String): String = when (error) {
            is UnknownServiceException ->
                "منع نظام أندرويد هذا الاتصال لأنه غير مشفر. التطبيق يتصل بالراوتر عبر HTTPS فقط — " +
                    "تأكد من عنوان البوابة على الشبكة المحلية ثم حاول مجددًا."
            is SocketTimeoutException ->
                "الراوتر ($gatewayLabel) لا يستجيب — انتهت مهلة الاتصال. تأكد من اتصالك بشبكة الواي فاي."
            is NoRouteToHostException, is UnknownHostException ->
                "تعذر الوصول للشبكة المحلية ($gatewayLabel). تأكد أن الهاتف متصل بواي فاي الراوتر وليس بيانات الموبايل."
            is ConnectException ->
                "تم رفض الاتصال من ($gatewayLabel). تأكد من صحة عنوان البوابة وأن واجهة الراوتر مفعّلة."
            is CertificateException ->
                error.message ?: "شهادة الراوتر غير موثوقة. تم رفض الاتصال لحمايتك."
            is IllegalArgumentException -> error.message ?: "قيمة غير صالحة."
            else -> error.message?.takeIf { it.isNotBlank() } ?: "خطأ غير متوقع أثناء الاتصال بالراوتر."
        }
    }
}
