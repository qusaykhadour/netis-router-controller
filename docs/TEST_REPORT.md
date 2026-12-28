# تقرير الاختبار — Netis WF2409E Controller

> **آخر تحديث:** 2026-12-28
> **النطاق:** المرحلة 1 (الأساس والقراءة الحقيقية، بدون كتابة على الراوتر).
> **البيئة الحية:** هاتف Xiaomi `23090RA98C` — Android 16 — MIUI `V816` على شبكة `Elia110` (IP `192.168.1.104`)، الراوتر `192.168.1.1` (`WF2409E` / `WF2409E-V4.0.1.4296`)، وقراءة PC حيّة عبر `curl` على نفس الشبكة. الأوقات أدناه بتوقيت PC المحلي (2026-12-28).

## 1. اختبارات الوحدة (JVM) — نُفِّذت

الأمر:
```
./gradlew.bat testDebugUnitTest --console=plain
```
النتيجة: **BUILD SUCCESSFUL — 67 اختباراً، 0 فشل** (2026-12-28).

| الملف | العدد | الحالة |
|---|---|---|
| `StaticHostPolicyTest` | 6 | ✅ |
| `LenientJsonTest` | 8 | ✅ |
| `Base64CodecTest` | 4 | ✅ |
| `NetisCgiClientTest` | 7 | ✅ |
| `NetisRouterApiTest` | 9 | ✅ |
| `RouterPreferencesTest` | 3 | ✅ |
| `GatewayDiscoveryTest` | 6 | ✅ |
| `SessionManagerTest` | 12 | ✅ |
| `PollingPolicyTest` | 1 | ✅ |
| `RouterRepositoryTest` | 8 | ✅ (أُضيف اختبار حفظ `deviceName` بعد تحديث `routerState` فقط) |
| `FormattersTest` | 3 | ✅ |

ملاحظات:
- اختبارات `RouterPreferences*`/`GatewayDiscovery*`/`SessionManager*`/`RouterRepository*` تستخدم `InMemoryPreferencesDataStore` بدل DataStore الملفّي، لأن DataStore 1.0.0 على Windows JVM يفشل في إعادة تسمية الملف الموجود (`Unable to rename ...preferences_pb.tmp`). هذا قيد بيئة اختبار فقط؛ التطبيق على Android يستخدم DataStore ملفّياً في `PreferencesModule`.
- `RouterRepositoryTest`: فشل الشبكة محاكى بغلاف `RouterApi` يعيد `ApiFailure.Network` (بدل `SocketPolicy.DISCONNECT_AT_START` الذي كان OkHttp يعيد المحاولة بعده فيحصل على استجابة فارغة).

## 2. البناء — نُفِّذ

الأمر:
```
./gradlew.bat assembleDebug assembleDebugAndroidTest --console=plain
```
النتيجة: **BUILD SUCCESSFUL** — تم توليد `app-debug.apk` و`app-debug-androidTest.apk`، ومخططا Room `app/schemas/.../1.json` و`2.json`.

فحص خلو الكود من الطبقة الوهمية:
```
grep -rnE "netcore_get|netcore_set|HttpLoggingInterceptor|Level\\.BODY" app/src/main
```
النتيجة: **لا نتائج**.

## 3. اختبارات الأجهزة (androidTest) — نُفِّذت على الجهاز ✅

الأمر:
```
./gradlew.bat connectedDebugAndroidTest --console=plain
```
النتيجة: **BUILD SUCCESSFUL in 30s — Starting 15 tests on 23090RA98C - 16**؛ ملف النتيجة `TEST-23090RA98C - 16-_app-.xml`: `tests=15 failures=0 errors=0 skipped=0` (مدة التشغيل 11.989 ثانية).

- `SecurityManagerInstrumentedTest` (3): حفظ/تحميل/مسح كلمة المرور المشفّرة، غياب المفاتيح القديمة.
- `MigrationTest` (1): ترحيل v1→v2 مع الحفاظ على بيانات `devices` وإسقاط الجداول القديمة.
- `DaoTest` (6): إدراج/قراءة/حذف/Flow لكل DAO جديد.
- `RouterAppContentTest` (5): شاشة الدخول بحقل واحد، عرض هوية الراوتر المكتشَف (`192.168.1.1` + `WF2409E` + `WF2409E-V4.0.1.4296`)، حالة `NeedsInitialPassword`، التبويبات الثلاثة ولوحة القيادة، `Unavailable` وشريط عدم الاتصال.

