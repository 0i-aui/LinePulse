package com.ahmedsameh.routerh188a.data

import java.security.MessageDigest
import java.util.Locale

/**
 * Pure parsers for the Vodafone Egypt ZTE ZXHN H188A web interface
 * (firmware H188A V2.1.1P9N3_VDF), reconstructed from an owner-provided
 * browser capture. See docs/COMPATIBILITY.md for the evidence table.
 *
 * Proven protocol facts:
 * - Menu data responses are XML ParaName/ParaValue pairs, optionally
 *   grouped in Instance elements. There are no invented *_t.lua tags.
 * - Every menuView page embeds its own _sessionTmpToken assignment
 *   (a \xNN-escaped numeric string) that must be appended to POST bodies.
 * - POSTs carry a "Check" header: JSEncrypt (RSA PKCS#1 v1.5) encryption
 *   of the lowercase hex SHA-256 of the exact POST body including the
 *   appended _sessionTOKEN, using the router public key served in the
 *   login page JavaScript.
 * - Login: GET login_entry returns a pre-login sess_token; GET
 *   login_token returns a one-time token; Password =
 *   sha256(plaintext + login_token); POST login_entry with
 *   Password/Username/_sessionTOKEN/action.
 *
 * Nothing in this file invents values: a field the router did not report
 * stays absent / "--".
 */
object ZteH188aParser {

    /** Public firmware identifiers (printed by the router itself). */
    const val TARGET_SOFTWARE_MARKER = "V2.1.1P9N3_VDF"
    const val TARGET_HARDWARE_MARKER = "V2.1.1"

    private val softwareMarkerRegex = Regex(
        """(?<![A-Za-z0-9_])${Regex.escape(TARGET_SOFTWARE_MARKER)}(?![A-Za-z0-9_])""",
    )
    private val hardwareMarkerRegex = Regex(
        """(?<![A-Za-z0-9_.])${Regex.escape(TARGET_HARDWARE_MARKER)}(?![A-Za-z0-9_.])""",
    )

    private val xmlEntityRegex = Regex("""&(amp|lt|gt|quot|apos|#x[0-9A-Fa-f]+|#[0-9]+);""")
    private val wifiQrSpecialRegex = Regex("""([\\;,:"])""")

    private val paraPairRegex = Regex(
        """<ParaName>\s*([^<]+?)\s*</ParaName>\s*<ParaValue>\s*([^<]*?)\s*</ParaValue>""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
    )

    private val instanceRegex = Regex(
        """<Instance>(.*?)</Instance>""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
    )

    private val xmlObjectBlockRegex = Regex(
        """<(OBJ_[A-Z0-9_]+)>([\s\S]*?)</\1>""",
        RegexOption.IGNORE_CASE,
    )

    private val xmlObjectNameRegex = Regex("""<(OBJ_[A-Z0-9_]+)\s*/?>""", RegexOption.IGNORE_CASE)

