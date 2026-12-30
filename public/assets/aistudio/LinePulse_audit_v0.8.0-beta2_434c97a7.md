# تقرير تدقيق LinePulse — v0.8.0-beta2

HEAD المدقَّق: `77d588c963b8f76bab71c3bb787ac78b17a1e9b7` — الـtag `v0.8.0-beta2` بيشاور على `4ae2408`. الريبو ما اتعدلش.

ترتيب التدقيق: inventory ← correctness ← compatibility ← security ← tests/CI ← docs/UX.

## 0) الملخص التنفيذي

- **الكويس:** firmware gate قبل الدخول في كل مسارات `ZteH188aClient`، ومفيش bypass لقيته. الكتابة مقفولة قبل أي network call. HTTPS + TOFU من غير redirect برا الراوتر. gitleaks على 29 commit: no leaks.
- **الاختبارات:** 53/53 عدّوا (31 + 22) على JVM مع Android stubs، مش عن طريق Gradle. CI على HEAD ناجح في GitHub Actions.
- **أخطر حاجة 1:** كلمة سر غلط أو lockout بتتبعت تاني كل 60 ثانية، ولو الجلسة وقعت وسط القراءة ممكن تتبعت 6 مرات في snapshot واحد.
- **أخطر حاجة 2:** تخطي مهلة 90 ثانية بيسيب الشاشة "بتحمّل" على طول.
- **أخطر حاجة 3:** ردود خطأ الراوتر في القراءة بتتعرض كبيانات فاضية، والأقسام الفاشلة بتظهر كأنها قيم حقيقية.
- **أخطر حاجة 4:** GitHub "Latest" لسه `v0.7.0`، وده بيستخدم HTTP وendpoints كتابة مخمّنة.
- **قبل أي كتابة:** DNS rollback ما بيشتغلش لو الـPOST أو إعادة القراءة رمت exception.

## 1) Inventory

- **Module:** `:app` بس. `applicationId`/`namespace` = `com.ahmedsameh.routerh188a`. **متغيرهمش**: تغيير `applicationId` بيكسر التحديث فوق النسخ المتثبتة.
- **Navigation:** `OnboardingScreen` لحد ما الإعداد يخلص، وبعدها 4 tabs (`OVERVIEW`, `WIFI`, `DEVICES_DNS`, `SETTINGS`). `NavigationRail` من 600dp وإلا `NavigationBar` (`DashboardScreen.kt:184-345`).
- **Dialogs:** rename, block, manual MAC block, reboot, apply DNS (`RouterDialogs.kt`).
- **ViewModel actions:** refresh, completeOnboarding, saveWifi, applyDns, setDeviceBlockedByMac, saveDeviceAlias, rebootRouter, logoutRouter, saveConnectionSettings, testConnectionDraft, setThemeMode, setSecurityOptions, clearSavedPassword, clearCertificatePin, runPingDiagnostics, toggleSensitiveInfo.

| البيانات | بتظهر فين |
|---|---|
| firmware, serial المموّه, model (`--` دايمًا) | Overview؛ firmware كمان في Settings |
| uptime, connectionState, WAN IP | Overview (hero card) |
| DSL rates/SNR/attenuation/CRC/XdslMode | Overview |
| SSID | Overview (بيتموّه) و Wi-Fi tab (**من غير تمويه**) |
| channel | Wi-Fi tab |
| security, viewName | بيتقرأوا، ومش لاقي ليهم عرض في الملفات المقروءة |
| devices (name, IP, MAC, port) | Devices tab؛ العدد في Overview |
| DNS 1/2 | Overview و Devices/DNS tab |

- **Dead code:** `applyDnsAndGetPrevious`, `restoreDns` (مفيش أي caller)، `invalidateSession`, `isLoggedIn`, `parseMacFilterSlots`. `buildMacFilterPolicyBody` للاختبارات بس.
- **Defaults:** gateway `192.168.1.1` و username `vodafone` (`RouterModels.kt:175-176`) قيم ابتدائية معلنة. `DnsServerSource ?: "1"` و `ServerEnable` الافتراضي `"1"` في مسار الكتابة المقفول (`ZteH188aClient.kt:220-223`) **تخمين**. مفيش تخمين لـSSID أو TX أو max clients أو model.
- **Branches (توصية فقط):**
  - `archive/web-dashboard`: مفيهوش أي commit مش موجود في `main` (ancestor). ينفع يتمسح.
  - `freebuff/f4015ef8…`: فيه 3 commits خاصة بيه، منها `MockRouterClient`. اعمله archive tag وبعدها امسحه.