أخطاء اكتُشفت وأُصلحت أثناء التشغيل:
1. **انهيار Compose runtime:** `ArrayIndexOutOfBoundsException: length=0; index=-5` في `SlotTableKt.key` داخل `needsInitialPasswordShowsGuidanceAndSendsNoRequest`. السبب: `return@Column` مبكر داخل lambda الخاص بـ `Column` (سلوك غير مدعوم في Compose). أُصلح بتحويله إلى `if/else` في `LoginScreen.kt` و`DashboardScreen.kt`.
2. **قيد MIUI على التشغيل من الخلفية:** MIUI `V816` يمنع بدء `androidx.activity.ComponentActivity` من داخل instrumentation (`MIUILOG- Permission Denied Activity`)، فتتوقف اختبارات Compose UI بانتظار النشاط. الحل المستخدم للتشغيل الناجح: بعد إعادة التثبيت/أثناء بدء الاختبار يُمنح التطبيق `adb shell cmd appops set com.qusay.netiscontroller 10021 allow` (أو تفعيل «التشغيل التلقائي/النوافذ المنبثقة» للتطبيق من إعدادات MIUI). ملاحظة: `connectedDebugAndroidTest` يُزيل التطبيق بعد انتهاء الجولة، فأُعيد تثبيته يدوياً بعدها.

## 4. بوابة خروج المرحلة 1 على الراوتر الحي — ✅ اجتازت

اللقطات محفوظة في `docs/screenshots/`: `login_en.png`، `login_ar.png`، `dashboard_en.png`، `dashboard_ar.png`، `login_wrong_password_en.png`، `dashboard_offline_en.png`.

- [x] **التثبيت والاكتشاف التلقائي** — 04:05:28: شاشة الدخول عرضت `Router: 192.168.1.1` و`Model: WF2409E` و`Firmware: WF2409E-V4.0.1.4296` دون إدخال أي عنوان (لقطة `login_en.png`).
  - إصلاح خلال البوابة: نتيجة الاكتشاف (الهوية) لم تكن تظهر على شاشة الدخول؛ أُضيف `RouterRepository.discovered` وأسطر الموديل/الإصدار في `LoginScreen` مع اختبار `loginShowsDetectedRouterIdentity`.
- [x] **تسجيل دخول حقيقي بكلمة المرور فقط ومطابقة قراءة PC في نفس اللحظة:**

| الحقل | التطبيق (آخر تحديث 04:14:21) | PC — `curl` (04:14:24) |
|---|---|---|
| Model | `WF2409E` | `WF2409E` |
| Firmware | `WF2409E-V4.0.1.4296` | `WF2409E-V4.0.1.4296` |
| Device name | `Netis-WF2409E` | `Netis-WF2409E` |
| Connected | متصل (`connected=1`) | `connected=1` |
| Uptime | `4d 16h 14m` | `uptime=404089` ث = `4d 16h 14m 49s` |
| WAN IP | `172.20.0.194` | `172.20.0.194` |
| Gateway | `172.20.0.1` | `172.20.0.1` |
| WAN MAC | `30:07:5c:49:1b:c8` | `30:07:5c:49:1b:c8` |
| DNS | `8.8.8.8, 8.8.4.4` | `8.8.8.8` / `8.8.4.4` |
| LAN | `192.168.1.1 / 255.255.255.0` | `192.168.1.1` / `255.255.255.0` |
| CPU | `16%` | `11%` (لحظي) |
| RAM | `56%` | `56%` |
| السرعة الحالية (تقديرية) | `5.8 KB/s` (≈5939 B/s) | `conn_speed=5061` (routerState) / `182` (routerInfo) |

  - القيم الثابتة متطابقة. CPU والسرعة لحظيان ويتغيران: في التقاط أسبق 04:08:04 كان CPU في التطبيق `14%` وPC (04:08:44) `13%`؛ التطبيق يقرأ `routerInfo` (CPU/RAM) مرة كل 30 ثانية كحد أدنى.
  - إصلاح خلال البوابة: `Device name` ظهر `Unavailable` بعد أول تحديث `routerState` تالٍ (04:08:04) لأن `deviceName` موجود في `routerInfo` فقط؛ صار `RouterRepository` يحتفظ به من الكاش، وأُضيف اختبار وحدة، وبعد الإصلاح ظهر `Netis-WF2409E` (04:10:36 وما بعدها).
  - إعادة فتح التطبيق: كلمة المرور محفوظة مشفّرة (خيار «تذكر كلمة المرور» مفعّل) فيسجّل الدخول صامتاً؛ إطلاق 04:10:34 أظهر لوحة القيادة و`Last update: 04:10:36` ثم `04:10:41` (تحديث كل ~5 ثوانٍ)؛ إطلاق 04:21 أعاد الدخول تلقائياً (`Last update: 04:21:30`).
