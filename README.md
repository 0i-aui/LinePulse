# LinePulse — ZTE ZXHN H188A (فودافون مصر)

تطبيق Android محلي لإدارة **Vodafone ZTE ZXHN H188A** فقط، على الفيرموير
`H188A V2.1.1P9N3_VDF` مع `HardwareVer` يحتوي `V2.1.1`.

> **حالة هذا الإصدار (`0.8.0-beta1` / versionCode 10): قراءة فقط.**
> البيتا تقرأ حالة الراوتر الحقيقية عبر جلسة HTTPS، ولا تعدّل أي إعداد.
> أزرار الكتابة/التعديل/الحظر/إعادة التشغيل وحقول تعديل الواي فاي وDNS معطّلة
> بصريًا وبرمجيًا في البيتا مع رسائل عربية صريحة، ولا توجد بيانات تجريبية.
> المصفوفة الكاملة للأدلة والافتراضات في
> [docs/COMPATIBILITY.md](docs/COMPATIBILITY.md) وهي المرجع الملزم للواجهة.

## ما يعمل في البيتا

- بوابة توافق **قبل تسجيل الدخول**: يُقرأ `hiddenData/msgShow_beforeLogin`
  أولًا؛ فإن غاب `SoftwareVer`/`HardwareVer` أو اختلفا عن المستهدف يظهر
  «غير مدعوم» ولا يُرسل هاش كلمة السر إلى الراوتر ولا يحدث أي اتصال كتابة.
- تسجيل دخول HTTPS على تسلسل الراوتر المقبوط (`login_entry` ثم
  `login_token` ثم بوست الدخول)، مع محاولة واحدة فقط: كلمة سر خاطئة أو قفل
  مؤقت لا يُعاد إرسالهما أبدًا. تدوير الشاشة لا يُنهي الجلسة الحالية.
- قراءة حالة الجهاز والاتصال (دون افتراض اسم موديل غائب، مع تمويه WAN IP
  والسيريال وSSID عند تفعيل وضع الخصوصية)، وحالة DSL بالقيم الخام (مع
  عرض `--` عند الغياب وتنبيه عند القيم الملتبسة في `1..24`)، وإعدادات الواي فاي
  2.4/5GHz كما يقرأها الراوتر (دون تخمين النطاق المجهول)، وقائمة أجهزة
  DHCP (مع تنبيه صريح بأن جدول DHCP لا يضمن الاتصال اللحظي)، وقيم DNS
  الحالية للـLAN (`Primary`/`Secondary DNS`).
- طلبات متسلسلة عبر جلسة واحدة، وفتح `menuView` وفحص انتهاء الجلسة فيه قبل
  كل قراءة `menuData`، وإعادة دخول واحدة فقط عند انتهاء جلسة صريح ثم إعادة
  قراءة واحدة، وفحص الاستجابة (Ping) للراوتر عبر HTTPS منفذ `443`.

## ما هو معطّل عمدًا في البيتا

- **تعديل الواي فاي** (SSID/كلمة سر/تفعيل): الحقول وزر الحفظ معطّلة لأن
  بوست الحفظ غير مقبوط (`UNPROVEN`). مستقبلًا أي كتابة لكلمة سر الواي فاي
  ستُبلَّغ «أُرسلت ولم يتم التحقق» لأن الراوتر لا يعيد كلمة السر.
- **كتابة DNS وNextDNS**: الحقول وزر التطبيق معطّلة في البيتا لأن بوست
  الحفظ لم يُثبت بعد (`UNPROVEN`). المنطق المحضّر (للاختبار على فيك سيرفر
  فقط) يحفظ القيم السابقة، ويتحقق من إعادة القراءة (بما في ذلك إفراغ
  `DNSServer2`)، ويحاول الاستعادة التلقائية عند الفشل، دون أي مفتاح API.
  **تنبيه:** `IPv6 DNS` أو `Android Private DNS (DoT)` أو `VPN` قد تتجاوز
  DNS الخاص بالراوتر.
- **حظر الأجهزة (MAC filter)**: أزرار الحظر معطّلة لأن ربط خانات السياسة
  بعناوين MAC غير مثبت بما يكفي للأمان (`UNPROVEN`)، ولا يُحظر هاتف
  المستخدم الحالي أبدًا بالتخمين.
