# حالة العمل — Netis WF2409E Controller

## 4B + 5.1 — مراقبة الخلفية وصقل الإعدادات والترجمة (2026-12-28)

- **المراقبة:** مهمة `WorkManager` دورية واحدة (كل 15 دقيقة على الأقل، وفق جدولة أندرويد)، مطفأة افتراضياً، وتُلغى عند إيقافها أو إيقاف كلا التنبيهَين. لا يبدأ العامل جلسة أو يجدّدها؛ بعد إنهاء عملية التطبيق يلزم تسجيل الدخول مجدداً. فحص الأجهزة يتطلّب نفس اتصال Wi‑Fi/Ethernet الذي تم تسجيل الدخول عبره وكان الراوتر بوابته المباشرة، من دون VPN أو اشتراط وجود إنترنت. يستخدم قراءتَي `routerState` و`wlan` فقط، ولا يزامن قائمة جزئية عند فشل قراءة أو تغيّر الشبكة.
- **التنبيهات:** إعداد مستقل للأجهزة الجديدة، وحدّ يومي اختياري بالـ MiB للاستهلاك التقديري (تنبيه واحد في اليوم المحلي عند بلوغ الحد). يستند الحدّ إلى العينات التي جُمعت في الواجهة؛ لا يحسب العامل عينات جديدة أو يملأ الفجوات. تحترم القناتان صلاحية أندرويد وإعداد كل قناة، وتوجد وصلة إلى إعدادات النظام. لا تغييرات في بوابات كتابة الإنتاج ولا طلبات إلى الراوتر الحي.
- **الواجهة والترجمة:** قسم إعدادات AR/EN بمفاتيح تبديل قابلة للوصول، ويدعم حقل الحد الأرقام العربية. فحص XML: تطابق 316 مفتاحاً دون نص فارغ؛ القيم المتطابقة أسماء اللغات أو اختصارات فنية. المعاينة على جهاز أو محاكي لـ RTL والثيمَين وجدولة التنبيه الفعلية لم تُجرَ.
- **التحقّق:** RED مقصود في `compileDebugUnitTestKotlin` قبل إضافة المراقبة. GREEN: `testDebugUnitTest lintDebug --offline --console=plain` → **BUILD SUCCESSFUL**؛ **208/208**، 5 اختبارات جديدة، 0 فشل/خطأ/تخطٍ. `lintDebug` بلا أخطاء، مع 99 تحذيراً في تقرير المشروع. تولّدت مصانع Hilt للعامل. لا قياس لتغطية الأسطر ولا اختبار جهاز/راوتر حي في هذه الجولة.

## 4A — تشخيص الشبكة وإعادة التشغيل وصقل واجهة Netis (2026-12-28)

- **تشخيص:** `RouterToolsGateway` يستخدم صيغة `Ping` / `Tracert` الموثّقة في `router-api.md` §3.11 للبدء والإيقاف (بلا `mode_name`)، ويقرأ `app=diagnostic` دورياً كل ثانية عبر `skk_get.cgi`. الواجهة تعرض عدّاد القراءات، والأسطر المرتّبة، وآخر زمن استجابة يمكن استخراجه من النص مع تسمية لونية وحدود عرض محلية، وزرّي نسخ ومسح. لا تُخزّن النتائج ولا يُعامل رد الخمول وحده كنجاح اختبار.
- **إعادة التشغيل:** مراجعة منفصلة وتحذير بالعربية والإنجليزية من انقطاع الإنترنت وWi-Fi؛ التنفيذ عبر `OperationExecutor` وبطلب واحد وفق §3.10. بعد الإقرار يبدأ عدّاد 90 ثانية، ولا تُعرض نتيجة مؤكّدة إلا بعد نجاح قراءة `routerInfo` وانخفاض `uptime` قياساً بما قبل الطلب. فشل أو فقد الإقرار لا يعيد إرسال الطلب تلقائياً.
- **الأمان:** `@ToolsWrites` بوابة مستقلة مربوطة بـ `DisabledRouterWriteGate` في الإنتاج؛ الأدوات متاحة كمعاينة فقط، بما فيها مراجعة إعادة التشغيل مع زر تأكيد معطّل. تبقى بوابتا MAC وWi-Fi مغلقتين. لم يُرسل أي طلب إلى `192.168.1.1`، ولم تُغلق أي بوابة تحقق حي أو تُفعّل الكتابة.
- **التصميم:** شاشة دخول بخلفية سماوية متدرّجة وشارة اكتشاف فعلية وحاوية نموذج ناعمة؛ بطاقات مشتركة مستديرة بحدود `1.dp` وارتفاعات مختلفة في الثيم الفاتح والداكن؛ شريط تنقّل بمؤشّر نشط وأيقونات `Filled` / `Outlined` وحركات انتقال خفيفة، وأيقونة الرسم باتجاه RTL المناسب.
- **TDD والتحقّق:** RED: فشل `compileDebugUnitTestKotlin` و`compileDebugAndroidTestKotlin` بسبب غياب مكوّنات 4A. GREEN: `testDebugUnitTest` نجح بـ **203/203** (10 اختبارات جديدة، 0 فشل/خطأ/تخطٍ)، ونجح `assembleDebugAndroidTest` و`lintDebug`. اختبارات Compose الأربعة الجديدة بُنيت ولم تُنفّذ؛ لا يوجد جهاز Android متصل أو محاكي مهيّأ. لم تُقَس تغطية الأسطر ولم تُعايَن الواجهة على جهاز.

## 3B — إعدادات Wi-Fi بمعاينة آمنة (2026-12-28)

- شاشة الشبكة الرئيسية تعرض محرّراً سماوياً عربياً/إنجليزياً للاسم (SSID)، كلمة مرور Wi-Fi، القناة (تلقائي أو 1–13)، والتفعيل. حوار المراجعة يعرض قبل/بعد ويحذّر من انقطاع الاتصال، ويقنّع كلمة المرور حتى لو كانت ظاهرة في المحرّر. قد يُعاد إدخال كلمة المرور الحالية لأي تعديل على شبكة محمية؛ لا تُحمّل الكلمة الحالية إلى المحرّر ولا تُحفظ المسودة في SavedState أو السجل أو الكاش.
- الخطة ترسل النموذج الكامل الموثّق في `router-api.md` §3.7 من خلال `OperationExecutor` فقط، مع إعادة قراءة `app=wlan` لرفض حالة قديمة أو ناقصة قبل الطلب، وعدم اعتبار أي تغيير ناجحاً قبل إقرار الراوتر ثم تطابق إعادة القراءة (بما فيها مقارنة قيمة PSK بترميز Base64 في الذاكرة فقط). عميل `skk_set.cgi` لا يتبع التحويلات ولا يعيد إرسال الحفظ تلقائياً. بعد انقطاع أو نتيجة غير مؤكدة، تعيد الواجهة توجيه المستخدم إلى الاتصال والتحديث وليس إعادة الإرسال التلقائي.
- صيغة الضيف §3.8 مخطّطة ومختبرة محلياً (`multiple_ssid`، باستخدام MAC الفتحة من القراءة؛ لا حقل قناة مستقل). تحرير الضيف مخفي؛ بوابة كتابة Wi-Fi مستقلّة ومقفلة في الإنتاج. واجهة الرئيسية تسمح بالمعاينة فقط. لم يُرسل أي طلب إلى `192.168.1.1` في هذه الجولة ولم تُغلق بوابات الراوتر الحي.
- TDD: مرحلة RED فشلت في `compileDebugUnitTestKotlin` و`compileDebugAndroidTestKotlin` لأن محرّر Wi-Fi ومسار التنفيذ لم يكونا موجودين. اختبار النقل على `127.0.0.1` فشل قبل منع تكرار الحفظ ونجح بعده. GREEN: `testDebugUnitTest` نجح بـ **193/193** (12 اختبار Wi-Fi جديداً، 0 فشل/خطأ/تخطٍ). نجح `assembleDebugAndroidTest` (3 اختبارات Compose جديدة) و`lintDebug`؛ اختبارات Compose لم تُشغّل لأنّه لم يتوفر جهاز متصل أو محاكي Android مهيّأ. لم تُقَس نسبة تغطية الأسطر.

