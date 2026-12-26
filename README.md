# Router H188A — ZTE ZXHN H188A (Vodafone)

تطبيق أندرويد (Kotlin + Jetpack Compose + Material 3) مخصص لراوتر
**Vodafone ZTE ZXHN H188A** بفيرموير **H188A V2.1.1P9N3_VDF**، مصمم كبديل
خفيف وسريع لتطبيقات مثل Router Chef وموجه لهذا الموديل تحديدًا.

## المميزات (v0.3.0)

واجهة Material 3 عربية بأربعة تبويبات رئيسية مع السحب للتحديث (Pull-to-Refresh):

- **الرئيسية**: حالة الراوتر، وقت التشغيل، قياسات خط DSL/VDSL (سرعة التنزيل والرفع الفعلية والقصوى مع مؤشر السعة، هامش الضوضاء SNR والتوهين للتنزيل والرفع، وأخطاء CRC)، وملخص الاستهلاك.
- **الواي فاي**: تفعيل/تعطيل شبكتي **2.4 GHz و 5 GHz**، تعديل SSID وكلمة السر، إخفاء الشبكة (Hidden SSID)، اختيار القناة (Channel)، التحكم في قوة الإشارة (Tx Power)، حد الأجهزة المتصلة، وتحديد السرعة.
- **الأجهزة و DNS**: عرض الأجهزة المتصلة والمحظورة مع فلاتر (الكل/متصل/محظور) والبحث والحظر/فك الحظر (مع تأكيد قبل الحظر)، وتغيير DNS بضغطة واحدة أو إدخال يدوي مع التحقق من صيغة IPv4.
- **الإعدادات**: التبديل بين **وضع المعاينة التجريبي (Demo)** والاتصال الفعلي بالراوتر عبر الشبكة المحلية (`192.168.1.1`)، زر **اختبار الاتصال**، تشفير كلمة السر محليًا عبر **Android Keystore (AES-256-GCM)**، بالإضافة لإعادة تشغيل الراوتر.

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
- اتصال HTTP المحلي مسموح فقط لعنوان الراوتر `192.168.1.1` عبر `network_security_config.xml`.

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

Version `0.2.0` adds a 4-tab Material 3 UI (Overview, Wi-Fi, Devices & DNS,
Settings), a local LAN HTTP client (`ZteH188aClient` + `ZteH188aParser`),
on-device Android Keystore AES-256-GCM credential encryption
(`SecureCredentialsStore`), one-tap DNS presets, and an interactive Demo mode.
No router credentials are stored in this repository.