- **إعادة تشغيل الراوتر من التطبيق**: الأزرار معطّلة لأن طلبها غير مثبت في
  الالتقاط (`UNPROVEN`)، ولا يعاد إرسالها أبدًا.

## الأمان والخصوصية

- HTTPS فقط: `cleartextTrafficPermitted=false` في كل التطبيق، بلا أي مسار
  HTTP، ومع `android:allowBackup="false"` وقواعد `data_extraction_rules.xml`
  التي تمنع النسخ الاحتياطي والنقل بين الأجهزة على Android 12+.
- الاتصال محكوم بتثبيت شهادة عند أول استعمال (TOFU) **مقترن بعنوان البوابة
  `gatewayIp`**، بلا trust-all، وبلا إعادة توجيه خارج الراوتر. اختبار
  الاتصال بمسودة لا يكتب فوق تثبيت الشهادة المحفوظ.
- المفتاح العام RSA يُجلب وقت التشغيل من صفحة الراوتر نفسها ويُصفَّر عند
  تسجيل الخروج؛ لا يوجد أي مفتاح مقبوط في الكود.
- كلمة سر الراوتر مشفّرة عبر Android Keystore (`AES-256-GCM`) وتُقرأ كسولًا
  داخل عملية الدخول على خيط IO، ولا تُسجَّل في أي سجل.
- `postSection` يعطّل `resendOnExpired` افتراضيًا لمنع إعادة إرسال الكتابات
  عند ردود غير متوقعة.
- لا تُضع بيانات دخول حقيقية في الكود أو الاختبارات أو Git، ولا ترفع أي
  ملف HAR من الراوتر إلى هذا الريبو أبدًا. التوقيع للنشر يأتي من أسرار
  GitHub Actions فقط عبر env؛ لا يوجد أي release keystore في الريبو.

## غير مدعوم عمدًا

- أي راوتر أو فيرموير غير المستهدف أعلاه.
- التعديلات في البيتا (قراءة فقط).
- إعادة اتصال WAN، قوة البث/القناة اليدوية، تحديد سرعة الواي فاي، إخفاء
  SSID، حد أقصى للأجهزة، تقدير استهلاك اليوم، ووضع Demo/المعاينة: حُذفت
  لأنها كانت بلا دليل من الالتقاط.
- الفلاش أو فتح القفل أو الحسابات المخفية أو TR-069 أو أي استغلال: خارج
  نطاق التطبيق تمامًا.

## البناء والاختبار

المتطلبات: JDK 17 وAndroid SDK Platform 35.

```bash
chmod +x gradlew
./gradlew :app:testDebugUnitTest
./gradlew lintDebug assembleDebug
```

النشر الموقّع يتم عبر `.github/workflows/release.yml` عند توفر الأسرار
الأربعة (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`,
`KEY_PASSWORD`)، مع التحقق عبر `apksigner verify` ومطابقة
`versionName`/`versionCode` لاسم الـtag، وحذف ملف `release.keystore` المؤقت
بعد البناء.

## بنية المشروع

```text
app/src/main/java/com/ahmedsameh/routerh188a/
├── MainActivity.kt
├── data/
│   ├── RouterModels.kt
│   ├── RouterClient.kt
│   ├── ZteH188aClient.kt
│   ├── ZteRouterSession.kt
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

LinePulse is a local-LAN Android client for the Vodafone Egypt
ZTE ZXHN H188A on firmware `H188A V2.1.1P9N3_VDF`. Version
`0.8.0-beta1` (versionCode 10) is strictly read-only: it verifies the
firmware gate **before** sending credentials, logs in over HTTPS with
host-scoped first-use certificate pinning, enforces `resendOnExpired = false`
by default for writes, validates `menuView` before `menuData`, and visually
disables all unproven write controls (Wi-Fi edits, DNS/NextDNS writes, MAC
blocking, reboot) until their real save requests are proven and verified on
the owner's router (see docs/COMPATIBILITY.md).

## الرخصة

MIT — انظر [LICENSE](LICENSE).