## 2) Findings — CONFIRMED DEFECTS

"مثبت P#" يعني اتعاد إنتاجه باختبار مؤقت على fake server محلي ببيانات synthetic. الباقي مثبت من قراءة الكود.

| ID | Sev | Area | الدليل | الخطر | الإصلاح | اختبار الإثبات |
|---|---|---|---|---|---|---|
| C-01 | High | security / release | `Latest` = `v0.7.0`؛ في الـtag: `ZteH188aClient.kt:35` بيبني `http://`، وفيه POSTs على `*_t.lua` (منها reboot و MAC) | المستخدم بينزل نسخة أقدم وأخطر | قرار المالك: تعليم v0.7.0 كـpre-release أو تحذير أو إخفاؤها | صفحة Releases |
| C-02 | High | correctness / security | `ZteRouterSession.kt:112-166`, `RouterViewModel.kt:110-127`. مثبت P1: 3 refresh = 3 محاولات | قفل حساب الراوتر | latch لفشل auth/lockout؛ مفيش محاولة جديدة غير بفعل صريح من المستخدم، واحترام `lockingTime` | 3 snapshots بكلمة غلط = POST واحد |
| C-03 | High | correctness | `ZteRouterSession.kt:204-231`, `ZteH188aClient.kt:55-63`. مثبت P2: **6** login POSTs في snapshot واحد | lockout | فشل auth يوقف باقي الأقسام، و re-login واحد لكل snapshot | expiry + lockout = POSTين بالكتير |
| C-04 | High | correctness | `ZteH188aClient.kt:50,58-59`, `RouterViewModel.kt:119,201-202`. مثبت P6: بيطلع `TimeoutCancellationException` | `isLoading` يفضل true، والتحديث التلقائي وزراير refresh/retry يقفوا (استنتاج من الكود)، والبيانات الجزئية تضيع | امسك `TimeoutCancellationException` قبل `CancellationException` أو استخدم `withTimeoutOrNull` مع حفظ الأقسام | مهلة صغيرة injectable ← `isLoading=false` |
| C-05 | High | correctness | `ZteRouterSession.kt:223-235`, `ZteH188aParser.kt:196-203`. مثبت P3: رد `SessionTimeout` ← `devices=0` و `errors=[]` | نجاح كاذب | أي `IF_ERRORID != 0` في القراءة = section error أو expiry | fixture برد خطأ |
| C-06 | High | docs-UX | `ZteH188aClient.kt:101-123`؛ `WifiTab.kt:121-134`؛ `DevicesDnsTab.kt:239-272`؛ `OverviewTab.kt:211,369-374` | Wi-Fi "معطّل" وأجهزة "0" وهي أصلًا فشلت، والبانر بيقول الباقي حقيقي | حالة unknown/error لكل قسم في كل tab | UI state test لكل قسم فاشل |
| C-07 | Medium | correctness | `RouterViewModel.kt:117-123,324-339` | الـlogout اليدوي بيترجع لوحده خلال 60 ثانية | flag يوقف auto-refresh لحد ما المستخدم يضغط تحديث | ViewModel test |
| C-08 | Medium | security | `ZteH188aClient.kt:141-149`, `RouterViewModel.kt:392-400`. مثبت P12: مفيش logout | session مفتوحة على الراوتر | logout في `finally` للـdraft client | عدّ `logout_entry` |
| C-09 | Medium (blocker للكتابة) | correctness | `ZteH188aClient.kt:225-247`. مثبت P5: الإعداد اتغير على الـfake ومفيش rollback | DNS يفضل متغير | أي خطأ بعد الإرسال ← إعادة قراءة ثم rollback أو تحذير "الحالة غير معروفة" | apply + رد غير متوقع |
| C-10 | Medium | security | `SettingsTab.kt:421-426`, `DashboardScreen.kt:469` | قفل البصمة بيتقفل من غير بصمة | auth قبل التعطيل | instrumented test |
| C-11 | Medium | security | `RouterComponents.kt:443,465`؛ حقول كلمة السر في `SettingsTab.kt:210-234` و `WifiTab.kt:195,332` بتستخدم `KeyboardType.Text` | الكيبورد ممكن يتعلم كلمة السر | `KeyboardType.Password` و autocorrect off | UI test على `ImeOptions` |
| C-12 | Medium | security | `ZteRouterSession.kt:532-540`. مثبت P11a: الـpin اتحفظ لجهاز unsupported | جهاز غلط على نفس IP يتثبت، والراوتر الحقيقي يترفض بعدها | pin مؤقت في الذاكرة، ويتحفظ بعد نجاح الـgate بس | HTTPS fake ← gate fail ← مفيش pin |
| C-13 | Medium | security | `RouterViewModel.kt:389-399` | "اختبار" بيبعت hash كلمة السر المحفوظة لأي private IP ملوش pin (القفل off افتراضيًا) | لو الـhost مختلف: اطلب كلمة السر تتكتب تاني | ViewModel test |
| C-14 | Medium | docs-UX | `DevicesDnsTab.kt:321-327,593-597` | preset cards بتتضغط في read-only وبتغير الحقول المقفولة، فتبان كأنها اتطبقت | `enabled = writesEnabled` | UI test |
| C-15 | Medium | correctness | `ZteH188aParser.kt:520-529`. مثبت P9: raw `20` ← `20.0 dB` | لو الوحدة أعشار dB، خط ضعيف (2.0) يبان ممتاز | اعرض `20 (raw)` من غير `dB` لحد التأكيد | parser test |
| C-16 | Medium | docs-UX | `README.md:33`, `OnboardingScreen.kt:132`, `NetworkDiagnostics.kt:84-86` | ادعاء "كل الطلبات داخل الشبكة" مع TCP لـ1.1.1.1 / 8.8.8.8 / 9.9.9.9 | صحّح النص واذكر إن الفحص الخارجي بيحصل بالزر | مراجعة نصوص |
| C-17 | Low | docs-UX | `README.md:43,104` و `DevicesDnsTab.kt:384` | "Ping عبر HTTPS" وهو TCP-connect على 443 | سمّيه "زمن اتصال TCP" | مراجعة |
| C-18 | Medium | tests-CI / security | `release.yml:14,99` | `softprops/action-gh-release@v2` بالـtag ومعاه `contents: write` | pin بالـSHA، وفصل publish في job، و `persist-credentials: false` | مراجعة + تشغيل |
| C-19 | Low | docs-UX | `WifiTab.kt` signature سطر 65، `DashboardScreen.kt:396-408` | زر الخصوصية مش شغال على SSID في Wi-Fi tab | مرّر `hideSensitiveInfo` | UI test |
| C-20 | Low | compatibility | `ZteH188aParser.kt:371-372`. مثبت P10 | SSID مقفول والراديو شغال بيظهر "مفعّل" | اعتبر `Enable` و `RadioStatus` مع بعض | parser test |
| C-21 | Low (blocker للكتابة) | compatibility | `ZteH188aParser.kt:234-239`. مثبت P8: `…VDFT9` + `V2.1.10` بيعدّوا | gate أوسع من المستهدف | مقارنة exact بعد trim **بعد** تأكيد النص الحرفي من المالك | parser test |
| C-22 | Low | docs-UX | `WifiTab.kt:360-366` | "5GHz مخفية للأمان" حتى لو الراوتر ما رجعهاش | نص محايد | parser/UI test |
| C-23 | Low | security | `SettingsTab.kt:500-511` | reset للـpin من غير confirmation dialog | dialog بيشرح الخطر | UI test |
| C-24 | Low | docs-UX | `docs/COMPATIBILITY.md:87`؛ KDoc في `RouterClient.kt:16` و `ZteH188aClient.kt:15` | لسه بيقولوا beta1 | تحديث | grep |
| C-25 | Low | docs-UX | `applyDnsAndGetPrevious`/`restoreDns` من غير caller و COMPATIBILITY:70 بيذكرهم؛ `OverviewTab.kt:496` "Router H188A" | dead code وبقايا branding | وضّح في الـdocs؛ متشيلش public API | grep |
| C-26 | Low | docs-UX | `SettingsTab.kt:421,447`؛ `WifiTab.kt:161,299`؛ `DevicesDnsTab.kt:594` | switches من غير label مربوط، و cards من غير `selected` semantics | `toggleable`/`semantics` | TalkBack |
| C-27 | Low | security | `.gitignore` | مفيش `*.har` ولا `*.p12` | إضافتهم | `git check-ignore` |
| C-28 | Low | tests-CI | `FakeRouterServerTest.kt` `snapshot_concurrentShareOneLogin` | الـ`queueMutex` بيسلسل الطلبات، فالاختبار مش بيختبر single-flight في `authMutex` | اختبار concurrent على `ensureLoggedIn` | login POST = 1 |
| C-29 | Low | docs-UX | وصف الريبو لسه "Android scaffold…" ومفيهوش LinePulse | branding | المالك يحدّثه | GitHub |