## متابعة: هوية Netis وأساس الأوامر المغلق (2026-12-28)

- أُضيف أساس محلي غير موصول بواجهة التطبيق أو بطبقة HTTP: نماذج أوامر مستندة إلى المرجع، تسلسل التنفيذ، ورفض الحظر عند غياب هوية جهاز الإدارة أو الهدف المعروف أو وضع قائمة المنع. لا يوجد مسار لتفعيل نقل الأوامر في هذا التعديل؛ اختبارات النجاح تستخدم بديلاً اختبارياً فقط.
- أُضيفت لوحة Material 3 الفاتحة والداكنة مع اتباع وضع النظام، وألوان دلالية مشتركة، واختصارا Wi‑Fi والاستهلاك في اللوحة. Wi‑Fi للقراءة فقط؛ لا أزرار حظر أو مشاركة أو تحرير غير مكتملة.
- لم تُشغّل أي كتابة أو إعادة تشغيل على `192.168.1.1`. لم تُغلق بوابة المرحلة 2، ولم تكتمل المراحل 3–5. يبقى قبل توصيل الكتابة: الحوار، الإقرار والتتبّع وإعادة القراءة والسجل، ثم تحقق الراوتر بموافقة مستقلة. وتبقى المراقبة الخلفية والتلميع الكامل للواجهات غير منفّذين.
- **ملخص المعاينة الحية الأخيرة:** ثُبّتت نسخة التصحيح على هاتف Xiaomi `23090RA98C`، والتُقطت شاشة الدخول بالإنجليزية في الوضع الداكن، وبالعربية في الوضع الداكن (مع تحقق RTL)، وبالإنجليزية في الوضع الفاتح. اللقطات محفوظة كأدلة في `docs/TEST_REPORT.md` §5؛ لم تُنفّذ مصادقة أو كتابة على الراوتر أثناء المعاينة.
- تحقق Windows: نجح `testDebugUnitTest assembleDebug assembleDebugAndroidTest` (170 اختبار وحدة، لا فشل أو تخطٍ)، ونجح `lintDebug` وتحقق توقيع APK (v2). وثّق تقرير الاختبار ما شُغّل على الهاتف وما تعطل.

> **آخر تحديث:** 2026-12-28
> **المرحلة الحالية:** 🟡 **المرحلة 2 — اكتملت المهام البرمجية 2.1–2.8** — المرحلة 1 مكتملة وبوابتها اجتازت (2026-12-28)؛ المهام 2.1–2.8 مكتملة ومودَعة، والمتبقي هو **بوابة خروج المرحلة 2 على الراوتر الحي** قبل بدء المرحلة 3.
> **مسار الانتقال إلى المرحلة 3:** (1) تشغيل اختبارات الجهاز والتصدير على الهاتف والتحقق من تصحيحات §7، (2) توثيق النتائج وتحديث `docs/TEST_REPORT.md` وقائمة «مختبر/غير مختبر»، (3) تنفيذ خطوة التحقق الحي الإلزامية لصيغ الكتابة مع موافقة مستقلة ومن دون تشغيل تلقائي، (4) توثيق الصيغ المؤكدة في `docs/router-api.md`، ثم (5) بدء مهام المرحلة 3 بالترتيب: `3.1` ثم `3.2` ثم `3.3` ثم `3.4` ثم `3.5`، ولا تُتجاوز أي بوابة.
> **متابعة المرحلة 2 (2026-12-28):** تتطلب الواجهة الآن تسجيل دخول صريحاً عند بدء تشغيل التطبيق؛ كلمة المرور المحفوظة تُستخدم فقط لتجديد جلسة نشطة. عُدّل تمرير تبويب الأجهزة واختُصر نص الحرارة باللغتين وحُدِّث المظهر. التحقق على الهاتف بعد هذه التعديلات ما زال مطلوباً (§7).
> **المسح القرائي مكتمل 2026-12-28:** جُلب `diagnose.html` و`access_control.html` من المتصفح المسجَّل (قراءة فقط) وأُغلقت آخر النقاط: `diagnose_type` (`1`=Ping، `2`=Tracert)، قيم راديوهات MAC filter (`mac_filter_status`: `1`=Enable/`0`=Disable؛ `mac_filter_mode`: `0`=whitelist/`1`=blacklist)، وترميز `wpaPsk` = Base64.
> **اسم الحزمة:** `com.qusay.netiscontroller` (namespace + applicationId + جميع مسارات الكود والاختبارات) — غُيِّر قبل المرحلة 1 بناءً على طلب المستخدم، ولا يوجد أي أثر للاسم القديم في ملفات المشروع أو التوثيق.

---

## 1. الهدف والمسار

