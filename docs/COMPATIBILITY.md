# فحص التوافق — ZTE ZXHN H188A (Vodafone Egypt)

هذا الجدول يمثل الحقيقة الوحيدة الملزمة للواجهة. كل صف يجب أن يكون له
دليل من الالتقاط الحقيقي (HAR منقّح من راوتر المالك على الفيرموير
المستهدف) أو أن يُعلَّم `UNKNOWN` / `UNPROVEN`. التطبيق لا يعرض ولا ينفذ
أي تحكم بلا دليل endpoint مثبت وإعادة قراءة تأكيدية.

- الجهاز المستهدف الوحيد: Vodafone ZTE ZXHN H188A
- الفيرموير المدعوم: `H188A V2.1.1P9N3_VDF` مع `HardwareVer` يحتوي `V2.1.1`
- أي جهاز آخر أو فيرموير مختلف/غائب: «غير مدعوم» ويُرفض قبل تسجيل الدخول
  (لا يُرسل هاش كلمة السر لراوتر غير مدعوم) وقبل أي كتابة.

## سلسلة الجلسة المقبوطة (الدليل)

واجهة الراوتر تعمل على HTTPS (`https://192.168.1.1`، شهادة ذاتية التوقيع،
منفذ `443`). تسلسل الدخول المقبوط فعليًا:

1. `GET /?_type=hiddenData&_tag=msgShow_beforeLogin` → فحص `SoftwareVer`
   و`HardwareVer` **قبل** إرسال أي بيانات دخول.
2. `GET /?_type=loginData&_tag=login_entry` → JSON فيه `sess_token`
   (يُزرع في حقل `_sessionTOKEN` المخفي بصفحة الدخول).
3. `GET /` (جلب المفتاح العام RSA وقت التشغيل فقط — لا مفتاح مقبوط في
   الكود) + `GET /?_type=loginData&_tag=login_token` → XML فيه قيمة
   `login_token` داخل `ajax_response_xml_root`.
4. `POST /?_type=loginData&_tag=login_entry` ببارامترات
   `Password`, `Username`, `_sessionTOKEN`, `action=login` (بلا هيدر
   `Check`) → JSON فيه `sess_token` و`login_need_refresh` و`loginErrType`.
   قيمة `Password` المرسلة هي هاش `sha256(password + login_token)`
   (ترتيب العملية مُستنتج؛ يُتحقق منه في اختبار البيتا على الجهاز).
   دور `login_need_refresh` غير مثبت (`UNKNOWN`).
5. الخروج: الكود ينفذ `POST loginData/logout_entry` ببارامترات
   `IF_LogOff=1` و`_sessionTOKEN` مباشرةً؛ مقارنة سلوك الراوتر مع وجود
   أو غياب `GET login_entry` قبل الخروج مصنفة `UNKNOWN` وتُتحقق على الجهاز.

القراءات المُصادق عليها:

- `GET /?_type=menuView&_tag=<view>` أولًا (الصفحة تحتوي
  `_sessionTmpToken` مشفرًا كتسلسل `\xNN` لكل صفحة؛ إن رجعت صفحة الدخول
  يُعاد الدخول مرة واحدة)، ثم
- `GET /?_type=menuData&_tag=<data>` وردودها XML بأزواج
  `ParaName`/`ParaValue` مجمعة داخل عناصر `Instance` (لا توجد أسماء
  `*_t.lua` في الالتقاط). الجسم الفارغ يُعامل كخطأ صريح وليس كبيانات فارغة.

الكتابة (من كود JS المقبوط + بوستات مقبوطة):

- نموذج البوست العام: إلحاق `&_sessionTOKEN=<token مرمّز>` بنهاية الجسم،
  وحساب `Check = Base64(RSA-PKCS1v1.5-encrypt(sha256hex(body)))` بمفتاح
  عام يُجلب وقت التشغيل من صفحة الدخول نفسها.
- `resendOnExpired` افتراضيًا `false` لمنع إعادة إرسال الكتابات/إعادة
  التشغيل عند ردود غير متوقعة.