    private val styleBlockRegex = Regex("""<style\b[^>]*>[\s\S]*?</style>""", RegexOption.IGNORE_CASE)
    private val scriptBlockRegex = Regex("""<script\b[^>]*>[\s\S]*?</script>""", RegexOption.IGNORE_CASE)
    private val htmlTagRegex = Regex("""<[^>]+>""")
    private val htmlTitleRegex = Regex("""<title\b[^>]*>([\s\S]*?)</title>""", RegexOption.IGNORE_CASE)
    private val htmlIdRegex = Regex("""\bid\s*=\s*["']([A-Za-z][A-Za-z0-9_-]{0,63})["']""", RegexOption.IGNORE_CASE)
    private val inputTagRegex = Regex("""<input\b[^>]*>""", RegexOption.IGNORE_CASE)
    private val formTagRegex = Regex("""<form\b[^>]*>""", RegexOption.IGNORE_CASE)
    private val attrValueRegex = Regex("""\b([A-Za-z_:][A-Za-z0-9_.:-]*)\s*=\s*["']([^"']*)["']""")
    private val menuTreeJsonRegex = Regex("""var\s+menuTreeJSON\s*=\s*(\[[\s\S]*?\])\s*;""")
    private val menuTreeObjInlineRegex = Regex("""menuTreeObj\s*=\s*new\s+MenuTreeClass\s*\(\s*(\[[\s\S]*?\])\s*\)""")
    private val menuTreeIdRegex = Regex(""""id"\s*:\s*"([A-Za-z0-9_-]+)"""")
    private val menuViewLinkRegex = Regex("""_type=menuView&_tag=([A-Za-z0-9_-]+)""")
    private val menuDataTagRegex = Regex("""_type=menuData&_tag=([A-Za-z0-9_.-]+_lua\.lua(?:&(?:TypeUplink|pageType|InstNum)=[A-Za-z0-9_-]+)*)""")
    private val bareLuaTagRegex = Regex("""\b([A-Za-z0-9_]+_lua\.lua)\b""")

    private val ajaxRootRegex = Regex(
        """<ajax_response_xml_root>\s*([^<]*?)\s*</ajax_response_xml_root>""",
        RegexOption.IGNORE_CASE,
    )

    private val directErrorIdRegex = Regex(
        """<IF_ERRORID(?:\s[^>]*)?>\s*([^<]*?)\s*</IF_ERRORID>""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
    )

    private val directErrorStrRegex = Regex(
        """<IF_ERRORSTR(?:\s[^>]*)?>\s*([^<]*?)\s*</IF_ERRORSTR>""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
    )

    // _sessionTmpToken = "\x33\x36..." (hex-escaped numeric token in page JS)
    private val sessionTmpEscapedRegex = Regex("""_sessionTmpToken\s*=\s*"((?:\\x[0-9A-Fa-f]{2})+)" """.trim())
    private val sessionTmpPlainRegex = Regex("""_sessionTmpToken\s*=\s*"([^"]{4,64})"""")
    private val sessionTmpInputRegex = Regex(
        """<input[^>]*name=["']_sessionTmpToken["'][^>]*value=["']([^"']+)["']""",
        RegexOption.IGNORE_CASE,
    )
    private val hexEscapeRegex = Regex("""\\x([0-9A-Fa-f]{2})""")

    private val publicKeyRegex = Regex(
        """-----BEGIN PUBLIC KEY-----[\s\S]*?-----END PUBLIC KEY-----""",
    )

    private val loginJsonFieldRegex = Regex(
        """"([A-Za-z0-9_]+)"\s*:\s*(?:"([^"]*)"|(-?\d+)|(true|false))""",
    )

    sealed interface ActionResult {
        data object Success : ActionResult
        data object SessionExpired : ActionResult
        data class Error(val message: String) : ActionResult
    }

    enum class PageType {
        LOGIN,
        MAIN,
        WIZARD,
        CHANGE_PASSWORD,
        ANOTHER_USER,
        UNKNOWN,
    }

    data class GatePageClassification(
        val pageType: PageType,
        val title: String,
        val elementIds: List<String>,
        val hasSkipWizardAction: Boolean,
        val hasChangePwdCancel: Boolean,
        val hasEncodeAttrInJs: Boolean,
        val sessionTokenField: String?,
        val usernameField: String?,
        val discoveredViewIds: List<String>,
        val skipWizardActionParam: String? = null,
    )

    /**
     * Classifies a router HTML page (typically post-login GET /) using real
     * DOM forms, inputs, element ids, and page JS bindings rather than loose
     * keyword matching. CSS/JS blocks are stripped before element inspection.
     */
    fun classifyPostLoginPage(html: String): GatePageClassification {
        if (html.isBlank()) {
            return GatePageClassification(
                pageType = PageType.UNKNOWN,
                title = "",
                elementIds = emptyList(),
                hasSkipWizardAction = false,
                hasChangePwdCancel = false,
                hasEncodeAttrInJs = false,
                sessionTokenField = null,
                usernameField = null,
                discoveredViewIds = emptyList(),
            )
        }
        val title = htmlTitleRegex.find(html)?.groupValues?.get(1)
            ?.let(::decodeXmlEntities)
            ?.trim()
            ?.take(60)
            .orEmpty()

        val htmlNoStyle = styleBlockRegex.replace(html, " ")
        val htmlBodyOnly = scriptBlockRegex.replace(htmlNoStyle, " ")
        val scriptsOnly = scriptBlockRegex.findAll(html).joinToString("\n") { it.value }

        val elementIds = htmlIdRegex.findAll(htmlBodyOnly)
            .map { it.groupValues[1] }
            .distinct()
            .take(80)
            .toList()
        val idSet = elementIds.map { it.lowercase(Locale.US) }.toSet()

        val forms = formTagRegex.findAll(htmlBodyOnly).map { parseHtmlAttrs(it.value) }.toList()
        val inputs = inputTagRegex.findAll(htmlBodyOnly).map { parseHtmlAttrs(it.value) }.toList()
        val inputIds = inputs.mapNotNull { it["id"]?.lowercase(Locale.US) }.toSet()
        val inputNames = inputs.mapNotNull { it["name"]?.lowercase(Locale.US) }.toSet()

        val hasFrmUsername = "frm_username" in inputIds || "frm_username" in inputNames
        val hasFrmPassword = "frm_password" in inputIds || "frm_password" in inputNames
        val hasFLoginForm = forms.any {
            it["id"].equals("fLogin", ignoreCase = true) || it["name"].equals("fLogin", ignoreCase = true)
        }
        val hasNewPasswordInput = "newpassword" in inputIds || "newpassword" in inputNames
        val hasPasswordInput = "password" in inputIds || "password" in inputNames
        val hasActionInput = "action" in inputIds || "action" in inputNames

        val hasBtnCancel = "btn_cancel" in idSet || "btn_cancel" in inputIds
        val hasBtnCustomSkip = "btn_custom_skip" in idSet || "btn_custom_skip" in inputIds
        val hasWizardWrapper = "wizard_wrapper" in idSet || forms.any {
            it["id"]?.contains("wizard", ignoreCase = true) == true
        }

        val hasSkipWizardJs = scriptsOnly.contains("skipWizard_data") &&
            scriptsOnly.contains("IF_ACTION=skip")
        val skipWizardActionParam = if (hasSkipWizardJs) "skip" else null

        val hasChangePwdJs = scriptsOnly.contains("login_changepwd")
        val hasChangePwdCancelJs = hasChangePwdJs && scriptsOnly.contains("changepwd_cancel")
        val hasEncodeAttrInJs = inputs.any {
            it["id"].equals("Password", ignoreCase = true) && it["encode"] == "1"
        } || Regex("""attr\(\s*["']encode["']\s*,\s*["']1["']\s*\)""").containsMatchIn(scriptsOnly)

        val sessionTokenField = inputs.firstOrNull {
            it["name"] == "_sessionTOKEN" || it["id"] == "_sessionTOKEN"
        }?.get("value")?.takeIf { it.isNotBlank() }

        val usernameField = inputs.firstOrNull {
            it["name"].equals("Username", ignoreCase = true) || it["id"].equals("Username", ignoreCase = true)
        }?.get("value")?.let(::decodeXmlEntities)?.trim()?.takeIf { it.isNotEmpty() }

        val discoveredViewIds = discoverMenuViewIds(html)

        val hasMainMarkers = "homewrapper" in idSet ||
            "mainnavigator" in idSet ||
            "commpagecontainer" in idSet ||
            (discoveredViewIds.isNotEmpty() && !hasFLoginForm && !hasFrmUsername && !hasWizardWrapper)

        val visibleText = htmlTagRegex.replace(htmlBodyOnly, " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .lowercase(Locale.US)

        val hasAnotherUserPrompt = !hasFrmUsername &&
            !hasMainMarkers &&
            ("login_error_span" in idSet || "login_warn_span" in idSet || "confirmmsg" in idSet || "confirmlayer" in idSet || "preempt" in idSet) &&
            (
                visibleText.contains("another user") ||
                    visibleText.contains("already logged") ||
                    visibleText.contains("already login") ||
                    visibleText.contains("preempt") ||
                    visibleText.contains("logged in elsewhere") ||
                    visibleText.contains("other user")
                )

        val pageType = when {
            hasFrmUsername || (hasFrmPassword && !hasNewPasswordInput && !hasChangePwdJs) -> PageType.LOGIN
            (hasFLoginForm && (hasNewPasswordInput || (hasPasswordInput && hasActionInput && hasChangePwdJs))) ||
                (hasNewPasswordInput && hasChangePwdJs) -> PageType.CHANGE_PASSWORD
            hasAnotherUserPrompt -> PageType.ANOTHER_USER
            hasWizardWrapper || (hasBtnCustomSkip && hasSkipWizardJs && !hasMainMarkers) -> PageType.WIZARD
            hasMainMarkers -> PageType.MAIN
            else -> PageType.UNKNOWN
        }

        return GatePageClassification(
            pageType = pageType,
            title = title,
            elementIds = elementIds,
            hasSkipWizardAction = (hasBtnCustomSkip || hasWizardWrapper) && hasSkipWizardJs,
            hasChangePwdCancel = hasBtnCancel && hasChangePwdCancelJs,
            hasEncodeAttrInJs = hasEncodeAttrInJs,
            sessionTokenField = sessionTokenField,
            usernameField = usernameField,
            discoveredViewIds = discoveredViewIds,
            skipWizardActionParam = skipWizardActionParam,
        )
    }

    /**
     * Detects a ZTE 404 menuView page (returned instead of a missing menu view).
     * Never matches a normal page that merely includes tipLayer/blackMask in its
     * shared chrome without a 404 indicator.
     */
    fun isViewNotFoundPage(html: String): Boolean {
        if (html.isBlank()) return false
        val hasToken = extractSessionTmpToken(html) != null
        val hasLuaTag = menuDataTagRegex.containsMatchIn(html) || bareLuaTagRegex.containsMatchIn(html)
        if (hasToken || hasLuaTag) return false
        if (html.contains("404 Not Found", ignoreCase = true)) return true
        val htmlBodyOnly = scriptBlockRegex.replace(styleBlockRegex.replace(html, " "), " ")
        val hasChrome = htmlBodyOnly.contains("tipLayer") && htmlBodyOnly.contains("blackMask")
        return hasChrome && Regex("""\b404\b""").containsMatchIn(htmlBodyOnly)
    }

    /**
     * Discovers menuView IDs from menuTreeJSON and literal `_type=menuView&_tag=` links.
     */
    fun discoverMenuViewIds(html: String): List<String> {
        val ids = linkedSetOf<String>()
        menuTreeJsonRegex.findAll(html).forEach { block ->
            menuTreeIdRegex.findAll(block.groupValues[1]).forEach { match ->
                ids += match.groupValues[1]
            }
        }
        menuTreeObjInlineRegex.findAll(html).forEach { block ->
            menuTreeIdRegex.findAll(block.groupValues[1]).forEach { match ->
                ids += match.groupValues[1]
            }
        }
        menuViewLinkRegex.findAll(html).forEach { match ->
            ids += match.groupValues[1]
        }
        return ids.toList()
    }

    /**
     * Discovers `.lua` data tags referenced inside a menuView HTML page.
     * Preserves literal query suffixes such as `&TypeUplink=1&pageType=1` when present.
     */
    fun extractLuaDataTags(viewHtml: String): List<String> {
        if (viewHtml.isBlank()) return emptyList()
        val tags = linkedSetOf<String>()
        menuDataTagRegex.findAll(viewHtml).forEach { match ->
            tags += match.groupValues[1]
        }
        bareLuaTagRegex.findAll(viewHtml).forEach { match ->
            val bare = match.groupValues[1]
            if (tags.none { it == bare || it.startsWith("$bare&") }) {
                tags += bare
            }
        }
        return tags.toList()
    }

    /**
     * Extracts XML `OBJ_*` object names only (never field values) for safe diagnostics.
     */
    fun extractXmlObjectNames(xml: String): List<String> {
        if (xml.isBlank()) return emptyList()
        return xmlObjectNameRegex.findAll(xml)
            .map { it.groupValues[1].uppercase(Locale.US) }
            .distinct()
            .sorted()
            .toList()
    }

    private fun parseHtmlAttrs(tag: String): Map<String, String> {
        val attrs = linkedMapOf<String, String>()
        for (m in attrValueRegex.findAll(tag)) {
            attrs[m.groupValues[1].lowercase(Locale.US)] = m.groupValues[2]
        }
        return attrs
    }

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(Locale.US, it) }
    }

    /** Minimal flat JSON reader for the router's simple login responses. */
    fun parseLoginJson(body: String): Map<String, String> {
        val out = linkedMapOf<String, String>()
        for (m in loginJsonFieldRegex.findAll(body)) {
            val key = m.groupValues[1]
            val value = when {
                m.groupValues[2].isNotEmpty() -> m.groupValues[2]
                m.groupValues[3].isNotEmpty() -> m.groupValues[3]
                else -> m.groupValues[4]
            }
            if (key !in out) out[key] = value
        }
        return out
    }

    fun extractAjaxRootToken(body: String): String? =
        ajaxRootRegex.find(body)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }

    /**
     * Extracts the per-page session token embedded by menuView pages.
     * The router ships it as a JS string of \xNN escapes; decode those.
     */
    fun extractSessionTmpToken(html: String): String? {
        sessionTmpEscapedRegex.find(html)?.let { m ->
            val decoded = hexEscapeRegex.replace(m.groupValues[1]) { match ->
                match.groupValues[1].toInt(16).toChar().toString()
            }
            if (decoded.isNotBlank()) return decoded
        }
        sessionTmpPlainRegex.find(html)?.let { m ->
            val v = m.groupValues[1].trim()
            if (v.isNotEmpty()) return v
        }
        sessionTmpInputRegex.find(html)?.let { m ->
            val v = m.groupValues[1].trim()
            if (v.isNotEmpty()) return v
        }
        return null
    }

    /**
     * Extracts the router RSA public key (PEM) from page JavaScript.
     * In the login page it is a JS string literal with literal "\n"
     * sequences; normalize those first. This key is public material the
     * router serves to every browser; it is fetched at runtime, never
     * embedded from a capture.
     */
    fun extractPublicKeyPem(text: String): String? {
        val normalized = text.replace("\\n", "\n")
        return publicKeyRegex.find(normalized)?.value?.trim()?.takeIf { it.isNotEmpty() }
    }

    fun parseXmlInstances(xml: String): List<Map<String, String>> {
        val instances = instanceRegex.findAll(xml).map { instanceMatch ->
            val block = instanceMatch.groupValues[1]
            buildMap {
                for (pair in paraPairRegex.findAll(block)) {
                    put(pair.groupValues[1].trim(), decodeXmlEntities(pair.groupValues[2].trim()))
                }
            }
        }.filter { it.isNotEmpty() }.toList()

        if (instances.isNotEmpty()) return instances

        val flat = parseFlatParams(xml)
        return if (flat.isEmpty()) emptyList() else listOf(flat)
    }

