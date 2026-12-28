# تقرير الاختبار — Netis WF2409E Controller

> **آخر تحديث:** 2026-12-29
> **النطاق:** المرحلة 1 (الأساس والقراءة الحقيقية، بدون كتابة على الراوتر).

## 1. اختبارات الوحدة (JVM) — نُفِّذت

الأمر:
```
./gradlew.bat testDebugUnitTest --console=plain
```
النتيجة: **BUILD SUCCESSFUL — 66 اختباراً، 0 فشل** (2026-12-29).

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
| `RouterRepositoryTest` | 7 | ✅ |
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
grep -rnE "netcore_get|netcore_set|HttpLoggingInterceptor|Level\.BODY" app/src/main
```
النتيجة: **لا نتائج**.

## 3. اختبارات الأجهزة (androidTest) — مُصرَّفة فقط، لم تُنفَّذ

`adb devices` أعاد قائمة فارغة (لا جهاز/محاكي موصول أثناء الجلسة). الاختبارات التالية تُصرَّف ضمن `assembleDebugAndroidTest` لكنها **لم تُشغَّل**:

- `SecurityManagerInstrumentedTest` (حفظ/تحميل/مسح كلمة المرور المشفّرة، غياب المفاتيح القديمة).
- `MigrationTest` (ترحيل v1→v2 مع الحفاظ على بيانات `devices` وإسقاط الجداول القديمة).
- `DaoTest` (إدراج/قراءة/حذف/Flow لكل DAO جديد).
- `RouterAppContentTest` (شاشة الدخول بحقل واحد، حالة `NeedsInitialPassword`، التبويبات الثلاثة، لوحة القيادة، `Unavailable`، شريط عدم الاتصال).

أمر التشغيل على جهاز موصول:
```
./gradlew.bat connectedDebugAndroidTest --console=plain
```

## 4. بوابة خروج المرحلة 1 على الراوتر الحي — لم تُنفَّذ بعد

مطلوب جهاز أندرويد على Wi‑Fi المنزل (`192.168.1.1`) + كلمة مرور الراوتر. البنود كلها **معلّقة**:

- [ ] تثبيت `app-debug.apk` والتحقق من الاكتشاف التلقائي لـ `192.168.1.1` وعرض `WF2409E` / `WF2409E-V4.0.1.4296` دون إدخال عنوان.
- [ ] تسجيل دخول حقيقي بكلمة المرور فقط ومطابقة Model/Version/Uptime/CPU/RAM/WAN IP/DNS/connected مع قراءة PC حيّة في نفس اللحظة (تُسجَّل القيمتان هنا مع الوقت).
- [ ] إعادة فتح التطبيق: الكاش يظهر فوراً ثم يتحدث.
- [ ] وضع الطيران/إيقاف Wi‑Fi: حالة غير متصل + بقاء آخر بيانات، ثم استعادة تلقائية عند عودة الشبكة.
- [ ] كلمة مرور خاطئة: فشل واضح بلا حفظ، و`adb logcat` خالٍ من كلمة المرور/Base64/الكوكيز.
- [ ] مسار انتهاء الجلسة: مثبت آلياً في `SessionManagerTest` و`RouterRepositoryTest`؛ إن أمكن إعادة إنتاجه حياً.
- [ ] لقطتا شاشة AR وEN/RTL للشاشات المنجزة.
