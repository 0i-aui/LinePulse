# Router H188A — ZTE ZXHN H188A (Vodafone)

تطبيق Android مفتوح المصدر لإدارة **Vodafone ZTE ZXHN H188A**، ومختبر أساسًا مع firmware:

`H188A V2.1.1P9N3_VDF`

التطبيق يعمل محليًا داخل شبكة المنزل فقط. لا توجد خوادم وسيطة ولا تُرسل بيانات الدخول إلى أي خدمة خارجية.

> **الحالة الحالية:** الإصدار `0.7.0` مع مراجعة أمنية وتقنية شاملة. لا يعرض التطبيق أي حالة نجاح غير مؤكَّدة، ولا ينتقل تلقائيًا إلى بيانات وهمية.

## أبرز التحسينات والإصلاحات الأمنية

- **تحقق صارم من تسجيل الدخول**: لا يُعتبر تسجيل الدخول ناجحًا إلا بوجود ملف جلسة جديد (session cookie) أو علامة نجاح صريحة من الراوتر (`login_error=0` أو `IF_ERRORSTR=SUCC`). أي استجابة غير معروفة أو صفحة وسيطة تُعامل كخطأ واضح.
- **منع إرسال كلمة المرور بدون تشفير**: إذا تعذر استخراج `loginToken` من الراوتر، يُلغى تسجيل الدخول فورًا ولا تُرسل كلمة السر بصيغة نصية عبر HTTP.
- **تأكيد فعلي بعد كل تعديل**: كل تعديل في الواي فاي أو DNS أو حظر الأجهزة يُعاد قراءته من الراوتر للتأكد من تطبيقه فعلًا. في تعديلات الواي فاي المزدوجة (2.4 / 5 GHz)، يُعرض التحديث الجزئي بوضوح إذا نجح نطاق وفشل الآخر.
- **تحديث تفاضلي لإعدادات الواي فاي**: يرسل التطبيق فقط الحقول التي غيّرها المستخدم مع الحفاظ على جميع الإعدادات الحالية الأخرى (مثل نوع التشفير والحماية) دون تصفيرها، ويتجنب تعديل شبكات الضيوف (`WLAN2..4`, `WLAN6..8`).
- **تحديد دقيق لشبكة 5 GHz**: مطابقة صارمة عبر `ViewName`/`Band`؛ وإذا تعذر التحديد بيقين تُعرض شبكة 2.4 GHz فقط لتجنب تعديل شبكة ضيوف بالخطأ.
- **لا بيانات تجريبية صامتة + شاشة بدء أولى**: يفتح التطبيق لأول مرة على شاشة اختيار واضحة بين الاتصال بالراوتر الحقيقي أو تجربة وضع المعاينة (Demo)، ولا يستبدل عنوان بوابة غير مدعوم ببيانات وهمية أبدًا.
- **تحميل جزئي أسرع للوحة التحكم**: جلب الأقسام بالتوازي المحدود (`Semaphore(2)`) مع مهلة كلية (25 ثانية)، وعرض ما نجح تحميله مع توضيح الأقسام التي تعذر قراءتها.
- **إدارة الجلسة وتسجيل الخروج**: كشف أوسع لانتهاء الجلسة (بما في ذلك غياب `<ParaName>` المتوقع) مع إعادة تسجيل دخول مرة واحدة، وزر صريح لتسجيل الخروج يمسح ملفات الجلسة من الذاكرة.
- **التعامل الآمن مع إعادة التوجيه (3xx)**: تُرفض أي إعادة توجيه خارج عنوان الراوتر أو لطلبات POST؛ ويُسمح فقط بمتابعة GET داخل نفس `http://<gateway>:80` بحد أقصى مرتين.
- **إخفاء البيانات الحساسة وحماية الحافظة**: إخفاء فعلي لعناوين IP في قائمة الأجهزة، ووسم جميع النسخ الحساسة (كلمة سر/QR الواي فاي، WAN IP، MAC) بعلامة `EXTRA_IS_SENSITIVE` على Android 13+.
- **دقة عدادات الاستهلاك**: تغيير المسمى إلى «الاستهلاك منذ آخر اتصال» مع حساب الفرق اليومي التقديري محليًا من قراءات العدادات الحقيقية فقط (بدون قيم حصة وهمية).
- **فصل تحليل XML**: تحليل استجابة معلومات الجهاز وWAN بشكل منفصل لمنع تداخل المفاتيح المتكررة.
- **قفل اختياري وحماية الشاشة**: خيار طلب البصمة/رمز القفل قبل الإجراءات الحساسة (إعادة التشغيل، تعديل الواي فاي، تغيير DNS، إعادة ربط WAN، مسح كلمة السر)، وخيار `FLAG_SECURE` لمنع لقطات الشاشة.
- **تجربة استخدام أوضح**: ترجمة أخطاء الراوتر (`IF_ERRORSTR`) إلى العربية، رسائل خطأ مميزة للشبكة وكلمة السر والمهلة، إيقاف التحديث التلقائي في الخلفية (`ON_STOP`)، وحوارات تأكيد قبل الحظر وتغيير DNS.