    /** First occurrence wins so duplicate keys across instances never overwrite. */
    fun parseFlatParams(xml: String): Map<String, String> {
        val merged = linkedMapOf<String, String>()
        for (pair in paraPairRegex.findAll(xml)) {
            val name = pair.groupValues[1].trim()
            if (name !in merged) {
                merged[name] = decodeXmlEntities(pair.groupValues[2].trim())
            }
        }
        return merged
    }

    fun parseActionResult(body: String, strictWriteExpiry: Boolean = false): ActionResult {
        if (strictWriteExpiry) {
            if (isExplicitSessionExpired(body)) return ActionResult.SessionExpired
        } else if (isSessionExpiredResponse(body, expectXmlParams = true)) {
            return ActionResult.SessionExpired
        }
        val flat = parseFlatParams(body)
        val errorId = flat["IF_ERRORID"]?.trim()
        val errorStr = flat["IF_ERRORSTR"]?.trim().orEmpty()
        return when {
            errorStr.contains("session", ignoreCase = true) ||
                errorStr.contains("expired", ignoreCase = true) ||
                errorStr.contains("timeout", ignoreCase = true) -> ActionResult.SessionExpired
            errorId != null && errorId != "0" ->
                ActionResult.Error(translateRouterError(errorStr.ifEmpty { "IF_ERRORID=$errorId" }))
            errorId == "0" || (errorId == null && errorStr.equals("SUCC", ignoreCase = true)) ->
                ActionResult.Success
            errorId != null || errorStr.isNotEmpty() ->
                ActionResult.Error(translateRouterError(errorStr.ifEmpty { "IF_ERRORID=$errorId" }))
            else -> ActionResult.Error("لم يرجع الراوتر تأكيدًا صريحًا لنجاح العملية.")
        }
    }