- إعادة بناء تطبيق Netis WF2409E (`WF2409E-V4.0.1.4296`) ليتصل فعلياً بالراوتر عبر واجهة CGI الحقيقية: **Kotlin أصلي + Jetpack Compose**، بدون أي بيانات أو أوامر مُختلقة.
- **المسار المختار:** Path A — البناء على المشروع الحالي مع استبدال الطبقة الوهمية والشاشات مرحلة بمرحلة (الحفاظ على Hilt/Room/Compose/الثيم/الأيقونة/CI).
- المصدر الوحيد لأي endpoint/حقل/قيمة enum/أمر كتابة هو `docs/router-api.md` (مبني على JS الراوتر الحي + قراءات حية + HAR #1).
- المصدر الوظيفي هو `docs/design.md` (معتمد من المستخدم، عربي).
- الخطة التفصيلية الكاملة (6 مراحل بمهام وملفات وتواقيع واختبارات وبوابات خروج) في `docs/IMPLEMENTATION_PLAN.md`.
- **اسم الحزمة:** `com.qusay.netiscontroller` في `app/build.gradle.kts` (namespace/applicationId) وفي `app/src/main/java/com/qusay/netiscontroller/`؛ أي مسار أو مرجع في الوثائق يستخدم هذا الاسم فقط.

---

## 2. قواعد غير قابلة للتفاوض

1. **لا اختراع:** لا endpoint/حقل/enum/أمر كتابة إلا إذا كان مثبتاً في `docs/router-api.md`. ما ليس مدعوماً = «Unavailable» أو مخفي. أي حقيقة جديدة تُكتشف على الراوتر تُوثَّق في `router-api.md` **قبل** استخدامها في الكود.
2. **HTTP 200 ≠ نجاح:** القراءة تنجح فقط إذا حُلّل الجسم إلى JSON متسامح صالح. الكتابة تنجح فقط إذا أعاد `skk_set.cgi` `["SUCCESS"]` أو `["SETTING"]` ثم نجح استطلاع `result.cgi` بـ `["SUCCESS"]` (1 ثانية × 60 كحد أقصى) **ثم** أكدت إعادة القراءة الحالة المطلوبة. غير ذلك = فشل/غير مؤكد.
3. **لا أسرار:** كلمة مرور الراوتر في Android Keystore (AES-GCM) فقط. لا تُسجَّل ولا تُعرض ولا تُصدَّر ولا تُخزَّن في Room/Cache: `password`, `wpaPsk`, `wepKey*`, `wscPin`, `pppPassword`, `pppUsername`, `Cookie`, `Set-Cookie`. **لا `HttpLoggingInterceptor` إطلاقاً.** Learn Mode ينقّي المفاتيح السرية ولا يخزّن على القرص.
4. **الشبكة:** HTTP فقط لعناوين خاصة/محلية/CGNAT/link-local/loopback عبر `StaticHostPolicy` قبل كل طلب؛ ممنوع أي طلب إنترنت عام. لا CIDR غير صالح في `network_security_config.xml`.
5. **الكتابة:** لا كتابة بدون شاشة تأكيد (الحالة الحالية ← الجديدة، الأسرار مقنّعة) + تأكيد صريح. كل كتابة عبر `OperationExecutor` (single-flight). لا حالة «محجوب» إلا من قراءة `app=filter` ناجحة. لا كتابة على الراوتر قبل المرحلة 3.
6. **الحجب المؤقت:** الراوتر لا يملك مؤقت فك حجب؛ الفك يعتمد على WorkManager في الهاتف. الإفصاح إلزامي في نافذة التأكيد. لا يُسجَّل الفك ناجحاً إلا بعد تأكيد القراءة.
7. **البيانات:** لا `fallbackToDestructiveMigration`. ترحيل Room صريح v1→v2 + اختبار ترحيل. البيانات المحلية تنجو من الترقية. لا تُعرض البيانات الوهمية القديمة كحقيقة.
8. **TDD + تحقق حي:** اختبارات وحدة/أداة تفشل أولاً ثم تنجح. الاختبارات الآلية لا تكتب على الراوتر الحقيقي؛ الكتابة الحقيقية اختبار يدوي موثق في بوابات المراحل فقط.
9. **الصدق في التوثيق:** لا يُقال إن ميزة «تعمل» قبل اختبارها على الراوتر الحقيقي. تُحدَّث قائمة «مختبر/غير مختبر» و`docs/TEST_REPORT.md` بعد كل مرحلة.
10. **حدود النطاق:** المرحلة 1 قراءة فقط؛ لا تُضاف ميزة من مرحلة لاحقة قبل موعدها؛ لا ملفات `.opencode` في المستودع؛ لا Mock/Simulated في كود الإنتاج.

---

## 3. حالة المراحل

| المرحلة | الحالة | ملاحظات |
|---|---|---|
| 0 — الاكتشاف والتوثيق | ✅ مكتملة | `router-api.md` + `design.md` + الخطة + هذا الملف (مودَعة في `d000d5d`). لا نقاط مسح قرائي متبقية. |
| 1 — الأساس والقراءة الحقيقية (بدون كتابة) | ✅ مكتملة | 1.1–1.7 + بوابة الخروج الحية (2026-12-28): 67 اختبار وحدة ناجح، 15 اختبار أجهزة ناجح على Xiaomi 23090RA98C (Android 16/MIUI V816)، اختبار حي ناجح على الراوتر (الأدلة والقيم في `docs/TEST_REPORT.md` §3–§4 و`docs/screenshots/`) |
| 2 — الأجهزة/Wi‑Fi قراءة/استهلاك تقديري/تصدير | 🟡 جارية (البرمجيات مكتملة) | 2.1 (`fff5e5c`) و2.2 (`aa76730`) و2.3 (`6e2816e`) و2.4 (`45cba18`) و2.5 (`104a006`) و2.6 (`fce0635`) و2.7 (`efb04c0`) و2.8 مكتملة؛ 160 اختبار وحدة إجمالاً. المتبقي: بوابة الخروج الحية |
| 3 — الحجب/فك + مؤقت + Wi‑Fi كتابة | 🟡 3A و3B منفّذتان برمجياً والتحقق الحي معلّق | 3A: حظر/فك حظر MAC. 3B: معاينة محرّر Wi-Fi الرئيسي + مخطّط الضيف + تحقق قبل وبعد الطلب؛ 193 اختبار وحدة ناجح. بوابات الكتابة مقفلة، واختبارات واجهة Wi-Fi تحتاج تشغيل جهاز أو محاكي؛ لا ادعاء تحقق حي. |
| 4 — خلفية/إشعارات/إضافات متحققة/Learn Mode/نسخ احتياطي/AR-EN | 🟡 4A و4B منفّذتان برمجياً | 208 اختبار وحدة ناجح؛ اختبار الإشعارات على جهاز والتحقق الحي معلّقان والبوابات مقفلة. لم تُنفّذ البنود المتبقية مثل Learn Mode والنسخ الاحتياطي. |
| 5 — صقل/أمان/أداء/APK نهائي/توثيق | 🟡 صقل الإعدادات ومراجعة AR/EN في هذه الجولة | معاينة الواجهة على جهاز وباقي مهام الأمان والأداء والإصدار النهائي خارج نطاق الجولة. |

### المهام بالتفصيل (انظر `docs/IMPLEMENTATION_PLAN.md` لكل خطوة واختبار)

- **المرحلة 1:** 1.1 تبعيات الاختبار وإصلاح إعداد الشبكة · 1.2 `StaticHostPolicy`+`LenientJson`+`Base64Codec` · 1.3 `NetisCgiClient`+نماذج القراءة+`RouterApi` · 1.4 `SecurityManager`+`CredentialStore`+`RouterPreferences`+`GatewayDiscovery`+`SessionManager` · 1.5 Room v2 + `MIGRATION_1_2` + DAOs · 1.6 `RouterRepository` كاش-أولاً + `PollingPolicy` + `NetworkUtils` · 1.7 شاشة الدخول + تبويبات ثلاثية + لوحة القيادة + حذف الطبقة الوهمية · **بوابة خروج على الراوتر الحي**.
- **المرحلة 2:** 2.1 `DeviceMerger`+`DeviceStatusCalculator` · 2.2 `DeviceRepository`+إشعار جديد · 2.3 قراءات wlan/wan_lan/time/filter/qos/sys_log + `WifiEnums` · 2.4 شاشات معلومات الراوتر/Wi‑Fi/الشبكة (قراءة) · 2.5 قائمة الأجهزة وتفاصيلها + اللوحة + صلاحية الإشعارات · 2.6 `UsageIntegrator`+`BillingCycle`+`UsageRepository` · 2.7 شاشة الاستهلاك والمخططات · 2.8 تصدير CSV/PDF · **بوابة خروج**.
- **المرحلة 3:** 3.1 `OperationExecutor` · 3.2 حجب MAC filter + حماية الجهاز المُدار (خطوة 0 تحقق حي إلزامية) · 3.3 الحجب المؤقت WorkManager + استعادة · 3.4 واجهة الحجب + حوار التأكيد + سجل العمليات · 3.5 تعديل Wi‑Fi + تحقق/مصالحة بعد إعادة الاتصال · **بوابة خروج**.
- **المرحلة 4:** 4.1 تحديث خلفي دوري بلا تقدير استهلاك · 4.2 إعدادات الإشعارات/الخلفية · 4.3 QoS (gate) · 4.4 إعادة تشغيل/وقت/NTP/سجل/وضع الفلتر (gate) · 4.5 WPS/ضيف/تشخيص (gate) · 4.6 Learn Mode آمن في قسم المتقدمين · 4.7 نسخ احتياطي/استعادة JSON + مسح سجل بتأكيد · 4.8 AR/EN كامل + RTL + تبديل اللغة · **بوابة خروج**.
- **المرحلة 5:** 5.1 صقل UI/UX ووصولية · 5.2 أداء/دورة حياة/مرونة VPN · 5.3 تدقيق أمني (Manifest/نسخ احتياطي/R8) · 5.4 وثائق نهائية (README, TEST_REPORT, SUPPORTED_FEATURES, KNOWN_LIMITATIONS, INSTALL) · 5.5 APK نهائي + CI + اختبار ترقية · **بوابة خروج نهائية**.

---

## 4. ما أُنجز فعلياً حتى الآن

### git
- **3A — حجب/فك حجب MAC (2026-12-28، برمجياً):** أُضيف `MacFilterOperationGateway` مع تحقق readback واستجابة `SUCCESS`/`SETTING`/`LOCK`، و`OperationsModule` مع `DisabledRouterWriteGate` (لا كتابة حيّة). أُضيفت `RouterRepository.refreshFilter` وحماية عناوين/MAC الراوتر، وربط `DevicesTabViewModel.toggleMacFilter` عبر `OperationExecutor`، وزر cyan سريع داخل `DeviceRow` مع حوار تأكيد عربي/إنجليزي. أُضيف اختبار `RouterRepositoryTest` واختبار Compose للزر، وصُحّحت fixtures/اختبارات gateway لتطابق readback الحقيقي.
- المهمة 2.8 (تصدير CSV/PDF): `ExportModels` (`ExportData`/`ExportOperationRow`)، `CsvExporter` (RFC 4180، BOM، CRLF، تهريب الاقتباسات/الفواصل/الأسطر الجديدة، null خلية فارغة، رؤوس AR/EN حسب اللغة)، `PdfReportBuilder` (`reportLines` + `build` بـ `PdfDocument`/`StaticLayout` بدعم RTL وA4 متعدد الصفحات)، `ExportFileWriter` (SAF)، `ExportRepository.collect` (أجهزة + استهلاك تقديري + سجل عمليات + موديل/إصدار من `router_snapshots` فقط بلا لمس `SecurityManager` أو `RouterPreferences`)، `ExportViewModel` + `ExportSection` في `UsageScreen` و`SettingsScreen` عبر `CreateDocument` مع رسالتي «تم الحفظ»/«فشل الحفظ»، نصوص AR/EN، اختبارات `CsvExporterTest` (8) و`PdfReportBuilderTest` (4) و`PdfReportBuilderInstrumentedTest`، وإجمالي اختبارات الوحدة 160.
- `efb04c0`: المهمة 2.7 (شاشة الاستهلاك التقديري: `UsageAggregator`+`DailyUsage`، `UsageViewModel`/`UsageUiState`/`UsageRangeOption`، `UsageChart` Canvas بأعمدة وفجوات، `UsageContent`/`UsageScreen` مع شرائح المجالات ودورة الفاتورة وDatePicker المخصص، بطاقة «استهلاك اليوم — تقديري» في اللوحة وربطها في `DevicesTabViewModel` و`RouterApp`، `Formatters.bytes`، نصوص AR/EN، واختبارات `UsageAggregatorTest`/`UsageViewModelTest`/`UsageScreenContentTest`، وإجمالي اختبارات الوحدة 148).
- `fce0635`: المهمة 2.6 (محرّك الاستهلاك التقديري من `conn_speed`: `SpeedSample`/`BucketDelta`/`DateRange`/`UsageSummary` + `UsageIntegrator` + `BillingCycle` + `UsageStore`/`RoomUsageStore` + `UsageRepository` + `AppSettings.billingCycleStartDay` + ربط `UsageRepository` بـ `RouterRepository` و`ZoneId`/`UsageStore` في DI + اختبارات الوحدة `UsageIntegratorTest`/`BillingCycleTest`/`UsageRepositoryTest`/`RouterPreferencesTest`/`RouterRepositoryUsageTest`، وإجمالي اختبارات الوحدة 134).
- `6751ddc` على `main` (ووسم `v1.0.0`): إصلاحات Compose + `.gitignore` + أيقونات Netis + صلاحية `contents: write` لمهمة الإصدار في CI.
- `d000d5d`: إعادة تسمية الحزمة إلى `com.qusay.netiscontroller` + إضافة `docs/` + إتمام المهمة 1.1.
- `920410a`: المهمة 1.2 (`StaticHostPolicy` + `LenientJson` + `Base64Codec` + الاختبارات).
- `8a73d2c`: المهمة 1.3 (`NetisCgiClient` + `NetisRouterApi` + النماذج + fixtures حيّة منقّاة + الاختبارات).
- `194773b`: المهمة 1.4 (`SecurityManager` AES-GCM + `CredentialsStore` + `RouterPreferences` + `GatewayDiscovery` + `SessionManager` + الاختبارات، واختبار أداة لـ `SecurityManager`).
- `99a70d6`: المهمة 1.5 (Room v2 + `MIGRATION_1_2` + DAOs + مخططان 1/2 + `MigrationTest` و`DaoTest`).
- `67e7409`: الممتان 1.6 + 1.7 (Repository كاش-أولاً + `PollingPolicy` + `NetworkUtils` + `AppViewModel` + شاشة الدخول + تبويبات ثلاثية + `DashboardSection` + نصوص AR/EN + حذف الطبقة الوهمية وRetrofit والخدمات القديمة).
- `417f4f5`: تحديث `docs/WORK_STATUS.md` و`README.md` وإضافة `docs/TEST_REPORT.md`.
- `104a006`: المهمة 2.5 (قائمة الأجهزة + البحث + التفاصيل + حوار التسمية/التصنيف/الأيقونة محلياً + `NotificationPermissionEffect` + عدّادات اللوحة + `displayName` nullable + دمج الأجهزة في `RouterRepository`).
- `45cba18`: المهمة 2.4 (توسيع `RouterRepositoryState` + `refreshTick(now, force)` بفواصل زمنية + `refreshQos`/`refreshSysLog` + `SettingsViewModel` + شاشات Router Info / Wi‑Fi / Network القراءة فقط + مسارات + نصوص AR/EN + اختبارات).
- `6e2816e`: المهمة 2.3 (`WlanData`/`WanLanData`/`TimeData`/`FilterData`/`QosData`/`SysLogData` + `readWlan/readWanLan/readTime/readFilter/readQos/readSysLog` + `WifiEnums` + fixtures حية منقّاة + §2.13 في `router-api.md`).
- `aa76730`: المهمة 2.2 (`DeviceRepository` + `DeviceEventNotifier`/`AndroidDeviceNotifier` + قناة `new_devices` + إعداد `newDeviceNotifications` + اختباراتها).
- `fff5e5c`: المهمة 2.1 (`DeviceModels`/`DeviceMerger`/`DeviceStatusCalculator` + اختباراتها).
- `e3998ca`: بوابة خروج المرحلة 1 الحية (2026-12-28) + إصلاحات اكتُشفت حياً: عرض الموديل/الإصدار على شاشة الدخول من الاكتشاف، الحفاظ على `deviceName` عند تحديث `routerState`، إعادة المحاولة تلقائياً عند عودة الشبكة بعد تشغيل بارد بلا شبكة، وإصلاح `return@Column` المبكر في Compose؛ مع اختبار `loginShowsDetectedRouterIdentity` واختبار وحدة `deviceName`، ولقطات `docs/screenshots/`، وتحديثات `docs/TEST_REPORT.md` و`docs/router-api.md`.

### التوثيق (المرحلة 0)
- `docs/router-api.md`: البروتوكول، القراءات الحية، أوامر الكتابة من JS، مصفوفة القدرات، البنود المفتوحة.
- `docs/design.md`: التصميم المعتمد (عربي) — §1–16.
- `docs/IMPLEMENTATION_PLAN.md`: الخطة التفصيلية للست مراحل.
- `docs/WORK_STATUS.md`: هذا الملف.

### حقائق الراوتر المؤكدة (حيّة)
- الراوتر: `http://192.168.1.1`، الشبكة المنزلية (PC: `192.168.1.105`)، `vender=NETIS`, `model=WF2409E`, `version=WF2409E-V4.0.1.4296`, `ax_support=0`.
- قراءة CGI: `POST /cgi-bin/skk_get.cgi` form `mode_name=skk_get&wl_link=0&app=<app>` مع `X-Requested-With: XMLHttpRequest` و`Referer: http://<router>/index.html`. التطبيقات المتحققة (مسح عميق حي 2026-12-28، 33 قيمة `app=`): `routerState`, `routerInfo`, `wlan`, `wan_lan`, `filter`, `qos`, `time`, `mode`, `sys_log`, `base`, `diagnostic` (خامل: `{"result":"The Router is ready."}`), `dhcpInfo`, `iptv`, `pingWatchdog`, `portMapping`, `ddns` (يحتوي كلمة مرور — سر، لا يُكاش)، `remoteACL`, `vpn`, `igmp`, `tr069` (وحدة مخفية؛ القراءة فيها أسرار — لا تُكاش)، `rebootSchedule`, `upgrade`. GET فارغ الجسم: `easymesh`, `multiple_ssid`, `advance`, `upnp`, `remote_access`, `ovpn`, `schedule`, `address_reservation`, `wan`, `lan`, `modem`, `status` (set-only أو تحتاج معاملات — القراءة من تطبيقات أخرى). جرد الوحدات الحي من `module_list.js`: `single_freq=true`, `reboot_time=90`, `model=WF2409E`؛ وحدة `restart` مخفية في القائمة (`display:false`) رغم وجود صفحتها.
- كتابة: `POST /cgi-bin/skk_set.cgi` (`mode_name=skk_set&wl_link=0&app=...`)، ثم متابعة `POST /cgi-bin/result.cgi` (جسم فارغ) 1 ثانية × 60 عند `["SETTING"]`. `["LOCK"]` = مشغول. استجابة HTML تعني جلسة منتهية/غير مُصادَق.
- تسجيل الدخول: `POST /cgi-bin/login.cgi` بحقل `password=<Base64>` فقط (لا اسم مستخدم)؛ النجاح = العنصر الأول `"SUCCESS"` + قراءة `routerState` ناجحة + `passwd != "0"`. `passwd=0` = كلمة مرور أولية تُعيَّن من واجهة الراوتر (لا تنفيذ تلقائي حالياً).
- الاستجابات تحتوي فواصل JSON زائدة؛ حقول كثيرة Base64 (ssid, wpaPsk, arp_host_name, comment, pppUsername, pppPassword, ntpTimeZone)؛ `"Kg=="` = `*` (اسم غير مسمى).
- `wpaPsk` في استجابة `app=wlan` **مؤكد Base64 حياً (2026-12-28)**: الفتحة 0 الرئيسية ترجع قيمة Base64 طولها 20 حرفاً تفك إلى 15 بايت مطبوعة؛ الفتحات الضيف المعطلة ترجع فارغاً.
- `diagnose.html` (جلب 2026-12-28 مع جلسة المتصفح): `diagnose_type` راديو `id=ping value=1` (محدد افتراضياً) = Ping، و`id=trace_router value=2` = Tracert؛ النموذج `#diagnose_frm`، حقل الهدف `#ip` (`maxlength=31`).
- `access_control.html` (جلب 2026-12-28 مع جلسة المتصفح): `mac_filter_status` `value=1` (id `mac_filter_enable`) = Enable و`value=0` (id `mac_filter_disable`) = Disable؛ `mac_filter_mode` `value=0` (id `mac_filter_mode_deny` — رفض افتراضي = Whitelist) و`value=1` (id `mac_filter_mode_permit` — سماح افتراضي = Blacklist)؛ نفس الزوجين 0/1 مستخدم في `ip_filter_mode`/`dns_filter_mode`/`ipv6_filter_mode`.
- نسخ الصفحتين المحميتين محفوظة في أدلة PC المؤقتة: `...\Temp\opencode\router_web\access_control.html` و`diagnose.html` (لا تحتوي أسراراً).
- لقطة حية: WAN `172.20.0.194/32` عبر `172.20.0.1`، DNS `8.8.8.8`/`8.8.4.4`، WAN MAC `30:07:5c:49:1b:c8`، `connected=1`، LAN `192.168.1.1/24`، DHCP `192.168.1.100–200`، lease 86400؛ `routerInfo`: CPU/RAM (`cpu`/`mem`)، `deviceName=Netis-WF2409E`، uptime ~392,114 ثانية.
- `wlan`: 6 فتحات؛ slot 0 رئيسية `Elia110` (b64 `RWxpYTExMA==`) WPA2-PSK(4)، b/g/n(11)، channel=0(تلقائي؛ الفعلي `st_channel=3`)، width=1(40M)، `broadSSID=0` مرئي، `wlanEnabled=1`، `wscEnabled=1`؛ الفتحات 1–4 ضيف `netis-VIP` معطلة؛ الفتحة 5 (راديو ثانٍ) معطلة → لا 5GHz. 4 عملاء في `apLinkList` (RSSI + tx/rx packets + host + ssid b64).
- `filter`: `macFilterEnabled=1`, `macFilterMode=1`, عنصران deny (`rule=0`, `day=127`, `time=all`). تعيين الوضع مُثبت بالأدلة (ترتيب تسميات اللغة `[Enable,Disable,Whitelist,Blacklist]` + منطق JS + الحالة الحية): ‏`enabled`: ‏1=Enable/0=Disable؛ ‏`mode`: ‏0=Whitelist/1=Blacklist؛ وقيم القاعدة `0`=Prohibit/‏1=Allow من قوائم اللغة. المتبقي: تأكيد `value=` الحرفي من HTML المحمي بعد تسجيل دخول المتصفح.
- `qos`: مفعّل، 5 قواعد (ceil ‏50/100 و50/50). **الوحدات Mbps مؤكدة حياً** (تسمية `"(Mbps)"` في ملف لغة صفحة QoS + إرسال خام بلا تحويل + قيم القواعد الحية). الإجماليان العالميان `qosSpeed_up/down=0` حالياً.
- `conn_speed`: تقدير لحظي مشترك لسرعة WAN بالبايت/ثانية (لا تفريق رفع/تنزيل، لا عدادات بايتات).
- غير مدعوم/غير موجود: الحرارة، DSL/ألياف، استهلاك/سرعة/مدة لكل جهاز (فقط حزم Wi-Fi tx/rx)، مؤقت حجب على الراوتر، WPA3.
- تسجيل الخروج **محلول حياً** من `header.js` ‏(`signOut`): ‏`POST /cgi-bin/login_exit.cgi` بحقلين فقط `app=exit&wl_link=0`، والنجاح = العنصر الأول `"SUCCESS"` (لم يُنفَّذ أثناء المسح القرائي).

---

## 5. غير مُتحقق / يحتاج قراراً أو اختباراً حياً (لن يُبنى عليه كود قبل إثباته)

- [ ] **صيغ الكتابة كلها:** لم يُنفَّذ أي `skk_set.cgi` بعد. يجب في المرحلة 3 (خطوة 0 من 3.2) إثبات: `macFilterMode` (1=blacklist؟)، شكل استجابة `skk_set` (`SUCCESS` مباشرة أم `SETTING` ثم `result.cgi`)، `id=macFilterNum` عند الإضافة، صيغة `del`.
- [x] **ترميز `wpaPsk`** في استجابة `app=wlan`: **مؤكد Base64** (قراءة حية 2026-12-28: قيمة Base64 طولها 20 حرفاً → 15 بايت مطبوعة؛ الفتحات المعطلة فارغة). موثّق في `router-api.md` §1.
- [x] **حقول `login_exit.cgi`**: محلولة من `header.js` (POST `login_exit.cgi` بحقلَي `app=exit&wl_link=0`، النجاح `data[0]=="SUCCESS"`) — §1 في `router-api.md`. لم تُنفَّذ أثناء المسح القرائي.
- [x] **`js_time_setting.js`**: قائمة حقول `app=sys_time` الكاملة وصيغة المنطقة الزمنية مستخرجة وموثّقة في `router-api.md` §3.13.
- [x] **`diagnose_type`** (ping/tracert/...): **محلولة** — `1`=Ping، `2`=Tracert من `diagnose.html` المسجَّلة (قراءة فقط 2026-12-28) — `router-api.md` §2.11/§3.11.
- [x] **قيم `value=` الحرفية** لراديوهات `mac_filter_status`/`mac_filter_mode`: **مؤكدة** من `access_control.html` المسجَّلة (`1`=Enable/`0`=Disable؛ `0`=whitelist/`1`=blacklist) — §3.5. لا ترجيح متبقٍ.
- [ ] **WPS/الضيف/الـ QoS:** صيغ `app=` وبوابات التحقق غير مثبتة بعد → `VerificationGate` = false افتراضياً وتُخفى الميزة إن لم تُثبت.
- [x] **وحدات QoS**: مؤكدة حياً = Mbps (`router-api.md` §2.6).
- [~] **جلسة `login.cgi` والكوكيز:** تسجيل الدخول الحقيقي نجح من التطبيق بكلمة المرور فقط على الهاتف (بوابة 1، 2026-12-28)، والفشل يعيد `["21"]` (موثّق في `router-api.md`). القراءات نجحت دون كوكيز بينما `index.html` يعيد 302 إلى `login.html`. انتهاء الجلسة مُختبر آلياً فقط ولم يُعَد إنتاجه حياً.
- [ ] **HAR #2** غير مطلوب حالياً (قرار المستخدم: المتابعة بما لدينا واختبار الكتابة على الراوتر في المرحلة 3).

---

## 6. بيئة البناء والاختبار

- المسار: `D:\AGENTS PROJECTS\APPS\wifi router`
- JDK 17: `C:\Users\qusay\.gradle\jdks\eclipse_adoptium-17-amd64-windows.2`
- `ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk`
- Gradle wrapper 8.2، AGP 8.2.2، Kotlin 1.9.22، compileSdk 34، minSdk 26، Compose BOM 2024.02.00 (compiler 1.5.8)، Hilt 2.50، Room 2.6.1، DataStore 1.0.0، WorkManager 2.9.0، OkHttp 4.12.0.
- توجد الآن `app/src/test` و`app/src/androidTest`؛ سكربتات الاختبار تستخدم `InMemoryPreferencesDataStore` لأن DataStore الملفّي لا يعيد تسمية ملف موجود على Windows JVM.
- أمر البناء:
```powershell
$env:JAVA_HOME = "C:\Users\qusay\.gradle\jdks\eclipse_adoptium-17-amd64-windows.2"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
.\gradlew.bat testDebugUnitTest assembleDebug --console=plain
```
- أدلة مؤقتة على PC (ليست في المستودع): `C:\Users\qusay\AppData\Local\Temp\opencode\router_web\` (JS/HTML الراوتر)، `...\har_out\` (استخراج HAR #1)، `...\router_reads\*.txt` (قراءات حية **تحتوي أسراراً — لا تُشارك/لا تُرفع**).

---

## 7. الخطوة التالية فوراً (لأي جلسة جديدة)

1. اقرأ هذا الملف ثم `docs/TEST_REPORT.md` ثم `docs/IMPLEMENTATION_PLAN.md` ثم `docs/router-api.md` (عند الحاجة `docs/design.md`).
2. **تحقّق على الهاتف من تصحيحي الواجهة:**
   - [ ] في `DevicesTabScreen` أصبحت اللوحة والبحث والأجهزة ضمن `LazyColumn` واحدة بدل تثبيت اللوحة فوق قائمة ضيقة. مرّر من اللوحة إلى آخر جهاز، جرّب البحث وفتح التفاصيل، ثم ارجع إلى أعلى اللوحة.
   - [ ] في بطاقة `Router Information` اختُصر نص الحرارة إلى `غير مدعوم` / `Not supported`. تأكد من ظهوره كاملاً باللغتين.
3. **المرحلة 2:** أكمل بوابة الخروج وفق `docs/IMPLEMENTATION_PLAN.md`، بما فيها اختبارات الجهاز `connectedDebugAndroidTest` وخصوصاً `DevicesScreensContentTest` و`UsageScreenContentTest` و`PdfReportBuilderInstrumentedTest`، والفحص الحي والتصدير عبر SAF واللقطات. راعِ أثر إزالة التطبيق على البيانات قبل تشغيل اختبارات الجهاز (البند 6).
4. بعد كل مهمة: `git commit` + تحديث هذا الملف (قسم الحالة + آخر مهمة مكتملة).
5. **لا تبدأ المرحلة 3 (أي كتابة) قبل إثبات صيغ الكتابة على الجهاز وتسجيلها في `router-api.md`.**
6. ملاحظة بيئة اختبار الأجهزة: على MIUI `V816` يجب منح `adb shell cmd appops set com.qusay.netiscontroller 10021 allow` بعد كل إعادة تثبيت لتشغيل اختبارات Compose UI، و`connectedDebugAndroidTest` يُزيل التطبيق بعد الجولة (تفاصيل في `docs/TEST_REPORT.md` §3).

### آخر مهمة مكتملة
- **4B + صقل الإعدادات (التنفيذ المحلي):** مراقبة دورية للقراءة فقط، تنبيه يومي تقديري، مراجعة AR/EN؛ راجع الملخّص أعلاه للقيود والفحوص المنفّذة.
- **4A — أدوات الراوتر وصقل واجهة Netis (التنفيذ المحلي):** راجع ملخص 4A أعلاه. لا تحقق حي ولا تفعيل للكتابة.
- **3B — إعدادات Wi-Fi (التنفيذ المحلي):** `WifiSettings` و`WifiOperationGateway` و`WifiSettingsEditor`، راجع ملخص 3B أعلاه. التطبيق الفعلي على الراوتر واختبارات Compose التشغيلية غير متحققَين.
- **2.8 — تصدير CSV/PDF (أجهزة/سجل عمليات/استهلاك تقديري)**: `CsvExporter` يصدّر ثلاثة ملفات RFC 4180 مع BOM و`\r\n` وتهريب الفواصل/الاقتباسات/الأسطر الجديدة وخلية فارغة لـ `null` ورؤوس عربية/إنجليزية حسب اللغة؛ `PdfReportBuilder` يبني تقريراً عربياً/إنجليزياً بـ `PdfDocument` + `StaticLayout` مع RTL وتنبيه «قيمة تقديرية والفجوات غير محسوبة» ورقماً/موديل/إصداراً بلا أي أسرار؛ `ExportRepository.collect` يجمع الأجهزة والاستهلاك وسجل العمليات من المستودعات/الـ DAOs ويقرأ الموديل/الإصدار من `router_snapshots` فقط دون `SecurityManager` أو `RouterPreferences`؛ `ExportViewModel` + `ExportSection` في شاشتي الاستهلاك والإعدادات عبر SAF `CreateDocument` مع «تم الحفظ» / «فشل الحفظ» وإلغاء SAF صامت؛ اختبارات `CsvExporterTest` (8) و`PdfReportBuilderTest` (4) و`PdfReportBuilderInstrumentedTest` (لم يُشغَّل على جهاز بعد).
- **2.7 — شاشة الاستهلاك (تقديري) والمخططات والمجالات ودورة الفاتورة** (`efb04c0`): `UsageAggregator.daily` يوزّع الدلاء على الأيام المحلية داخل `[start, endExclusive)` ويجعل اليوم بلا دلاء `null` (وليس صفراً) مع نسبة تغطية محسوبة بطول اليوم الحقيقي (23/25 ساعة لأيام DST) ومقصوصة 0..1؛ `UsageViewModel` يحسب `LAST_7/30/60` و`CURRENT_CYCLE` (من `billingCycleStartDay` المحفوظ) و`CUSTOM` (تواريخ شاملة → `[start, end+1)`)، ويرفض يوم دورة خارج 1..31؛ `UsageScreen`/`UsageContent` يعرض لافتة التقدير الصريحة وشرائح المجالات الخمس وبطاقة دورة الفاتورة وحوارها مع تحقق 1..31، ومخطط `UsageChart` Canvas بدون مكتبات (أعمدة LTR للأيام ذات البيانات مع فجوات للأيام الفارغة)، وتفاصيل يومية تعرض «لا توجد بيانات» لليوم بلا بيانات، وحالة «لا توجد عينات» بلا مخطط أو أصفار؛ بطاقة اللوحة «استهلاك اليوم — تقديري» من `observeSummary(lastDaysRange(1))` مع «لا توجد عينات بعد» عند غياب الدلاء؛ `Formatters.bytes`؛ 7 اختبارات `UsageAggregatorTest` و6 `UsageViewModelTest` واختبار `FormattersTest` الجديد و`UsageScreenContentTest`. لم يُشغَّل اختبار `UsageScreenContentTest` على جهاز بعد.
- **2.6 — محرّك الاستهلاك التقديري من `conn_speed` + دورة الفاتورة** (`fce0635`): `UsageModels` (`SpeedSample`/`BucketDelta`/`DateRange`/`UsageSummary`)؛ `UsageIntegrator` يدمج القراءات المتتالية داخل `1_000`..`10_000ms` (فجوة أكبر = تُهمَل لا تُحسب صفراً) ويقسّم عند حدود الساعة المحلية بالمنطقة الزمنية ويقرّب البايتات كعدد صحيح ويدمج الأجزاء في نفس الدلو؛ `BillingCycle` (`cycleRange` بقصّ اليوم لآخر الشهر وبداية الشهر التالي، و`lastDaysRange` 7 أيام شاملة اليوم)؛ `UsageStore`/`RoomUsageStore` (قراءة الدلاء `[from, to)` عبر `observeBuckets(from, toExclusive - 1)` وحفظ `upsertBucket` داخل معاملة)؛ `UsageRepository` (`recordSpeedReading`: يمسح الجلسة عند عدم توفر قراءة أو قيمة سالبة، ويحسب الدلتا من العينة السابقة ويحفظ العينة الجديدة؛ `breakSession`؛ `observeBuckets`؛ `observeSummary` مع `coverageRatio` مقصوصة 0..1؛ `clearAll`)؛ `AppSettings.billingCycleStartDay = 1` مع التحقق `1..31`؛ ربط `ZoneId`/`UsageStore`/`UsageRepository` في DI واستدعاء `recordSpeedReading` بعد نجاح `routerState` و`breakSession` عند فشله وعند تسجيل الخروج؛ 22 اختبار وحدة جديداً (134 إجمالاً).
- **2.5 — قائمة الأجهزة وتفاصيلها وتسميتها محلياً + عدّادات اللوحة + صلاحية الإشعارات** (`104a006`): `DeviceCategory`/`DeviceIcon` و`KnownDeviceView.displayName` nullable (UI تستخدم «جهاز غير مسمى»)؛ `RouterRepository.refreshTick` يبني `RouterOwned` (WAN MAC/WAN/LAN/NIC MACs + wlan slots + LAN/WAN IPs) ويمرّر عملاء Wi‑Fi من آخر `WlanData` ثم `DeviceMerger.merge` → `DeviceRepository.sync`؛ `DevicesTabScreen` (لوحة القيادة + بحث بالاسم/IP/MAC + قائمة)؛ `DeviceDetailScreen` (IP/MAC/النوع/SSID/RSSI/حزم tx/rx + 4 حقول «Unavailable» + حوار تعديل محلي)؛ إخفاء شريط التبويبات في `device/{mac}`؛ `NotificationPermissionEffect` (طلب مرة واحدة على Android 13+ بعد الدخول)؛ عدّادات اللوحة (متصل/غير متصل/قديم/قواعد المنع من `filter`)؛ نصوص AR/EN؛ 3 اختبارات وحدة جديدة (112) و`DevicesScreensContentTest` يترجم (3 اختبارات).
- **2.4 — توسيع `RouterRepository` + شاشات معلومات الراوتر/Wi‑Fi/الشبكة** (`45cba18`): `SnapshotKey.INFO` و`RouterRepositoryState` الموسّع (info/wanLan/wlan/filter/time/qos + `lastAuxError`)؛ `refreshTick(now, force)` يقرأ `routerState` كل tick ثم info/30s وwlan/15s وfilter/15s وwan_lan+time/60s، وفشل القراءة الثانوية لا يفشل الـ tick ويُبقي الكاش؛ `refreshQos` يخزّن QOS، `refreshSysLog` بلا كاش؛ `AppViewModel` يستخدم `refreshTick` و`refreshNow(force=true)`؛ شاشات `RouterInfoContent`/`NetworkContent`/`WifiContent` عديمة الحالة (قراءة فقط، الحرارة/الألياف/DSL = Unavailable، الفتحة 6/5GHz غير معروضة، أي قيمة غير معروفة = Unavailable) + `SettingsScreen` كقائمة + مسارات `settings/router-info|wifi|network` + نصوص AR/EN؛ 6 اختبارات وحدة جديدة (109) + اختبار Compose `ReadScreensContentTest` يترجم (4 اختبارات).
- **2.3 — قراءات Wi‑Fi/WAN‑LAN/الوقت/الفلتر/QoS/سجل النظام + `WifiEnums`** (`6e2816e`): نماذج قراءة آمنة بلا أي حقل سري، دوال `readWlan/readWanLan/readTime/readFilter/readQos/readSysLog` بنفس `skk_get`، فك Base64 لـ SSID/timezone/comment، فتحات wlan مع الراديو والعملاء، و`WifiEnums` تقبل القيم المؤكدة فقط (0/2/4/6، 1/2/8/3/10/11، 0/1، 0→Auto و1..13→Fixed)؛ 6 fixtures حية منقّاة + 14 اختباراً جديداً (103 إجمالاً).
- **2.2 — `DeviceRepository` + التتبع + إشعار الجهاز الجديد** (`aa76730`): `sync` يدمج قائمة `MergedClient` مع Room (`devices` + `device_observations` بحد 5 دقائق و7 أيام)، يحفظ `firstSeen`/الحقول المخصصة، يضع الغائبين OFFLINE دون حذفهم، يخزّن `SnapshotKey.DEVICES` بلا بيانات حساسة (عدد فقط)، ويشعر مرة واحدة للأجهزة الجديدة عبر قناة `new_devices` مع احترام الإعداد والصلاحية؛ `updateMetadata` يحول الفراغ إلى null؛ 9 اختبارات جديدة (89 إجمالاً).
- **2.1 — `DeviceMerger` + `DeviceStatusCalculator`** (`fff5e5c`): تطبيع MAC والتحقق من unicast ورفض البث/multicast/الصفر، دمج ARP+Wi‑Fi بلا تكرار مع تفضيل اسم ARP غير المجهول وحفظ `commentRawB64` واستبعاد MAC/IP الراوتر، ترتيب ثابت، `isRandomizedMac`، وحالات ONLINE/OFFLINE/STALE بحد 24 ساعة؛ 13 اختباراً ناجحاً (إجمالي الوحدة 80).
- **بوابة خروج المرحلة 1 على الراوتر الحي** (2026-12-28): نجحت كل بنود البوابة عدا مسار انتهاء الجلسة (مُختبر آلياً فقط)؛ القيم الحية ومطابقة PC والأوقات واللقطات في `docs/TEST_REPORT.md` §4. إصلاحات حية: هوية الاكتشاف على شاشة الدخول، `deviceName`، إعادة الاتصال بعد تشغيل بارد بلا شبكة، وإصلاح `return@Column` في Compose.
- **1.7 — شاشة الدخول + هيكل التبويبات الثلاثة + لوحة القيادة + حذف الطبقة الوهمية** (commit `67e7409`): `AppViewModel`، `RouterApp`/`RouterAppContent`، `LoginScreen` (حقل كلمة مرور واحد + تذكرني + حوار تغيير العنوان + حالة `NeedsInitialPassword`)، `DashboardSection`، `UsageScreen`/`SettingsScreen` نائبان صادقان، `Formatters`، نصوص AR/EN، وحُذفت `data/api/` و`worker/` و`RouterViewModel`/`DevicesScreen` وRetrofit وأُزيلت صلاحيات/خدمة المراقبة القديمة.
- **1.6 — `RouterRepository` كاش-أولاً + `PollingPolicy` + مراقبة الشبكة** (في `67e7409`): `Clock`/`AppModule`، `RouterSnapshotStore`، `RouterRepository` (single-flight، دمج CPU/RAM عند نجاح `routerInfo` فقط، حفظ snapshot آمن بلا أسرار)، `NetworkUtils.observeNetworkChanges`، اختبارات `PollingPolicyTest` و`RouterRepositoryTest`.
- **1.5 — Room v2 + `MIGRATION_1_2` + DAOs** (`99a70d6`).
- **1.4 — `SecurityManager` + `CredentialStore` + `RouterPreferences` + `GatewayDiscovery` + `SessionManager`** (`194773b`).
- **1.3 — `NetisCgiClient` + نماذج القراءة + `RouterApi`** (`8a73d2c`).
- **1.2 — `StaticHostPolicy` + `LenientJson` + `Base64Codec`** (`920410a`).
- **1.1 — اعتماديات الاختبار وإصلاح إعداد الشبكة** (`d000d5d`).

### التحقق الأخير (2026-12-28)
- تحقق 3A: `.\gradlew.bat testDebugUnitTest` → **BUILD SUCCESSFUL**؛ تقرير Gradle: **181 tests، 0 failures، 0 errors، 0 skipped**. لا يوجد أي اتصال أو أمر كتابة إلى `192.168.1.1`.
- تحقق ترجمة اختبارات Android: `.\gradlew.bat assembleDebugAndroidTest` → **BUILD SUCCESSFUL**. لم يُشغَّل `connectedDebugAndroidTest` في هذه الجولة.
- فحص تعديلات الدخول والواجهة: `testDebugUnitTest assembleDebug assembleDebugAndroidTest` نجح على Windows (164 اختبار وحدة، 0 فشل، 0 خطأ، 0 تخطٍ). بُني تطبيق التصحيح وملف APK للاختبارات؛ لم يُشغَّل أي اختبار أجهزة في هذه الجولة ولم يُرسل أي أمر كتابة للراوتر.
- `./gradlew.bat testDebugUnitTest assembleDebug assembleDebugAndroidTest` → **BUILD SUCCESSFUL** (160 اختبار وحدة في 26 مجموعة، 0 فشل، 0 خطأ؛ `assembleDebug` و`assembleDebugAndroidTest` ناجحان).
- ملاحظة صدق: نتائج 2.7 و2.8 أعلاه اختبارات وحدة JVM وترجمة Compose UI وبناء APK فقط؛ لم يُنفَّذ بعد اختبار حي على الراوتر لمحرّك الاستهلاك ولا تشغيل اختبارات الأجهزة الجديدة (`UsageScreenContentTest`/`PdfReportBuilderInstrumentedTest`) ولا تصدير فعلي إلى SAF على الهاتف (تأتي في بوابة خروج المرحلة 2).
- `./gradlew.bat connectedDebugAndroidTest` على Xiaomi `23090RA98C` (Android 16/MIUI V816) أُجري في بوابة المرحلة 1 → **BUILD SUCCESSFUL** (15 اختبار أجهزة، 0 فشل؛ مع منح `appops 10021` بعد إعادة التثبيت) ولم يُعَد في 2.6.
- بوابة خروج المرحلة 1 على الراوتر الحي `192.168.1.1` → ✅ اجتازت (تفاصيل وأدلة في `docs/TEST_REPORT.md` §4).
- فحص خلو الكود من `netcore_get`/`netcore_set`/`HttpLoggingInterceptor`/`Level.BODY` → لا نتائج.
- تفاصيل النتائج في `docs/TEST_REPORT.md`، وقائمة «مختبر/غير مختبر» في `README.md`.

### المهمة التالية
- شغّل `RouterToolsContentTest` على جهاز أو محاكي معزول، وعاين الوضعين الفاتح والداكن وRTL. أبقِ `@ToolsWrites` مقفلة حتى موافقة مستقلة وتحقّق منفصل لكل أمر.
0. تشغيل `WifiSettingsEditorTest` على محاكي أو جهاز معزول من دون كتابة للراوتر وتوثيق النتيجة، ثم مراجعة بوابات Wi-Fi الرئيسية والضيف كلٌّ على حدة قبل أي تفعيل وبموافقة مستقلة.
1. **إكمال بوابة خروج المرحلة 2 على الهاتف والراوتر الحي** وفق `docs/IMPLEMENTATION_PLAN.md`، مع توثيق النتائج في `docs/TEST_REPORT.md`.
2. **بعد موافقة مستقلة فقط:** إثبات صيغ كتابة MAC filter على الراوتر الحي بشكل قابل للاسترجاع، ثم تحديث `docs/router-api.md`؛ بعدها فقط يمكن تفعيل `RouterWriteGate`.
3. بعد بوابة التحقق الحي، متابعة 3.3 (المؤقت والاستعادة) ثم 3.4/3.5 وبوابة خروج المرحلة 3.
