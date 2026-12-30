<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher_round.png" width="112" height="112" alt="LinePulse App Icon" />
</p>

<h1 align="center">LinePulse</h1>

<p align="center">
  <strong>تطبيق Android محلي وآمن لإدارة ومراقبة راوتر Vodafone Egypt ZTE ZXHN H188A</strong>
  <br />
  <sub>Local-LAN, read-only Android monitor &amp; diagnostics client for Vodafone Egypt ZTE ZXHN H188A</sub>
</p>

<p align="center">
  <a href="https://github.com/0i-aui/LinePulse/actions/workflows/ci.yml"><img src="https://github.com/0i-aui/LinePulse/actions/workflows/ci.yml/badge.svg" alt="CI" /></a>
  <a href="https://github.com/0i-aui/LinePulse/releases"><img src="https://img.shields.io/badge/version-0.8.0--beta2-blue" alt="Version 0.8.0-beta2" /></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026%E2%80%9335)-3DDC84?logo=android&logoColor=white" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/Protocol-HTTPS%20%2B%20TOFU%20Pinning-0F766E" alt="HTTPS + TOFU" />
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-MIT-lightgrey" alt="MIT License" /></a>
</p>

---

> [!IMPORTANT]
> **حالة الإصدار الحالي (`v0.8.0-beta2` / `versionCode 11`): وضع القراءة فقط (Read-Only Beta).**
>
> يتصل التطبيق بالراوتر محليًا عبر **HTTPS** فقط، ولا يُعدّل أي إعدادات على الراوتر في هذه النسخة. جميع أزرار الكتابة (تعديل الواي فاي، DNS، حظر الأجهزة، إعادة التشغيل) معطّلة بصريًا وبرمجيًا حتى يتم إثبات طلبات الحفظ الحقيقية وتأكيدها.
> راجع [مصفوفة التوافق والأدلة (`docs/COMPATIBILITY.md`)](docs/COMPATIBILITY.md) للتفاصيل الكاملة.

---

## نظرة عامة | Overview

**LinePulse** هو تطبيق Kotlin / Jetpack Compose مخصّص لراوتر **Vodafone Egypt ZTE ZXHN H188A** على الفيرموير **`H188A V2.1.1P9N3_VDF`** (مع `HardwareVer` يحتوي `V2.1.1`). جميع اتصالات الراوتر تبقى داخل شبكتك المحلية (`LAN`) دون أي خوادم وسيطة أو تتبع أو بيانات تجريبية وهمية؛ فقط زر **فحص زمن اتصال TCP** الاختياري يتصل بالمنفذ `443` على خوادم DNS خارجية (`1.1.1.1`، `8.8.8.8`، `9.9.9.9`) عند ضغط المستخدم عليه.

### ما يقدّمه التطبيق حاليًا (`0.8.0-beta2`)

| القسم | المزايا المتاحة |
|---|---|
| **بوابة التوافق المسبقة** | فحص `SoftwareVer` و`HardwareVer` قبل إرسال أي كلمة مرور؛ يُرفض أي جهاز مختلف فورًا بحالة «غير مدعوم». |
| **حالة الجهاز وWAN** | عرض الفيرموير، وقت التشغيل، السيريال المموّه، وعنوان WAN IP (مع وضع الخصوصية لإخفاء البيانات الحساسة). |
| **تشخيص خط DSL** | سرعة التنزيل والرفع الحالية والقصوى، نوع التضمين (`XdslMode`)، التوهين، هامش التشويش (SNR)، وأخطاء CRC (وتُعرض الأعداد الصحيحة المبهمة `1..24` بصيغة `(raw)` دون وحدة `dB`). |
| **الواي فاي (2.4 & 5 GHz)** | قراءة اسم الشبكة (`SSID` مموّه مع وضع الخصوصية)، القناة المستخدمة، حالة الراديو و`Enable` معًا، ونوع التشفير لكل نطاق دون تخمين. |
| **الأجهزة المتصلة وDNS** | قائمة أجهزة DHCP مع البحث والتصفية والتسمية المحلية، عرض DNS الحالي للـLAN، وفحص **زمن اتصال TCP** على المنفذ `443`. |
| **الأمان وتجربة الاستخدام** | تشفير `AES-256-GCM` عبر Android Keystore، قفل الإجراءات الحساسة بالبصمة/PIN، `FLAG_SECURE`، وسمة داكنة/فاتحة/AMOLED. |

---

## معمارية الأمان والخصوصية | Security & Privacy