## 3) Findings — SUSPECTED / MISSING EVIDENCE

| ID | Sev | التصنيف | الملاحظة | يتأكد إزاي |
|---|---|---|---|---|
| S-01 | High قبل الكتابة | MISSING EVIDENCE | الـparser بيقرأ `IF_ERRORID` من `ParaName/ParaValue` بس، والـfake server معمول على نفس الافتراض. لو الراوتر بيرجعه كـ`<IF_ERRORID>` tag (شائع في ZTE؛ ده استنتاج) كل كتابة ناجحة هتتحسب فشل (P4) ومن غير rollback | المالك يبعت **شكل** رد POST من غير قيم |
| S-02 | Medium | SUSPECTED | الطلبات مش مربوطة بشبكة Wi-Fi (`NetworkDiagnostics.kt:39-44`, `ZteRouterSession.kt:373`). لما الـWAN يقع Android ممكن يحوّل لبيانات الموبايل | افصل DSL مع تشغيل mobile data وافتح التطبيق |
| S-03 | High قبل الكتابة | MISSING EVIDENCE | جسم DNS POST المحضّر فيه حقول قليلة؛ الباقي ممكن يتمسح. و `ServerEnable` غالبًا بتاع DHCP server (استنتاج) | capture لحفظ حقيقي |
| S-04 | Low | SUSPECTED | logout الـclient القديم async ممكن يكتب pin قديم فوق الجديد بعد تغيير gateway (slot واحد) | اختبار race |
| S-05 | Low | SUSPECTED | رسالة pin mismatch بتيجي `SSLHandshakeException` بـprefix تقني (P11b على JVM) | تجربتها على Android |
| S-06 | Low | SUSPECTED | `Expires` بصيغة `01-Jan-1970` مش بتتفهم (`ZteRouterSession.kt:431-434`) | unit test + شكل header الراوتر |
| S-07 | Low | MISSING EVIDENCE | أول `APN` لكل band = الأساسي (افتراض) | مقارنة بصفحة الراوتر مع guest مفعّل |
| S-08 | Low | MISSING EVIDENCE | معدلات DSL = kbps، وأعشار dB | مقارنة حرفية |