- [x] **إيقاف Wi‑Fi وإعادته:**
  - إيقاف 04:12:56 → عند 04:13:06: شريط `Connection lost. Showing the last saved data.` + زر `Retry`، وتحذير `Offline — data may be out of date`، والحالة `Offline`، مع بقاء القيم السابقة (`Last update: 04:12:54`، Uptime `4d 16h 13m`، WAN/Gateway/MAC/DNS/LAN/السرعة) — لقطة `dashboard_offline_en.png` (من اختبار مطابق عند 04:11:14).
  - إعادة تشغيل Wi‑Fi 04:13:09 → عاد تلقائياً دون أي إدخال عند 04:13:38 (`Status: Connected`، `Last update: 04:13:38`)؛ التأخير ~29 ثانية بسبب تدرّج إعادة المحاولة (backoff) بعد فشل القراءات.
  - إعادة فتح التطبيق أثناء انقطاع الشبكة (إغلاق قسري ثم تشغيل عند 04:11:40): ظهرت شاشة الدخول برسالة `Cannot reach the router` ولم يكن الإصدار السابق يعيد المحاولة تلقائياً عند عودة الشبكة. أُصلح: `RouterRepository.start()` أصبح قابلاً لإعادة التنفيذ و`AppViewModel` يعيد `bootstrap` عند عودة الشبكة المحلية. أُعيد التحقق 04:24: تشغيل بلا شبكة → `Cannot reach the router` → تشغيل Wi‑Fi → دخول تلقائي وظهور لوحة القيادة `Last update: 04:24:12` دون أي إدخال.
