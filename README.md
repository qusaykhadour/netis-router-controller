# 📡 Netis Router Controller (WF2409E)

تطبيق أندرويد أصلي (Kotlin + Jetpack Compose) للتحكم براوتر **Netis WF2409E** (إصدار البرنامج الثابت `WF2409E-V4.0.1.4296`) عبر واجهة CGI الحقيقية الخاصة به.

## الحالة الحالية

- **المرحلة 1 (قراءة فقط) — الكود مكتمل، بوابة الاختبار الحي معلّقة.**
- التطبيق يتصل حالياً بالراوتر عبر `http://<gateway>` المحلي فقط، باكتشاف تلقائي للبوابة، وتسجيل دخول بكلمة المرور فقط (بدون اسم مستخدم).
- **الكتابة على الراوتر غير مفعّلة في هذه المرحلة** (الحجب/فك الحجب، إعدادات Wi‑Fi، QoS، إلخ تأتي في المراحل 3–4).

## المختبر / غير المختبر

| البند | الحالة |
|---|---|
| 66 اختبار وحدة JVM (HostPolicy، LenientJson، Base64، CgiClient، RouterApi، Preferences، Discovery، SessionManager، Polling، Repository، Formatters) | ✅ نُفِّذت ونجحت |
| بناء `assembleDebug` و`assembleDebugAndroidTest` | ✅ نجح |
| خلو الكود من الطبقة الوهمية و`HttpLoggingInterceptor` | ✅ لا نتائج |
| اختبارات androidTest (SecurityManager، Migration v1→v2، DAO، واجهة Compose) | ⚠️ مُصرَّفة فقط — لم تُنفَّذ (لا جهاز موصول) |
| اختبار حي على الراوتر `192.168.1.1` من الهاتف | ⬜ معلّق (بوابة خروج المرحلة 1) |

التفاصيل في `docs/TEST_REPORT.md` و`docs/WORK_STATUS.md`.

## المميزات الحالية (قراءة فقط)

- **أمان**: كلمة مرور الراوتر تُخزَّن مشفّرة AES-256-GCM في Android Keystore فقط، ولا تُسجَّل في السجلات.
- **شبكة مقيّدة**: `StaticHostPolicy` يسمح فقط بعناوين IP الرقمية الخاصة/المحلية/CGNAT/link-local/loopback، وبلا DNS؛ لا اتصال بالإنترنت العام.
- **تسجيل دخول حقيقي**: `login.cgi` بـ Base64 فقط، والنجاح يتطلب `["SUCCESS"]` + قراءة ناجحة لـ `routerState` + `passwd != "0"`.
- **كاش أولاً**: لوحة القيادة تُعرض من Room فوراً ثم تُحدَّث من `routerState` و`routerInfo`.
- **ثلاثة تبويبات**: الأجهزة (مع لوحة القيادة) · الاستهلاك (نائب صادق) · الإعدادات (نائب صادق + تسجيل خروج).
- **عربي/إنجليزي** للنصوص الحالية (RTL مدعوم).

## 🛠️ البناء

- JDK 17، Android SDK (compileSdk 34، minSdk 26).
- أمر البناء:
```
./gradlew.bat testDebugUnitTest assembleDebug --console=plain
```
- اختبارات الجهاز (تحتاج جهازاً/محاكياً موصولاً):
```
./gradlew.bat connectedDebugAndroidTest --console=plain
```

## 📚 التوثيق

- `docs/router-api.md` — المرجع الوحيد للـ endpoints والحقول (حي + JS الراوتر).
- `docs/design.md` — التصميم المعتمد.
- `docs/IMPLEMENTATION_PLAN.md` — خطة المراحل الست.
- `docs/WORK_STATUS.md` — حالة العمل والخطوة التالية.
- `docs/TEST_REPORT.md` — نتائج الاختبارات وبوابة الخروج.

## 📂 هيكل الكود

- `data/router/` — `StaticHostPolicy`, `LenientJson`, `Base64Codec`, `NetisCgiClient`, `NetisRouterApi`, `GatewayDiscovery`, `SessionManager`.
- `data/security/` — `SecurityManager` (Keystore AES-GCM) و`CredentialStore`.
- `data/prefs/` — `RouterPreferences` (DataStore).
- `data/local/` — Room v2 (مخطط صريح + `MIGRATION_1_2`) وDAOs.
- `data/repository/` — `RouterSnapshotStore` و`RouterRepository` (كاش أولاً + single-flight).
- `domain/` — نماذج القراءة وسياسة polling.
- `ui/` — Compose: `LoginScreen`, تبويبات `RouterApp`, `DashboardSection`, عناصر نائبة.