## 4) Correctness — نقط اتراجعت وطلعت سليمة

- `ON_STOP` بيعمل logout، ومع `isChangingConfigurations` بيوقف الـtimer بس (`MainActivity.kt:49`, `RouterViewModel.kt:95-107`).
- الكتابة `resendOnExpired=false` افتراضيًا. مفيش blind resend.
- Login order: `Password, Username, _sessionTOKEN, action` ومن غير `Check`.
- `login_need_refresh` مش بيتقرأ خالص.
- Timeouts: connect 5s و read 10s؛ الرد max 2 MB؛ redirects للـGET بس وعلى نفس host/scheme/port.
- public key: بيتجاب وقت التشغيل؛ لو فشل، الـPOST بيترفض قبل الإرسال.
- WAN `0.0.0.0` ← `--`. XML entities بتتفك مرة واحدة.

## 5) Compatibility matrix

`PROVEN*` = التوثيق بيقول إنه proven. الـHAR مش متاح، فما قدرتش أتحقق منه بنفسي.

الـgate في `ZteH188aClient` بس؛ `ZteRouterSession` نفسه مش بيفرضه، ومفيش مسار production بيعدّي من غيره.

| Feature | Endpoint(s) في الكود | Evidence | Gate (client / session) | المالك بس يأكد |
|---|---|---|---|---|
| Firmware gate | `hiddenData/msgShow_beforeLogin` | PROVEN* | قبل login في snapshot/test/DNS / لا | النص الحرفي لـ`SoftwareVer` و `HardwareVer` |
| Login | `loginData/login_entry`, `/`, `login_token` | PARTIAL | بعد gate / لا | ترتيب الـhash، lockout، `login_need_refresh` |
| Logout | `loginData/logout_entry` | PARTIAL | مفيش / لا | هل الجلسة بتقفل فعلًا |
| Status / uptime / serial | `msgShow_beforeLogin` | PROVEN* | قبل login | مطابقة |
| WAN | `IPAddress`; `wan_dsluser_config` → `wan_dsluser_config_lua.lua` | PROVEN* | بعد gate | مطابقة |
| DSL | `dslWanStatus` → `dsl_interface_status_lua.lua` | PROVEN* (الوحدات UNPROVEN) | بعد gate | الوحدات |
| Wi-Fi read | `wlanBasic` → `wlan_status_lua.lua`, `wlan_basiconoff_lua.lua` | PROVEN* | بعد gate | primary vs guest، enable |
| Devices | `localNetStatus` → `dhcp4s_dhcphostinfo_m.lua` | PROVEN* | بعد gate | leases قديمة |
| DNS read | `lanMgrIpv4` → `dhcp4s_dhcpbasiccfg_lua.lua` | PROVEN* | بعد gate | معنى `DnsServerSource` |
| DNS write | POST نفس الـdata tag: `IF_ACTION,_InstID,ServerEnable,DNSServer1,DNSServer2,DnsServerSource` | UNPROVEN | مقفول قبل أي network؛ لو اتفتح: gate / لا | capture ثم apply/re-read/rollback |
| MAC block | مفيش POST؛ body builder لـ`ACLPolicy` | PARTIAL (mapping UNPROVEN) | fail-closed محلي | slot ↔ MAC؛ **ممنوع تجربة على موبايلك** |
| Wi-Fi save | مفيش endpoint | UNPROVEN | validation ثم رفض محلي | capture |
| Reboot | مفيش endpoint | UNPROVEN | رفض دايم | capture |
| NextDNS preset / API key | مفيش | DELIBERATELY UNSUPPORTED | — | — |