- بوستات مقبوطة فعليًا: `hiddenData/skipWizard_data`،
  `loginData/login_changepwd`، `loginData/logout_entry`، و
  `menuData/wlan_macfilteraclpolicy_lua.lua` (مرتان).
- لا يوجد أي بوست DNS أو بوست واي فاي أو إعادة تشغيل في الالتقاط.

## مصفوفة الميزات

| الميزة | Endpoint(s) في الكود | مستوى الدليل | سلوك بوابة الفيرموير | ما يؤكده اختبار المالك على الراوتر الحقيقي |
|---|---|---|---|---|
| بوابة فيرموير/هاردوير | `hiddenData/msgShow_beforeLogin` (`SoftwareVer`, `HardwareVer`) | **PROVEN in capture** | تُفحص قبل الدخول؛ الغياب/الاختلاف = «غير مدعوم» ويمنع إرسال كلمة السر والكتابات | مطابقة النص المعروض لصفحة الراوتر والتأكد من رفض راوتر مختلف دون إرسال دخول |
| تسجيل الدخول / الخروج | `GET loginData/login_entry`، `GET /`، `GET loginData/login_token`، `POST loginData/login_entry`، `POST loginData/logout_entry` | **PARTIAL** | مسبوقة ببوابة الفيرموير | ترتيب `sha256(password + login_token)`، معنى `login_need_refresh=true`، سلوك القفل/الخطأ دون إعادة، وقبول `POST logout_entry` مباشرةً |
| حالة الجهاز / النظرة العامة | `hiddenData/msgShow_beforeLogin` (`SerialNumber`, `SysUpTime`/`dwV4AddrUpTime`) | **PROVEN in capture** | قراءة بعد اجتياز البوابة (لا يُفترض اسم موديل إن لم يرجعه الراوتر: يُعرض `--`) | مطابقة `uptime` والسيريال المموّه والتأكد إن كان الراوتر يرجع حقل موديل أصلًا |
| بيانات WAN | `msgShow_beforeLogin` (`IPAddress`) + `wan_dsluser_config_lua.lua` (`XdslMode`) | **PROVEN in capture** | قراءة بعد اجتياز البوابة؛ `0.0.0.0` يُعرض `--` | تأكيد تمويه WAN IP عند تفعيل الإخفاء ومطابقة `XdslMode` |
| حالة DSL | `menuView dslWanStatus` → `dsl_interface_status_lua.lua` (`Module_type`, `CurrentProfile`) | **PROVEN in capture** | قراءة فقط بالقيم الخام؛ يُفضَّل `Module_type`/`CurrentProfile` على `wan_dsluser_config` (`atm` لأول مثيل TR-069) | مطابقة السرعات وSNR والتوهين وCRC حرفيًا (خاصة أي قيمة صحيحة `< 25`) |
| الواي فاي 2.4/5GHz (قراءة) | `menuView wlanBasic` → `wlan_status_lua.lua` + `wlan_basiconoff_lua.lua` | **PROVEN in capture** | قراءة فقط؛ الـBand غير المعروف لا يُخمَّن كـ2.4GHz؛ غياب 5GHz يظهر بتحذير | التأكد أن أول `APN` لكل نطاق هو الأساسي (لا ضيوف) ومطابقة القنوات وحالة الراديو |
| تعديل الواي فاي (SSID/كلمة سر/تفعيل) | غير منفّذ (حقول معطّلة في البيتا) | **UNPROVEN** | تفشل محليًا قبل أي شبكة في البيتا (`WIFI_WRITE_UNPROVEN_MESSAGE`) | **UNKNOWN:** التقاط POST حقيقي لحفظ 2.4GHz و5GHz + اختبار تطبيق/إعادة قراءة/استرجاع (كلمة السر مستقبلًا «أُرسلت ولم يتم التحقق») |
| قائمة الأجهزة (LAN/DHCP) | `menuView lanMgrIpv4` → `dhcp4s_dhcphostinfo_m.lua` (`OBJ_DHCPHOSTINFO_ID.*`) + fallback `wlan_homepage_lua.lua&InstNum=5` | **PROVEN in capture** | قراءة فقط مع تنبيه أن جدول DHCP لا يضمن الاتصال اللحظي (`PhyPortName` قد يكون `SSID1`/`SSID6`) | مقارنة العدد والأسماء و`PhyPortName` واكتشاف إن كانت عقود DHCP القديمة تبقى ظاهرة |
| جدار الحماية (قراءة) | `menuView homePage` → `firewall_homepage_lua.lua` (`OBJ_FWLEVEL_ID`: `Level`, `AntiAttack`) | **PROVEN in capture** | قراءة اختيارية بعد الأقسام الأساسية (لا تثير تنبيه فشل على الفيرموير القديم) | مطابقة مستوى الحماية وحالة AntiAttack لصفحة الراوتر |
| سياسات وقواعد فلترة MAC (قراءة) | `menuView wlanAdvanced` → `wlan_macfilteraclpolicy_lua.lua` (`OBJ_WLANACL_ID`) + `wlanadvanced_aclrule_lua.lua` (`OBJ_ACL_MACCFG_ID`) | **PROVEN in capture** | قراءة اختيارية فقط مع تمويه MAC وتصنيع OUI؛ الكتابة تظل معطّلة | مطابقة سياسة كل SSID وأسماء قواعد MAC |
| حظر MAC (كتابة) | `wlan_macfilteraclpolicy_lua.lua` (بناء الجسم فقط للاختبار) | **PARTIAL** | يفشل محليًا مغلقًا؛ لا يُحظر هاتف المالك أبدًا بالتخمين | **UNKNOWN:** تأكيد ربط خانات `ACLPolicy_0..7` ومعنى القيم المسموحة (لا يُختبر على هاتف المالك) |
| قراءة DNS (LAN) | `menuView lanMgrIpv4` → `dhcp4s_dhcpbasiccfg_lua.lua` (`OBJ_Br0AndDhcpsHosCfg_ID`, `OBJ_BRGRP2ndIP_ID`) | **PROVEN in capture** | قراءة فقط؛ `--` عند الغياب؛ `DnsServerSource`: `0` = يدوي (ISP DNS Off)، `1` = ISP DNS On | مطابقة `DNSServer1/2` و`ServerEnable` وتأكيد `DnsServerSource` |
| كتابة DNS / NextDNS (LAN) | محضّرة فقط (الدوال `applyDnsAndGetPrevious` / `restoreDns` غير مستدعاة حاليًا ومحفوظة فقط لاختبارات الـfake server المستقبلية) مع rollback تلقائي | **UNPROVEN** | معطّلة في البيتا (`writesEnabledFlag = false`)؛ تفشل محليًا قبل أي اتصال | **UNKNOWN:** التقاط POST حفظ DNS حقيقي بكل الحقول، اختبار تطبيق ← إعادة قراءة ← استرجاع وإفراغ `DNSServer2`؛ تحذيرات IPv6/Private DNS/VPN إلزامية، ولا مفتاح API |
| إعادة تشغيل الراوتر | غير منفّذة (معطّلة في البيتا) | **UNPROVEN** | تفشل محليًا مغلقة (`REBOOT_UNPROVEN_MESSAGE`) | **UNKNOWN:** التقاط طلب إعادة التشغيل الحقيقي وإثبات عدم إعادة إرساله أبدًا |
| إعادة تعيين تثبيت الشهادة | محليًا (`SecureCredentialsStore` مقترن بـ`gatewayIp`) | **PROVEN** (محليًا) | مستقل عن الفيرموير | اختبار مسح التثبيت ثم إعادة الاتصال وتثبيت شهادة جديدة بنجاح |
| بوابة ما بعد الدخول (Wizard / ChangePwd) | `GET /` (فحص النماذج و`id` العناصر) + `hiddenData/skipWizard_data` أو تخطي/إلغاء فقط | **PARTIAL** | لا يُرسل أي كلمة مرور جديدة أبدًا؛ إن لم يوجد إلغاء يُطلب من المستخدم إكمالها في المتصفح | التحقق على الراوتر الحقيقي من مسار التخطي لكل فيرموير |
| اكتشاف المسارات البديلة و404 | `menuView` المستخلَص من `GET /` + اكتشاف وسوم `.lua` بديلة (`statusMgr`, `localNetStatus`, `wlanConfig`, إلخ) | **PARTIAL** | صفحة 404 تُعلَّم كـ`UNSUPPORTED` دون إعادة دخول ودون تعطيل باقي الأقسام | التحقق من أي مسارات بديلة تظهر في تقرير التشخيص |
| أدوات الشبكة المحلية (محليًا) | `LanScanner` (اكتشاف `/24` وفحص منافذ RFC 1918)، `MacVendorLookup` (OUI محلي + كشف MAC العشوائي)، `NetworkDiagnostics` (Ping مستمر مع Jitter/Loss) | **PROVEN** (محليًا) | مقيدة بعناوين الشبكة المحلية الخاصة فقط (باستثناء فحص TCP الاختياري على منفذ 443 لخوادم DNS) | لا يتطلب صلاحيات أو كتابات على الراوتر |
| تقرير التشخيص (`نسخ التشخيص`) | `ZteRouterSession.formatDiagnosticsReport()` | **PROVEN** (محليًا) | أسماء هيكلية فقط (بلا كلمات سر أو توكنات أو كوكيز أو MAC أو SSID أو IP) | مشاركة التقرير بأمان عند الإبلاغ عن مشاكل التوافق |
| قوة البث/القناة/إخفاء SSID/حد أجهزة/تحديد سرعة/إعادة اتصال WAN/تقدير الاستهلاك/وضع Demo | محذوفة | **DELIBERATELY UNSUPPORTED** | غير موجودة في الواجهة أو الكود | لا شيء (تبقى محذوفة ما لم يُثبت دليل جديد) |