- [x] **كلمة مرور خاطئة** (04:19–04:20، بعد `Logout` الذي يُبقي كلمة المرور المحفوظة): أُدخلت كلمة مرور خاطئة (ليست كلمة مرور الراوتر) → ظهرت رسالة `Wrong password` باللون الأحمر وبقي التطبيق غير مسجَّل (لقطة `login_wrong_password_en.png`)، وبصمة SHA-256 لملف `secure_router_prefs.xml` بقيت كما هي (`439cbde9…417`) أي أن المحاولة الفاشلة لم تكتب/تستبدل كلمة المرور المحفوظة. `adb logcat` لعملية التطبيق: **0** مطابقة لكلمة المرور المُدخلة أو Base64 لها أو `password=` أو `Cookie:` أو `Set-Cookie:`. (في السجل الكامل ظهرت فقط أسطر لوحة مفاتيح Gboard مثل `enable_number_row_in_password=true` وسطر `adbd` الخاص بأمر الاختبار `input text` نفسه، وليس من التطبيق.) بعد الاختبار أُعيد فتح التطبيق فسجّل الدخول تلقائياً بكلمة المرور المحفوظة الصحيحة (04:21:30).
- [~] **مسار انتهاء الجلسة:** مُختبر آلياً في `SessionManagerTest` و`RouterRepositoryTest` (HTML → إعادة مصادقة واحدة → نجاح أو فشل صريح)، **لم يُعَد إنتاجه حياً**: قراءات CGI نجحت من PC والهاتف دون كوكيز بينما `index.html` يعيد 302 إلى `login.html`، و`login.cgi` بكلمة خاطئة/فارغة يعيد HTTP 200 بالجسم `["21"]` (رُصد حياً ~04:01).
- [x] **AR/EN وRTL:** لقطات `login_en.png` و`login_ar.png` و`dashboard_en.png` و`dashboard_ar.png`. العربية فُعّلت عبر لغة التطبيق (`adb shell cmd locale set-app-locales com.qusay.netiscontroller --locales ar-SA` ثم أُعيدت إلى `en-US`). الاتجاه RTL صحيح: العنوان والتسميات يميناً والقيم يساراً والتبويبات معكوسة. ملاحظات صغيرة للصقل في 4.8/5.1 (ليست موانع للبوابة): قائمة DNS تظهر بترتيب بصري معكوس في RTL، ووحدات Uptime تبقى لاتينية (`4d 16h 15m`)، ووقت «آخر تحديث» يستخدم أرقاماً عربية-هندية.
- [x] تحديث `docs/WORK_STATUS.md` و`docs/TEST_REPORT.md` و`README.md` وقائمة «مختبر/غير مختبر»، وتوثيق `["21"]` كنتيجة فشل `login.cgi` وتنفيذ `login_exit.cgi` حياً في `docs/router-api.md`.

**الخلاصة:** بوابة خروج المرحلة 1 اجتازت على الراوتر الحي (القراءة فقط، دون أي كتابة على الراوتر)، مع إصلاحين اكتُشفا حياً (`deviceName` وعرض هوية الاكتشاف، وإعادة الاتصال عند عودة الشبكة بعد تشغيل بارد بلا شبكة) واختبار وحدة إضافي (67 إجمالاً).

## 5. متابعة هوية Netis والأساس المغلق للأوامر — 2026-12-28

- **Windows:** نجح `testDebugUnitTest assembleDebug assembleDebugAndroidTest`: 170 اختبار وحدة، لا فشل أو خطأ أو تخطٍ. شملت الاختبارات تسلسل التنفيذ ورفض النقل، وحقول النماذج، وحماية بيانات Wi‑Fi في تمثيل الطلب النصي، وتباين ألوان Material 3. نجح `lintDebug` وتحقق توقيع APK باستخدام `apksigner` (v2). يوجد 245 مفتاح نص متطابق بين العربية والإنجليزية.
- **الهاتف:** ثُبّت التطبيق وAPK الاختبار فوق النسخة القائمة. نفّذت أداة الاختبار 11 حالة قبل اختبار واجهة Compose الأول (Room، الترحيل، مخزن اختبار الأمن، PDF). منع Android بدء نشاط الاختبار من الخلفية؛ انتهى تشغيل الحزمة برسالة `Process crashed`، وليس نجاحاً لاختبارات Compose. لم تُغيّر صلاحيات النظام لعلاج ذلك.
- **Android CLI / Device Hub:** فُحصت شاشة الدخول بـ`android layout` بالإنجليزية والعربية؛ انعكس موضع تسمية حقل كلمة المرور وأيقونة إظهارها في العربية. أُنشئت لقطات `netis-login-en.png` و`netis-login-ar.png` (داكن) و`netis-login-light.png` (فاتح) في مخرجات الجلسة، وتحقق لون الخلفية من البكسلات. عادت لغة التطبيق إلى `en-US` وعاد وضع الهاتف إلى الداكن. لم تُفتح الشاشات خلف تسجيل الدخول في هذا الفحص.
- **الراوتر:** لم يُسجّل دخول آلي ولم تُرسل أوامر إعداد أو إعادة تشغيل إلى `192.168.1.1`. بوابة المرحلة 2 وما بعدها باقية؛ يلزم تحقق منفصل للوحة ولائحة الأجهزة والاستهلاك والتصدير الحي، ولأوامر الحظر وQoS وWi‑Fi والتشخيص وإعادة التشغيل بعد بناء مسار التأكيد والتحقق.
