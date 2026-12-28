# Router H188A — ZTE ZXHN H188A (فودافون مصر)

تطبيق Android محلي لإدارة **Vodafone ZTE ZXHN H188A** فقط، على الفيرموير
`H188A V2.1.1P9N3_VDF` مع `HardwareVer` يحتوي `V2.1.1`.

> **حالة هذا الإصدار (`0.8.0-beta1` / versionCode 10): قراءة فقط.**
> البيتا تقرأ حالة الراوتر الحقيقية عبر جلسة HTTPS، ولا تعدّل أي إعداد.
> أي تحكم لم يثبت طلبه من واجهة الراوتر يظهر معطّلًا برسالة عربية صريحة،
> ولا توجد بيانات تجريبية. المصفوفة الكاملة للأدلة والافتراضات في
> [docs/COMPATIBILITY.md](docs/COMPATIBILITY.md) وهي المرجع الملزم للواجهة.

## ما يعمل في البيتا

- تسجيل دخول HTTPS على تسلسل الراوتر المقبوط (`login_entry` ثم
  `login_token` ثم بوست الدخول)، مع محاولة واحدة فقط: كلمة سر خاطئة أو قفل
  مؤقت لا يُعاد إرسالهما أبدًا.
- بوابة توافق: إن غاب `SoftwareVer`/`HardwareVer` أو اختلفا عن المستهدف
  يظهر «غير مدعوم» ولا يحدث أي اتصال كتابة.
- قراءة حالة الجهاز والاتصال، وحالة DSL بالقيم الخام (بلا درجة صحة
  مخترعة)، وإعدادات الواي فاي 2.4/5GHz كما يقرأها الراوتر، وقائمة أجهزة
  DHCP، وقيم DNS الحالية للـLAN (`Primary`/`Secondary DNS`).
- طلبات متسلسلة عبر جلسة واحدة، وفتح الـview قبل كل قراءة بيانات، وإعادة
  دخول واحدة فقط عند انتهاء جلسة صريح ثم إعادة قراءة واحدة.

## ما هو معطّل عمدًا في البيتا

- **تعديل الواي فاي** (SSID/كلمة سر/تفعيل): لا بوست حفظ مقبوط في الالتقاط،
  فالتطبيق يفشل بصدق قبل أي كتابة. مستقبلًا أي كتابة لكلمة سر الواي فاي
  ستُبلَّغ «أُرسلت ولم يتم التحقق» لأن الراوتر لا يعيد كلمة السر.
- **كتابة DNS وNextDNS**: منطق الحفظ/الاسترجاع/إعادة القراءة محضّر ومختبَر
  على فيك سيرفر، لكنه معطّل في البيتا لأن بوست الحفظ لم يُثبت بعد. يمكنك
  تغيير DNS من صفحة الراوتر نفسها (قسم DHCP Server) وستظهر القيم الجديدة
  في قراءة التطبيق.
- **حظر الأجهزة (MAC filter)**: ربط خانات السياسة بالعناوين غير مثبت بما
  يكفي للأمان، فهو معطّل — ولا يُحظر هاتف المستخدم الحالي أبدًا بتخمين.
- **إعادة تشغيل الراوتر من التطبيق**: طلبها غير مثبت في الالتقاط، فهي
  معطّلة في البيتا ولا يعاد إرسالها أبدًا.

## الأمان والخصوصية

- HTTPS فقط: `cleartextTrafficPermitted=false` في كل التطبيق، بلا أي مسار
  HTTP. الاتصال محكوم بتثبيت شهادة عند أول استعمال (TOFU) لهوست الراوتر
  المُهيأ فقط، بلا trust-all، وبلا إعادة توجيه خارج الراوتر.
- المفتاح العام RSA يُجلب وقت التشغيل من صفحة الراوتر نفسها؛ لا يوجد أي
  مفتاح مقبوط في الكود.
- كلمة سر الراوتر تُقرأ كسولًا داخل عملية الدخول على خيط IO، ولا تُسجَّل
  ولا تُطبع في أي سجل، وكوكيز الجلسة والتوكنات تبقى في الذاكرة فقط.
- لا تُضع بيانات دخول حقيقية في الكود أو الاختبارات أو Git، ولا ترفع أي
  ملف HAR من الراوتر إلى هذا الريبو أبدًا. الاختبارات تستخدم قيمًا وهمية
  synthetic فقط تعكس هيكل البروتوكول.
- التوقيع للنشر يأتي من أسرار GitHub Actions فقط عبر env؛ لا يوجد أي
  keystore في الريبو.

## غير مدعوم عمدًا

- أي راوتر أو فيرموير غير المستهدف أعلاه.
- التعديلات في البيتا (قراءة فقط).
- إعادة اتصال WAN، وتحديد سرعة الواي فاي، وإخفاء SSID، وحد أقصى للأجهزة،
  وتقدير استهلاك اليوم، ووضع Demo/المعاينة: حُذفت لأنها كانت بلا دليل من
  الالتقاط.
- الفلاش أو فتح القفل أو الحسابات المخفية أو TR-069 أو أي استغلال: خارج
  نطاق التطبيق تمامًا؛ العمل بجلسة إدارة الويب العادية من حساب المالك فقط.

## البناء والاختبار

المتطلبات: JDK 17 وAndroid SDK Platform 35.

```bash
chmod +x gradlew
./gradlew :app:testDebugUnitTest
./gradlew lintDebug assembleDebug
```

`assembleRelease` بدون أسرار التوقيع في البيئة يفشل صراحةً عند التغليف
(`storeFile` مفقود) بدل إنتاج APK غير موقّع؛ النشر الموثق يتم في CI عند
توفر الأسرار الأربعة.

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

اختبارات الوحدة تشمل بارسر على قيم وهمية وفيك سيرفر كامل للراوتر يغطي
الدخول الواحد عند الطلبات المتزامنة، ورفض كلمة السر والقفل بلا إعادة،
وإعادة الدخول الواحدة عند انتهاء الجلسة، وبوابة الفيرموير، ومسار DNS
المحضّر مع فك هيدر `Check`، وحالات الكتابة المتجاهلة.

## English summary

Router H188A is a local-LAN Android client for the Vodafone Egypt
ZTE ZXHN H188A on firmware `H188A V2.1.1P9N3_VDF`. Version
`0.8.0-beta1` is read-only: it logs in over HTTPS with first-use
certificate pinning for the configured router host, enforces a
firmware gate, and reads status/DSL/Wi-Fi/devices/DNS using only the
protocol proven by the owner's browser capture (see
docs/COMPATIBILITY.md). Wi-Fi edits, DNS/NextDNS writes, MAC blocking,
and reboot stay honestly disabled in the beta until their save
requests are proven and re-read verified on the real router. There is
no demo mode and no invented data; release signing comes only from CI
secrets.

## الرخصة

MIT — انظر [LICENSE](LICENSE).