## افتراضات موثقة (محمية بحواجز في الكود)

- معدلات DSL مقبوطة كـkbps (تُقسم على `1000` لعرض Mbps؛ القيم السالبة/غير الرقمية تُعرض بتنبيه خام بدل قسمة خاطئة).
- قيم Noise/Attenuation بعشرات الـdB: الأعداد الصحيحة `>= 25` تُقسم على `10`، أما الأعداد الصحيحة في `1..24` فتُعرض **خام مع تنبيه** لعدم الجزم بالوحدة.
- النطاق اللاسلكي يُقرأ صراحةً من `Band` (`2.4` أو `5`)؛ الـAPN ذو النطاق الغائب/المجهول لا يُخمَّن كـ2.4GHz.
- حضور الجهاز في جدول DHCP يُعرض كمتصل مع تنبيه صريح بالواجهة أن عقد DHCP قد يبقى بعد فصل الجهاز.
- ترتيب `sha256(password + login_token)` مُستنتج من هيكل JS صفحة الدخول.
- معنى `DnsServerSource` مثبت من كود JS في `lanMgrIpv4` (`g_DnsServerSource_DNSCtrlDisp`): `1` = ISP DNS مفعّل (يخفي حقول DNS اليدوية ويضيف `PostIgnore`)، `0` = يدوي (ISP DNS معطّل). مسار الكتابة المحضّر غير المفعّل يحتفظ بالقيمة الحالية إن وُجدت ويستخدم `"0"` كـfallback.

## غير مدعوم عمدًا

- أي راوتر/فيرموير غير المستهدف (`غير مدعوم` قبل تسجيل الدخول).
- أي كتابة على الراوتر في نسخة `0.9.1` (قراءة فقط).
- فلاش/فتح قفل/حسابات مخفية/TR-069/أي استغلال (خارج نطاق التطبيق تمامًا).
- إرسال كلمة سر الواي فاي كتحقق كامل: أي كتابة مستقبلية تُبلَّغ «أُرسلت ولم يتم التحقق» لأن الراوتر لا يعيد كلمة السر.
