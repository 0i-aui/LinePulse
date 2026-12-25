# Router H188A — ZTE ZXHN H188A (Vodafone)

تطبيق أندرويد (Kotlin + Jetpack Compose + Material 3) مخصص لراوتر
**Vodafone ZTE ZXHN H188A** بفيرموير **H188A V2.1.1P9N3_VDF**، مستوحى من
فكرة Router Chef وموجه لجهاز واحد محدد بدل دعم عشرات الموديلات.

> **الحالة الحالية: سقالة أولى (scaffold) ببيانات تجريبية (mock).**
> التطبيق لا يتصل براوتر حقيقي بعد، ولا يحتوي أي بيانات دخول.

## نطاق النسخة الأولى

من شاشة واحدة (dashboard) تُعرض، وتُربط لاحقًا بعميل الراوتر الحقيقي:

- إعدادات الواي فاي: SSID، الباسورد (بدون عرضه في GitHub)، حد الأجهزة، قوة الإشارة، حد السرعة
- الأجهزة المتصلة
- معلومات خط DSL
- DNS
- الاستهلاك اليومي
- إعادة التشغيل
- صفحة إعدادات الراوتر

خارج النطاق الآن (مرحلة تانية، وبتأكيد صريح من أحمد قبل أي تنفيذ):
ضبط المصنع (factory reset) وإعداد ISP.

## البنية

```
app/src/main/java/com/ahmedsameh/routerh188a/
├── MainActivity.kt            # الدخول: يركّب الثيم والداشبورد
├── data/
│   ├── RouterModels.kt        # موديلات مستقلة عن بروتوكول الراوتر
│   ├── RouterClient.kt        # واجهة الاتصال (الحد بين الـUI والراوتر)
│   └── MockRouterClient.kt    # بيانات تجريبية مؤقتة للمعاينة والمراجعة
└── ui/
    ├── DashboardScreen.kt     # واجهة Material 3 لكل أقسام النسخة الأولى
    └── Theme.kt
```

طبقة الاتصال بالراوتر **منفصلة عمدًا** عن الواجهة: عند جاهزية خريطة
بروتوكول H188A (تسجيل الدخول، الجلسة، endpoints القراءة والتعديل)،
سيُضاف عميل حقيقي خلف واجهة `RouterClient` نفسها، من غير تغيير الواجهة.

## الأمان

- بيانات دخول الراوتر **لا تُكتب ولا تُلتزم (commit) في هذا الريبو أبدًا**،
  ولا تُرسل في الشات أو الـissues أو الـlogs.
- عند ربط العميل الحقيقي، أي بيانات محفوظة تكون مشفرة على الجهاز فقط
  (Android Keystore)، وتُدخل من واجهة التطبيق محليًا.
- لا تُجمع باسوردات ولا توكنات حسابات في أي خطوة من خطوات التطوير هنا.
- مبدئيًا القراءة فقط أولًا، ثم الكتابة/إعادة التشغيل بعد التحقق.

## البناء

يتطلب JDK 17 وAndroid SDK (منصة 35):

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

أو من GitHub Actions: كل push/pull request على `main` يشغّل اختبارات
الوحدة (`testDebugUnitTest`)، ثم يبني debug APK ويرفعه كـartifact
(انظر `.github/workflows/android.yml`).

اتصال HTTP الفعلي (عند ربط العميل الحقيقي) مسموح فقط لعنوان الراوتر على
الشبكة المحلية `192.168.1.1` عبر `network_security_config.xml` — لا يوجد
cleartext عام للتطبيق كله.

## الخطوات التالية

1. خريطة بروتوكول H188A لهذا الفيرموير: ما المؤكد علنًا وما يحتاج صورة
   صفحة من أحمد (من غير أي باسورد).
2. عميل قراءة حقيقي خلف `RouterClient` مع بيانات تجريبية كاحتياطي للاختبار.
3. اختبارات للـ parsing والجلسة، ثم ربط إعادة التشغيل وإعدادات الواي فاي.
4. أيقونة نهائية للتطبيق، وتحسينات واجهة بعد مراجعة أحمد.

## English summary

Android app (Kotlin, Jetpack Compose, Material 3) scaffold for the
Vodafone **ZTE ZXHN H188A** router on firmware **H188A V2.1.1P9N3_VDF**.
First-version scope: Wi-Fi settings, connected devices, DSL line info,
DNS, daily usage, reboot, and a router settings page. This initial commit
is a UI scaffold backed by mock data through a separate `RouterClient`
layer; the real protocol client lands later behind the same interface.
No router credentials are stored in this repository — ever.
Factory reset and ISP setup are explicitly phase 2.