| الآلية | التنفيذ الفعلي في الكود |
|---|---|
| **HTTPS إجباري فقط** | `cleartextTrafficPermitted="false"` في [network_security_config.xml](app/src/main/res/xml/network_security_config.xml) مع التحقق من `https://` في `ZteRouterSession`. |
| **تثبيت الشهادة (TOFU)** | تثبيت بصمة SHA-256 لأول شهادة يراها التطبيق مقترنة بعنوان البوابة `gatewayIp`، مع تثبيت مؤقت في الذاكرة أثناء اختبار الاتصال المبدئي (`testConnectionDraft`). |
| **منع التسريب والنسخ الاحتياطي** | `android:allowBackup="false"` واستبعاد كامل في [data_extraction_rules.xml](app/src/main/res/xml/data_extraction_rules.xml) و[full_backup_content.xml](app/src/main/res/xml/full_backup_content.xml). |
| **تخزين كلمة السر** | تشفير `AES-256-GCM` بمفتاح داخل `AndroidKeyStore`، قراءة كسولة عند الدخول فقط، وتصفير مصفوفة البايتات بعد التشفير. |
| **قفل الإجراءات الحساسة** | التحقق بالبصمة أو قفل الجهاز عند تفعيله قبل: حفظ إعدادات الاتصال، اختبار الاتصال بكلمة السر المحفوظة، مسح كلمة السر، أو إعادة تعيين تثبيت الشهادة. |
| **جلسة محمية** | تسلسل الطلبات عبر `Mutex` واحد، فحص `menuView` قبل `menuData`، محاولة دخول واحدة عند الخطأ، تعقيم الكوكيز، وإغلاق الجلسة عند الخروج للخلفية. |
| **عدم وجود أسرار في الريبو** | لا توجد كلمات مرور أو مفاتيح أو ملفات HAR أو Keystore في الكود أو Git؛ التوقيع يتم حصريًا عبر أسرار GitHub Actions. |

---

## الميزات المعطّلة أو خارج النطاق

- **معطّل عمدًا في البيتا (قراءة فقط):** تعديل الواي فاي، كتابة DNS / NextDNS، حظر الأجهزة (MAC Filter)، وإعادة تشغيل الراوتر — جميعها معطّلة برمجيًا وبصريًا لأن طلبات الحفظ الحقيقية غير مثبتة بعد (`UNPROVEN`).
- **خارج نطاق التطبيق تمامًا:** أي راوتر أو فيرموير آخر، إعادة اتصال WAN، قوة البث/القناة اليدوية، إخفاء SSID، تحديد السرعة، فلاش الفيرموير، أو الحسابات المخفية/TR-069.

---

## التثبيت والبناء | Build & Test

**المتطلبات:** JDK 17+ وAndroid SDK Platform 35.

```bash
git clone https://github.com/0i-aui/LinePulse.git
cd LinePulse
chmod +x gradlew

# تشغيل اختبارات الوحدة
./gradlew :app:testDebugUnitTest

# فحص Lint وبناء نسخة Debug
./gradlew lintDebug assembleDebug
```

### النشر والتوقيع | Release Signing

يتم بناء وإصدار النسخ الموقّعة تلقائيًا عبر [`.github/workflows/release.yml`](.github/workflows/release.yml) عند دفع tag يبدأ بـ `v` (مثل `v0.8.0-beta2`) مع توفر أسرار المستودع الأربعة:
`KEYSTORE_BASE64`، `KEYSTORE_PASSWORD`، `KEY_ALIAS`، و`KEY_PASSWORD`.
يتحقق الـworkflow من مطابقة `versionName` في [`app/build.gradle.kts`](app/build.gradle.kts) لاسم الـtag، ويفحص التوقيع عبر `apksigner verify` قبل النشر.

---

## بنية المشروع | Project Structure

```text
app/src/main/java/com/ahmedsameh/routerh188a/
├── MainActivity.kt                  # نقطة الدخول + BiometricPrompt / FLAG_SECURE
├── data/
│   ├── RouterModels.kt              # نماذج البيانات وقواعد التحقق (RFC 1918 / MAC / SSID)
│   ├── RouterClient.kt              # واجهة التجريد بين الواجهة والراوتر
│   ├── ZteH188aClient.kt            # عميل H188A (بوابة الفيرموير + القراءة المتسلسلة)
│   ├── ZteRouterSession.kt          # جلسة HTTPS + TOFU Pinning + RSA Check + تعقيم الكوكيز
│   ├── ZteH188aParser.kt            # محلل XML/JSON وقيم DSL/Wi-Fi/DHCP الخام
│   ├── NetworkDiagnostics.kt        # مراقبة الشبكة المحلية وفحص زمن اتصال TCP (منفذ 443)
│   └── SecureCredentialsStore.kt    # تخزين الإعدادات وتشفير كلمة السر بـ Android Keystore
└── ui/
    ├── DashboardScreen.kt           # الهيكل الرئيسي والتنقل وبوابة المصادقة الحساسة
    ├── OnboardingScreen.kt          # شاشة الترحيب الأولى
    ├── RouterDialogs.kt             # نوافذ التأكيد والتسمية
    ├── RouterViewModel.kt           # إدارة الحالة والتحديث التلقائي وإغلاق الجلسة
    ├── Theme.kt                     # Material 3 (فاتح / داكن / AMOLED)
    ├── components/
    │   └── RouterComponents.kt      # مكونات UI قابلة لإعادة الاستخدام + نسخ حساس
    └── tabs/
        ├── OverviewTab.kt           # النظرة العامة وخط DSL
        ├── WifiTab.kt               # حالة شبكات 2.4 / 5 GHz وQR
        ├── DevicesDnsTab.kt         # أجهزة DHCP وDNS وفحص Ping
        └── SettingsTab.kt           # إعدادات الاتصال والأمان والمظهر
```

---

## الرخصة | License

مرخّص بموجب رخصة **MIT** — راجع ملف [LICENSE](LICENSE).