## 6) Security audit

- **TOFU:** host-bound؛ legacy pin للـdefault gateway بس (`SecureCredentialsStore.kt:250-256`). مشاكله C-12 و C-23 و S-04.
- **Hostname verifier:** بيقارن host الـURL بـ`baseHost` بس، من غير فحص SAN. متوقع مع شهادة self-signed، بس معناه إن الحماية كلها على الـpin، وأول اتصال بيتقبل أي شهادة.
- **Check header:** RSA PKCS#1 v1.5 على SHA-256 hex بمفتاح من الراوتر. ده توافق مع البروتوكول، مش حماية إضافية فوق TLS.
- **Credentials:** AES-256-GCM في AndroidKeyStore من غير user-auth: أي كود شغال بصلاحية التطبيق يقدر يفك. لو أول encrypt فشل، المفتاح بيتمسح ويتعمل من جديد، والقديم ما بيتفكش (بيطلب إعادة إدخال). الـbyte array بيتصفر، بس الـ`String` نفسها لأ.
- **SharedPreferences:** gateway و username و aliases (مفاتيحها MAC كامل) و pin، كلها plaintext. الـbackup مستبعد.
- **Raw values:** `RouterStatus.wanIp` و `ConnectedDevice.macAddress/ipAddress` محفوظين في الذاكرة جنب المموّه. بيوصلوا للـUI عند إلغاء التمويه، وللـclipboard بـ`IS_SENSITIVE` (نسخ MAC/WAN بينسخ القيمة الكاملة حتى والتمويه شغال). مفيش `Log`/`println`. `data class toString` بيشمل القيم الخام، بس مفيش مكان بيطبعها.
- **Defaults:** biometric و `FLAG_SECURE` الاتنين off؛ التمويه on.
- **Manifest:** 3 permissions، و`MainActivity` بس exported؛ cleartext ممنوع.
- **forTest:** `internal` ومحصور على `127.0.0.1/localhost`، فمش fail-open من برا الـmodule.
- **CI secrets:** `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` (أسماء بس). الـkeystore بيتمسح بـ`if: always()`. Local release من غير secrets بيطلع unsigned.
- **Secret scan:** gitleaks 8.21.2 على `--all` (29 commits): no leaks. مفيش `.keystore/.jks/.p12/.har/.pem` في أسماء الملفات عبر التاريخ.

