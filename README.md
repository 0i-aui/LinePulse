# Router H188A — ZTE ZXHN H188A (Vodafone)

تطبيق Android مفتوح المصدر لإدارة **Vodafone ZTE ZXHN H188A**، ومختبر أساسًا مع firmware:

`H188A V2.1.1P9N3_VDF`

التطبيق بديل خفيف لتطبيقات مثل Router Chef، ويعمل محليًا داخل شبكة المنزل. لا توجد خوادم وسيطة ولا تُرسل بيانات الدخول إلى أي خدمة خارجية.

> **الحالة الحالية:** الإصدار `0.7.0` تجريبي. عميل HTTP مخصص لواجهة الراوتر المحلية، لذلك قد تختلف أسماء الحقول أو بعض العمليات إذا غيّر Vodafone/ZTE firmware الواجهة.

## المزايا

- لوحة عربية Material 3 بأربعة أقسام: الرئيسية، Wi‑Fi، الأجهزة وDNS، الإعدادات.
- وضع Demo تفاعلي لا يحتاج راوترًا حقيقيًا.
- اتصال فعلي بالراوتر من خلال LAN عبر HTTP المحلي.
- عرض حالة الراوتر، الـfirmware، uptime، WAN IP، ومعلومات DSL/VDSL.
- تشخيص مبسط لجودة الخط باستخدام SNR والتوهين وأخطاء CRC.
- إدارة شبكتي 2.4 GHz و5 GHz: SSID، كلمة المرور، التفعيل، القناة، إخفاء الشبكة، قوة الإشارة، حد الأجهزة، وتحديد السرعة.
- عرض الأجهزة المتصلة، البحث والتصفية، تسمية الأجهزة محليًا، وحظر/فك حظر MAC.
- تغيير DNS باستخدام presets أو عناوين IPv4 مخصصة.
- فحص زمن الاستجابة للراوتر وDNS، وإعادة ربط WAN أو إعادة تشغيل الراوتر.
- حفظ كلمة مرور الراوتر محليًا فقط باستخدام Android Keystore وAES-256-GCM.
- إخفاء البيانات الحساسة افتراضيًا عند مشاركة لقطات الشاشة.
- دعم Android 8.0 (API 26) فأحدث، مع استهداف Android SDK 35.

## الإصدار 0.7.0

- توحيد التحقق من SSID: من 1 إلى 32 بايت UTF‑8.
- توحيد التحقق من كلمات مرور Wi‑Fi: من 8 إلى 63 حرفًا، في Demo والاتصال الفعلي.
- عدم اعتبار استجابة تعديل فارغة من الراوتر نجاحًا.
- جعل parser أكثر تحملًا لاختلاف حالة أحرف وسوم XML وفك numeric XML entities.
- رفع `versionCode` إلى 9 و`versionName` إلى `0.7.0`.
- إزالة توقيع debug من build type `release`؛ الـrelease الناتج من CI unsigned ما لم يُضف توقيع خاص بالمشروع.
- إضافة اختبارات regression لهذه الحالات.

## التشغيل والاتصال

1. ثبّت APK الـdebug من صفحة [Releases](https://github.com/0i-aui/zte-h188a-router/releases) أو ابنِه محليًا.
2. افتح التطبيق واترك Demo Mode مفعّلًا لتجربة الواجهة بدون راوتر.
3. للاتصال الحقيقي، اتصل بهاتفك بشبكة Wi‑Fi الخاصة بالراوتر.
4. أوقف Demo Mode، اختر عنوان البوابة الصحيح (الافتراضي `192.168.1.1`)، وأدخل اسم المستخدم وكلمة المرور.
5. استخدم **اختبار الاتصال** قبل الحفظ. إذا تغيّر عنوان الراوتر، يجب أن يكون ضمن القائمة المسموح بها داخل التطبيق و`network_security_config.xml`.

التطبيق لا ينفذ Factory Reset ولا يغير إعدادات ISP؛ هذه العمليات خارج النطاق لتقليل خطر فقدان الاتصال.

## البناء والاختبار

المتطلبات: JDK 17، Android SDK Platform 35، وAndroid Build Tools 35.0.0.

```bash
chmod +x gradlew
./gradlew testDebugUnitTest
./gradlew assembleDebug
./gradlew assembleRelease
```

الملفات الناتجة:

- `app/build/outputs/apk/debug/app-debug.apk` — قابل للتثبيت مباشرة للتجربة.
- `app/build/outputs/apk/release/app-release-unsigned.apk` — يحتاج توقيعًا بمفتاح إصدار حقيقي قبل التوزيع الإنتاجي.

يفحص GitHub Actions الاختبارات ويبني debug وrelease عند كل push وpull request، ويرفع APKs كـartifacts. عند إنشاء tag بصيغة `v*` ينشئ Release تلقائيًا.

## الأمان والخصوصية

- لا تضع بيانات دخول حقيقية في الكود أو الاختبارات أو Git.
- كلمة المرور تُشفّر محليًا داخل Android Keystore ولا تُسجل في log.
- كوكيز جلسة الراوتر والـtokens تبقى في الذاكرة فقط.
- الاتصال المسموح cleartext محدود بعناوين LAN محددة؛ لا تستخدم `usesCleartextTraffic="true"` على نطاق التطبيق كله.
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
    └── Theme.kt
```

## English summary

Router H188A is an Android app for the Vodafone ZTE ZXHN H188A router, tested primarily with firmware `H188A V2.1.1P9N3_VDF`. It provides a local-LAN HTTP client, interactive demo mode, Wi‑Fi and device controls, DNS presets, DSL diagnostics, Keystore-backed credential storage, and Arabic Material 3 UI. Version `0.7.0` adds shared Wi‑Fi validation, safer empty-response handling, more tolerant XML parsing, and an unsigned release build suitable for signing in CI or locally.

## License

MIT — see [LICENSE](LICENSE).
