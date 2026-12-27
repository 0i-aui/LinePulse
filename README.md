# Router H188A — ZTE ZXHN H188A (Vodafone)

تطبيق أندرويد (Kotlin + Jetpack Compose + Material 3) مخصص لراوتر
**Vodafone ZTE ZXHN H188A** بفيرموير **H188A V2.1.1P9N3_VDF**، مصمم كبديل
خفيف وسريع لتطبيقات مثل Router Chef وموجه لهذا الموديل تحديدًا.

## المميزات (v0.6.1)

واجهة Material 3 عربية بأربعة تبويبات رئيسية مع السحب للتحديث (Pull-to-Refresh)، دعم Edge-to-Edge ولوحة المفاتيح، واختيار المظهر (تلقائي / فاتح / داكن):

- **الرئيسية**: حالة الراوتر، وقت التشغيل، قياسات خط DSL/VDSL (سرعة التنزيل والرفع الفعلية والقصوى، هامش الضوضاء SNR والتوهين، أخطاء CRC)، **تشخيص جودة الخط (0-100) مع نصائح استكشاف الأعطال**، ملخص الاستهلاك مع تفصيل التنزيل والرفع، **نسخ WAN IP بضغطة واحدة**، **تنبيه عند الاتصال ببيانات الموبايل (LTE) بدل الواي فاي**، **زر إعادة ربط الإنترنت (تغيير IP)** بدون ريستارت كامل، وزر إخفاء/إظهار البيانات الحساسة لأمان السكرين شوت.
- **الواي فاي**: تفعيل/تعطيل شبكتي **2.4 GHz و 5 GHz** (حتى لو تطابق اسم الشبكة)، تعديل SSID وكلمة السر، إخفاء الشبكة (Hidden SSID) لكل من 2.4 GHz و 5 GHz، اختيار جميع قنوات 2.4 GHz (Auto و 1-13) وقنوات 5 GHz، التحكم في قوة الإشارة (Tx Power)، حد الأجهزة المتصلة، تحديد السرعة (مع إمكانية إلغاء الحد فعليًا)، ونسخ بيانات الشبكة بصيغة QR أو مشاركتها مباشرة.
- **الأجهزة و DNS**: عرض الأجهزة المتصلة والمحظورة (مع منع تكرار MAC) مع فلاتر (الكل/متصل/محظور)، البحث، **تسمية الأجهزة بأسماء مخصصة محفوظة محليًا**، نسخ MAC بضغطة واحدة، الحظر/فك الحظر (مع دعم الحظر اليدوي بعنوان MAC)، تغيير DNS بضغطة واحدة أو إدخال يدوي مع التحقق من صيغة IPv4، و**فحص سرعة الاستجابة (Ping)** للراوتر و DNS.
- **الإعدادات**: التبديل بين **وضع المعاينة التجريبي (Demo)** والاتصال الفعلي بالراوتر عبر الشبكة المحلية (`192.168.1.1`) مع أزرار سريعة للعنوان، زر **اختبار الاتصال** المباشر قبل الحفظ، تشفير كلمة السر محليًا عبر **Android Keystore (AES-256-GCM)**، اختيار المظهر، **فتح صفحة الراوتر في المتصفح**، بالإضافة لإعادة تشغيل الراوتر.

### تحسينات v0.6.1

- توحيد عناوين الراوتر التي تقبلها الواجهة مع عناوين HTTP المحلية المسموح بها في Android.
- تعطيل إعادة توجيه طلبات عميل الراوتر لمنع تمرير كوكيز الجلسة إلى عنوان آخر.
- اعتبار استجابة تسجيل الدخول الفارغة خطأً بدل اعتبارها تسجيل دخول ناجحًا.
- إضافة اختبارات تغطي هذه الحالات.
- إصلاح أخطاء Kotlin في شاشة الرئيسية كانت تمنع بناء التطبيق في CI.

خارج النطاق الآن (مرحلة تانية، وبتأكيد صريح قبل أي تنفيذ):
ضبط المصنع (factory reset) وإعداد ISP.

## البنية

```
app/src/main/java/com/ahmedsameh/routerh188a/
├── MainActivity.kt                  # نقطة الدخول وربط العميل النشط بالإعدادات
├── data/
│   ├── RouterModels.kt              # موديلات الواي فاي وDSL والأجهزة وDNS
│   ├── RouterClient.kt              # واجهة الاتصال الموحدة
│   ├── MockRouterClient.kt          # عميل معاينة تفاعلي بالذاكرة
│   ├── ZteH188aClient.kt            # عميل HTTP المحلي لراوتر ZTE H188A
│   ├── ZteH188aParser.kt            # محلل XML/HTML وتشفير SHA-256 للتسجيل
│   └── SecureCredentialsStore.kt    # حفظ كلمة السر مشفرة عبر Android Keystore
└── ui/
    ├── DashboardScreen.kt           # واجهة Material 3 بأربعة تبويبات
    └── Theme.kt                     # ثيم فودافون (فاتح/داكن)
```

## الأمان

- بيانات دخول الراوتر **لا تُكتب ولا تُلتزم (commit) في هذا الريبو أبدًا**.
- كلمة سر الراوتر تُحفظ محليًا على الجهاز فقط ومشفرة عبر **Android Keystore** (`AES/GCM/NoPadding`).
- اتصال HTTP المحلي مسموح فقط بقائمة عناوين الراوتر المحددة في `network_security_config.xml`، وتظهر نفس القائمة في الإعدادات.

## البناء والاختبار

يتطلب JDK 17 وAndroid SDK (منصة 35):

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

## English summary

Android app (Kotlin, Jetpack Compose, Material 3) tailored for the
Vodafone **ZTE ZXHN H188A** router on firmware **H188A V2.1.1P9N3_VDF**,
built as a focused alternative to Router Chef.

Version `0.6.0` includes a 4-tab Material 3 UI (Overview, Wi-Fi, Devices & DNS,
Settings), a local LAN HTTP client (`ZteH188aClient` + `ZteH188aParser`),
on-device Android Keystore AES-256-GCM credential encryption
(`SecureCredentialsStore`), one-tap DNS presets, and an interactive Demo mode.
No router credentials are stored in this repository.