## 7) Tests / CI

- **اتشغّل:** `kotlinc 2.0.21` + JUnit 4.13.2: **OK (53 tests)**.
- **NOT RUN:** `./gradlew :app:testDebugUnitTest lintDebug assembleDebug` (Google Maven مش متاح من بيئتي). عدد الـ27 lint warning ما اتأكدش.
- **GitHub Actions:** CI على `77d588c` ناجح، و Release لـbeta2 ناجح.
- **Dependabot:** فيه runs فاشلة على `77d588c` لمكتبات زي netty و protobuf و commons-io. غالبًا transitive من build tools فمش بتتحدث مباشرة (استنتاج). مفيش `dependabot.yml`.
- **ناقص:** lockout وسط snapshot، رد خطأ في القراءة، overall timeout، wrong password مع auto-refresh، pin mismatch و legacy عبر TLS حقيقي، public-key fetch failure، `login_need_refresh`، DNS exception بعد POST، ViewModel/ON_STOP، `SecureCredentialsStore`، biometric/navigation، ومفيش `androidTest` خالص.

**Dependencies** (ما راجعتش أحدث الإصدارات؛ متعملش bump أعمى):

| Dependency | الحالي | المخاطرة |
|---|---|---|
| AGP / Gradle | 8.7.3 / 8.9 | Medium: يتحدثوا سوا |
| Kotlin + Compose plugin | 2.0.21 | Medium: سوا |
| Compose BOM | 2024.10.01 | Medium: راجع UI و RTL |
| core-ktx, activity, lifecycle | 1.13.1, 1.9.3, 2.8.6 | Low–Medium: ممكن تحتاج compileSdk أعلى |
| coroutines, junit | 1.9.0, 4.13.2 | Low |
| targetSdk | 35 | **High عند 37:** Android 17 بيطلب `ACCESS_LOCAL_NETWORK` runtime permission ([Android docs](https://developer.android.com/privacy-and-security/local-network-permission)) |

## 8) Docs / UX

- الـrename: مفيش أي أثر لـ`zte-h188a-router` في الملفات الـtracked. أسماء packages/classes/theme متسابة عمدًا.
- README بيقول كل أزرار الكتابة معطلة بصريًا: preset cards مش كده (C-14).
- RTL مفروض من `Theme.kt:177` والقيم التقنية LTR.
- Read-only messaging موجود في Onboarding و Wi-Fi و DNS، وفي Devices على الزرار نفسه.
- ناقص: error/offline/unsupported state واضحة داخل Wi-Fi و Devices tabs.
- 48dp: الأزرار الأساسية 48-52dp أو `IconButton`؛ مفيش قياس فعلي على جهاز.

## 9) Roadmap

### (a) قبل الـbeta الجاية

| البند | Effort / Risk | الاختبار | Rollback |
|---|---|---|---|
| C-02 + C-03: auth latch | M / Medium | POST count | revert الـcommit |
| C-04: timeout | S / Low | injected timeout | revert |
| C-05 + C-06: أخطاء الأقسام | M / Medium | error fixtures | revert |
| C-01: قناة الإصدارات | S / Low (قرار مالك) | صفحة Releases | رجّع العلامة |
| C-07, C-08, C-10, C-11, C-12, C-13 | M / Medium | لكل واحد test | commit لكل بند |
| C-14 → C-17, C-19, C-24, C-27 | S / Low | UI/grep | revert |

### (b) قبل أي كتابة خالص

| البند | Effort / Risk | الاختبار | Rollback |
|---|---|---|---|
| S-01 و S-03: capture لشكل POST والرد | M / High | fixture مطابق للحقيقي | الكتابة تفضل مقفولة |
| C-09: rollback على أي exception | M / High | P5 يتحول لاختبار أخضر | `writesEnabled=false` |
| C-21: exact gate | S / Medium | parser test | revert |
| Gate داخل session لأي POST | M / Medium | POST من غير gate = 0 requests | revert |
| MAC: slot mapping + استحالة حظر الموبايل الحالي | L / High | fake + مالك | يفضل fail-closed |

### (c) Nice-to-have

- C-18, C-22, C-23, C-25, C-26, C-28, C-29؛ instrumented tests؛ Wi-Fi network binding بعد تأكيد S-02؛ تحديث dependencies على دفعات.

## 10) أسئلة للمالك على الراوتر الحقيقي

من غير HAR خام، ولا قيم حقيقية، ولا كلمات سر. **apply/rollback هنا من صفحة الراوتر نفسها مش من التطبيق.**

**Onboarding / Settings**
1. النص الحرفي لـ`SoftwareVer` و `HardwareVer` (دول identifiers عامة)؟
2. "اختبار" بينجح؟ وبعده صفحة الويب بتقولك فيه مستخدم داخل؟
3. بعد "تسجيل الخروج" الجلسة بتقفل؟
4. الراوتر بيقفل بعد كام محاولة غلط؟ (لو التوثيق بيقول؛ **متجربش بالعافية** على beta2)

**Overview**

5. uptime و XdslMode و CRC مطابقين؟
6. SNR/attenuation: صفحة الراوتر بتعرض كام مقابل التطبيق؟ (خصوصًا لو أقل من 25)
7. الـrates بالـkbps؟
8. افصل كابل DSL والموبايل data شغال: التطبيق لسه بيوصل للراوتر؟ (S-02)

**Wi-Fi**

9. SSID والقناة لكل band مطابقين مع guest مفعّل؟
10. اقفل الـguest أو 5GHz من الويب، اقرأ في التطبيق، ورجّعه زي ما كان.

**Devices / DNS**

11. افصل جهاز: بيفضل ظاهر قد إيه؟
12. قيم `DnsServerSource` في dropdown الويب ومعنى كل واحدة؟
13. للـcapture لاحقًا: غيّر DNS من الويب، سجّل **أسماء** الحقول وشكل الرد بس، اعمل refresh، ورجّع القيم القديمة.
14. حظر MAC: جرب على جهاز تاني مش موبايلك، ومعاك اتصال كابل أو جهاز تاني للرجوع؛ سجّل ربط الخانة بالـMAC وفك الحظر.

## 11) Acceptance checklist — beta2 على الراوتر

- [ ] التثبيت فوق النسخة القديمة ناجح.
- [ ] نزّلت من tag `v0.8.0-beta2` مش "Latest".
- [ ] كلمة السر صح من أول مرة (متختبرش كلمة غلط، C-02).
- [ ] كل الأقسام محملة من غير "تحميل جزئي".
- [ ] DSL / Wi-Fi / devices / DNS مطابقين لصفحة الراوتر.
- [ ] كل أزرار الكتابة مقفولة (preset cards هتتضغط: C-14 معروف).
- [ ] مفيش أي إعداد اتغير على الراوتر.
- [ ] background ثم رجوع: بيقرأ تاني بدخول واحد.
- [ ] لو الشاشة علقت في التحميل، سجّل ده (C-04) واقفل التطبيق.