## قيود أندرويد للعنوان المحلي (`network_security_config.xml`)

لأسباب أمنية لا نفعّل `usesCleartextTraffic="true"` على مستوى التطبيق كله. ونظرًا لأن نظام Android **لا يدعم نطاقات CIDR أو wildcards** داخل `network_security_config.xml`، فإن الاتصال عبر HTTP مسموح فقط للعناوين المحلية الخاصة المدرجة صراحةً في الملف (13 عنوانًا شائعًا مثل `192.168.1.1` و`192.168.0.1` و`10.0.0.1` وغيرها). يميّز التطبيق بوضوح بين عنوان LAN خاص غير مدرج وعنوان غير خاص/عام.

## المزايا المؤجلة (تحتاج تحققًا على فيرموير فعلي)

لم تُضف المزايا التالية حتى يتم التحقق من مسارات وحقول Lua الفعلية على راوتر H188A حقيقي (تجنبًا لإنشاء واجهات وهمية أو أوامر غير مختبرة):
- شبكة الضيوف، زر WPS، تحويل المنافذ وDMZ، حجوزات DHCP، جدولة الواي فاي والرقابة الأبوية، تحديد سرعة لكل جهاز (QoS)، فحص تحديث الفيرموير، النسخ الاحتياطي/الاستعادة، سجل أحداث الراوتر، إشعارات الأجهزة الجديدة، اختبار السرعة الداخلي، DDNS وIPv6، وإحصائيات الاستهلاك لكل جهاز.

## البناء والاختبار

المتطلبات: JDK 17+، Android SDK Platform 35، وAndroid Build Tools 35.0.0.

```bash
chmod +x gradlew
./gradlew :app:testDebugUnitTest
./gradlew assembleDebug
```

## الأمان والخصوصية

- لا تضع بيانات دخول حقيقية في الكود أو الاختبارات أو Git.
- كلمة المرور تُشفّر محليًا داخل Android Keystore (AES-256-GCM) ولا تُسجل في log.
- كوكيز جلسة الراوتر والـtokens تبقى في الذاكرة فقط وتُمسح عند تسجيل الخروج.
- لا تستخدم التطبيق على راوتر ليس لديك إذن لإدارته.

## بنية المشروع

```text
app/src/main/java/com/ahmedsameh/routerh188a/
├── MainActivity.kt
├── data/
│   ├── RouterModels.kt
│   ├── RouterClient.kt
│   ├── MockRouterClient.kt
│   ├── ZteH188aClient.kt
│   ├── ZteH188aParser.kt
│   ├── NetworkDiagnostics.kt
│   └── SecureCredentialsStore.kt
└── ui/
    ├── DashboardScreen.kt
    ├── OnboardingScreen.kt
    ├── RouterDialogs.kt
    ├── RouterViewModel.kt
    ├── Theme.kt
    ├── components/
    │   └── RouterComponents.kt
    └── tabs/
        ├── OverviewTab.kt
        ├── WifiTab.kt
        ├── DevicesDnsTab.kt
        └── SettingsTab.kt
```

## English summary

Router H188A is a local-LAN Android client for the Vodafone ZTE ZXHN H188A (`H188A V2.1.1P9N3_VDF`). This hardened update enforces positive login and action verification (no unknown-response success defaults), aborts login when no login token is present (no plaintext password fallback), performs diff-only Wi-Fi updates with mandatory post-write readback and partial-success reporting, avoids silent Mock fallback via a first-run onboarding flow, masks IPs and marks clipboard copies sensitive, fetches snapshot sections concurrently with partial error reporting and session-expiry handling, validates 3xx redirects strictly to the gateway host, separates device/WAN XML parsing, calculates daily counter deltas locally, adds optional biometric/PIN gating and `FLAG_SECURE`, stops auto-refresh in the background, and honestly documents Android's `network_security_config.xml` non-CIDR limitation. Unverified firmware features (guest network, WPS, port forwarding, QoS, etc.) remain deferred rather than simulated.

## License

MIT — see [LICENSE](LICENSE).
