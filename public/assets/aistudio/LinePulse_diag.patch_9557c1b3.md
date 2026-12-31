```kotlin
diff --git a/app/src/main/java/com/ahmedsameh/routerh188a/data/ZteRouterSession.kt b/app/src/main/java/com/ahmedsameh/routerh188a/data/ZteRouterSession.kt
index 7e9e72e..9183054 100644
--- a/app/src/main/java/com/ahmedsameh/routerh188a/data/ZteRouterSession.kt
+++ b/app/src/main/java/com/ahmedsameh/routerh188a/data/ZteRouterSession.kt
@@ -202,6 +202,9 @@ class ZteRouterSession(
         throw failure
     }
 
+    /** Field names (never values) of the last login response, for diagnose(). */
+    @Volatile private var lastLoginShape = "-"
+
     private fun loginLocked() {
         val password = passwordProvider()
         if (password.isBlank()) {
@@ -237,6 +240,9 @@ class ZteRouterSession(
         val body = httpPost("/?_type=loginData&_tag=login_entry", params, checkHeader = null)
         val resp = parseLoginJsonOrThrow(body, "تعذر قراءة رد تسجيل الدخول من الراوتر.")
 
+        lastLoginShape = resp.keys.sorted().joinToString("+") { key ->
+            if (key == "login_need_refresh") "$key:${resp[key].orEmpty().take(5)}" else key
+        }
         val lockingTime = resp["lockingTime"]?.toIntOrNull() ?: 0
         if (lockingTime > 0) {
             loggedIn = false
@@ -306,35 +312,43 @@ class ZteRouterSession(
     suspend fun fetchSection(viewTag: String, dataTag: String): String = withContext(Dispatchers.IO) {
         ensureLoggedIn()
         val generationAtStart = loginGeneration
+        // The menuView page only primes router-side context. Session state is
+        // judged from the data response, which is what actually matters.
         val viewPage = fetchViewPage(viewTag)
-        if (ZteH188aParser.isSessionExpiredResponse(viewPage, expectXmlParams = false)) {
-            reloginOnceIfGenerationUnchanged(generationAtStart)
-            val retryViewPage = fetchViewPage(viewTag)
-            if (ZteH188aParser.isSessionExpiredResponse(retryViewPage, expectXmlParams = false)) {
-                throw IOException("انتهت جلسة الراوتر وتعذر استعادتها. أعد فتح التطبيق وحاول مجددًا.")
-            }
-            val retryBody = httpGet(menuDataPath(dataTag))
-            return@withContext validateReadBody(
-                body = retryBody,
-                allowRelogin = false,
-                generationAtStart = generationAtStart,
-                viewTag = viewTag,
-                dataTag = dataTag,
-            )
-        }
         val body = httpGet(menuDataPath(dataTag))
         validateReadBody(
             body = body,
-            allowRelogin = true,
+            viewPage = viewPage,
             generationAtStart = generationAtStart,
             viewTag = viewTag,
             dataTag = dataTag,
         )
     }
 
+    /**
+     * Short support code for a read the router rejected twice. Contains only
+     * flags, names and the router error word: no values, tokens or addresses.
+     */
+    private fun diagnose(dataTag: String, view: String, body: String): String {
+        val routerError = Regex("""<IF_ERRORSTR>\s*([A-Za-z_]{1,40})\s*</IF_ERRORSTR>""")
+            .find(body)?.groupValues?.get(1) ?: "none"
+        fun page(text: String): String = when {
+            text.isBlank() -> "empty"
+            text.contains("Frm_Username") -> "login"
+            text.contains("Frm_Password") -> "pwdField"
+            text.contains("<ParaName>") -> "data"
+            text.contains("ajax_response_xml_root") -> "xml"
+            text.trimStart().startsWith("{") -> "json"
+            else -> "html"
+        }
+        return "[d2 ${dataTag.substringBefore("_lua")} data=${page(body)}/${body.length} " +
+            "err=$routerError view=${page(view)}/${view.length} " +
+            "cookies=${cookies.keys.sorted().joinToString("+")} login=$lastLoginShape]"
+    }
+
     private suspend fun validateReadBody(
         body: String,
-        allowRelogin: Boolean,
+        viewPage: String,
         generationAtStart: Long,
         viewTag: String,
         dataTag: String,
@@ -346,14 +360,8 @@ class ZteRouterSession(
             null, is ZteH188aParser.ActionResult.Success -> body
             is ZteH188aParser.ActionResult.Error -> throw IOException(readError.message)
             is ZteH188aParser.ActionResult.SessionExpired -> {
-                if (!allowRelogin) {
-                    throw IOException("انتهت جلسة الراوتر وتعذر استعادتها. أعد فتح التطبيق وحاول مجددًا.")
-                }
                 reloginOnceIfGenerationUnchanged(generationAtStart)
                 val retryViewPage = fetchViewPage(viewTag)
-                if (ZteH188aParser.isSessionExpiredResponse(retryViewPage, expectXmlParams = false)) {
-                    throw IOException("انتهت جلسة الراوتر وتعذر استعادتها. أعد فتح التطبيق وحاول مجددًا.")
-                }
                 val retryBody = httpGet(menuDataPath(dataTag))
                 if (retryBody.isBlank()) {
                     throw IOException("أعاد الراوتر استجابة فارغة غير متوقعة.")
@@ -362,7 +370,10 @@ class ZteRouterSession(
                     null, is ZteH188aParser.ActionResult.Success -> retryBody
                     is ZteH188aParser.ActionResult.Error -> throw IOException(retryError.message)
                     is ZteH188aParser.ActionResult.SessionExpired ->
-                        throw IOException("انتهت جلسة الراوتر وتعذر استعادتها. أعد فتح التطبيق وحاول مجددًا.")
+                        throw IOException(
+                            "انتهت جلسة الراوتر وتعذر استعادتها. " +
+                                diagnose(dataTag, retryViewPage, retryBody),
+                        )
                 }
             }
         }
diff --git a/app/src/test/java/com/ahmedsameh/routerh188a/FakeRouterServerTest.kt b/app/src/test/java/com/ahmedsameh/routerh188a/FakeRouterServerTest.kt
index 108da7b..b7666b9 100644
--- a/app/src/test/java/com/ahmedsameh/routerh188a/FakeRouterServerTest.kt
+++ b/app/src/test/java/com/ahmedsameh/routerh188a/FakeRouterServerTest.kt
@@ -259,6 +259,8 @@ class FakeRouterServerTest {
         extraHeaders: Map<String, String> = emptyMap(),
     ): FakeResponse = FakeResponse(body, contentType, extraHeaders)
 
+    @Volatile private var viewPagesMentionPasswordField = false
+
     private fun handle(req: FakeRequest): FakeResponse {
         totalRequests.incrementAndGet()
         return try {
@@ -328,6 +330,14 @@ class FakeRouterServerTest {
                     respond(body)
                 }
                 type == "menuView" -> {
+                    if (viewPagesMentionPasswordField) {
+                        viewsOpened.add(tag)
+                        requestSequence.add("menuView:$tag")
+                        return respond(
+                            "<html><input id=\"Frm_Password\"></html>",
+                            "text/html; charset=utf-8",
+                        )
+                    }
                     if (tag == expireFirstViewTag && !expiredViewOnce) {
                         expiredViewOnce = true
                         requestSequence.add("menuView:$tag:EXPIRED")
@@ -515,11 +525,12 @@ class FakeRouterServerTest {
     }
 
     @Test
-    fun expiredMenuView_reloginAndRetryOnce() = runBlocking {
+    fun expiredLookingMenuView_withValidData_needsNoRelogin() = runBlocking {
         expireFirstViewTag = "dslWanStatus"
         val snap = client().snapshot()
         assertEquals("FakeHome", snap.wifi.ssid)
-        assertEquals(2, loginPosts.get())
+        // The data response is authoritative: valid data means the session is alive.
+        assertEquals(1, loginPosts.get())
     }
 
     @Test
@@ -871,6 +882,28 @@ class FakeRouterServerTest {
         assertEquals(2, loginPosts.get())
     }
 
+    @Test
+    fun viewPageContainingPasswordField_doesNotHideValidData() = runBlocking {
+        viewPagesMentionPasswordField = true
+        val snapshot = client().snapshot()
+        assertTrue(snapshot.sectionErrors.toString(), snapshot.sectionErrors.isEmpty())
+        assertEquals(1, loginPosts.get())
+    }
+
+    @Test
+    fun rejectedReads_reportDiagnosticWithoutSecrets() = runBlocking {
+        val timeoutBody = "<ajax_response_xml_root>" +
+            "<IF_ERRORSTR>SessionTimeout</IF_ERRORSTR></ajax_response_xml_root>"
+        customMenuDataResponses = listOf(
+            "dsl_interface_status_lua.lua", "wlan_status_lua.lua",
+            "dhcp4s_dhcphostinfo_m.lua", "dhcp4s_dhcpbasiccfg_lua.lua",
+        ).associateWith { timeoutBody }
+        val message = runCatching { client().snapshot() }.exceptionOrNull()?.message.orEmpty()
+        assertTrue(message, message.contains("[d2 dsl_interface_status"))
+        assertTrue(message, message.contains("err=SessionTimeout"))
+        assertTrue(message, !message.contains(correctPassword) && !message.contains(preLoginToken))
+    }
+
     @Test
     fun c04_snapshotTimeoutAfterFirstSection_preservesLoadedAndReportsArabicTimeout() = runBlocking {
         menuDataDelaysMs = mapOf("wan_dsluser_config_lua.lua" to 250L)
```