    /**
     * Checks a read (menuData GET) response for session expiry or any nonzero
     * `IF_ERRORID` / session-expired `IF_ERRORSTR`, whether encoded as
     * `<ParaName>/<ParaValue>` pairs or direct XML tags.
     *
     * This helper only turns read responses into failures/expiry signals and
     * intentionally does NOT change how write success is accepted in [parseActionResult].
     */
    fun extractReadError(body: String): ActionResult? {
        if (body.isBlank()) return null
        if (isSessionExpiredResponse(body, expectXmlParams = true)) {
            return ActionResult.SessionExpired
        }
        val flat = parseFlatParams(body)
        val errorId = flat["IF_ERRORID"]?.trim()?.takeIf { it.isNotEmpty() }
            ?: directErrorIdRegex.find(body)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }
                ?.let(::decodeXmlEntities)
        val errorStr = flat["IF_ERRORSTR"]?.trim()?.takeIf { it.isNotEmpty() }
            ?: directErrorStrRegex.find(body)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }
                ?.let(::decodeXmlEntities)
                .orEmpty()
        return when {
            errorStr.contains("session", ignoreCase = true) ||
                errorStr.contains("expired", ignoreCase = true) ||
                errorStr.contains("timeout", ignoreCase = true) -> ActionResult.SessionExpired
            errorId != null && errorId != "0" ->
                ActionResult.Error(translateRouterError(errorStr.ifEmpty { "IF_ERRORID=$errorId" }))
            else -> null
        }
    }

    /** Explicit session-expiry markers only (safe for write POSTs to avoid blind retries). */
    private fun isExplicitSessionExpired(body: String): Boolean {
        if (body.isBlank()) return false
        if (body.contains("Frm_Password")) return true
        val trimmed = body.trimStart()
        return trimmed.startsWith("{") && body.contains("\"sess_token\"")
    }

    /**
     * A menuData/menuView response that is really the login page (or a
     * pre-login JSON blob) means the session is gone. Legitimate empty
     * sections carry IF_ERRORID/IF_ERRORSTR and are not expiry.
     */
    fun isSessionExpiredResponse(body: String, expectXmlParams: Boolean = true): Boolean {
        if (body.isBlank()) return false
        if (isExplicitSessionExpired(body)) return true
        if (!expectXmlParams) return false
        val hasXmlParams = body.contains("<ParaName>") || body.contains("<paraName>", ignoreCase = true)
        val hasErrorBlock = body.contains("IF_ERRORID") || body.contains("ajax_response_xml_root")
        return !hasXmlParams && !hasErrorBlock
    }

    fun translateRouterError(raw: String): String {
        val clean = raw.trim()
        return when {
            clean.equals("SUCC", ignoreCase = true) -> "تمت العملية بنجاح."
            clean.contains("InvalidParam", ignoreCase = true) ||
                clean.contains("ParamErr", ignoreCase = true) -> "قيمة غير مقبولة من الراوتر."
            clean.contains("AuthFail", ignoreCase = true) ||
                clean.contains("NoPermission", ignoreCase = true) ||
                clean.contains("Permission", ignoreCase = true) -> "غير مصرح بهذا التعديل — أعد تسجيل الدخول."
            clean.contains("Session", ignoreCase = true) ||
                clean.contains("Timeout", ignoreCase = true) -> "انتهت جلسة الراوتر. حاول مرة أخرى."
            clean.contains("Busy", ignoreCase = true) ||
                clean.contains("Locked", ignoreCase = true) -> "الراوتر مشغول حاليًا. انتظر لحظة وحاول مجددًا."
            clean.contains("FormatError", ignoreCase = true) -> "تنسيق البيانات غير صحيح للراوتر."
            clean.contains("OutOfRange", ignoreCase = true) -> "القيمة خارج النطاق المسموح به في الراوتر."
            clean.contains("Duplicate", ignoreCase = true) ||
                clean.contains("Exist", ignoreCase = true) -> "هذا الإدخال موجود مسبقًا في الراوتر."
            clean.contains("NotSupport", ignoreCase = true) -> "هذه الميزة غير مدعومة في إصدار الفيرموير الحالي."
            clean.contains("Full", ignoreCase = true) ||
                clean.contains("Max", ignoreCase = true) -> "تم الوصول للحد الأقصى المسموح به في الراوتر."
            clean.contains("FAIL", ignoreCase = true) -> "رفض الراوتر تنفيذ العملية."
            else -> "رفض الراوتر التعديل ($clean)."
        }
    }

    /**
     * Firmware/model gate from hiddenData msgShow_beforeLogin fields.
     * Uses token-boundary matching so suffix extensions (e.g. `VDFT9`,
     * `V2.1.10`, `V2.1.1.2`) are rejected. Switch to exact equality after
     * trim once the owner confirms the literal router-reported strings.
     * Missing or different values mean "unsupported" — never guessed.
     */
    fun isSupportedDevice(info: Map<String, String>): Boolean {
        val software = info["SoftwareVer"]?.trim().orEmpty()
        val hardware = info["HardwareVer"]?.trim().orEmpty()
        return softwareMarkerRegex.containsMatchIn(software) &&
            hardwareMarkerRegex.containsMatchIn(hardware)
    }

    fun parseStatus(info: Map<String, String>, gatewayIp: String, dslStatusRaw: String?): RouterStatus {
        val firmware = info["SoftwareVer"]?.trim()?.takeIf { it.isNotEmpty() } ?: "--"
        val uptimeSeconds = info["SysUpTime"]?.toLongOrNull()
            ?: info["dwV4AddrUpTime"]?.toLongOrNull()
        val uptime = uptimeSeconds?.let(::formatUptime) ?: "--"
        val serial = info["SerialNumber"]?.trim()?.takeIf { it.isNotEmpty() }?.let(::maskSerial) ?: "--"
        val rawWanIp = info["IPAddress"]?.trim()?.takeIf { it.isNotEmpty() } ?: "--"
        // PR #1 port: an all-zero WAN address means "no address", not a real IP.
        val wanIp = if (rawWanIp == "0.0.0.0") "--" else rawWanIp
        val wanIpMasked = if (wanIp == "--") "--" else maskIp(wanIp)
        val connectionState = dslStatusRaw?.trim()?.takeIf { it.isNotEmpty() }
            ?: "غير متاح من الراوتر"
        return RouterStatus(
            model = "--",
            firmware = firmware,
            connectionState = connectionState,
            uptime = uptime,
            serialNumber = serial,
            wanIpMasked = wanIpMasked,
            wanIp = wanIp,
        )
    }

    /**
     * DSL line data from dsl_interface_status_lua.lua.
     * Units (documented assumptions, owner-verified against the web UI in
     * beta testing): *_current_rate / *_max_rate are kbit/s; noise margin,
     * attenuation and power are integer tenths handled by scaleTenthDb.
     * modulationRaw comes from wan_dsluser_config XdslMode (raw string).
     */
    fun parseDslInfo(xml: String, modulationRaw: String? = null): DslInfo {
        val params = parseFlatParams(xml)
        val notes = mutableListOf<String>()

        fun parseKbps(name: String, label: String): Pair<Double, Boolean> {
            val raw = params[name]?.trim()
            if (raw.isNullOrEmpty()) return 0.0 to false
            val value = raw.toDoubleOrNull()
            if (value == null || !value.isFinite() || value < 0.0) {
                notes += "$label (قيمة خام غير متوقعة: $raw)"
                return 0.0 to false
            }
            return round1(value / 1000.0) to true
        }

        fun parseDb(name: String, label: String): Triple<Double, Boolean, Boolean> {
            val raw = params[name]?.trim()
            if (raw.isNullOrEmpty()) return Triple(0.0, false, false)
            val value = raw.toDoubleOrNull()
            if (value == null || !value.isFinite() || value < 0.0) {
                notes += "$label (قيمة خام غير متوقعة: $raw)"
                return Triple(0.0, false, false)
            }
            val (scaled, ambiguous) = scaleTenthDbWithFlag(raw, value)
            if (ambiguous) {
                notes += "$label: عُرضت القيمة الخام ($raw) لأنها خارج نطاق القسمة المفترض (≥ 25)"
            }
            return Triple(round1(scaled), true, ambiguous)
        }

        val (downMbps, hasDown) = parseKbps("Downstream_current_rate", "التنزيل")
        val (upMbps, hasUp) = parseKbps("Upstream_current_rate", "الرفع")
        val (maxDownMbps, hasMaxDown) = parseKbps("Downstream_max_rate", "أقصى تنزيل")
        val (maxUpMbps, hasMaxUp) = parseKbps("Upstream_max_rate", "أقصى رفع")
        val (downAtt, hasDownAtt, downAttRaw) = parseDb("Downstream_attenuation", "توهين التنزيل")
        val (upAtt, hasUpAtt, upAttRaw) = parseDb("Upstream_attenuation", "توهين الرفع")
        val (downNoise, hasDownNoise, downNoiseRaw) = parseDb("Downstream_noise_margin", "SNR التنزيل")
        val (upNoise, hasUpNoise, upNoiseRaw) = parseDb("Upstream_noise_margin", "SNR الرفع")
        val crcRaw = params["DownCrc_errors"]?.trim()?.toIntOrNull()
        val hasCrc = crcRaw != null && crcRaw >= 0
        val moduleType = params["Module_type"]?.trim()?.takeIf { it.isNotEmpty() }
        val profile = params["CurrentProfile"]?.trim()?.takeIf { it.isNotEmpty() }
        val modulation = when {
            moduleType != null && profile != null -> "$moduleType ($profile)"
            moduleType != null -> moduleType
            else -> modulationRaw?.trim()?.takeIf { it.isNotEmpty() } ?: "--"
        }

        return DslInfo(
            lineStatus = params["Status"]?.trim()?.takeIf { it.isNotEmpty() } ?: "--",
            downstreamMbps = downMbps,
            upstreamMbps = upMbps,
            attenuationDb = downAtt,
            noiseMarginDb = downNoise,
            maxDownstreamMbps = maxDownMbps,
            maxUpstreamMbps = maxUpMbps,
            modulation = modulation,
            upstreamAttenuationDb = upAtt,
            upstreamNoiseMarginDb = upNoise,
            crcErrors = (crcRaw ?: 0).coerceAtLeast(0),
            hasDownstreamRate = hasDown,
            hasUpstreamRate = hasUp,
            hasMaxDownstreamRate = hasMaxDown,
            hasMaxUpstreamRate = hasMaxUp,
            hasAttenuation = hasDownAtt,
            hasUpstreamAttenuation = hasUpAtt,
            hasNoiseMargin = hasDownNoise,
            hasUpstreamNoiseMargin = hasUpNoise,
            hasCrcErrors = hasCrc,
            scalingNote = notes.takeIf { it.isNotEmpty() }?.joinToString(" • "),
            noiseMarginIsRaw = downNoiseRaw,
            upstreamNoiseMarginIsRaw = upNoiseRaw,
            attenuationIsRaw = downAttRaw,
            upstreamAttenuationIsRaw = upAttRaw,
        )
    }

    fun parseXdslMode(wanConfigXml: String): String? {
        val modes = parseXmlInstances(wanConfigXml)
            .mapNotNull { it["XdslMode"]?.trim()?.takeIf { v -> v.isNotEmpty() } }
        return modes.firstOrNull { it.equals("ptm", ignoreCase = true) }
            ?: modes.firstOrNull()
    }

    /**
     * Wi-Fi read state from wlan_status_lua.lua (APN instances) plus
     * wlan_basiconoff_lua.lua (radio on/off per band). The primary network
     * of each band is its first APN instance; guest BSSIDs are ignored.
     * Band comes strictly from the router-reported Band field ("2.4GHz" / "5GHz");
     * unknown/absent bands are never guessed as 2.4 GHz.
     * Router-absent 5 GHz simply yields nulls — never invented values.
     */
    fun parseWifiSettings(statusXml: String, basicOnOffXml: String): WifiSettings {
        val statusObjects = parseXmlObjectBlocks(statusXml)
        val allStatusInstances = parseXmlInstances(statusXml)

        val settingInstances = statusObjects["OBJ_WLANSETTING_ID"] ?: emptyList()
        val bandByRd = mutableMapOf<String, String>()
        for (inst in settingInstances) {
            val id = inst["_InstID"]?.trim().orEmpty()
            val band = inst["Band"]?.trim().orEmpty()
            if (id.isNotEmpty() && band.isNotEmpty()) {
                bandByRd[id] = band
            }
        }

        val drvInstances = statusObjects["OBJ_WLANCONFIGDRV_ID"] ?: emptyList()
        val drvByAp = mutableMapOf<String, Map<String, String>>()
        for (inst in drvInstances) {
            val id = inst["_InstID"]?.trim().orEmpty()
            if (id.isNotEmpty()) {
                drvByAp[id] = inst
            }
        }

        val apnCandidates = statusObjects["OBJ_WLANAP_ID"]
            ?: allStatusInstances.filter {
                val id = it["_InstID"].orEmpty()
                id.contains("APN", ignoreCase = true) || id.contains(".AP", ignoreCase = true)
            }

        val apns = apnCandidates.map { inst ->
            val id = inst["_InstID"]?.trim().orEmpty()
            val viewName = inst["WLANViewName"]?.trim().orEmpty()
            val resolvedBand = inst["Band"]?.trim()?.takeIf { it.isNotEmpty() }
                ?: bandByRd[viewName]
            val drv = drvByAp[id]
            val resolvedChannel = inst["ChannelInUsed"]?.trim()?.takeIf { it.isNotEmpty() }
                ?: drv?.get("ChannelInUsed")?.trim()?.takeIf { it.isNotEmpty() }
            if (resolvedBand == null && resolvedChannel == null) {
                inst
            } else {
                buildMap {
                    putAll(inst)
                    if (resolvedBand != null) put("Band", resolvedBand)
                    if (resolvedChannel != null) put("ChannelInUsed", resolvedChannel)
                }
            }
        }

        fun is5g(inst: Map<String, String>): Boolean =
            inst["Band"]?.contains("5", ignoreCase = true) == true
        fun is24g(inst: Map<String, String>): Boolean =
            inst["Band"]?.contains("2.4", ignoreCase = true) == true

        val primary24 = apns.firstOrNull { is24g(it) }
        val primary5 = apns.firstOrNull { is5g(it) }

        val radios = parseXmlInstances(basicOnOffXml)
            .filter { it["RadioStatus"] != null }
        fun radioOn(band5g: Boolean): Boolean? {
            val inst = radios.firstOrNull { inst ->
                val band = inst["Band"] ?: return@firstOrNull false
                if (band5g) band.contains("5", ignoreCase = true)
                else band.contains("2.4", ignoreCase = true)
            } ?: return null
            return inst["RadioStatus"]?.trim() == "1"
        }

        fun enabledOf(primary: Map<String, String>?, band5g: Boolean): Boolean {
            val radio = radioOn(band5g)
            val apnEnable = primary?.get("Enable")?.trim()?.takeIf { it.isNotEmpty() }?.let { it == "1" }
            return when {
                radio == false || apnEnable == false -> false
                radio == true && apnEnable == true -> true
                else -> radio ?: apnEnable ?: false
            }
        }

        fun channelOf(primary: Map<String, String>?): String =
            primary?.get("ChannelInUsed")?.trim()?.takeIf { it.isNotEmpty() } ?: "--"

        fun securityOf(primary: Map<String, String>?): String? {
            val auth = primary?.get("WPAAuthMode")?.trim()?.takeIf { it.isNotEmpty() }
            val enc = primary?.get("WPAEncryptType")?.trim()?.takeIf { it.isNotEmpty() }
            return when {
                auth != null && enc != null -> "$auth / $enc"
                auth != null -> auth
                else -> enc
            }
        }

        val bands = mutableListOf<String>()
        if (primary24 != null) bands += "2.4 GHz"
        if (primary5 != null) bands += "5 GHz"

        return WifiSettings(
            ssid = primary24?.get("ESSID")?.trim()?.takeIf { it.isNotEmpty() } ?: "--",
            band = bands.joinToString(" + ").ifEmpty { "--" },
            enabled = enabledOf(primary24, band5g = false),
            channel = channelOf(primary24),
            security = securityOf(primary24),
            ssid5g = primary5?.get("ESSID")?.trim()?.takeIf { it.isNotEmpty() },
            enabled5g = if (primary5 != null) enabledOf(primary5, band5g = true) else false,
            channel5g = if (primary5 != null) channelOf(primary5) else null,
            security5g = securityOf(primary5),
            viewName24g = primary24?.get("WLANViewName")?.trim()?.takeIf { it.isNotEmpty() },
            viewName5g = primary5?.get("WLANViewName")?.trim()?.takeIf { it.isNotEmpty() },
        )
    }

    /**
     * Parses XML instances grouped by enclosing `OBJ_*` block name.
     */
    fun parseXmlObjectBlocks(xml: String): Map<String, List<Map<String, String>>> {
        if (xml.isBlank()) return emptyMap()
        val out = linkedMapOf<String, MutableList<Map<String, String>>>()
        for (m in xmlObjectBlockRegex.findAll(xml)) {
            val objName = m.groupValues[1].uppercase(Locale.US)
            val body = m.groupValues[2]
            val parsed = parseXmlInstances(body)
            if (parsed.isNotEmpty()) {
                out.getOrPut(objName) { mutableListOf() }.addAll(parsed)
            }
        }
        return out
    }

    /**
     * Connected devices from:
     * - `dhcp4s_dhcphostinfo_m.lua` (`OBJ_DHCPHOSTINFO_ID.*`)
     * - `accessdev_ssiddev_lua.lua` / `accessdev_landevs_lua.lua` / `accessdev_homepage_lua.lua` /
     *   `wlan_homepage_lua.lua` (`OBJ_ACCESSDEV_ID`)
     * - `OBJ_WLAN_AD_ID`
     *
     * Presence in the table is treated as connected (documented assumption).
     * Blocked state is NOT derivable from the capture, so isBlocked stays false.
     */
    fun parseDevices(hostinfoXml: String): List<ConnectedDevice> {
        val objects = parseXmlObjectBlocks(hostinfoXml)
        val candidates: List<Map<String, String>> = buildList {
            objects["OBJ_DHCPHOSTINFO_ID"]?.let(::addAll)
            objects["OBJ_ACCESSDEV_ID"]?.let(::addAll)
            objects["OBJ_WLAN_AD_ID"]?.let(::addAll)
            if (isEmpty()) {
                addAll(parseXmlInstances(hostinfoXml))
            }
        }

        val seen = mutableSetOf<String>()
        val out = mutableListOf<ConnectedDevice>()
        for (inst in candidates) {
            val macRaw = firstNonBlank(
                inst["OBJ_DHCPHOSTINFO_ID.MACAddr"],
                inst["MACAddress"],
                inst["MACAddr"],
            )
            if (macRaw.isEmpty() || !NetworkValidators.isValidMac(macRaw)) continue
            val mac = NetworkValidators.normalizeMac(macRaw)
            if (!seen.add(mac)) continue
            val ip = firstNonBlank(
                inst["OBJ_DHCPHOSTINFO_ID.IPAddr"],
                inst["IPAddress"],
                inst["IPAddr"],
            )
            val name = firstNonBlank(
                inst["OBJ_DHCPHOSTINFO_ID.HostName"],
                inst["HostName"],
                inst["AliasName"],
                inst["Alias"],
            ).ifEmpty { "جهاز" }
            val connType = firstNonBlank(
                inst["OBJ_DHCPHOSTINFO_ID.PhyPortName"],
                inst["PhyPortName"],
                inst["PortName"],
                inst["InterfaceName"],
                inst["SSID"],
            ).ifEmpty { "--" }
            out += ConnectedDevice(
                name = name,
                macMasked = maskMac(mac),
                ipMasked = if (ip.isEmpty()) "--" else maskIp(ip),
                connectionType = connType,
                macAddress = mac,
                ipAddress = ip,
                isBlocked = false,
                isOnline = true,
            )
        }
        return out
    }

    private fun firstNonBlank(vararg values: String?): String =
        values.firstOrNull { !it.isNullOrBlank() }?.trim().orEmpty()

    data class DnsInfo(
        val primary: String,
        val secondary: String,
        val source: String?,
        val serverEnabled: Boolean?,
        val instId: String?,
    )

    fun parseDnsInfo(dhcpBasicCfgXml: String): DnsInfo {
        val flat = parseFlatParams(dhcpBasicCfgXml)
        return DnsInfo(
            primary = flat["DNSServer1"]?.trim()?.takeIf { it.isNotEmpty() } ?: "--",
            secondary = flat["DNSServer2"]?.trim()?.takeIf { it.isNotEmpty() } ?: "--",
            source = flat["DnsServerSource"]?.trim()?.takeIf { it.isNotEmpty() },
            serverEnabled = flat["ServerEnable"]?.trim()?.let { it == "1" },
            instId = flat["_InstID"]?.trim()?.takeIf { it.isNotEmpty() },
        )
    }

    /**
     * Firewall summary from `firewall_homepage_lua.lua` (`OBJ_FWLEVEL_ID`: `Level`, `AntiAttack`).
     * Returns null when neither field is reported.
     */
    fun parseFirewallInfo(xml: String): FirewallInfo? {
        val objects = parseXmlObjectBlocks(xml)
        val inst = objects["OBJ_FWLEVEL_ID"]?.firstOrNull()
            ?: parseFlatParams(xml).takeIf { it.isNotEmpty() }
            ?: return null
        val level = inst["Level"]?.trim()?.takeIf { it.isNotEmpty() }
        val antiAttackRaw = inst["AntiAttack"]?.trim()?.takeIf { it.isNotEmpty() }
        val antiAttack = when (antiAttackRaw) {
            "1" -> true
            "0" -> false
            else -> null
        }
        if (level == null && antiAttack == null) return null
        return FirewallInfo(
            level = level ?: RouterSnapshot.ABSENT_VALUE,
            antiAttackEnabled = antiAttack,
        )
    }

    /**
     * Wi-Fi MAC-filter policies per SSID from `wlan_macfilteraclpolicy_lua.lua` (`OBJ_WLANACL_ID`).
     */
    fun parseWifiAclPolicies(xml: String): List<WifiAclPolicy> {
        val objects = parseXmlObjectBlocks(xml)
        val instances = objects["OBJ_WLANACL_ID"] ?: parseMacFilterSlots(xml)
        return instances.mapNotNull { inst ->
            val instId = inst["_InstID"]?.trim().orEmpty()
            val policy = inst["ACLPolicy"]?.trim().orEmpty()
            if (instId.isEmpty() && policy.isEmpty()) return@mapNotNull null
            val alias = inst["Alias"]?.trim()?.takeIf { it.isNotEmpty() }
                ?: instId.substringAfterLast('.').ifEmpty { RouterSnapshot.ABSENT_VALUE }
            WifiAclPolicy(
                instId = instId,
                alias = alias,
                policy = policy.ifEmpty { RouterSnapshot.ABSENT_VALUE },
            )
        }
    }

    /**
     * Wi-Fi MAC-filter rules from `wlanadvanced_aclrule_lua.lua` (`OBJ_ACL_MACCFG_ID`).
     * Skips entries without a valid MAC address; numeric XML entities in `Name`
     * are already decoded by the single-pass decoder.
     */
    fun parseWifiAclRules(xml: String): List<WifiAclRule> {
        val objects = parseXmlObjectBlocks(xml)
        val instances = objects["OBJ_ACL_MACCFG_ID"] ?: parseXmlInstances(xml)
        return instances.mapNotNull { inst ->
            val macRaw = inst["MACAddress"]?.trim().orEmpty()
            if (macRaw.isEmpty() || !NetworkValidators.isValidMac(macRaw)) return@mapNotNull null
            val mac = NetworkValidators.normalizeMac(macRaw)
            val instId = inst["_InstID"]?.trim().orEmpty()
            val name = inst["Name"]?.trim()?.takeIf { it.isNotEmpty() } ?: "قاعدة MAC"
            val iface = inst["Interface"]?.trim()?.takeIf { it.isNotEmpty() } ?: RouterSnapshot.ABSENT_VALUE
            WifiAclRule(
                instId = instId.ifEmpty { mac },
                name = name,
                macAddress = mac,
                iface = iface,
                macMasked = maskMac(mac),
            )
        }
    }

    /** MAC-filter policy slots from wlan_macfilteraclpolicy_lua.lua read. */
    fun parseMacFilterSlots(xml: String): List<Map<String, String>> =
        parseXmlInstances(xml).filter { it.containsKey("ACLPolicy") || it.containsKey("_InstID") }

    /**
     * Prepared MAC-filter policy POST body in the exact captured shape:
     * IF_ACTION, _InstNum, _InstID_n/ACLPolicy_n pairs, _InstID,
     * Btn_cancel_MACFilterACLPolicy, Btn_apply_MACFilterACLPolicy
     * (_sessionTOKEN is appended by the session layer, as in the capture).
     * Slot-to-MAC mapping inside Alias is NOT proven by the capture, so
     * the beta never sends this; it exists for fake-server logic tests.
     */
    fun buildMacFilterPolicyBody(slots: List<Map<String, String>>, modeValue: String): LinkedHashMap<String, String> {
        val body = linkedMapOf<String, String>()
        body["IF_ACTION"] = "Apply"
        body["_InstNum"] = slots.size.toString()
        slots.forEachIndexed { index, slot ->
            body["_InstID_$index"] = slot["_InstID"].orEmpty()
            body["ACLPolicy_$index"] = modeValue
        }
        body["_InstID"] = ""
        body["Btn_cancel_MACFilterACLPolicy"] = ""
        body["Btn_apply_MACFilterACLPolicy"] = ""
        return body
    }

    fun formatUptime(totalSeconds: Long): String {
        if (totalSeconds <= 0) return "--"
        val days = totalSeconds / 86400
        val hours = (totalSeconds % 86400) / 3600
        val minutes = (totalSeconds % 3600) / 60
        return buildString {
            if (days > 0) append("${days}d ")
            if (hours > 0 || days > 0) append("${hours}h ")
            append("${minutes}m")
        }.trim()
    }

    fun maskMac(mac: String): String {
        val parts = mac.split(":")
        return if (parts.size == 6) {
            "${parts[0]}:${parts[1]}:••:••:••:${parts[5]}"
        } else {
            mac
        }
    }

    /** PR #1 port: only mask syntactically valid IPv4 addresses. */
    fun maskIp(ip: String): String {
        if (!NetworkValidators.isValidIpv4(ip)) return ip
        val parts = ip.split(".")
        return "${parts[0]}.•••.•••.${parts[3]}"
    }

    fun maskSsid(ssid: String): String {
        val trimmed = ssid.trim()
        if (trimmed.isEmpty() || trimmed == RouterSnapshot.ABSENT_VALUE) return trimmed
        if (trimmed.length <= 2) return "••"
        return "${trimmed.take(2)}••••${trimmed.takeLast(1)}"
    }

    private fun maskSerial(serial: String): String {
        if (serial.length <= 6) return "••••••"
        return "${serial.take(3)}••••••${serial.takeLast(3)}"
    }

    private fun scaleTenthDbWithFlag(trimmed: String, value: Double): Pair<Double, Boolean> {
        if (value == 0.0) return 0.0 to false
        // ZTE reports integer tenths of dB (e.g. 55 -> 5.5 dB, 145 -> 14.5 dB).
        // Integer values in 1..24 are ambiguous (e.g. 12 could be 1.2 dB or 12 dB),
        // so keep raw and flag ambiguous rather than silently mis-scaling.
        if (!trimmed.contains('.')) {
            return if (value >= 25.0) (value / 10.0) to false else value to true
        }
        return value to false
    }

    private fun round1(value: Double): Double =
        kotlin.math.round(value * 10.0) / 10.0

    /**
     * Escapes special characters per the Wi-Fi QR code specification
     * (`WIFI:T:WPA;S:...;P:...;;`).
     */
    fun escapeWifiQrField(value: String): String =
        wifiQrSpecialRegex.replace(value) { "\\${it.groupValues[1]}" }

    /**
     * Single-pass XML entity decoder preventing double-unescaping
     * (e.g. `&amp;lt;` stays `&lt;`).
     */
    private fun decodeXmlEntities(value: String): String {
        if (!value.contains('&')) return value
        return xmlEntityRegex.replace(value) { match ->
            when (val token = match.groupValues[1]) {
                "amp" -> "&"
                "lt" -> "<"
                "gt" -> ">"
                "quot" -> "\""
                "apos" -> "'"
                else -> {
                    val codePoint = if (token.startsWith("#x", ignoreCase = true)) {
                        token.substring(2).toIntOrNull(16)
                    } else {
                        token.substring(1).toIntOrNull(10)
                    }
                    if (codePoint != null && Character.isValidCodePoint(codePoint) && codePoint > 0) {
                        String(Character.toChars(codePoint))
                    } else {
                        match.value
                    }
                }
            }
        }
    }
}
