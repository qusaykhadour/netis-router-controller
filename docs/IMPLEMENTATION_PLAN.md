# Netis WF2409E — خطة التنفيذ التفصيلية

> **لمنفّذ الخطة (وكيل جديد):** اقرأ أولاً `docs/WORK_STATUS.md` ثم `docs/router-api.md` ثم `docs/design.md` ثم هذه الخطة. استخدم مهارة `executing-plans` (أو `subagent-driven-development` عند الحاجة). لا تبدأ أي كتابة على الراوتر قبل المرحلة 3. بعد كل مهمة: حدّث `docs/WORK_STATUS.md` واعمل commit. بعد كل مرحلة: نفّذ بوابة الخروج على الراوتر الحقيقي، سجّل الدليل في `docs/TEST_REPORT.md`، وحدّث قائمة «مختبر/غير مختبر»، ثم أبلغ المستخدم.

**الهدف:** تطبيق أندرويد أصلي (Kotlin + Jetpack Compose) يتصل فعلياً براوتر Netis WF2409E (`WF2409E-V4.0.1.4296`) عبر واجهة CGI الحقيقية، بلا بيانات وهمية، مع تأكيد وتحقق لكل عملية كتابة.

**المعمارية:** OkHttp + عميل CGI (`NetisCgiClient`) + محلل JSON متسامح + `RouterApi` بأنواع مُشتقّة من الاستجابات الحقيقية + Room للكاش والسجل (بدون ترحيل مُدمِّر) + Hilt + Compose + WorkManager، وكل كتابة تمر عبر `OperationExecutor` (single-flight → `skk_set.cgi` → متابعة `result.cgi` → إعادة قراءة → مقارنة → سجل).

**التقنيات الحالية:** Kotlin 1.9.22، AGP 8.2.2، Gradle 8.2، JDK 17، Compose BOM 2024.02.00 (compiler 1.5.8)، Hilt 2.50، Room 2.6.1، OkHttp 4.12.0، WorkManager 2.9.0، DataStore 1.0.0، Gson 2.10.1 (يُضاف صراحةً). تُزال Retrofit و`logging-interceptor` عند حذف الطبقة الوهمية. الاختبارات: JUnit4 + MockWebServer + coroutines-test + Turbine + Room/Work testing + Compose UI test.

**المواصفات المرجعية (تُقرأ مع الخطة):**
- `docs/design.md` — التصميم المعتمد من المستخدم (المصدر الوظيفي).
- `docs/router-api.md` — **المرجع الوحيد المسموح** لأي endpoint/حقل/قيمة enum/أمر كتابة (مبني على الراوتر الحي + JS الخاص به).

**المسار المختار:** المسار A — البناء على المشروع الحالي مع استبدال الطبقة الوهمية والشاشات مرحلة بمرحلة.

**اسم الحزمة:** `com.qusay.netiscontroller` (namespace + applicationId في `app/build.gradle.kts`، وجميع مسارات المصدر والاختبارات تحت `com/qusay/netiscontroller`). غُيِّر قبل المرحلة 1؛ لا يُستخدم أي اسم حزمة قديم في الكود أو الوثائق.

**بيئة البناء المحلية (Windows):**
```powershell
$env:JAVA_HOME = "C:\Users\qusay\.gradle\jdks\eclipse_adoptium-17-amd64-windows.2"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
.\gradlew.bat testDebugUnitTest assembleDebug --console=plain
```
الراوتر الحي: `http://192.168.1.1` (الشبكة المنزلية؛ PC عليه `192.168.1.105`).

---

## المرحلة 0 — الاكتشاف والتوثيق (مكتملة)

**المخرجات:** `docs/router-api.md` (بروتوكول + قراءات حيّة + أوامر JS + مصفوفة قدرات)، `docs/design.md` (معتمد)، `docs/IMPLEMENTATION_PLAN.md` (هذا الملف)، `docs/WORK_STATUS.md`.

**بوابة الخروج:** الوثائق موجودة ومُراجَعة؛ لا كود تطبيق تغيّر منذ `6751ddc`. (الوثائق غير مُودَعة بعد في git؛ تُودَع مع أول commit للمرحلة 1 أو عند طلب المستخدم.)

---

## القيود العامة (تنطبق على كل مهمة)

1. **لا اختراع:** لا endpoint أو اسم حقل أو قيمة enum أو أمر كتابة إلا إذا كان مثبتاً في `docs/router-api.md`. أي حقيقة جديدة تُكتشف على الراوتر تُوثَّق هناك **قبل** استخدامها في الكود. ما ليس مدعوماً يظهر "Unavailable" أو يُخفى.
2. **HTTP 200 ≠ نجاح:** القراءة ناجحة فقط إذا حُلّل الجسم إلى JSON متسامح وصالح. الكتابة ناجحة فقط إذا: `skk_set.cgi` أعاد `["SUCCESS"]` أو `["SETTING"]` ثم نجح استطلاع `result.cgi` بـ `["SUCCESS"]` (كل 1 ثانية × 60 كحد أقصى)، **ثم** أعادت إعادة القراءة الحالة المطلوبة. غير ذلك = فشل مُصنَّف.
3. **لا أسرار:** كلمة مرور الراوتر في Android Keystore (AES-GCM) فقط. لا تُسجَّل ولا تُعرض ولا تُصدَّر ولا تُخزَّن في Room/Cache: `password`, `wpaPsk`, `wepKey*`, `wscPin`, `pppPassword`, `pppUsername`, `Cookie`, `Set-Cookie`. لا `HttpLoggingInterceptor` إطلاقاً. Learn Mode يلتقط الطلبات بعد تنقية المفاتيح الحساسة.
4. **الشبكة:** HTTP فقط للعناوين الخاصة/المحلية/CGNAT/link-local/loopback عبر `StaticHostPolicy` قبل كل طلب. ممنوع أي طلب إنترنت عام. إعداد `network_security_config.xml` لا يعتمد على CIDR غير صالح.
5. **الكتابة:** لا كتابة بدون شاشة تأكيد تعرض الحالة الحالية ← الجديدة (الأسرار مقنّعة) + تأكيد صريح. كل كتابة عبر `OperationExecutor` (single-flight). لا تُحدَّث حالة "محجوب" إلا من قراءة `app=filter` ناجحة.
6. **الحجب المؤقت:** الراوتر لا يملك مؤقت فك حجب؛ الفك يعتمد على WorkManager في الهاتف. الإفصاح إلزامي في شاشة التأكيد. لا يُسجَّل الفك ناجحاً إلا بعد تأكيد القراءة.
7. **البيانات:** لا `fallbackToDestructiveMigration`. ترحيلات Room صريحة + اختبار ترحيل. البيانات المحلية تنجو من الترقية. لا بيانات وهمية من النسخة القديمة تُعرض كحقيقة.
8. **الاختبارات أولاً (TDD):** لكل مهمة اختبارات وحدة/أداة تفشل أولاً ثم تنجح. الاختبارات الآلية لا تكتب على الراوتر الحقيقي؛ الكتابة الحقيقية اختبار يدوي موثّق في بوابات المراحل فقط.
9. **التوثيق الحيّ:** بعد كل مرحلة يُحدَّث `docs/WORK_STATUS.md` و`docs/TEST_REPORT.md` وقائمة «مختبر/غير مختبر». لا يُقال إن ميزة «تعمل» قبل اختبارها على الراوتر الحقيقي.
10. **النطاق:** المرحلة 1 قراءة فقط. الكتابة تبدأ في المرحلة 3 بعد التحقق على الجهاز. لا تُضاف ميزة من مرحلة لاحقة قبل موعدها. لا إضافة ملفات `.opencode` إلى المستودع.

---

## نقاط التركيز للمراجعة (أخطاء محتملة لا تغطيها اختبارات المهمة وحدها)

1. **استجابة HTML/غير JSON أو `SETTING` عالق:** يجب ألا تُفسَّر أبداً كقراءة ناجحة أو كتابة ناجحة؛ إعادة مصادقة واحدة فقط ثم حالة صريحة، دون حلقة أو مسح للكاش. (اختبارات المهام 1.3، 1.4، 3.1)
2. **انقطاع الشبكة/تبدّل VPN أثناء الكتابة:** لا يتحول الغموض إلى نجاح؛ النتيجة `Unverified`/`Uncertain` مع إعادة قراءة عند العودة، والعمال المؤجلون يعيدون المحاولة دون إقرار كاذب. (1.6، 3.1، 3.5، 3.6، 4.1)
3. **حدود الحجب الخطرة:** حجب هاتف الإدارة، MAC الراوتر/البث، وضع Whitelist، أو قائمة معطّلة؛ يجب أن تُمنع أو تتطلب مساراً صريحاً، وعدم عرض "محجوب" قبل قراءة `filter`. (3.2، 3.4)
4. **تسريب الأسرار:** كلمة المرور/`wpaPsk`/بيانات PPP/الكوكيز في الكاش أو السجل أو Learn Mode أو النسخ الاحتياطي أو التصدير أو الإشعارات. (1.4، 1.5، 3.6، 4.7، 4.8، 5.2)
5. **الوقت والفجوات والحدود:** الاستهلاك تقديري فقط، الفجوة >10 ثوانٍ لا تُدمج، تغيير المنطقة الزمنية/دورة الفاتورة/منتصف الليل، وحالات «لا توجد بيانات» بدل صفر كاذب؛ واتجاه RTL عند تبديل اللغة. (1.6، 2.5، 2.6، 4.8، 5.1)

---
## المرحلة 1 — الأساس والقراءة الحقيقية (بدون كتابة)

**الهدف:** إزالة الطبقة الوهمية تدريجياً، بناء عميل CGI حقيقي + كاش + جلسة + شاشة دخول + هيكل التبويبات الثلاثة مع لوحة القيادة أعلى «الأجهزة». كل القراءات حقيقية من الراوتر.

### المهمة 1.1 — اعتماديات الاختبار وإصلاح إعداد الشبكة

**Files:**
- Modify: `app/build.gradle.kts`
- Modify: `app/src/main/res/xml/network_security_config.xml`
- Modify: `app/src/main/java/com/qusay/netiscontroller/di/NetworkModule.kt`
- Test: (تحقق بناء فقط في هذه المهمة)

**Interfaces:**
- Consumes: لا شيء.
- Produces: `MockWebServer` 4.12.0, `kotlinx-coroutines-test` 1.7.3, `turbine` 1.1.0, `androidx.work:work-testing` 2.9.0، `androidx.room:room-testing` 2.6.1، `androidx.test:core-ktx` 1.5.0، `androidx.arch.core:core-testing` 2.2.0، `Gson` 2.10.1 صريح، `androidx.lifecycle:lifecycle-runtime-compose:2.7.0`، و`androidTestImplementation("androidx.test.ext:junit:1.1.5")`.

- [ ] **Step 1: عدّل `app/build.gradle.kts`** — أضف اعتماديات الاختبار أعلاه و`testOptions { unitTests.isReturnDefaultValues = true }`؛ أضف `ksp { arg("room.schemaLocation", "$projectDir/schemas") }` (سيُستخدم في 1.5). أبقِ Retrofit مؤقتاً لأن الطبقة القديمة ما زالت تُبنى، لكن أزل `logging-interceptor` من `NetworkModule`.
- [ ] **Step 2: أعد كتابة `network_security_config.xml`** — أزل `<domain>100.64.0.0/10</domain>` وكل قائمة النطاقات الثابتة؛ اجعل `<base-config cleartextTrafficPermitted="true">` مع trust-anchors النظامية. **السياسة الفعلية تُفرض في الكود عبر `StaticHostPolicy` (المهمة 1.2).** لا تترك CIDR غير صالح.
- [ ] **Step 3: عدّل `NetworkModule.kt`** — احذف `provideHttpLoggingInterceptor` واستدعاء `addInterceptor(loggingInterceptor)`؛ أبقِ بقية الكود القديم مؤقتاً حتى المهمة 1.7. لا يوجد أي تسجيل BODY.
- [ ] **Step 4: تحقق** — شغّل `.\gradlew.bat testDebugUnitTest assembleDebug --console=plain` وتأكد أن البناء ينجح، ثم `git commit -am "build: add test dependencies and fix network security config"`.
- [ ] **Step 5: حدّث `docs/WORK_STATUS.md`** بحالة المهمة.

### المهمة 1.2 — `StaticHostPolicy` + `LenientJson` + `Base64Codec`

**Files:**
- Create: `app/src/main/java/com/qusay/netiscontroller/data/router/StaticHostPolicy.kt`
- Create: `app/src/main/java/com/qusay/netiscontroller/data/router/LenientJson.kt`
- Create: `app/src/main/java/com/qusay/netiscontroller/data/router/Base64Codec.kt`
- Test: `app/src/test/java/com/qusay/netiscontroller/data/router/StaticHostPolicyTest.kt`
- Test: `app/src/test/java/com/qusay/netiscontroller/data/router/LenientJsonTest.kt`
- Test: `app/src/test/java/com/qusay/netiscontroller/data/router/Base64CodecTest.kt`

**Interfaces:**
- Consumes: لا شيء.
- Produces:
```kotlin
object StaticHostPolicy {
    fun isAllowedHost(host: String): Boolean
    fun normalizeHost(raw: String): String? // IPv4/IPv6 رقمي فقط؛ يرفض scheme/path/port/domain
}
object LenientJson {
    fun parse(raw: String): com.google.gson.JsonElement?
    fun parseObject(raw: String): com.google.gson.JsonObject?
    fun parseArray(raw: String): com.google.gson.JsonArray?
}
object Base64Codec {
    fun encodeUtf8(value: String): String
    fun decodeUtf8(value: String?): String? // null/فارغ/غير صالح => null
}
```

- [ ] **Step 1: اكتب الاختبارات الفاشلة.**
  - `StaticHostPolicyTest`: مسموح `10.0.0.1`, `172.16.0.1`, `172.31.255.254`, `192.168.1.1`, `169.254.1.1`, `100.64.0.1`, `100.127.255.254`, `127.0.0.1`, `::1`, `fc00::1`, `fd12::1`, `fe80::1`. مرفوض `8.8.8.8`, `172.32.0.1`, `100.128.0.1`, `192.169.1.1`, `1.1.1.1`, `evil.com`, `192.168.1.1.evil.com`, `""`, `http://192.168.1.1`, `192.168.1.1:80`, `192.168.1.1/24`. اختبار `normalizeHost` يقبل/IP مع فراغات ويطبّع IPv4؛ يرفض النطاقات.
  - `LenientJsonTest`: `{"a":"1",}` → object؛ `{"wlan":[{"id":"1",},],}` → array size 1؛ الفاصلة داخل نص `{"ssid":"a,}"}` لا تُحذف؛ `""` و`"<html>login</html>"` → `null`؛ `["SUCCESS"]` → array[0]="SUCCESS"؛ JSON صحيح عادي يمر.
  - `Base64CodecTest`: `encodeUtf8("Elia110") == "RWxpYTExMA=="`؛ `decodeUtf8("Kg==") == "*"`؛ round-trip نص عربي؛ `decodeUtf8("")`, `decodeUtf8(null)`, `decodeUtf8("@@@")` → `null`.
- [ ] **Step 2: شغّل الاختبارات وتأكد من الفشل** — `.\gradlew.bat testDebugUnitTest --tests "*StaticHostPolicyTest" --tests "*LenientJsonTest" --tests "*Base64CodecTest" --console=plain` (فشل: الرموز غير موجودة).
- [ ] **Step 3: نفّذ.**
  - `StaticHostPolicy`: ارفض أي شيء ليس عنوان IP رقمياً خالصاً (IPv4 4 خانات 0–255؛ IPv6 عبر `InetAddress.getByName` بعد التأكد أنه literal يحتوي `:` فقط)، ثم اسمح فقط بالنطاقات: 10/8، 172.16/12، 192.168/16، 169.254/16، 100.64/10، 127/8، `::1`، fc00::/7، fe80::/10. لا تستدعِ DNS.
  - `LenientJson`: ماسح يحذف الفواصل الزائدة قبل `}`/`]` **خارج** النصوص فقط (يتتبع `"` والهروب `\"`) ثم `JsonParser.parseString`؛ أي استثناء → `null`.
  - `Base64Codec`: `java.util.Base64` (متاح API 26+) UTF-8، encode بدون أسطر جديدة.
- [ ] **Step 4: شغّل الاختبارات وتأكد من النجاح** — نفس الأمر أعلاه، Expected: PASS.
- [ ] **Step 5: Commit** — `git add ... && git commit -m "feat: add host policy, lenient JSON parser and Base64 codec"`.

### المهمة 1.3 — `NetisCgiClient` + نماذج القراءة الأساسية + `RouterApi`

**Files:**
- Create: `app/src/main/java/com/qusay/netiscontroller/data/router/RouterContracts.kt`
- Create: `app/src/main/java/com/qusay/netiscontroller/data/router/NetisModels.kt`
- Create: `app/src/main/java/com/qusay/netiscontroller/data/router/NetisCommands.kt`
- Create: `app/src/main/java/com/qusay/netiscontroller/data/router/NetisCgiClient.kt`
- Create: `app/src/main/java/com/qusay/netiscontroller/data/router/NetisRouterApi.kt`
- Create: `app/src/test/resources/fixtures/{base,routerState,routerInfo}.json` (استجابات حيّة حقيقية منقّاة من كل حقل سري)
- Test: `app/src/test/java/com/qusay/netiscontroller/data/router/NetisCgiClientTest.kt`
- Test: `app/src/test/java/com/qusay/netiscontroller/data/router/NetisRouterApiTest.kt`

**Interfaces:**
```kotlin
sealed interface ApiFailure {
    data object SessionExpired : ApiFailure
    data object InvalidResponse : ApiFailure
    data object RejectedHost : ApiFailure
    data object LoginRejected : ApiFailure
    data class Http(val code: Int) : ApiFailure
    data class Network(val cause: java.io.IOException? = null) : ApiFailure
}
sealed interface ApiResult<out T> {
    data class Success<T>(val value: T) : ApiResult<T>
    data class Failure(val failure: ApiFailure) : ApiResult<Nothing>
}
sealed interface CgiOutcome {
    data class Http(val code: Int, val body: String) : CgiOutcome
    data class NetworkError(val cause: java.io.IOException) : CgiOutcome
    data class RejectedHost(val host: String) : CgiOutcome
}
@Singleton class InMemoryCookieJar : okhttp3.CookieJar { fun clear() }
@Singleton class NetisCgiClient @Inject constructor(
    private val okHttpClient: okhttp3.OkHttpClient,
    private val cookieJar: InMemoryCookieJar
) {
    fun setEndpoint(host: String, port: Int = 80): Boolean
    fun currentHost(): String?
    fun clearCookies()
    suspend fun postForm(path: String, fields: Map<String, String>): CgiOutcome
}
// NetisCommands.kt — المسارات وأسماء التطبيقات المثبتة فقط
object NetisPaths { const val SKK_GET = "/cgi-bin/skk_get.cgi"; const val SKK_SET = "/cgi-bin/skk_set.cgi"; const val RESULT = "/cgi-bin/result.cgi"; const val LOGIN = "/cgi-bin/login.cgi" }
interface RouterApi {
    suspend fun login(password: String): ApiResult<Unit>
    suspend fun readBase(): ApiResult<BaseInfo>
    suspend fun readRouterState(): ApiResult<RouterState>
    suspend fun readRouterInfo(): ApiResult<RouterInfo>
}
@Singleton class NetisRouterApi @Inject constructor(private val client: NetisCgiClient) : RouterApi
```
النماذج في `NetisModels.kt` (كلها حقول آمنة فقط):
```kotlin
data class RouterIdentity(val vender: String?, val model: String?, val version: String?, val deviceName: String?, val axSupport: Int?, val wl2gIdx: Int?, val passwdRaw: String?)
data class BaseInfo(val identity: RouterIdentity, val connected: Boolean?, val wlanSlotFlags: List<WlanSlotFlag>)
data class WlanSlotFlag(val id: Int, val enabled: Boolean, val wlanMode: Int?)
data class ArpClient(val id: Int?, val ip: String, val mac: String, val hostNameRawB64: String?, val hostName: String?, val isQos: Boolean, val qosIndex: Int?, val qosUpLimit: Int?, val qosDownLimit: Int?)
data class MacFilterEntry(val id: Int?, val mac: String, val rule: Int?, val commentRawB64: String?, val comment: String?, val day: Int?, val time: String?)
data class RouterState(
    val identity: RouterIdentity, val uptimeSeconds: Long?, val connected: Boolean?,
    val stWanIpAddr: String?, val stWanSubMask: String?, val stWanDefGw: String?, val stWanMacAddr: String?,
    val stDns1: String?, val stDns2: String?, val connSpeedBytesPerSec: Long?,
    val macFilterNum: Int?, val macFilterList: List<MacFilterEntry>, val qosEnabled: Boolean?, val qosRuleNum: Int?,
    val arpList: List<ArpClient>, val wlanSlotFlags: List<WlanSlotFlag>, val connectedV6: Boolean?
)
data class RouterInfo(
    val identity: RouterIdentity, val uptimeSeconds: Long?, val cpuPercent: Int?, val memPercent: Int?,
    val connSpeedBytesPerSec: Long?, val connected: Boolean?, val wanIp: String?, val wanGateway: String?,
    val dns1: String?, val dns2: String?, val lanIp: String?, val lanSubnetMask: String?,
    val dhcpEnabledRaw: Int?, val dhcpClientStart: String?, val dhcpClientEnd: String?, val deviceName: String?,
    val wirelessRate: String?, val flash: String?
)
```
`WlanSlotFlag`/`RouterIdentity` يُستخدمان أيضاً في `base`/`routerState`.

- [ ] **Step 1: اكتب الاختبارات الفاشلة.**
  - `NetisCgiClientTest` (MockWebServer على `127.0.0.1`): `setEndpoint("192.168.1.1")` ثم استبدله بمضيف الخادم التجريبي (اسمح `127.0.0.1`)؛ `postForm("/cgi-bin/skk_get.cgi", linkedMapOf("mode_name" to "skk_get","wl_link" to "0","app" to "routerState"))` يرسل POST بالجسم بالترتيب نفسه و`Content-Type: application/x-www-form-urlencoded` و`X-Requested-With: XMLHttpRequest`؛ `postForm` إلى `8.8.8.8` بعد `setEndpoint` يعيد `false` ولا يصل أي طلب للخادم؛ `setEndpoint("http://x")`/نطاق→`false`؛ استجابة 500 → `CgiOutcome.Http(500,...)`؛ استجابة فارغة/HTML تبقى `Http(200,...)` (التصنيف في API)؛ انقطاع الاتصال → `NetworkError`.
  - `NetisRouterApiTest` (MockWebServer + fixtures): `login("secret")` يرسل `password=c2VjcmV0` (Base64) إلى `/cgi-bin/login.cgi` **بدون** `mode_name`؛ `["SUCCESS"]` → `Success(Unit)`؛ `["FAIL"]`/`[]`/HTML → `Failure` (`LoginRejected`/`InvalidResponse`)؛ HTTP 200 مع HTML لا ينجح.
  - `readBase`/`readRouterState`/`readRouterInfo`: جسم الطلب حرفياً `mode_name=skk_get&wl_link=0&app=base|routerState|routerInfo`؛ fixture `routerState` مع فاصلة زائدة تُحلَّل: `model=="WF2409E"`, `connSpeedBytesPerSec==310000`, `arpList` 6 عناصر، عنصر `hostNameRawB64=="Kg=="` → `hostName=="*"` (ويُعتبر غير مسمّى في طبقة الدمج)، `macFilterList` عنصران؛ fixture `routerInfo`: `cpuPercent==14`, `memPercent==56`, `deviceName=="Netis-WF2409E"`, `uptimeSeconds` ≈ 392114؛ HTML login → `Failure(SessionExpired)`؛ JSON غير كائن (مثل `[]`) → `InvalidResponse`؛ حقل ناقص لا يرمي استثناء (null).
- [ ] **Step 2: شغّل الاختبارات وتأكد من الفشل** — `.\gradlew.bat testDebugUnitTest --tests "*NetisCgiClientTest" --tests "*NetisRouterApiTest" --console=plain`.
- [ ] **Step 3: نفّذ.**
  - `InMemoryCookieJar`: يخزّن الكوكيز لكل مضيف في الذاكرة فقط، يطابق `matches`، `clear()` يفرغها. لا حفظ على القرص.
  - `NetisCgiClient`: يحوّل `host` عبر `StaticHostPolicy.normalizeHost` ويبني `HttpUrl` بـ `http://host[:port]/`؛ يرفض أي مضيف غير مسموح **قبل** إنشاء الطلب؛ يبني `FormBody` من `fields` بترتيب الخريطة؛ يضيف `X-Requested-With: XMLHttpRequest` و`Referer: http://<host>/index.html`؛ ينفّذ على `Dispatchers.IO`؛ يحوّل `IOException` إلى `NetworkError`؛ أي `code !in 200..299` → `Http`.
  - `NetworkModule`: وفّر `InMemoryCookieJar` و`OkHttpClient` (connect 5s, read 15s, write 15s, callTimeout 20s, cookieJar، **بدون** logging) و`NetisCgiClient`. (تُضاف بقية providers في 1.4/1.7.)
  - `NetisRouterApi`: جسم GET كما في الاختبارات؛ 200 + `LenientJson.parseObject==null` → `Failure(SessionExpired)`؛ `parse` ينجح لكن الجذر ليس كائناً → `InvalidResponse`؛ استخراج الحقول عبر `optString`/`optInt`/`asArray` بأمان؛ `"cpu":"14%"` → 14؛ `conn_speed` → Long? (فارغ/غير رقمي → null)؛ `wlan` → `WlanSlotFlag`؛ `arpList` و`macFilterList` يتخطيان العناصر غير الصالحة دون اختلاق قيم؛ `login` يرسل Base64 من `Base64Codec.encodeUtf8(password)`.
- [ ] **Step 4: شغّل الاختبارات وتأكد من النجاح** — نفس الأمر، Expected: PASS.
- [ ] **Step 5: Commit** — `git add ... && git commit -m "feat: add real Netis CGI client and core read API"`.

### المهمة 1.4 — التخزين الآمن + التفضيلات + اكتشاف البوابة + `SessionManager`

**Files:**
- Modify: `app/src/main/java/com/qusay/netiscontroller/data/router/RouterContracts.kt` (أضف `ApiFailure.NotAuthenticated`)
- Modify: `app/src/main/java/com/qusay/netiscontroller/data/security/SecurityManager.kt` (إعادة كتابة)
- Create: `app/src/main/java/com/qusay/netiscontroller/data/security/CredentialStore.kt`
- Create: `app/src/main/java/com/qusay/netiscontroller/data/prefs/RouterPreferences.kt`
- Create: `app/src/main/java/com/qusay/netiscontroller/di/PreferencesModule.kt`
- Create: `app/src/main/java/com/qusay/netiscontroller/di/SecurityModule.kt`
- Create: `app/src/main/java/com/qusay/netiscontroller/data/router/GatewayDiscovery.kt`
- Create: `app/src/main/java/com/qusay/netiscontroller/data/router/SessionManager.kt`
- Modify: `app/src/main/java/com/qusay/netiscontroller/di/NetworkModule.kt` (providers: `GatewayCandidateSource`, `GatewayDiscovery`, `SessionManager` إن لزم)
- Test: `app/src/test/java/com/qusay/netiscontroller/data/router/GatewayDiscoveryTest.kt`
- Test: `app/src/test/java/com/qusay/netiscontroller/data/router/SessionManagerTest.kt`
- Test: `app/src/test/java/com/qusay/netiscontroller/data/prefs/RouterPreferencesTest.kt`
- Test (androidTest): `app/src/androidTest/java/com/qusay/netiscontroller/data/security/SecurityManagerInstrumentedTest.kt`

**Interfaces:**
```kotlin
interface CredentialStore {
    fun saveRouterPassword(password: String)
    fun loadRouterPassword(): String?
    fun clearRouterPassword()
}
@Singleton class SecurityManager @Inject constructor(@ApplicationContext context: Context) : CredentialStore {
    fun encrypt(plainText: String): String
    fun decrypt(encryptedText: String): String
    fun clearAll()
}
data class AppSettings(val preferredHost: String? = null, val rememberPassword: Boolean = true)
@Singleton class RouterPreferences @Inject constructor(private val dataStore: androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences>) {
    val settings: kotlinx.coroutines.flow.Flow<AppSettings>
    suspend fun setPreferredHost(host: String?)
    suspend fun setRememberPassword(enabled: Boolean)
}
data class RouterCandidate(val host: String, val port: Int = 80)
interface GatewayCandidateSource { fun candidates(): List<RouterCandidate> }
@Singleton class AndroidGatewayCandidateSource @Inject constructor(@ApplicationContext context: Context) : GatewayCandidateSource
data class DiscoveredRouter(val candidate: RouterCandidate, val base: BaseInfo)
@Singleton class GatewayDiscovery @Inject constructor(
    private val candidates: GatewayCandidateSource,
    private val client: NetisCgiClient,
    private val api: RouterApi,
    private val prefs: RouterPreferences
) {
    suspend fun discover(manualHost: String? = null): ApiResult<DiscoveredRouter>
}
sealed interface AuthState {
    data object LoggedOut : AuthState
    data object LoggingIn : AuthState
    data class LoggedIn(val router: RouterIdentity, val host: String) : AuthState
    data class NeedsInitialPassword(val host: String, val identity: RouterIdentity) : AuthState
    data class SessionExpired(val host: String) : AuthState
    data class Failed(val reason: ApiFailure) : AuthState
}
@Singleton class SessionManager @Inject constructor(
    private val client: NetisCgiClient, private val api: RouterApi, private val credentials: CredentialStore,
    private val prefs: RouterPreferences, private val discovery: GatewayDiscovery
) {
    val authState: kotlinx.coroutines.flow.StateFlow<AuthState>
    suspend fun bootstrap(): ApiResult<DiscoveredRouter>
    suspend fun connect(manualHost: String? = null): ApiResult<DiscoveredRouter>
    suspend fun login(password: String, remember: Boolean): ApiResult<RouterIdentity>
    suspend fun <T> authorized(call: suspend () -> ApiResult<T>): ApiResult<T>
    suspend fun logout(clearSavedPassword: Boolean = false)
}
```

- [ ] **Step 1: اكتب الاختبارات الفاشلة.**
  - `SecurityManagerInstrumentedTest`: حفظ/تحميل/مسح كلمة مرور؛ النص المخزّن في SharedPreferences لا يساوي كلمة المرور ولا Base64 لها؛ `clearAll` يمسح؛ لا وجود لمفاتيح `enc_username`/`enc_session`.
  - `RouterPreferencesTest` (DataStore مؤقت): القيم الافتراضية؛ set/get لـ `preferredHost` و`rememberPassword`؛ البقاء بعد إعادة الإنشاء.
  - `GatewayDiscoveryTest`: `GatewayCandidateSource` وهمي يعيد `[candidate("127.0.0.1", portA), candidate("127.0.0.1", portB)]`؛ الخادم A يعيد `vender=OTHER` → يُتخطى؛ B يعيد `NETIS/WF2409E` → `Success` مع حفظ `preferredHost`؛ محاولة يدوية `8.8.8.8` → `Failure(RejectedHost)` بدون طلب؛ كل المرشحين غير صالحين → `Failure`؛ `preferredHost` المحفوظ يُجرَّب أولاً؛ طلب `base` لا يحمل كوكيز.
  - `SessionManagerTest` (MockWebServer + `CredentialStore` وهمي + `GatewayCandidateSource` وهمي):
    - `login("pw", remember=true)`: يرسل `password=cHc=` فقط؛ `["SUCCESS"]` + `routerState` بـ `passwd=1` → `LoggedIn` ويُحفظ `"pw"`؛ `["SUCCESS"]` ثم `routerState` HTML/فاشل → فشل **ولا** يُحفظ؛ `["FAIL"]` → فشل؛ `passwd=0` → `NeedsInitialPassword` ولا يُحفظ.
    - `bootstrap`: عند وجود كلمة محفوظة يسجّل الدخول صامتاً؛ عند غيابها `LoggedOut`؛ عند `passwd=0` `NeedsInitialPassword`.
    - `authorized`: نجاح عادي؛ `SessionExpired` ثم إعادة دخول ناجحة ثم إعادة المحاولة مرة واحدة → نجاح؛ فشل إعادة الدخول → `Failure(SessionExpired)` و`authState=SessionExpired`؛ استجابة HTML ثانية بعد إعادة المحاولة → لا حلقة ثالثة؛ لا يوجد `NotAuthenticated` يمرر الطلب.
    - `logout(clearSavedPassword)`: يمسح الكوكيز والحالة (والمحفوظ عند الطلب) **دون** إرسال طلب شبكة غير مُتحقق منه.
- [ ] **Step 2: شغّل اختبارات الوحدة وتأكد من الفشل** — `.\gradlew.bat testDebugUnitTest --tests "*GatewayDiscoveryTest" --tests "*SessionManagerTest" --tests "*RouterPreferencesTest" --console=plain`.
- [ ] **Step 3: نفّذ.**
  - `SecurityManager`: AES/GCM/NoPadding بمفتاح AndroidKeyStore `netis_router_master_key` (256-bit، IV عشوائي، tag 128)؛ SharedPreferences `secure_router_prefs` بمفتاح واحد `enc_router_password` فقط؛ عند أول استخدام أزل أي مفاتيح قديمة (`enc_username`, `enc_password`, `enc_session`, `router_ip`)؛ `RouterPreferences` (DataStore `router_prefs`) يحفظ `preferred_host` و`remember_password` (افتراضي true). `PreferencesModule` يوفّر `DataStore<Preferences>` عبر `PreferenceDataStoreFactory.create`؛ `SecurityModule` يربط `CredentialStore` بـ `SecurityManager`.
  - `AndroidGatewayCandidateSource`: اقرأ `ConnectivityManager.allNetworks` و`getLinkProperties(network)`؛ أولوية Wi-Fi/Ethernet ثم VPN؛ اجمع عناوين gateways من `routes` (غير 0.0.0.0/::) و`dhcpInfo.serverAddress` إن وُجد، مرّرها عبر `StaticHostPolicy`، أزل التكرار، وأضف fallback `192.168.1.1`؛ لا استدعاء شبكي هنا.
  - `GatewayDiscovery`: ابنِ قائمة المرشحين: manual (إن مُرّر، عبر `normalizeHost` فقط وإلا `RejectedHost`) ← ثم `preferredHost` المحفوظ ← ثم `candidates()`؛ لكل مرشح `client.setEndpoint(host, port)` ثم `api.readBase()`؛ اقبل فقط `vender == "NETIS"` و`model == "WF2409E"` (أي شيء آخر يُتخطى ولا يُختلق)؛ عند النجاح احفظ host إن كان port=80؛ إن لم ينجح أي مرشح أعد `ApiFailure.Network`/`SessionExpired`/`InvalidResponse` المناسب دون تفاصيل حساسة.
  - `SessionManager`: `login` يطبّق معيار النجاح حرفياً (استجابة `login.cgi` عنصر أول `"SUCCESS"` + `readRouterState` ناجحة + `passwd != "0"`). `authorized` يستخدم `Mutex` لإعادة مصادقة واحدة عند `SessionExpired` فقط ثم يعيد تنفيذ `call` مرة واحدة؛ إن كانت الحالة بعد انتظار القفل `LoggedIn` حديثاً يعيد المحاولة دون تسجيل دخول ثانٍ. `logout` محلي فقط في هذه المرحلة (إن وُجدت حقول `login_exit.cgi` في JS/HTML تُوثَّق أولاً في `router-api.md` وتُضاف باختبار، وإلا لا يُرسل شيء).
- [ ] **Step 4: شغّل الاختبارات وتأكد من النجاح** — نفس أمر الوحدة؛ ثم `.\gradlew.bat connectedDebugAndroidTest --tests "*SecurityManagerInstrumentedTest"` مع جهاز موصول (أو `assembleDebugAndroidTest` على الأقل).
- [ ] **Step 5: Commit** — `git commit -am "feat: add secure credential storage, endpoint discovery and session manager"`.

### المهمة 1.5 — مخطط Room v2 + ترحيل صريح 1→2 + DAOs

**Files:**
- Modify: `app/build.gradle.kts` (`sourceSets["androidTest"].assets.srcDir("$projectDir/schemas")`)
- Modify: `app/src/main/java/com/qusay/netiscontroller/data/local/AppDatabase.kt` (إعادة كتابة، version=2، exportSchema=true)
- Create: `app/src/main/java/com/qusay/netiscontroller/data/local/Entities.kt`
- Create: `app/src/main/java/com/qusay/netiscontroller/data/local/Migrations.kt`
- Create: `app/src/main/java/com/qusay/netiscontroller/data/local/RouterSnapshotDao.kt`
- Create: `app/src/main/java/com/qusay/netiscontroller/data/local/DeviceDao.kt`
- Create: `app/src/main/java/com/qusay/netiscontroller/data/local/DeviceObservationDao.kt`
- Create: `app/src/main/java/com/qusay/netiscontroller/data/local/UsageDao.kt`
- Create: `app/src/main/java/com/qusay/netiscontroller/data/local/OperationDao.kt`
- Create: `app/src/main/java/com/qusay/netiscontroller/data/local/ScheduledUnblockDao.kt`
- Create: `app/src/main/java/com/qusay/netiscontroller/domain/model/SnapshotKey.kt`
- Modify: `app/src/main/java/com/qusay/netiscontroller/di/DatabaseModule.kt`
- Create (مولّد): `app/schemas/com.qusay.netiscontroller.data.local.AppDatabase/1.json`, `2.json`
- Test (androidTest): `app/src/androidTest/java/com/qusay/netiscontroller/data/local/MigrationTest.kt`
- Test (androidTest): `app/src/androidTest/java/com/qusay/netiscontroller/data/local/DaoTest.kt`

**Interfaces:**
```kotlin
enum class SnapshotKey(val key: String) { DASHBOARD("dashboard"), DEVICES("devices"), WLAN("wlan"), WAN_LAN("wan_lan"), FILTER("filter"), QOS("qos"), TIME("time") }
@Entity(tableName = "router_snapshots") data class RouterSnapshotEntity(@PrimaryKey val key: String, val payload: String, val updatedAt: Long)
@Entity(tableName = "devices") data class DeviceEntity(
    @PrimaryKey val mac: String, val customName: String? = null, val category: String? = null, val icon: String? = null,
    val firstSeen: Long, val lastSeen: Long, val lastIp: String? = null, val lastHostname: String? = null,
    val lastSsid: String? = null, val lastConnection: String? = null, val lastRssi: Int? = null,
    val lastTxPackets: Long? = null, val lastRxPackets: Long? = null, val isRandomMac: Boolean = false, val lastSeenOnline: Long? = null
)
@Entity(tableName = "device_observations") data class DeviceObservationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0, val mac: String, val ts: Long, val online: Boolean,
    val ip: String? = null, val rssi: Int? = null, val txPackets: Long? = null, val rxPackets: Long? = null, val ssid: String? = null
)
@Entity(tableName = "usage_samples") data class UsageSampleEntity(@PrimaryKey val id: Int = 1, val sampledAt: Long, val bytesPerSec: Long)
@Entity(tableName = "usage_buckets") data class UsageBucketEntity(@PrimaryKey val bucketStart: Long, val secondsSampled: Long, val estimatedBytes: Long, val sampleCount: Int)
@Entity(tableName = "operation_history") data class OperationHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0, val type: String, val target: String? = null,
    val currentValueMasked: String? = null, val newValueMasked: String? = null, val requestedAt: Long,
    val finishedAt: Long? = null, val result: String, val verifiedReadBack: String? = null, val error: String? = null
)
@Entity(tableName = "scheduled_unblocks") data class ScheduledUnblockEntity(
    @PrimaryKey val mac: String, val entryId: Int? = null, val commentB64: String? = null, val fireAt: Long,
    val state: String, val createdAt: Long
)
const val MIGRATION_1_2_VERSION = 2
val MIGRATION_1_2: Migration // data/local/Migrations.kt
```
DAO signatures (تُوسَّع في المراحل اللاحقة دون تغيير الجداول):
- `RouterSnapshotDao`: `get(key)`, `observe(key)`, `put(entity)`, `clear()`.
- `DeviceDao`: `observeAll()`, `get(mac)`, `allMacs()`, `upsert(device)`, `updateMetadata(mac, name, category, icon)`, `clear()`.
- `DeviceObservationDao`: `insert(obs)`, `deleteOlderThan(cutoff)`, `clear()`.
- `UsageDao`: `sample()`, `putSample(s)`, `clearSample()`, `bucket(start)`, `putBucket(b)`, `observeBuckets(from,to)`, `allBuckets()`, `clearBuckets()`.
- `OperationDao`: `upsert(record)`, `observeRecent(limit)`, `getAll()`, `clear()`.
- `ScheduledUnblockDao`: `upsert(row)`, `get(mac)`, `delete(mac)`, `observeAll()`, `pending()`, `clear()`.
- `AppDatabase` abstract funs: `routerSnapshotDao()`, `deviceDao()`, `deviceObservationDao()`, `usageDao()`, `operationDao()`, `scheduledUnblockDao()`.
- لا جدول `learn_traces`: Learn Mode يبقى في الذاكرة فقط (أكثر أماناً؛ راجع 4.7).

- [ ] **Step 1: ولّد مخطط v1 قبل الترقية** — مع `exportSchema = true` والإصدار 1 المؤقت، شغّل `assembleDebug` لتوليد `app/schemas/.../1.json` واحفظه في git.
- [ ] **Step 2: اكتب اختبارات الفشل** — `MigrationTest`: أنشئ قاعدة v1 عبر `MigrationTestHelper.createDatabase(TEST_DB, 1)`، أدخل صفاً في `devices` وصفي في `usage_history` و`block_history` و`learn_mode_logs`، ثم `runMigrationsAndValidate(TEST_DB, 1, 2, MIGRATION_1_2)`؛ تحقق: صف الجهاز باقٍ مع `customName/category/firstSeen/lastSeen` و`lastSeenOnline IS NULL`، الجداول القديمة `usage_history/block_history/learn_mode_logs` أزيلت (البيانات الوهمية لا تُعرض كحقيقة)، وكل الجداول الجديدة تُنشأ وتقبل قراءة/كتابة. `DaoTest`: لكل DAO اختبار إدراج/قراءة/حذف أساسي (snapshot، device metadata، observation، sample+bucket، operation، scheduled unblock) + `Flow` يبث التغيير.
- [ ] **Step 3: شغّل الاختبارات وتأكد من الفشل** — `.\gradlew.bat connectedDebugAndroidTest --tests "*MigrationTest" --tests "*DaoTest" --console=plain` (أو `assembleDebugAndroidTest` إن لم يتوفر جهاز مؤقتاً).
- [ ] **Step 4: نفّذ.**
  - `MIGRATION_1_2` (SQL صريح):
    1. أنشئ كل الجداول الجديدة بأعمدة Room الصارمة (بدون `DEFAULT` غير معلن في `@ColumnInfo`).
    2. `CREATE TABLE devices_new (...)`؛ `INSERT INTO devices_new(mac, customName, category, icon, firstSeen, lastSeen, lastSeenOnline) SELECT mac, customName, category, NULL, firstSeen, lastSeen, NULL FROM devices`؛ `DROP TABLE devices`؛ `ALTER TABLE devices_new RENAME TO devices`.
    3. `DROP TABLE IF EXISTS usage_history`، `block_history`، `learn_mode_logs`.
    4. أنشئ `device_observations`، `usage_samples`، `usage_buckets`، `operation_history`، `scheduled_unblocks`، `router_snapshots`.
  - `AppDatabase` version 2 و`exportSchema = true`؛ `DatabaseModule` يزيل `.fallbackToDestructiveMigration()` ويضيف `.addMigrations(MIGRATION_1_2)` ويوفّر كل DAO.
  - لا تستخدم `fallbackToDestructiveMigration` في أي مكان.
- [ ] **Step 5: أعد تشغيل الاختبارات وتأكد من النجاح ثم `git commit -am "feat: replace Room schema with explicit v1 to v2 migration"`.** حدّث `docs/WORK_STATUS.md`.

### المهمة 1.6 — `RouterRepository` (كاش أولاً) + سياسة polling + مراقبة الشبكة

**Files:**
- Create: `app/src/main/java/com/qusay/netiscontroller/util/Clock.kt` (`fun interface Clock { fun now(): Long }`)
- Create: `app/src/main/java/com/qusay/netiscontroller/di/AppModule.kt` (provides `Clock`, `Gson`, `@ApplicationScope CoroutineScope`)
- Create: `app/src/main/java/com/qusay/netiscontroller/domain/net/PollingPolicy.kt`
- Create: `app/src/main/java/com/qusay/netiscontroller/domain/model/RouterModels.kt`
- Create: `app/src/main/java/com/qusay/netiscontroller/data/repository/RouterSnapshotStore.kt`
- Modify: `app/src/main/java/com/qusay/netiscontroller/data/repository/RouterRepository.kt` (إعادة كتابة كاملة)
- Modify: `app/src/main/java/com/qusay/netiscontroller/utils/NetworkUtils.kt`
- Test: `app/src/test/java/com/qusay/netiscontroller/domain/net/PollingPolicyTest.kt`
- Test: `app/src/test/java/com/qusay/netiscontroller/data/repository/RouterRepositoryTest.kt`

**Interfaces:**
```kotlin
data class DashboardSnapshot(
    val model: String? = null, val version: String? = null, val vendor: String? = null, val deviceName: String? = null,
    val uptimeSeconds: Long? = null, val connected: Boolean? = null,
    val wanIp: String? = null, val wanGateway: String? = null, val wanMac: String? = null, val dns1: String? = null, val dns2: String? = null,
    val connSpeedBytesPerSec: Long? = null, val cpuPercent: Int? = null, val memPercent: Int? = null,
    val lanIp: String? = null, val lanSubnetMask: String? = null
)
object PollingPolicy {
    const val TICK_MS = 5_000L; const val INFO_MS = 30_000L
    const val BACKOFF_MIN_MS = 2_000L; const val BACKOFF_MAX_MS = 60_000L
    fun nextBackoffMs(consecutiveFailures: Int): Long
}
data class CachedValue<T>(val value: T, val updatedAt: Long)
@Singleton class RouterSnapshotStore @Inject constructor(dao: RouterSnapshotDao, gson: Gson) {
    suspend fun <T> put(key: SnapshotKey, value: T, updatedAt: Long)
    suspend fun <T> get(key: SnapshotKey, clazz: Class<T>): CachedValue<T>?
    fun <T> observe(key: SnapshotKey, clazz: Class<T>): Flow<CachedValue<T>?>
    suspend fun clear()
}
enum class ConnectionStatus { CONNECTED, RECONNECTING, OFFLINE, SESSION_EXPIRED, AUTH_REQUIRED }
data class RouterRepositoryState(
    val connection: ConnectionStatus = ConnectionStatus.AUTH_REQUIRED,
    val dashboard: DashboardSnapshot? = null, val dashboardUpdatedAt: Long? = null,
    val isRefreshing: Boolean = false, val consecutiveFailures: Int = 0, val lastError: ApiFailure? = null
)
sealed interface RefreshResult {
    data class Updated(val at: Long, val state: RouterState) : RefreshResult
    data class Failed(val failure: ApiFailure) : RefreshResult
    data object Busy : RefreshResult
}
@Singleton class RouterRepository @Inject constructor(
    private val session: SessionManager, private val api: RouterApi, private val snapshotStore: RouterSnapshotStore,
    private val clock: Clock, @ApplicationScope private val scope: CoroutineScope
) {
    val state: StateFlow<RouterRepositoryState>
    suspend fun start() // idempotent: يحمّل الكاش ثم bootstrap ثم refreshCore إن كان مسجلاً
    suspend fun refreshCore(now: Long = clock.now()): RefreshResult
    suspend fun login(password: String, remember: Boolean): ApiResult<RouterIdentity>
    suspend fun connect(manualHost: String?): ApiResult<DiscoveredRouter>
    suspend fun logout(clearSavedPassword: Boolean)
}
@Singleton class NetworkUtils @Inject constructor(@ApplicationContext context: Context) {
    fun isNetworkAvailable(): Boolean
    fun observeNetworkChanges(): Flow<Unit> // callbackFlow على registerDefaultNetworkCallback، يُلغى عند awaitClose
}
```

- [ ] **Step 1: اكتب الاختبارات الفاشلة.**
  - `PollingPolicyTest`: `nextBackoffMs(0)=2000`, `1=2000`, `2=4000`, `3=8000`, `4=16000`, `5=32000`, `6=60000`, `10=60000`.
  - `RouterRepositoryTest` (MockWebServer + `RouterSnapshotDao` وهمي في الذاكرة + `RouterSnapshotStore` حقيقي + DataStore مؤقت + Fake `CredentialStore`/`GatewayCandidateSource` + Clock ثابت):
    1. **الكاش أولاً:** DAO يمهّد صف `DASHBOARD` بقيمة محفوظة؛ عند إنشاء المستودع يظهر `state.dashboard` و`dashboardUpdatedAt` فوراً **بدون أي طلب شبكة**.
    2. **تحديث ناجح:** `routerState` + `routerInfo` (بفواصل زائدة) → `state.dashboard` فيها model/version/uptime/connected/WAN IP/DNS/CPU/RAM، `dashboardUpdatedAt=now`، `connection=CONNECTED`، والـ JSON المحفوظ في `router_snapshots` **لا يحتوي** `password\|wpaPsk\|pppPassword\|pppUsername\|wscPin\|Cookie`.
    3. **فشل الشبكة:** بعد نجاح، افصل الخادم (`SocketPolicy.DISCONNECT_AT_START`) ثم `refreshCore` → يعيد `Failed(Network)`، `dashboard` و`dashboardUpdatedAt` القدامى باقيان، `connection=OFFLINE`، `consecutiveFailures=1`، `lastError` من النوع الصحيح؛ نجاح لاحق يصفر `consecutiveFailures` و`lastError`.
    4. **فشل `routerInfo`:** نجاح `routerState` وفشل `routerInfo` لا يمسح القراءة الجديدة ولا القيم القديمة لـ CPU/RAM.
    5. **single-flight:** استدعاءان متزامنان `refreshCore()` مع استجابة متأخرة → واحد فقط يرسل الطلبات والآخر يعيد `RefreshResult.Busy`.
    6. **انتهاء الجلسة:** استجابة HTML في `refreshCore` بعد فشل إعادة الدخول → `connection=SESSION_EXPIRED` مع بقاء الكاش.
  - `RouterSnapshotStore`: round-trip `DashboardSnapshot`؛ payload تالف لا يرمي استثناء ويعيد `null`.
- [ ] **Step 2: شغّل الاختبارات وتأكد من الفشل** — `.\gradlew.bat testDebugUnitTest --tests "*PollingPolicyTest" --tests "*RouterRepositoryTest" --console=plain`.
- [ ] **Step 3: نفّذ.**
  - `RouterSnapshotStore`: DAO + Gson `toJson/fromJson`، أي استثناء تحليل → `null`؛ `observe` يربط `dao.observe(key)` ويحوّل.
  - `RouterRepository`: في `init` اجمع `snapshotStore.observe(DASHBOARD, DashboardSnapshot::class.java)` داخل `scope` لتحديث `state.dashboard/dashboardUpdatedAt` قبل أي شبكة؛ `refreshCore` يحرس بـ `Mutex.tryLock()`؛ عند النجاح ابنِ `DashboardSnapshot` من `RouterState` (الحقول الموجودة فقط) ثم استدعِ `authorized { api.readRouterInfo() }` فقط إذا مضى `INFO_MS` على آخر محاولة info أو لم توجد قيم CPU/RAM، وادمج CPU/RAM فقط عند نجاحه؛ خزّن الـ snapshot الآمن؛ حدّث الحالة. عند الفشل صنّف: `SessionExpired/NotAuthenticated → SESSION_EXPIRED`، غير ذلك → `OFFLINE` مع الحفاظ على الكاش و`consecutiveFailures+1`. `Routing`: `login` يفوّض لـ `session.login` ثم `refreshCore` عند النجاح؛ `connect` يفوّض لـ discovery؛ `logout` يفوّض لـ `session.logout` ويعيد `connection=AUTH_REQUIRED` دون مسح كاش القراءات.
  - `NetworkUtils`: استخدم `ConnectivityManager.registerDefaultNetworkCallback` داخل `callbackFlow` وأرسل حدثاً عند `onAvailable/onCapabilitiesChanged/onLost` ثم `awaitClose { unregisterNetworkCallback }`.
- [ ] **Step 4: شغّل الاختبارات وتأكد من النجاح** — نفس الأمر، Expected: PASS.
- [ ] **Step 5: Commit** — `git commit -am "feat: add cache-first router repository with polling policy"`.

### المهمة 1.7 — شاشة الدخول + هيكل التبويبات الثلاثة + لوحة القيادة + حذف الطبقة الوهمية

**Files:**
- Create: `app/src/main/java/com/qusay/netiscontroller/ui/AppViewModel.kt`
- Create: `app/src/main/java/com/qusay/netiscontroller/ui/navigation/AppDestinations.kt` (`object AppRoutes { const val DEVICES="devices"; const val USAGE="usage"; const val SETTINGS="settings" }`)
- Create: `app/src/main/java/com/qusay/netiscontroller/ui/components/StateComponents.kt`
- Modify: `app/src/main/java/com/qusay/netiscontroller/ui/screens/RouterApp.kt` (إعادة كتابة: `RouterApp` + `RouterAppContent` عديمة الحالة + `Scaffold` + `NavHost` + `NavigationBar` بثلاثة تبويبات فقط)
- Modify: `app/src/main/java/com/qusay/netiscontroller/ui/screens/LoginScreen.kt` (إعادة كتابة)
- Modify: `app/src/main/java/com/qusay/netiscontroller/ui/screens/DashboardScreen.kt` (إعادة كتابة كـ `DashboardSection`)
- Create: `app/src/main/java/com/qusay/netiscontroller/ui/screens/UsageScreen.kt` (عنصر نائب صادق «المرحلة 2»)
- Create: `app/src/main/java/com/qusay/netiscontroller/ui/screens/settings/SettingsScreen.kt` (عنصر نائب صادق «المرحلة 4» + تسجيل الخروج)
- Create: `app/src/main/java/com/qusay/netiscontroller/util/Formatters.kt`
- Delete: `app/src/main/java/com/qusay/netiscontroller/data/api/NetisApiService.kt`, `data/api/Models.kt`, `data/api/LearnModeInterceptor.kt`, `data/repository/RouterRepository.kt` القديم (استُبدل)، `ui/screens/RouterViewModel.kt`, `ui/screens/DevicesScreen.kt`, `worker/RouterMonitorService.kt`, `worker/UnblockWorker.kt`
- Modify: `app/src/main/java/com/qusay/netiscontroller/NetisApplication.kt` (أزل قناة المراقبة القديمة؛ أبقِ Hilt + `Configuration.Provider`)
- Modify: `app/src/main/java/com/qusay/netiscontroller/di/NetworkModule.kt` (providers نهائية: OkHttp بلا logging، `InMemoryCookieJar`، `Gson`، `NetisCgiClient`، `RouterApi`→`NetisRouterApi`، `GatewayCandidateSource`→`AndroidGatewayCandidateSource`؛ احذف Retrofit/`NetisApiService`)
- Modify: `app/build.gradle.kts` (احذف `retrofit`, `converter-gson`, `logging-interceptor`)
- Modify: `app/src/main/AndroidManifest.xml` (احذف `<service>` والصلاحيات `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_CONNECTED_DEVICE`, `ACCESS_WIFI_STATE`, `CHANGE_WIFI_STATE`, `WAKE_LOCK`؛ أبقِ `INTERNET`, `ACCESS_NETWORK_STATE`, `POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED`)
- Modify: `app/src/main/res/values/strings.xml` و`app/src/main/res/values-ar/strings.xml` (مفاتيح الدخول/التبويبات/اللوحة/حالات الاتصال/Unavailable — لا نصوص ظاهرة مكتوبة داخل Compose)
- Test: `app/src/test/java/com/qusay/netiscontroller/util/FormattersTest.kt`
- Test (androidTest): `app/src/androidTest/java/com/qusay/netiscontroller/ui/RouterAppContentTest.kt`

**Interfaces:**
```kotlin
enum class LoginFailure { WRONG_CREDENTIALS, NETWORK, UNSUPPORTED_ROUTER, INVALID_HOST, INITIAL_PASSWORD_REQUIRED, UNKNOWN }
data class AppUiState(
    val auth: AuthState = AuthState.LoggedOut, val repository: RouterRepositoryState = RouterRepositoryState(),
    val isLoggingIn: Boolean = false, val loginFailure: LoginFailure? = null,
    val detectedHost: String? = null, val rememberPassword: Boolean = true
)
@HiltViewModel class AppViewModel @Inject constructor(
    private val repo: RouterRepository, private val session: SessionManager,
    private val prefs: RouterPreferences, private val networkUtils: NetworkUtils
) : ViewModel() {
    val uiState: StateFlow<AppUiState>
    fun login(password: String, remember: Boolean = true)
    fun connectToHost(host: String) // يتحقق عبر StaticHostPolicy؛ خطأ INVALID_HOST عند الرفض
    fun retry()
    suspend fun pollOnce(): RefreshResult // يستدعي repo.refreshCore()
    fun refreshNow()
    fun logout(clearSavedPassword: Boolean)
}
@Composable fun RouterApp(viewModel: AppViewModel = hiltViewModel())
@Composable fun RouterAppContent(uiState: AppUiState, onLogin: (String, Boolean) -> Unit, onConnectHost: (String) -> Unit, onRetry: () -> Unit, onLogout: (Boolean) -> Unit, onPoll: suspend () -> RefreshResult)
@Composable fun LoginScreen(auth: AuthState, isLoggingIn: Boolean, failure: LoginFailure?, detectedHost: String?, onLogin: (String, Boolean) -> Unit, onConnectHost: (String) -> Unit)
@Composable fun DashboardSection(state: RouterRepositoryState, onRefresh: () -> Unit)
object Formatters { fun bytesPerSecond(value: Long?): String?; fun percent(value: Int?): String?; fun uptime(seconds: Long?): String? }
```

- [ ] **Step 1: اكتب الاختبارات الفاشلة.**
  - `FormattersTest`: `bytesPerSecond(null)=null`, `0="0 B/s"`, `1536="1.5 KB/s"`, `310000` ≈ `"302.7 KB/s"` (أو binary حسب التنفيذ ثابت)، `percent(14)="14%"`, `uptime(392114)` = `"4d 12h 53m"` (أو الصيغة المثبتة)، `uptime(null)=null`.
  - `RouterAppContentTest` (Compose androidTest): حالة `AuthState.LoggedOut` تُظهر حقل كلمة مرور واحداً فقط ولا يوجد حقل "Username" ولا حقل IP افتراضي (العنوان داخل حوار "تغيير عنوان الراوتر")؛ زر الدخول معطّل عند الفراغ؛ حالة `NeedsInitialPassword` تُظهر رسالة إرشاد لتعيين كلمة المرور من واجهة الراوتر ولا تُرسل طلباً؛ حالة `LoggedIn` تُظهر ثلاثة عناصر تنقل فقط بنصوص Devices/Usage/Settings (أو العربية) ولوحة القيادة ظاهرة أعلى تبويب الأجهزة؛ النقر على Usage/Settings يبدّل الشاشة؛ `DashboardSection` مع snapshot جزئي يعرض "Unavailable" للحقول الناقصة ولا يعرض أصفاراً مخترعة؛ وعند `connection=OFFLINE` يبقى آخر snapshot ظاهراً مع تحذير قديم.
- [ ] **Step 2: شغّل الاختبارات وتأكد من الفشل** — `.\gradlew.bat testDebugUnitTest --tests "*FormattersTest"` و`connectedDebugAndroidTest --tests "*RouterAppContentTest"` (أو `assembleDebugAndroidTest`).
- [ ] **Step 3: نفّذ.**
  - `AppViewModel`: اجمع `session.authState` و`repo.state` و`prefs.settings` في `uiState`؛ في `init` استدعِ `repo.start()` مرة واحدة واجمع `networkUtils.observeNetworkChanges()` لاستدعاء `refreshNow()` عند عودة الشبكة؛ `login` يحوّل `ApiFailure` إلى `LoginFailure` دون رسائل خام؛ `logout` يفوّض لـ repo.
  - `RouterApp` / `RouterAppContent`: عندما `auth is LoggedIn` اعرض `Scaffold` مع `NavigationBar` لثلاثة مسارات فقط (Devices/Usage/Settings) و`NavHost` بها؛ التبويبات الثلاثة هي الجذر فقط. شغّل حلقة polling داخل `repeatOnLifecycle(Lifecycle.State.STARTED)` عندما يكون المستخدم مسجلاً: `while (isActive) { val r = onPoll(); delay(if (r is RefreshResult.Failed) PollingPolicy.nextBackoffMs(uiState.repository.consecutiveFailures) else PollingPolicy.TICK_MS) }`. عند الخروج من المقدمة تتوقف الحلقة فوراً. عند حالة `Offline` اعرض الشريط مع زر إعادة المحاولة؛ عند `SessionExpired` اعرض `LoginScreen` مع تنبيه «انتهت الجلسة» دون مسح الكاش.
  - `LoginScreen`: اكتشاف تلقائي عند الدخول (`detectedHost`/حالة الاكتشاف)؛ حقل كلمة مرور واحد + إظهار/إخفاء + مفتاح «تذكرني» (افتراضي مفعّل) + زر دخول؛ رابط صغير «تغيير عنوان الراوتر» يفتح حواراً بحقل IP يتحقق عبر `StaticHostPolicy.normalizeHost` (رسالة خطأ محلية عند الرفض)؛ لا حقل اسم مستخدم إطلاقاً. `NeedsInitialPassword`: بطاقة شرح: «هذا الراوتر يطلب تعيين كلمة مرور من واجهته — افتح http://<host> من المتصفح وعيّن كلمة المرور ثم عد» (لا تنفيذ تلقائي لأمر غير مُتحقق منه).
  - `DashboardSection`: يعرض من `DashboardSnapshot` فقط: حالة الاتصال + آخر تحديث، الموديل/الإصدار/اسم الجهاز، الإنترنت + WAN IP/Gateway/DNS، السرعة `conn_speed` موسومة «تقديرية»، CPU/RAM، LAN؛ الحرارة «Unavailable — غير مدعوم في هذا الإصدار». استخدم `Formatters` و`stringResource` فقط.
  - العناصر النائبة: نص صادق «هذه الشاشة تُستكمل في المرحلة X» بدون أرقام وهمية.
  - أضف كل النصوص في `values/strings.xml` و`values-ar/strings.xml` (مفاتيح متطابقة).
- [ ] **Step 4: تحقق** — `.\gradlew.bat testDebugUnitTest assembleDebug --console=plain` و`connectedDebugAndroidTest --tests "*RouterAppContentTest"`؛ ثم `git add -A && git commit -m "feat: replace fake API with real read-only dashboard shell"`.
- [ ] **Step 5: افحص خلو الكود من الطبقة الوهمية** — `rg -n "netcore_get|netcore_set|HttpLoggingInterceptor|Level.BODY" app/src/main` يجب ألا يعيد نتائج.

### بوابة خروج المرحلة 1 (على الراوتر الحقيقي — إلزامية)

- [ ] جميع اختبارات الوحدة + اختبارات androidTest المذكورة تمر، و`assembleDebug` ينجح.
- [ ] تثبيت APK على هاتف على Wi‑Fi المنزل: الاكتشاف التلقائي يجد `192.168.1.1`، وتعرض شاشة الدخول الموديل `WF2409E` والإصدار `WF2409E-V4.0.1.4296` (بدون إدخال عنوان).
- [ ] تسجيل دخول حقيقي بكلمة المرور فقط؛ لوحة القيادة تعرض Model/Version/Uptime/CPU/RAM/WAN IP/DNS/connected مطابقة لقراءة PC حيّة في نفس اللحظة (سجّل القيمتين في `docs/TEST_REPORT.md` مع الوقت). إعادة فتح التطبيق تُظهر الكاش فوراً ثم تُحدِّث.
- [ ] وضع الطيران/إيقاف Wi‑Fi: تظهر حالة غير متصل + آخر تحديث محفوظ، والقيم السابقة تبقى؛ إعادة التشغيل تعيد الاتصال تلقائياً وتحدّث الوقت.
- [ ] كلمة مرور خاطئة: فشل واضح بدون حفظ كلمة المرور؛ `adb logcat` لا يحتوي كلمة المرور/Base64/الكوكيز.
- [ ] مسار انتهاء الجلسة: يثبت باختبارات MockWebServer (HTML → إعادة مصادقة واحدة → نجاح/فشل صريح)؛ إن أمكن اختبار حي بإبطال الجلسة من واجهة الراوتر ثم المحاولة التالية، وإلا يسجّل كـ «مُختبر آلياً، لم يُعاد إنتاجه حياً».
- [ ] اختباران على الأقل لـ AR/EN وRTL للشاشات المنجزة (لقطة شاشة)؛ تبديل اللغة الكامل مؤجل للمرحلة 4/5.
- [ ] تحديث `docs/WORK_STATUS.md` و`docs/TEST_REPORT.md` وقائمة «مختبر/غير مختبر» في `README.md`، ثم إبلاغ المستخدم بنتيجة البوابة قبل بدء المرحلة 2.

## المرحلة 2 — الأجهزة وWi‑Fi (قراءة) ومعلومات الراوتر والاستهلاك التقديري

**الهدف:** قائمة أجهزة حقيقية مدموجة ومتتبعة محلياً، قراءة Wi‑Fi كاملة، معلومات الراوتر/الشبكة، لوحة القيادة المكتملة، تقدير استهلاك من `conn_speed` مع فجوات صادقة، وتصدير CSV/PDF. **لا كتابة على الراوتر في هذه المرحلة.**

### المهمة 2.1 — دمج الأجهزة MAC العشوائي وحساب الحالة (منطق نقي)

**Files:**
- Create: `app/src/main/java/com/qusay/netiscontroller/domain/devices/DeviceModels.kt`
- Create: `app/src/main/java/com/qusay/netiscontroller/domain/devices/DeviceMerger.kt`
- Create: `app/src/main/java/com/qusay/netiscontroller/domain/devices/DeviceStatusCalculator.kt`
- Test: `app/src/test/java/com/qusay/netiscontroller/domain/devices/DeviceMergerTest.kt`
- Test: `app/src/test/java/com/qusay/netiscontroller/domain/devices/DeviceStatusCalculatorTest.kt`

**Interfaces:**
```kotlin
enum class DeviceConnection { WIFI, ETHERNET_OR_OTHER }
data class WifiClient(val mac: String, val host: String?, val ssid: String?, val rssi: Int?, val txPackets: Long?, val rxPackets: Long?)
data class RouterOwned(val macs: Set<String>, val ips: Set<String>)
data class MergedClient(
    val mac: String, val ip: String?, val hostname: String?, val commentRawB64: String?,
    val connection: DeviceConnection, val ssid: String?, val rssi: Int?, val txPackets: Long?, val rxPackets: Long?,
    val isQos: Boolean, val qosIndex: Int?, val isRandomMac: Boolean
)
object DeviceMerger {
    fun normalizeMac(raw: String): String? // "aa:bb:cc:dd:ee:ff" أحرف صغيرة؛ null لغير الصالح/المتعدد/البث
    fun isRandomizedMac(mac: String): Boolean // بت LAA: firstOctet and 0x02 != 0
    fun merge(arp: List<ArpClient>, wifi: List<WifiClient>, owned: RouterOwned): List<MergedClient>
}
enum class DeviceStatus { ONLINE, OFFLINE, STALE }
object DeviceStatusCalculator {
    const val STALE_AFTER_MS = 24L * 60 * 60 * 1000
    fun status(lastSeenOnline: Long?, lastDeviceSyncAt: Long?, now: Long): DeviceStatus
}
```

- [ ] **Step 1: اكتب الاختبارات الفاشلة.**
  - `DeviceMergerTest`: تطبيع `AA-BB-CC-DD-EE-FF`/بدون فواصل → `aa:bb:cc:dd:ee:ff`؛ رفض `ff:ff:ff:ff:ff:ff` (بث) و`01:00:5e:...` (multicast) و`gg:...`؛ `isRandomizedMac`: `0a:51:e4:...` (أول بايت 0x0a، 0x02 مضبوط) = true، `30:07:5c:...` = false؛ دمج قائمة ARP فيها 6 عملاء (أحدهم `hostNameRawB64="Kg=="` و`hostName="*"`) مع 4 Wi‑Fi عملاء + عميل Wi‑Fi-only → 7 نتائج بلا تكرار؛ عميل Wi‑Fi يحمل `rssi/tx/rx/ssid`، عميل ARP فقط `connection=ETHERNET_OR_OTHER` وrssi=null؛ `*`/الفارغ → `hostname=null`؛ استبعاد MAC الراوتر (`owned.macs`) وعناوين الراوتر/البوابة (`owned.ips`)، واستبعاد WAN MAC `30:07:5c:49:1b:c8`؛ ترتيب ثابت (hostname ثم IP ثم MAC)؛ MAC بحروف مختلفة يندمج.
  - `DeviceStatusCalculatorTest`: آخر ظهور == آخر مزامنة و`now-lastSeen < 24h` → `ONLINE`؛ مزامنة أحدث من آخر ظهور → `OFFLINE`؛ `now - lastSeenOnline >= 24h` → `STALE` حتى لو كان ONLINE سابقاً؛ `lastSeenOnline=null` → `STALE`؛ `lastDeviceSyncAt=null` مع ظهور حديث → `OFFLINE`؛ حدود 23:59:59 و24:00:00 بالضبط.
- [ ] **Step 2: شغّل الاختبارات وتأكد من الفشل** — `.\gradlew.bat testDebugUnitTest --tests "*DeviceMergerTest" --tests "*DeviceStatusCalculatorTest" --console=plain`.
- [ ] **Step 3: نفّذ `DeviceModels.kt`, `DeviceMerger.kt`, `DeviceStatusCalculator.kt`** — `normalizeMac` عبر regex + فحص unicast؛ `merge` يوحّد بـ MAC المطبّع، يفضّل المضيف غير المجهول من ARP ثم Wi‑Fi، يحفظ `commentRawB64` من ARP للحجب لاحقاً، ولا يختلق IP/SSID/rssi لعنصر ARP فقط.
- [ ] **Step 4: شغّل الاختبارات وتأكد من النجاح ثم `git commit -am "feat: add MAC-normalized device merger and status calculator"`.**

### المهمة 2.2 — `DeviceRepository` + تتبع الأجهزة + إشعار الجهاز الجديد (أساس)

**Files:**
- Modify: `app/src/main/java/com/qusay/netiscontroller/data/local/DeviceDao.kt` (أضف `get(mac)` موجود؛ أضف ما يلزم)
- Modify: `app/src/main/java/com/qusay/netiscontroller/data/local/DeviceObservationDao.kt` (أضف `latest(mac)`, `deleteOlderThan(cutoff)`)
- Create: `app/src/main/java/com/qusay/netiscontroller/data/repository/DeviceRepository.kt`
- Create: `app/src/main/java/com/qusay/netiscontroller/domain/notifications/DeviceEventNotifier.kt`
- Create: `app/src/main/java/com/qusay/netiscontroller/platform/AndroidDeviceNotifier.kt`
- Modify: `app/src/main/java/com/qusay/netiscontroller/data/prefs/RouterPreferences.kt` (أضف `newDeviceNotifications: Boolean = true` إلى `AppSettings` + `setNewDeviceNotifications`)
- Modify: `app/src/main/java/com/qusay/netiscontroller/NetisApplication.kt` (أنشئ قناة `new_devices` باسمها المترجم أو العام؛ لا قناة مراقبة قديمة)
- Test: `app/src/test/java/com/qusay/netiscontroller/data/repository/DeviceRepositoryTest.kt`

**Interfaces:**
```kotlin
interface DeviceEventNotifier { suspend fun notifyNewDevices(devices: List<KnownDeviceView>) }
@Singleton class AndroidDeviceNotifier @Inject constructor(@ApplicationContext context: Context, prefs: RouterPreferences) : DeviceEventNotifier
data class DevicesSyncSnapshot(val activeCount: Int)
data class KnownDeviceView(
    val mac: String, val displayName: String, val routerHostname: String?, val customName: String?, val category: String?, val icon: String?,
    val ip: String?, val connection: DeviceConnection?, val ssid: String?, val rssi: Int?, val txPackets: Long?, val rxPackets: Long?,
    val isRandomMac: Boolean, val status: DeviceStatus, val firstSeen: Long, val lastSeen: Long, val lastSeenOnline: Long?
)
data class DeviceSyncResult(val newDevices: List<KnownDeviceView>, val totalKnown: Int)
@Singleton class DeviceRepository @Inject constructor(
    private val deviceDao: DeviceDao, private val observationDao: DeviceObservationDao,
    private val snapshotStore: RouterSnapshotStore, private val clock: Clock, private val notifier: DeviceEventNotifier,
    @ApplicationScope private val scope: CoroutineScope
) {
    val devices: StateFlow<List<KnownDeviceView>>
    fun observeDevice(mac: String): Flow<KnownDeviceView?>
    suspend fun loadCache()
    suspend fun sync(merged: List<MergedClient>, now: Long = clock.now()): DeviceSyncResult
    suspend fun updateMetadata(mac: String, customName: String?, category: String?, icon: String?)
    suspend fun clear()
}
```

- [ ] **Step 1: اكتب الاختبارات الفاشلة** (`DeviceRepositoryTest` بـ DAOs وهمية في الذاكرة + `RouterSnapshotDao` وهمي + `RouterSnapshotStore` حقيقي + `DeviceEventNotifier` وهمي + `Clock` ثابت):
  - `sync` أول مرة مع 3 أجهزة: يُرجع 3 كأجهزة جديدة، يُدرجها في DB، `devices` تبث 3 ONLINE، `firstSeen=lastSeen=lastSeenOnline=now`، snapshot `DEVICES.updatedAt=now`، ويُستدعى notifier مرة واحدة بالثلاثة.
  - `sync` ثانية بنفس الأجهزة: `newDevices` فارغة، لا استدعاء notifier ثانٍ، قيم `customName/category/icon` المحفوظة لا تُمس، `firstSeen` ثابت و`lastSeen` يتحدث.
  - `sync` ثالث بجهازين فقط (غياب الثالث): الغائب `OFFLINE` (آخر ظهوره < آخر مزامنة) مع بقاء بياناته؛ لا يُحذف.
  - `updateMetadata` بحقول فارغة → null وتُحفظ كـ null؛ `displayName = customName ?: routerHostname ?: "device_unnamed"` (النص المترجم يُطبَّق في UI وليس في الطبقة).
  - `lastSeenOnline` أقدم من 24 ساعة → `STALE` عند نفس التدفق.
  - تضخيم الملاحظات: لا تُدرج ملاحظة جديدة لنفس الجهاز قبل 5 دقائق؛ تُدرج عند أول ظهور/بعد 5 دقائق؛ تُحذف الملاحظات الأقدم من 7 أيام.
  - `observeDevice(mac)` يعيد الجهاز الصحيح/null.
- [ ] **Step 2: شغّل الاختبار وتأكد من الفشل** — `.\gradlew.bat testDebugUnitTest --tests "*DeviceRepositoryTest" --console=plain`.
- [ ] **Step 3: نفّذ.**
  - `DeviceRepository.devices`: `combine(deviceDao.observeAll(), snapshotStore.observe(SnapshotKey.DEVICES, DevicesSyncSnapshot::class.java))` داخل `scope`، احسب `status` بـ `DeviceStatusCalculator.status(lastSeenOnline, lastSyncAt, clock.now())`؛ `loadCache` يستدعي `snapshotStore.get` (أو يعتمد على observe) لتحميل `lastSyncAt`.
  - `sync`: اقرأ `allMacs()` قبل الإدراج لتحديد الجدد؛ لكل عنصر madmuj أنشئ/حدّث `DeviceEntity` مع الحفاظ على الحقول المخصصة و`firstSeen`؛ أدخل `DeviceObservationEntity` بفاصل 5 دقائق (`OBSERVATION_INTERVAL_MS = 300_000L`)؛ احذف الملاحظات الأقدم من 7 أيام؛ خزّن `DevicesSyncSnapshot(merged.size)` بمفتاح `DEVICES` ووقت `now`؛ استدعِ `notifier.notifyNewDevices(newDevices)` إن لم تكن فارغة؛ أعد `DeviceSyncResult`.
  - `AndroidDeviceNotifier`: تحقق من `Build.VERSION.SDK_INT` وصلاحية `POST_NOTIFICATIONS` (Android 13+) و`prefs.settings.first().newDeviceNotifications`؛ إن نجح أرسل إشعاراً واحداً (أو مجمّعاً) على قناة `new_devices` بعنوان/نص محليين وأيقونة صغيرة؛ بدون MAC حساس؟ اسم الجهاز/العنوان يكفي. لا يرمي استثناء إن مُنعت الصلاحية.
- [ ] **Step 4: شغّل الاختبار وتأكد من النجاح ثم `git commit -am "feat: add device repository with tracking, states and new-device notification"`.**

### المهمة 2.3 — قراءات Wi‑Fi وWAN/LAN والوقت والفلتر وQoS والسجل + جداول التعداد الآمنة

**Files:**
- Modify: `app/src/main/java/com/qusay/netiscontroller/data/router/NetisModels.kt` (أضف نماذج القراءة الآمنة أدناه)
- Modify: `app/src/main/java/com/qusay/netiscontroller/data/router/RouterContracts.kt` (وسّع `RouterApi`)
- Modify: `app/src/main/java/com/qusay/netiscontroller/data/router/NetisRouterApi.kt` (نفّذ القراءات)
- Create: `app/src/main/java/com/qusay/netiscontroller/domain/wifi/WifiEnums.kt`
- Create: `app/src/test/resources/fixtures/{wlan,wan_lan,time,filter,qos,sys_log}.json` (استجابات حيّة منقّاة من الأسرار)
- Test: `app/src/test/java/com/qusay/netiscontroller/data/router/NetisRouterApiReadsTest.kt`
- Test: `app/src/test/java/com/qusay/netiscontroller/domain/wifi/WifiEnumsTest.kt`

**Interfaces:**
```kotlin
data class WlanSlot(
    val index: Int, val id: Int?, val ssid: String?, val enabled: Boolean, val hidden: Boolean,
    val encrypt: Int?, val wlanBand: Int?, val channel: Int?, val channelWidth: Int?,
    val wlanMacAddr: String?, val wscEnabled: Boolean?, val wscConfigured: Int?, val wlanMode: Int?, val access: Int?, val rfPower: Int?
)
data class WlanRadioInfo(val actualChannel: Int?, val clients: List<WifiClient>)
data class WlanData(val identity: RouterIdentity, val wlanNum: Int?, val wl2gIdx: Int?, val slots: List<WlanSlot>, val radio: WlanRadioInfo?)
data class WanLanData(
    val identity: RouterIdentity, val connected: Boolean?, val wanIp: String?, val wanSubnetMask: String?, val wanDefGw: String?, val wanMac: String?,
    val dns1: String?, val dns2: String?, val lanIpAddr: String?, val lanSubMask: String?, val dhcpEnabledRaw: Int?,
    val dhcpClientStart: String?, val dhcpClientEnd: String?, val dhcpLeaseTime: Long?, val stpEnabled: Boolean?, val deviceName: String?, val domainName: String?,
    val nic0Addr: String?, val nic1Addr: String?, val lanAutoDns: Int?
)
data class TimeData(val timeNow: String?, val sysDate: String?, val ntpEnabled: Boolean?, val ntpTimeZone: String?, val ntpServIp: String?)
data class FilterData(val enabled: Boolean?, val mode: Int?, val list: List<MacFilterEntry>, val ipFilterEnabled: Boolean?, val urlFilterEnabled: Boolean?)
data class QosRule(val id: Int?, val comment: String?, val macAddr: String?, val rateUp: Long?, val rateDown: Long?, val ceilUp: Long?, val ceilDown: Long?)
data class QosData(val enabled: Boolean?, val speedUp: Long?, val speedDown: Long?, val ruleCount: Int?, val rules: List<QosRule>)
data class SysLogEntry(val id: String?, val time: String?, val msg: String?)
data class SysLogData(val entries: List<SysLogEntry>)
interface RouterApi {
    // ... دوال المرحلة 1 ...
    suspend fun readWlan(): ApiResult<WlanData>
    suspend fun readWanLan(): ApiResult<WanLanData>
    suspend fun readTime(): ApiResult<TimeData>
    suspend fun readFilter(): ApiResult<FilterData>
    suspend fun readQos(): ApiResult<QosData>
    suspend fun readSysLog(): ApiResult<SysLogData>
}
enum class WifiSecurity(val wireValue: Int) { OPEN(0), WPA_PSK(2), WPA2_PSK(4), WPA_WPA2_PSK(6) }
enum class WifiMode(val wireValue: Int) { B(1), G(2), N(8), BG(3), GN(10), BGN(11) }
enum class WifiWidth(val wireValue: Int) { M20(0), M40(1) }
sealed interface ChannelOption { data object Auto : ChannelOption; data class Fixed(val channel: Int) : ChannelOption }
object WifiEnums {
    fun security(value: Int?): WifiSecurity?
    fun mode(value: Int?): WifiMode?
    fun width(value: Int?): WifiWidth?
    fun channel(value: Int?): ChannelOption? // 0=Auto, 1..13=Fixed, غير ذلك null
}
```

- [ ] **Step 1: اكتب الاختبارات الفاشلة.**
  - `WifiEnumsTest`: القيم 0,2,4,6 للأمان؛ 1,2,8,3,10,11 للنمط؛ 0,1 للعرض؛ 0→Auto، 1..13→Fixed، 14/-1/null→null؛ القيم غير المعروفة (مثل 16/20) → null ولا تُعرض.
  - `NetisRouterApiReadsTest` (MockWebServer + fixtures): كل قراءة ترسل `mode_name=skk_get&wl_link=0&app=<wlan|wan_lan|time|filter|qos|sys_log>`؛
    - `wlan` الحيّ: 6 فتحات، `slots[0]`: `ssid=="Elia110"`, `enabled==true`, `hidden==false`, `encrypt==4`, `wlanBand==11`, `channel==0`, `channelWidth==1`, `wscEnabled==true`; الفتحات 1..4 معطلة؛ الفتحة 5 معطلة؛ `radio.actualChannel==3` و4 عملاء بـ rssi وtx/rx packets؛ SSID b64 يُفكّ؛
    - `wan_lan`: `lanIpAddr=="192.168.1.1"`, `lanSubMask=="255.255.255.0"`, `dhcpEnabledRaw==2`, pool 100–200, lease 86400, `connected==true`؛ لا حقول ppp في النموذج؛
    - `time`: `ntpEnabled==true`, `ntpServIp=="time.windows.com"`, `ntpTimeZone` مفكوك من Base64؛ `filter`: `enabled==true`, `mode==1`, عنصران rule=0؛ `qos`: `enabled==true`, 5 قواعد؛ `sys_log`: 26 عنصراً.
    - **حماية الأسرار:** `Gson().toJson` لكل نموذج عام (wlan/wan_lan/time/filter/qos) لا يحتوي أي مفتاح/قيمة من: `wpaPsk`, `wepKey`, `wscPin`, `pppUsername`, `pppPassword` (استخدم قيم fixtures السرية الوهمية للتأكد من غيابها نصاً).
    - HTML → `Failure(SessionExpired)` لكل قراءة.
- [ ] **Step 2: شغّل الاختبارات وتأكد من الفشل** — `.\gradlew.bat testDebugUnitTest --tests "*WifiEnumsTest" --tests "*NetisRouterApiReadsTest" --console=plain`.
- [ ] **Step 3: نفّذ.**
  - في `NetisModels.kt`: دوال تحليل خاصة لكل استجابة، SSID/host/timezone عبر `Base64Codec.decodeUtf8`، أسماء المضيفين `Kg==` → `"*"` (يُعالج في الدمج)، القيم الغائبة → null، `wlanInfo` أول عنصر فقط إن وُجد، `apLinkList` → `WifiClient(mac, host, ssid=decoded, rssi, txPackets, rxPackets)` مع تطبيع MAC لاحقاً.
  - في `NetisRouterApi`: استخدم نفس `getJson(app)`؛ `readSysLog` لا يُسجَّل ولا يُخزَّن في الكاش؛ لا تُضف أي حقل غير موجود في `router-api.md`.
  - `WifiEnums`: القيم أعلاه فقط.
- [ ] **Step 4: شغّل الاختبارات وتأكد من النجاح ثم `git commit -am "feat: add verified Wi-Fi, network, filter, QoS and log read APIs"`.**

### المهمة 2.4 — توسيع `RouterRepository` بالقراءات + شاشات معلومات الراوتر/Wi‑Fi/الشبكة (قراءة فقط)

**Files:**
- Modify: `app/src/main/java/com/qusay/netiscontroller/domain/model/SnapshotKey.kt` (أضف `INFO("info")`)
- Modify: `app/src/main/java/com/qusay/netiscontroller/domain/net/PollingPolicy.kt` (أضف `WLAN_MS=15_000L`, `FILTER_MS=15_000L`, `SETTINGS_MS=60_000L`)
- Modify: `app/src/main/java/com/qusay/netiscontroller/data/repository/RouterRepository.kt` (وسّع `RouterRepositoryState` + `refreshTick(now, force)` + `refreshQos()` + `refreshSysLog()`)
- Modify: `app/src/main/java/com/qusay/netiscontroller/ui/AppViewModel.kt` (استخدم `refreshTick`؛ أضف `refreshNow(force=true)`)
- Create: `app/src/main/java/com/qusay/netiscontroller/ui/screens/settings/SettingsViewModel.kt`
- Rewrite: `app/src/main/java/com/qusay/netiscontroller/ui/screens/settings/SettingsScreen.kt` (قائمة: Router Info / Wi‑Fi / Network + Logout)
- Create: `app/src/main/java/com/qusay/netiscontroller/ui/screens/settings/RouterInfoScreen.kt`
- Create: `app/src/main/java/com/qusay/netiscontroller/ui/screens/settings/NetworkScreen.kt`
- Create: `app/src/main/java/com/qusay/netiscontroller/ui/screens/wifi/WifiScreen.kt`
- Modify: `app/src/main/java/com/qusay/netiscontroller/ui/navigation/AppDestinations.kt` و`ui/screens/RouterApp.kt` (مسارات: `settings/router-info`, `settings/network`, `settings/wifi`)
- Modify: `values/strings.xml` و`values-ar/strings.xml`
- Test: `app/src/test/java/com/qusay/netiscontroller/data/repository/RouterRepositoryReadsTest.kt`
- Test (androidTest): `app/src/androidTest/java/com/qusay/netiscontroller/ui/ReadScreensContentTest.kt`

**Interfaces:**
```kotlin
data class RouterRepositoryState(
    val connection: ConnectionStatus = ConnectionStatus.AUTH_REQUIRED,
    val dashboard: DashboardSnapshot? = null, val dashboardUpdatedAt: Long? = null,
    val info: RouterInfo? = null, val infoUpdatedAt: Long? = null,
    val wanLan: WanLanData? = null, val wanLanUpdatedAt: Long? = null,
    val wlan: WlanData? = null, val wlanUpdatedAt: Long? = null,
    val filter: FilterData? = null, val filterUpdatedAt: Long? = null,
    val time: TimeData? = null, val timeUpdatedAt: Long? = null,
    val qos: QosData? = null, val qosUpdatedAt: Long? = null,
    val isRefreshing: Boolean = false, val consecutiveFailures: Int = 0,
    val lastError: ApiFailure? = null, val lastAuxError: ApiFailure? = null
)
// RouterRepository:
suspend fun refreshTick(now: Long = clock.now(), force: Boolean = false): RefreshResult
suspend fun refreshQos(): ApiResult<QosData> // تحديث عند فتح QoS/بعد عملية
suspend fun refreshSysLog(): ApiResult<SysLogData> // بدون كاش
// SettingsViewModel:
val state: StateFlow<RouterRepositoryState>; fun refreshAll(); fun refreshQos(); fun refreshSysLog()
// Composables عديمة الحالة للاختبار:
@Composable fun RouterInfoContent(state: RouterRepositoryState)
@Composable fun NetworkContent(state: RouterRepositoryState)
@Composable fun WifiContent(state: RouterRepositoryState, onRefresh: () -> Unit)
```

- [ ] **Step 1: اكتب الاختبارات الفاشلة.**
  - `RouterRepositoryReadsTest`: (نفس أدوات 1.6)
    - تحميل الكاش لكل المفاتيح (`DASHBOARD/INFO/WLAN/WAN_LAN/FILTER/QOS/TIME`) يظهر في الحالة فوراً دون شبكة.
    - `refreshTick(now=1000)` يقرأ `routerState, routerInfo, wlan, filter, wan_lan, time`؛ `refreshTick(now=6000)` يقرأ `routerState` فقط؛ عند `now=16000` يقرأ `routerState + wlan + filter`؛ عند `now=31000` يقرأ `routerState + routerInfo`؛ عند `now=61000` يقرأ `routerState + wlan + filter + routerInfo + wan_lan + time`. (استخدم Clock وهمي وتحقق من طلبات MockWebServer بالترتيب/العدد.)
    - فشل `wlan` الثانوي لا يفشل `refreshTick` إن نجح `routerState`: تبقى آخر `wlan` ووقتها، ويُضبط `lastAuxError`؛ نجاح لاحق يمسحه.
    - `force=true` يقرأ كل شيء فوراً.
    - `refreshQos` يقرأ `app=qos` ويخزّن QOS؛ `refreshSysLog` يقرأ `app=sys_log` ولا يكتب أي snapshot في `router_snapshots`.
    - كل snapshots المخزنة لا تحتوي أسراراً (wlan/wan_lan/time/filter/qos).
  - `ReadScreensContentTest`: `RouterInfoContent` مع حالة فيها info/wanLan يعرض القيم الحقيقية؛ الحرارة/الألياف/DSL تعرض «Unavailable» وليس أصفاراً؛ `WifiContent` مع `WlanData` تجريبي يعرض `Elia110` وWPA2 وb/g/n و40M والقناة الفعلية 3 وعدد العملاء 4، يعرض الفتحات 1..4 كضيف معطّل `netis-VIP`، **ولا يعرض** 5GHz/الفتحة 6؛ `NetworkContent` يعرض LAN/DHCP/WAN/DNS من البيانات؛ لا تظهر أي قيمة مخترعة عند null.
- [ ] **Step 2: شغّل الاختبارات وتأكد من الفشل.**
- [ ] **Step 3: نفّذ.**
  - `RouterRepository`: في `init` اجمع `observe` لكل مفاتيح الكاش (DASHBOARD, INFO, WLAN, WAN_LAN, FILTER, QOS, TIME)؛ `refreshTick` كما في الجدول الزمني أعلاه؛ ثبّت `lastReadAt` بمعرفات داخلية (clock)؛ القراءات الثانوية تُنفَّذ بعد نجاح `routerState`؛ كل نجاح يخزّن snapshot آمن ويحدّث `updatedAt`؛ أي `SessionExpired` من الأساسي → `SESSION_EXPIRED` + إبقاء الكاش. `refreshQos`/`refreshSysLog` يمرّان عبر `session.authorized`.
  - `RouterInfoContent`: اقرأ من `info` + `wanLan` + `time` + `dashboard` فقط؛ WAN/LAN/DHCP/NTP/uptime/CPU/RAM/اسم الجهاز/اللاسلكي/الفلاش؛ الحرارة/الألياف/DSL = "Unavailable — غير مدعوم في هذا الإصدار".
  - `WifiContent`: main = الفهرس `wl2gIdx ?: 0`؛ اعرض الفتحات 1..4 (ضيف) كمعطّلة/حالتها الحقيقية؛ أخفِ الفتحة 5 (الراديو الثاني)؛ لا 5GHz؛ زر تحديث فقط (التعديل في المرحلة 3)؛ استخدم `WifiEnums` — أي قيمة غير معروفة = "Unavailable".
  - `NetworkContent`: WAN/DNS/LAN/DHCP/lease/STP/domain/time من `wanLan/time`؛ قراءة فقط. لا تعديل DNS/WAN.
  - `SettingsScreen`: قائمة تنقّل للإعدادات الثلاثة + تسجيل خروج (محلي)؛ لا عناصر لميزات غير منجزة. أضف كل النصوص AR/EN.
- [ ] **Step 4: شغّل `testDebugUnitTest assembleDebug` + اختبار androidx/compose ذا الصلة، ثم `git commit -am "feat: add cached router reads and read-only settings/wifi screens"`.**

### المهمة 2.5 — قائمة الأجهزة وتفاصيلها وتسميتها محلياً + ربط اللوحة + صلاحية الإشعارات

**Files:**
- Modify: `app/src/main/java/com/qusay/netiscontroller/domain/devices/DeviceModels.kt` (أضف `DeviceCategory`, `DeviceIcon` كقيم محلية ثابتة)
- Modify: `app/src/main/java/com/qusay/netiscontroller/data/repository/RouterRepository.kt` (أدخل `DeviceRepository`؛ في `refreshTick` بعد نجاح `routerState` ابنِ `RouterOwned` من `wanLan/wlan/routerState` ثم `deviceRepository.sync(DeviceMerger.merge(...))`)
- Create: `app/src/main/java/com/qusay/netiscontroller/ui/screens/devices/DevicesTabViewModel.kt`
- Create: `app/src/main/java/com/qusay/netiscontroller/ui/screens/devices/DevicesTabScreen.kt` (لوحة القيادة أعلى القائمة + بحث + قائمة الأجهزة)
- Create: `app/src/main/java/com/qusay/netiscontroller/ui/screens/devices/DeviceDetailScreen.kt` + `DeviceDetailViewModel.kt`
- Create: `app/src/main/java/com/qusay/netiscontroller/ui/components/NotificationPermissionEffect.kt`
- Modify: `app/src/main/java/com/qusay/netiscontroller/ui/navigation/AppDestinations.kt` و`ui/screens/RouterApp.kt` (مسار `device/{mac}`، إخفاء شريط التبويبات في التفاصيل)
- Modify: `ui/screens/DashboardScreen.kt` (أضف عدّادات الأجهزة: متصل/غير متصل/قديم + عدد قواعد المنع من `filter`)
- Modify: `ui/screens/RouterApp.kt` (استدعِ `NotificationPermissionEffect` بعد الدخول على Android 13+)
- Modify: `values/strings.xml` و`values-ar/strings.xml` (تسميات الأجهزة، التصنيفات، الأيقونات، الحالات، Unavailable)
- Test: `app/src/test/java/com/qusay/netiscontroller/data/repository/RouterRepositoryDevicesTest.kt`
- Test (androidTest): `app/src/androidTest/java/com/qusay/netiscontroller/ui/DevicesScreensContentTest.kt`

**Interfaces:**
```kotlin
enum class DeviceCategory { PHONE, COMPUTER, TV, IOT, CONSOLE, OTHER }
enum class DeviceIcon { PHONE, LAPTOP, TV, IOT, GAME, UNKNOWN }
@HiltViewModel class DevicesTabViewModel @Inject constructor(deviceRepo: DeviceRepository, routerRepo: RouterRepository) : ViewModel() {
    val devices: StateFlow<List<KnownDeviceView>>
    val routerState: StateFlow<RouterRepositoryState>
    fun updateMetadata(mac: String, customName: String?, category: String?, icon: String?)
}
@HiltViewModel class DeviceDetailViewModel @Inject constructor(savedStateHandle: SavedStateHandle, deviceRepo: DeviceRepository, routerRepo: RouterRepository) : ViewModel() {
    val device: StateFlow<KnownDeviceView?>
    val routerState: StateFlow<RouterRepositoryState>
    fun updateMetadata(mac: String, customName: String?, category: String?, icon: String?)
}
@Composable fun DevicesTabContent(devices: List<KnownDeviceView>, routerState: RouterRepositoryState, onOpenDevice: (String) -> Unit, onRefresh: () -> Unit)
@Composable fun DeviceDetailContent(device: KnownDeviceView?, routerState: RouterRepositoryState, onBack: () -> Unit, onSaveMetadata: (String?, String?, String?) -> Unit)
```
`KnownDeviceView.displayName` = `customName ?: routerHostname` (nullable؛ UI تستخدم `stringResource(R.string.device_unnamed)` عند null).

- [ ] **Step 1: اكتب الاختبارات الفاشلة.**
  - `RouterRepositoryDevicesTest`: بعد `refreshTick` ناجح مع `routerState.arpList` + `wlan.radio.clients`: يُستدعى `deviceRepository.sync` بقائمة مدموجة صحيحة (عميل Wi‑Fi له rssi/ssid، ARP فقط بلا rssi)، ويُستبعد WAN MAC `30:07:5c:49:1b:c8`; جهاز جديد → notifier مرة واحدة؛ tick ثانٍ → لا إشعار؛ فشل `routerState` → لا `sync` ولا إشعار.
  - `DevicesScreensContentTest`: القائمة تعرض الأسماء المخصّصة/اسم الراوتر/«جهاز غير مسمى»، حالة متصل/غير متصل/قديم، شارة MAC عشوائي، وعدد قواعد المنع من `filter` (وليس «محجوب» فعلياً)؛ البحث يرشّح بالاسم/IP/MAC؛ التفاصيل تعرض IP/MAC/النوع/SSID/RSSI/حزم tx/rx موسومة «حزم»، وتُظهر «Unavailable» لسرعة الوصلة/مدة الاتصال/السرعة اللحظية/استهلاك البيانات لكل جهاز؛ حوار التسمية يحفظ `customName/category/icon` ويعيدها للـ callback؛ لا يظهر أي زر حجب في هذه المرحلة.
- [ ] **Step 2: شغّل الاختبارات وتأكد من الفشل.**
- [ ] **Step 3: نفّذ.**
  - `RouterOwned` في `RouterRepository`: MACs = `stWanMacAddr`, `wanLan.wanMac`, `wanLan.nic0Addr`, `wanLan.nic1Addr`, كل `wlan.slots.wlanMacAddr`؛ IPs = `wanLan.lanIpAddr`, `state.stWanDefGw`, `state.stWanIpAddr`. مرّر `wifiClients = routerState.wlan?.radio?.clients ?: emptyList()` من آخر `WlanData` متاح (المخزّن أو المُحدَّث في نفس الـ tick).
  - `DevicesTabViewModel`: اجمع `deviceRepo.devices` و`routerRepo.state` عبر `stateIn`؛ `DevicesTabContent` ترتّب Dashboard أولاً ثم حقل بحث ثم `LazyColumn` (مفاتيح `mac`) مع عناصر قابلة للنقر. `DeviceDetailViewModel`: `savedStateHandle.get<String>("mac")`، اجمع `deviceRepo.observeDevice(mac)` و`routerRepo.state`.
  - تفاصيل الجهاز: اعرض فقط الحقول الحقيقية + بطاقة "غير متاح في هذا الإصدار" للحقول غير المدعومة صراحة؛ حوار تعديل الاسم/التصنيف/الأيقونة محلي فقط (لا يُرسل للراوتر) بتأكيد؛ قيم `category/icon` تُخزَّن كأسماء enum نصية.
  - `NotificationPermissionEffect`: على API 33+ إن لم تُمنح الصلاحية أطلق `RequestPermission` مرة واحدة بعد أول دخول ناجح؛ لا تُعطّل التطبيق إن رُفضت.
  - عدّادات اللوحة: `online/offline/stale` من `devices`، و«قواعد المنع» = عدد عناصر `filter.list` بـ `rule == 0` (وليس ادعاء أن الجهاز محجوب فعلياً).
- [ ] **Step 4: شغّل الاختبارات وتأكد من النجاح ثم `git commit -am "feat: add real device list, details, local metadata and dashboard counts"`.**

### المهمة 2.6 — محرّك الاستهلاك التقديري من `conn_speed` + دورة الفاتورة

**Files:**
- Create: `app/src/main/java/com/qusay/netiscontroller/domain/usage/UsageModels.kt`
- Create: `app/src/main/java/com/qusay/netiscontroller/domain/usage/UsageIntegrator.kt`
- Create: `app/src/main/java/com/qusay/netiscontroller/domain/usage/BillingCycle.kt`
- Create: `app/src/main/java/com/qusay/netiscontroller/data/local/UsageStore.kt` (`interface UsageStore` + `RoomUsageStore`)
- Create: `app/src/main/java/com/qusay/netiscontroller/data/repository/UsageRepository.kt`
- Modify: `app/src/main/java/com/qusay/netiscontroller/di/DatabaseModule.kt` (bind `UsageStore`→`RoomUsageStore`) و`di/AppModule.kt` (provide `ZoneId`)
- Modify: `app/src/main/java/com/qusay/netiscontroller/data/prefs/RouterPreferences.kt` (أضف `billingCycleStartDay: Int = 1` + setter يتحقق 1..31)
- Modify: `app/src/main/java/com/qusay/netiscontroller/data/repository/RouterRepository.kt` (أدخل `UsageRepository`؛ نجاح `refreshTick` الأساسي → `recordSpeedReading(state.connSpeedBytesPerSec, now)`؛ أي فشل أساسي/جلسة/خروج → `breakSession()`)
- Test: `app/src/test/java/com/qusay/netiscontroller/domain/usage/UsageIntegratorTest.kt`
- Test: `app/src/test/java/com/qusay/netiscontroller/domain/usage/BillingCycleTest.kt`
- Test: `app/src/test/java/com/qusay/netiscontroller/data/repository/UsageRepositoryTest.kt`

**Interfaces:**
```kotlin
data class SpeedSample(val at: Long, val bytesPerSec: Long)
data class BucketDelta(val bucketStart: Long, val seconds: Long, val bytes: Long)
object UsageIntegrator {
    const val MAX_GAP_MS = 10_000L
    fun integrate(previous: SpeedSample, current: SpeedSample, zone: ZoneId): List<BucketDelta>
}
data class DateRange(val startInclusive: Long, val endExclusive: Long)
object BillingCycle {
    fun cycleRange(now: Long, startDay: Int, zone: ZoneId): DateRange // 1..31 مع قصّ اليوم لآخر الشهر
    fun lastDaysRange(now: Long, days: Int, zone: ZoneId): DateRange // يشمل اليوم الحالي
}
data class UsageSummary(
    val startInclusive: Long, val endExclusive: Long, val estimatedBytes: Long, val secondsCovered: Long,
    val coverageRatio: Double, val buckets: List<UsageBucketEntity>
)
interface UsageStore {
    suspend fun sample(): UsageSampleEntity?
    suspend fun clearSample()
    suspend fun applyIntegration(deltas: List<BucketDelta>, newSample: UsageSampleEntity) // transaction
    fun observeBuckets(fromInclusive: Long, toExclusive: Long): Flow<List<UsageBucketEntity>>
    suspend fun clearAll()
}
@Singleton class RoomUsageStore @Inject constructor(db: AppDatabase, dao: UsageDao) : UsageStore
@Singleton class UsageRepository @Inject constructor(store: UsageStore, clock: Clock, zone: ZoneId, prefs: RouterPreferences) {
    val lastSample: StateFlow<SpeedSample?>
    suspend fun recordSpeedReading(bytesPerSec: Long?, now: Long = clock.now())
    suspend fun breakSession()
    fun observeBuckets(fromInclusive: Long, toExclusive: Long): Flow<List<UsageBucketEntity>>
    fun observeSummary(range: DateRange): Flow<UsageSummary>
    suspend fun clearAll()
}
```

- [ ] **Step 1: اكتب الاختبارات الفاشلة.**
  - `UsageIntegratorTest` (UTC): عيّنتان 100 ثم 200 خلال 5000ms → دلتا واحدة `seconds=5`, `bytes≈750`؛ 0→0 خلال 5s → `seconds=5, bytes=0` (تغطية بلا بيانات مستخدمة، ليست فجوة)؛ فجوة 10000ms بالضبط تُقبل؛ 10001ms → فارغ؛ `at` غير متزايد أو سالب → فارغ؛ سرعة سالبة → فارغ؛ عبور حد الساعة (10:59:58 → 11:00:03) يُقسم إلى دلتين بنسب الوقت الصحيحة؛ تغيير المنطقة الزمنية يغيّر حدود الدلاء؛ DST (مثلاً `America/New_York` يوم تغيير الساعة) لا يرمي ويقسّم بحدود الساعة الصحيحة.
  - `BillingCycleTest`: `startDay=1` في 2026-01-15 → [2026-01-01, 2026-02-01) بتوقيت UTC؛ `startDay=15` وnow قبل 15 → تبدأ من الشهر السابق؛ `startDay=31` في فبراير 2026 (غير كبيس) → 28 فبراير؛ الآن 15 فبراير مع startDay=31 → [31 يناير, 28 فبراير)؛ `lastDaysRange(now, 7)` يشمل اليوم الحالي (7 أيام كاملة)؛ startDay خارج 1..31 يُرفض في `RouterPreferences` (يبقى السابق).
  - `UsageRepositoryTest` (Fake `UsageStore` + Clock/ZoneId ثابتان): أول قراءة لا تضيف دلتا؛ 3 قراءات كل 5 ثوانٍ 100→200→200 تضيف `sampleCount` صحيحاً و`secondsSampled=10` و`estimatedBytes=750+1000`؛ بعد فجوة 15s لا يُدمج الفارق لكن القراءة الجديدة تصبح نقطة الانطلاق؛ `breakSession` يمنع دمج القراءة التالية حتى لو كانت بعد 2s؛ `bytesPerSec=null`/سالب يستدعي break؛ إعادة إنشاء Repository مع sample محفوظ حديث (<10s) تكمل؛ sample أقدم من 10s لا يكمل؛ `observeSummary` يحسب الإجمالي ونسبة التغطية (0 عند غياب البيانات، وليس صفراً مضللاً)؛ `clearAll` يمسح العينات والدلاء.
- [ ] **Step 2: شغّل الاختبارات وتأكد من الفشل.**
- [ ] **Step 3: نفّذ.**
  - `UsageIntegrator`: احسب المتوسط `(prev + curr)/2.0` بايت/ثانية؛ قسّم المجال `[prev.at, curr.at]` عند حدود الساعة في `zone` عبر `Instant.atZone(zone).truncatedTo(ChronoUnit.HOURS).plusHours(1).toInstant()`؛ `seconds = segMs / 1000`؛ `bytes = round(avg * segMs / 1000.0)`؛ اجمع الأجزاء لنفس الـ bucket؛ `bucketStart = بداية الساعة epochMs`.
  - `UsageRepository`: `recordSpeedReading` يتجاهل السالب/الـ null بمسح العينة الحالية؛ إن وُجدت سابقة والفرق ≤10s استخدم `UsageIntegrator` و`store.applyIntegration`؛ خزّن العينة الجديدة دائماً؛ `applyIntegration` داخل `db.withTransaction`: لكل دلتا اقرأ `bucket` أو أنشئ صفاً واجمع `secondsSampled/estimatedBytes/sampleCount+1` ثم `putSample`. `observeSummary` يجمع `observeBuckets` ويحسب `estimatedBytes`، `secondsCovered`، `coverageRatio = secondsCovered / ((end-start)/1000.0)` (مقصوصة 0..1)، **دون** اختراع صفر لدلاء غير موجودة (اترك `buckets` كما هي؛ الواجهة ترسم الفجوات).
  - `RoomUsageStore`: ينفّذ العقد عبر `UsageDao` و`AppDatabase.withTransaction`.
  - اربط `RouterRepository`: قراءة `conn_speed` تُسجَّل في نفس لحظة نجاح القراءة؛ أي `Failure` أساسي (شبكة/HTTP/جلسة) + `logout` ينادي `breakSession()`؛ لا استدعاء من العامل الدوري (المرحلة 4).
- [ ] **Step 4: شغّل الاختبارات وتأكد من النجاح ثم `git commit -am "feat: add estimated usage integrator, buckets and billing cycle"`.**

### المهمة 2.7 — شاشة الاستهلاك (تقديري) والمخططات والمجالات ودورة الفاتورة

**Files:**
- Create: `app/src/main/java/com/qusay/netiscontroller/domain/usage/UsageAggregator.kt` (`data class DailyUsage(date, estimatedBytes: Long?, secondsCovered, coverageRatio)` + `fun daily(buckets, range, zone): List<DailyUsage>`)
- Create: `app/src/main/java/com/qusay/netiscontroller/ui/screens/usage/UsageViewModel.kt`
- Create: `app/src/main/java/com/qusay/netiscontroller/ui/screens/usage/UsageScreen.kt` (يستبدل العنصر النائب)
- Create: `app/src/main/java/com/qusay/netiscontroller/ui/screens/usage/UsageChart.kt` (Canvas — بدون مكتبة خارجية)
- Modify: `app/src/main/java/com/qusay/netiscontroller/ui/screens/RouterApp.kt` (مسار Usage يستخدم `UsageScreen`)
- Modify: `app/src/main/java/com/qusay/netiscontroller/ui/screens/devices/DevicesTabViewModel.kt` + `DashboardScreen.kt` (بطاقة «استهلاك اليوم — تقديري» من `UsageRepository`)
- Modify: `values/strings.xml` و`values-ar/strings.xml`
- Test: `app/src/test/java/com/qusay/netiscontroller/domain/usage/UsageAggregatorTest.kt`
- Test: `app/src/test/java/com/qusay/netiscontroller/domain/usage/UsageViewModelTest.kt` (منطق المجالات/دورة الفاتورة بدون Android)
- Test (androidTest): `app/src/androidTest/java/com/qusay/netiscontroller/ui/UsageScreenContentTest.kt`

**Interfaces:**
```kotlin
enum class UsageRangeOption { LAST_7, LAST_30, LAST_60, CURRENT_CYCLE, CUSTOM }
data class UsageUiState(
    val selected: UsageRangeOption = UsageRangeOption.LAST_30,
    val range: DateRange, val summary: UsageSummary?, val daily: List<DailyUsage>,
    val billingCycleStartDay: Int, val lastSampleAt: Long?, val customStartEpochDay: Long?, val customEndEpochDay: Long?
)
@HiltViewModel class UsageViewModel @Inject constructor(repo: UsageRepository, prefs: RouterPreferences, clock: Clock, zone: ZoneId) : ViewModel() {
    val uiState: StateFlow<UsageUiState>
    fun select(option: UsageRangeOption)
    fun setCustomRange(startEpochDay: Long, endEpochDayInclusive: Long)
    fun setBillingCycleStartDay(day: Int)
}
@Composable fun UsageScreen(viewModel: UsageViewModel = hiltViewModel())
@Composable fun UsageContent(state: UsageUiState, onSelect: (UsageRangeOption) -> Unit, onCustomRange: (Long, Long) -> Unit, onBillingDay: (Int) -> Unit)
@Composable fun UsageChart(daily: List<DailyUsage>, modifier: Modifier = Modifier)
```
`UsageUiState.range` يُحسب من `BillingCycle`؛ `summary` عبر `observeSummary(range)`؛ `daily` عبر `UsageAggregator.daily`. `lastSampleAt` من `UsageRepository.lastSample`.

- [ ] **Step 1: اكتب الاختبارات الفاشلة.**
  - `UsageAggregatorTest`: دلاء ساعية في يومين متباعدين → يوم ببيانات `estimatedBytes` مجموع صحيح، يوم بلا دلاء `estimatedBytes=null` (وليس 0)، `coverageRatio` = ثواني مغطاة / طول اليوم (23h/25h لأيام DST)؛ حدود المجال `[start, endExclusive)`.
  - `UsageViewModelTest` (Fake store + clock ثابت + ZoneId UTC + prefs وهمي؟ استخدم RouterPreferences مع DataStore مؤقت): الخيارات 7/30/60 تعطي نطاقات صحيحة تشمل اليوم؛ CURRENT_CYCLE يستخدم `billingCycleStartDay`؛ CUSTOM يحوّل تواريخ شاملة إلى `[start, end+1day)`؛ تغيير يوم دورة الفاتورة يُحدِّث النطاق ويُحفظ في التفضيلات؛ يوم غير صالح يُرفض.
  - `UsageScreenContentTest`: لافتة «استهلاك تقديري مبني على قراءات سرعة الراوتر أثناء استخدام التطبيق — الفترات التي لم يعمل فيها التطبيق تظهر كفجوات» ظاهرة؛ الخيارات 7/30/60/الدورة الحالية/مخصص ظاهرة؛ يوم بلا بيانات يعرض «لا توجد بيانات» وليس 0؛ حالة لا عينات تعرض شرحاً صادقاً (وليس مخططاً فارغاً بأرقام)؛ المخطط يُرسم عند وجود بيانات؛ حوار دورة الفاتورة يستدعي `onBillingDay` بقيمة 1..31.
- [ ] **Step 2: شغّل الاختبارات وتأكد من الفشل.**
- [ ] **Step 3: نفّذ.**
  - `UsageAggregator`: وزّع كل bucket على يومه المحلي في `zone` (bucketStart هو بداية ساعة؛ مجموع الثواني/البايتات لليوم)؛ أنشئ صفاً لكل يوم في المجال؛ اليوم بلا buckets → `estimatedBytes=null`؛ غطِّ 0..1.
  - `UsageViewModel`: `billingCycleStartDay` من `prefs.settings`؛ `flatMapLatest` للمجال → `repo.observeSummary`؛ اجمع `lastSample`؛ `select`/`setCustomRange`/`setBillingCycleStartDay` (يتحقق 1..31 ثم يحفظ).
  - `UsageContent`: اختيارات المجال كـ FilterChips؛ بطاقة إجمالي تقديري + نسبة التغطية + تنبيه الفجوات؛ `UsageChart` أعمدة يومية (الأيام بلا بيانات بلا عمود، محور زمني LTR داخل تخطيط RTL للحفاظ على ترتيب الزمن)؛ قائمة تفاصيل يومية؛ Dialog لإعداد دورة الفاتورة؛ DatePicker للمجال المخصص (Material3)؛ كل النصوص من الموارد. لا تعرض «0» ليوم بلا بيانات.
  - اللوحة: بطاقة استهلاك اليوم من `UsageRepository.observeSummary(BillingCycle.lastDaysRange(now, 1, zone))`؛ إن لم توجد buckets → «لا توجد عينات بعد»؛ اعرض أيضاً نسبة التغطية وآخر عينة.
- [ ] **Step 4: شغّل الاختبارات وتأكد من النجاح ثم `git commit -am "feat: add estimated usage screen, charts and billing cycle UI"`.**

### المهمة 2.8 — تصدير CSV/PDF (أجهزة/سجل عمليات/استهلاك تقديري)

**Files:**
- Create: `app/src/main/java/com/qusay/netiscontroller/domain/export/ExportModels.kt`
- Create: `app/src/main/java/com/qusay/netiscontroller/domain/export/CsvExporter.kt`
- Create: `app/src/main/java/com/qusay/netiscontroller/domain/export/PdfReportBuilder.kt`
- Create: `app/src/main/java/com/qusay/netiscontroller/platform/ExportFileWriter.kt` (SAF `CreateDocument` + `ContentResolver.openOutputStream`)
- Create: `app/src/main/java/com/qusay/netiscontroller/data/repository/ExportRepository.kt`
- Modify: `app/src/main/java/com/qusay/netiscontroller/ui/screens/usage/UsageScreen.kt` + `SettingsScreen.kt` (زر تصدير CSV/PDF عبر `rememberLauncherForActivityResult(CreateDocument)`)
- Modify: `values/strings.xml` + `values-ar/strings.xml`
- Test: `app/src/test/java/com/qusay/netiscontroller/domain/export/CsvExporterTest.kt`
- Test: `app/src/test/java/com/qusay/netiscontroller/domain/export/PdfReportBuilderTest.kt`

**Interfaces:**
```kotlin
data class ExportData(
    val generatedAt: Long, val devices: List<KnownDeviceView>, val usageDaily: List<DailyUsage>,
    val range: DateRange, val rangeLabel: String, val operations: List<ExportOperationRow>,
    val routerModel: String?, val routerVersion: String?
)
data class ExportOperationRow(val requestedAt: Long, val type: String, val target: String?, val maskedNewValue: String?, val result: String, val verifiedReadBack: String?)
object CsvExporter {
    fun devicesCsv(devices: List<KnownDeviceView>): String
    fun usageCsv(daily: List<DailyUsage>, zone: ZoneId): String
    fun operationsCsv(rows: List<ExportOperationRow>, zone: ZoneId): String
}
object PdfReportBuilder { fun build(data: ExportData, zone: ZoneId, locale: Locale): ByteArray }
@Singleton class ExportRepository @Inject constructor(deviceRepo: DeviceRepository, usageRepo: UsageRepository, operationDao: OperationDao, snapshotStore: RouterSnapshotStore, clock: Clock) {
    suspend fun collect(range: DateRange, zone: ZoneId): ExportData
}
```
- [ ] **Step 1: اكتب الاختبارات الفاشلة.**
  - `CsvExporterTest`: UTF-8 BOM في البداية؛ رأس الأعمدة؛ تهريب الفواصل/علامات التنصيص/الأسطر الجديدة داخل القيم؛ جهاز باسم فيه فاصلة يُقتبس صحيحاً؛ يوم بلا بيانات `estimatedBytes` فارغ وليس `0`؛ الأرقام/التواريخ بصيغة ISO-8601 محلية؛ **لا** عمود لكلمة مرور/SSID-password/Cookie؛ إخراج أسماء أعمدة عربية/إنجليزية حسب اللغة.
  - `PdfReportBuilderTest` (JVM Android unit test مع `PdfDocument` قد يحتاج instrumented test؛ إن لم يتوفر استخدم `androidTest`): يبني مستنداً غير فارغ يبدأ بـ `%PDF`؛ عنوان التقرير، الموديل/الإصدار، ملخص الاستهلاك التقديري، تنبيه «قيمة تقديرية والفجوات غير محسوبة»؛ لا يُضمَّن أي سر (نفس بيانات fixtures السرية في `ExportData` السابقة).
- [ ] **Step 2: شغّل الاختبارات وتأكد من الفشل.**
- [ ] **Step 3: نفّذ.**
  - `CsvExporter`: RFC 4180، سطر `\r\n`، BOM، `null` → خلية فارغة.
  - `PdfReportBuilder`: `android.graphics.pdf.PdfDocument` + `StaticLayout` مع دعم RTL عند اللغة العربية (LayoutDirection) — اختبار على API 26+؛ إن كانت الكتابة العربية في `PdfDocument` غير مرضية استخدم WebView/HTML-to-PDF غير متصل إن لزم، لكن لا مكتبة تجمع بيانات.
  - `ExportRepository.collect`: يجمع من المستودعات/الـ DAOs؛ يقرأ `router_snapshots` للـ model/version فقط؛ **لا يلمس** `SecurityManager` ولا `RouterPreferences`؛ يتجاهل أي حقل سري.
  - `UsageScreen`/`SettingsScreen`: قائمة تصدير: CSV (أجهزة/استهلاك/سجل عمليات) وPDF تقرير مختصر؛ بعد نجاح الكتابة رسالة «تم الحفظ»؛ عند إلغاء SAF لا شيء؛ أي استثناء → رسالة فشل.
- [ ] **Step 4: شغّل الاختبارات وتأكد من النجاح ثم `git commit -am \"feat: add CSV/PDF export of devices, operations and estimated usage\"`.**
- [ ] **Step 5: افحص التسريب** — افتح ملف CSV/PDF مُصدَّراً وتأكد يدوياً من غياب كلمة المرور/الأسرار.

### بوابة خروج المرحلة 2 (على الراوتر الحقيقي — إلزامية)

- [ ] كل اختبارات المرحلتين تمر و`assembleDebug` ينجح.
- [ ] قائمة الأجهزة تطابق `routerState.arpList` + `wlanInfo.apLinkList` الحيّين (احفظ لقطة من PC في نفس اللحظة): عدد 6 ARP + أي Wi‑Fi-only = القائمة؛ أسماء الـ ARP الحقيقية كما هي؛ RSSI/حزم tx/rx مطابقة لـ `apLinkList`؛ MAC الراوتر وWAN غير ظاهرين.
- [ ] جهاز غير موجود في ARP يظهر «غير متصل» بعد تحديث؛ بعد 24 ساعة (أو بمحاكاة وقت الاختبار في اختبار الوحدة + فحص يدوي) «قديم»؛ إعادة تسمية جهاز تبقى بعد إعادة فتح التطبيق وبعد ترقية/إعادة تشغيل.
- [ ] شاشة Wi‑Fi تعرض `Elia110`، WPA2-Personal، b/g/n، 40M، القناة الفعلية 3، 4 عملاء، والفتحات 1..4 ضيف معطّلة `netis-VIP`، ولا تعرض 5GHz/الفتحة 6.
- [ ] معلومات الراوتر والشبكة تطابق القراءة الحية؛ الحرارة/الألياف/DSL «Unavailable»؛ DNS للقراءة فقط.
- [ ] أثناء تنزيل حقيقي على الكمبيوتر: `conn_speed` في اللوحة يرتفع؛ شاشة الاستهلاك تُراكم دلاءً؛ بعد إيقاف التطبيق 15 دقيقة تظهر فجوة (وليس صفراً)؛ استهلاك اليوم/7/30/60/الدورة الحالية/المخصص يعمل؛ تغيير يوم بداية الدورة يُحفظ.
- [ ] إشعار جهاز جديد يظهر مرة واحدة (بعد منح الصلاحية) عند ظهور جهاز MAC جديد، ولا يتكرر.
- [ ] CSV/PDF يحويان بيانات حقيقية فقط وبلا أسرار.
- [ ] تحديث `docs/WORK_STATUS.md` و`docs/TEST_REPORT.md` وقائمة «مختبر/غير مختبر» ثم إبلاغ المستخدم قبل المرحلة 3.

## المرحلة 3 — الكتابة الحقيقية: الحجب/فك الحجب + الحجب المؤقت + Wi‑Fi

> **قاعدة حاكمة:** أي كتابة لا تُفعَّل في الواجهة إلا بعد إثبات صيغة الأمر على الراوتر الحقيقي وتسجيلها في `docs/router-api.md` (بما فيها `macFilterMode` و`["SETTING"]`/`result.cgi`). أكمل المهمة 3.2 خطوة صفر (تحقق حي يدوي بصفحة Access Control أو curl من PC) قبل كتابة كود الحجب. لا تُخترع قيم بديلة عند الفشل.

### المهمة 3.1 — محرّك الكتابة `OperationExecutor` (single-flight + result.cgi + إعادة قراءة + سجل)

**Files:**
- Create: `app/src/main/java/com/qusay/netiscontroller/domain/operation/WriteModels.kt`
- Create: `app/src/main/java/com/qusay/netiscontroller/domain/operation/OperationExecutor.kt`
- Create: `app/src/main/java/com/qusay/netiscontroller/data/router/WritePayload.kt` (`fun writeForm(fields: Map<String,String>): Map<String,String>` يضيف `mode_name=skk_set` أولاً ثم `wl_link=0` حسب ما يتطلبه الأمر)
- Modify: `app/src/main/java/com/qusay/netiscontroller/data/router/RouterContracts.kt` (أضف `ApiFailure.WriteRejected(val raw: String?)`، `ApiFailure.Busy`، ودالة `NetisRouterApi` خاصة `postSet(fields)` غير معرّضة في `RouterApi`)
- Modify: `app/src/main/java/com/qusay/netiscontroller/data/router/NetisCgiClient.kt` (أضف `suspend fun postFormRaw(path, fields): CgiOutcome` إن لم يكن `postForm` كافياً — نفس الدالة)
- Create: `app/src/test/resources/fixtures/set_responses/{success,setting,lock,error,html}.txt`
- Test: `app/src/test/java/com/qusay/netiscontroller/domain/operation/OperationExecutorTest.kt`

**Interfaces:**
```kotlin
enum class WriteType { BLOCK, UNBLOCK, WIFI_EDIT }
sealed interface Verification {
    data class Confirmed(val readBack: String) : Verification
    data class Mismatch(val readBack: String?) : Verification
    data class Error(val failure: ApiFailure) : Verification
}
data class WritePlan(
    val type: WriteType, val target: String?, val fields: Map<String, String>, // بدون mode_name
    val currentSummary: String?, val newSummary: String?,
    val secretFields: Set<String> = emptySet(),
    val disclosure: String? = null, // نص إفصاح إلزامي (مثل الحجب المؤقت)
    val verify: suspend (RouterApi) -> Verification,
    val onVerified: (suspend () -> Unit)? = null // تحديثات محلية بعد الإثبات فقط (مثل scheduled_unblocks)
)
sealed interface WriteOutcome {
    data object Busy : WriteOutcome
    data class Verified(val readBack: String) : WriteOutcome
    data class Failed(val stage: WriteStage, val failure: ApiFailure?, val detail: String? = null) : WriteOutcome
    data class Unverified(val stage: WriteStage, val failure: ApiFailure?, val readBack: String? = null) : WriteOutcome
}
enum class WriteStage { SEND, RESULT_POLL, READ_BACK, COMPARE }
data class OperationProgress(val type: WriteType, val target: String?, val stage: WriteStage)
@Singleton class OperationExecutor @Inject constructor(
    private val session: SessionManager, private val writeApi: NetisWriteApi, private val api: RouterApi,
    private val operationDao: OperationDao, private val clock: Clock,
    private val pollDelay: suspend (Long) -> Unit = { kotlinx.coroutines.delay(it) }
) {
    val progress: StateFlow<OperationProgress?>
    suspend fun execute(plan: WritePlan): WriteOutcome
}
interface NetisWriteApi { suspend fun postSet(fields: Map<String, String>): ApiResult<SetResponse> }
sealed interface SetResponse { data object Success : SetResponse; data object Setting : SetResponse; data class Raw(val body: String) : SetResponse }
```
- [ ] **Step 1: اكتب الاختبارات الفاشلة** (`OperationExecutorTest` بـ MockWebServer، `pollDelay = {}`، `OperationDao` وهمي في الذاكرة، Clock ثابت، session حقيقي على MockWebServer مع `routerState`):
  - أمر `set` يعيد `["SUCCESS"]` ثم `verify` → `Confirmed` → النتيجة `Verified`؛ الطلب إلى `/cgi-bin/skk_set.cgi` جسمه يبدأ `mode_name=skk_set&wl_link=0&` ثم حقول الخطة بالترتيب؛ سجل العملية `result=SUCCESS` و`verifiedReadBack` محفوظ؛ `onVerified` نُفِّذ.
  - `["SETTING"]` → يستدعي `result.cgi` (POST جسم فارغ)؛ تسلسل `SETTING, SETTING, SUCCESS` → يكمل للتحقق؛ 60 استدعاء `SETTING` → `Failed(RESULT_POLL, ...)` ولا `Verified` (history FAILED)؛ `result.cgi` HTML/غير قابل للتحليل → `Unverified(RESULT_POLL)` إن تعذّر التحقق، أو `Verified` إن أكدت إعادة القراءة التغيير (حدد: بعد فشل الاستطلاع تُجرى إعادة قراءة واحدة؛ إن أكدت → Verified، وإلا Unverified).
  - `["LOCK"]` → `Failed(SEND, Busy)` مع history FAILED؛ HTML في `skk_set` → يعيد `SessionManager.authorized` محاولة إعادة مصادقة واحدة ثم يعيد الإرسال مرة واحدة فقط (لأن HTML = لم يُطبَّق)؛ HTML ثانية → `Failed(SEND, SessionExpired)`.
  - `verify` يعيد `Mismatch` → `Failed(COMPARE)` وhistory FAILED مع `error=MISMATCH`؛ `verify` يعيد `Error(Network)` → `Unverified(READ_BACK)` وhistory UNVERIFIED؛ لا `Verified`.
  - انقطاع الشبكة في `skk_set` → `Unverified(SEND, Network)` ثم إعادة قراءة واحدة؛ إن أكدت الحالة → Verified؛ وإلا Unverified.
  - **single-flight:** استدعاءان متزامنان `execute` مع استجابة `skk_set` متأخرة → الثاني `Busy` فوراً ولا يرسل طلباً ثانياً؛ بعد انتهاء الأول يعمل الثاني.
  - **الأسرار:** خطة فيها `secretFields={"wpaPsk"}` وقيمة سرية في fields → `operation_history` (كل الأعمدة) لا تحتوي القيمة السرية ولا Base64 لها؛ `newSummary` يُخزَّن كما مُرِّر (مقنّعاً من المُخطِّط)؛ `progress` لا يحمل قيماً.
  - `session` يُستدعى فقط عبر `session.authorized` لإعادة القراءة.
- [ ] **Step 2: شغّل الاختبارات وتأكد من الفشل** — `.\\gradlew.bat testDebugUnitTest --tests \"*OperationExecutorTest\" --console=plain`.
- [ ] **Step 3: نفّذ.**
  - `OperationExecutor.execute`: `mutex.tryLock()` وإلا `Busy`؛ أنشئ صف `OperationHistoryEntity(result=\"IN_PROGRESS\")` بالحالة المقنّعة (لا fields)؛ أرسل `writeApi.postSet(mapOf(\"mode_name\" to \"skk_set\", \"wl_link\" to \"0\") + plan.fields)`؛ صنّف الاستجابة عبر `LenientJson.parseArray(body)?.firstOrNull()?.asString`:
    - `\"SUCCESS\"` → تحقق؛ `\"SETTING\"` → حلقة `pollDelay(1000)` × 60 على `POST /cgi-bin/result.cgi` بجسم فارغ: `\"SUCCESS\"` → تحقق؛ `\"SETTING\"` → أكمل؛ غير ذلك/HTML → اكسر إلى إعادة قراءة واحدة؛ `\"LOCK\"` → فشل؛ HTML/غير صالح → `session.authorized` يعيد المحاولة مرة واحدة ثم يحلل، وإلا `Failed(SEND, SessionExpired)`.
  - التحقق: `verification = plan.verify(api)` داخل `try`؛ `Confirmed` → حدّث history SUCCESS + `onVerified` بعد النجاح؛ `Mismatch` → Failed(COMPARE, detail=MISMATCH)؛ `Error` → Unverified(READ_BACK). أي `CancellationException` تُرمى كما هي مع ترك history UNVERIFIED (لا تُبتلع).
  - عند أي `Unverified` من مرحلة سابقة حاول `plan.verify(api)` مرة واحدة (ما لم تكن قد تحققت) لتقرير الحقيقة من القراءة فقط؛ `Verified` فقط عندما تقول إعادة القراءة ذلك.
  - `NetisWriteApi` (في `NetisRouterApi` أو ملف منفصل): يرسل إلى `/cgi-bin/skk_set.cgi`؛ HTTP غير 2xx → `Failure(Http)`؛ جسم HTML → `Failure(SessionExpired)` (ليُمرَّر عبر `SessionManager`).
  - لا تطبع أو تسجل `fields` أبداً.
- [ ] **Step 4: شغّل الاختبارات وتأكد من النجاح ثم `git commit -am \"feat: add single-flight verified write executor with result polling and history\"`.**

### المهمة 3.2 — الحجب/فك الحجب عبر MAC filter + وضع القائمة + حماية الجهاز المُدار

**Files:**
- Create: `app/src/main/java/com/qusay/netiscontroller/domain/blocking/BlockingModels.kt`
- Create: `app/src/main/java/com/qusay/netiscontroller/domain/blocking/MacFilterPlanner.kt`
- Create: `app/src/main/java/com/qusay/netiscontroller/domain/blocking/BlockingRepository.kt`
- Modify: `app/src/main/java/com/qusay/netiscontroller/platform/` (أضف `LocalDeviceIdentity.kt`: يقرأ عناوين IP المحلية للهاتف على Wi-Fi من `LinkProperties` لكل الشبكات؛ لا يستخدم `WifiInfo.macAddress`)
- Modify: `app/src/main/java/com/qusay/netiscontroller/di/NetworkModule.kt`/`AppModule.kt`
- Modify: `docs/router-api.md` (سجّل نتيجة التحقق اليدوي لصيغة `macFilterMode`/`SETTING`/`result.cgi` إن نجح)
- Test: `app/src/test/java/com/qusay/netiscontroller/domain/blocking/MacFilterPlannerTest.kt`
- Test: `app/src/test/java/com/qusay/netiscontroller/domain/blocking/BlockingRepositoryTest.kt`

**Interfaces:**
```kotlin
enum class MacFilterMode { DISABLED, BLACKLIST, WHITELIST, UNKNOWN }
object MacFilterInspector {
    fun mode(filter: FilterData?): MacFilterMode // enabled==false -> DISABLED; enabled==true && mode==1 -> BLACKLIST; enabled==true && mode==0 -> WHITELIST; غير ذلك UNKNOWN
    fun denyEntries(filter: FilterData?): List<MacFilterEntry> // rule == 0 فقط، MAC مطبّع
    fun isBlocked(mac: String, filter: FilterData?): Boolean
}
sealed interface BlockRefusal { data object WhitelistMode; data object FilterDisabled; data object ModeUnknown; data object ProtectedDevice; data object InvalidMac; data object AlreadyBlocked; data object NotBlocked; data object Busy }
sealed interface BlockPlanResult { data class Ready(val plan: WritePlan); data class Refused(val reason: BlockRefusal) }
data class ProtectedDevices(val localIps: Set<String>, val routerMacs: Set<String>, val routerIps: Set<String>, val gatewayIps: Set<String>)
object MacFilterPlanner {
    const val RULE_DENY = 0; const val RULE_PERMIT = 1; const val DAY_ALL = 127; const val TIME_ALL = \"all\"
    fun planBlock(mac: String, commentB64: String, filter: FilterData?, protected: ProtectedDevices, targetIp: String?, targetHostname: String?): BlockPlanResult
    fun planUnblock(entry: MacFilterEntry, filter: FilterData?): BlockPlanResult
}
@Singleton class BlockingRepository @Inject constructor(
    private val executor: OperationExecutor, private val api: RouterApi, private val snapshotStore: RouterSnapshotStore,
    private val routerRepository: RouterRepository, private val localIdentity: LocalDeviceIdentity, private val clock: Clock
) {
    suspend fun block(mac: String, displayName: String?, commentB64: String?, targetIp: String?): WriteOutcome
    suspend fun unblock(mac: String): WriteOutcome
    suspend fun isMacBlocked(mac: String): Boolean? // null إن تعذّرت قراءة filter (لا ندّعي الحجب)
}
```
- [ ] **Step 0 (تحقق حي إلزامي قبل الكود):** من واجهة الراوتر أو curl مع كلمة المرور، أنشئ قاعدة حجب/فك تجريبية على جهاز اختبار غير مُدار، وسجّل في `docs/router-api.md`: (أ) قيمة `macFilterMode` التي تعني blacklist (هل 1؟)، (ب) شكل استجابة `skk_set.cgi` الفعلي وهل يظهر `SETTING` أم `SUCCESS` مباشرة، (ج) هل `id=macFilterNum` صحيح عند الإضافة. إن اختلف أي افتراض، عدّل الثوابت والاختبارات قبل المتابعة. **إن لم يمكن التحقق، لا تُفعَّل واجهة الحجب وتُترك المهمة معلّقة كـ Blocked.**
- [ ] **Step 1: اكتب الاختبارات الفاشلة.**
  - `MacFilterPlannerTest`: `MacFilterInspector.mode`: `enabled=false` → DISABLED؛ `true,1` → BLACKLIST؛ `true,0` → WHITELIST؛ null/غيره → UNKNOWN؛ `planBlock` في وضع WHITELIST/DISABLED/UNKNOWN → `Refused(WhitelistMode/FilterDisabled/ModeUnknown)`؛ MAC غير صالح → InvalidMac؛ MAC محمي (IP الهاتف المحلي، MAC الراوتر، IP البوابة/Router IPs، broadcast) → Refused(ProtectedDevice)؛ موجود مسبقاً في deny → AlreadyBlocked؛ خطة ناجحة: fields بالترتيب `mac_filter`: `app=mac_filter`, `macFilterList=add`, `rule=0`, `day=127`, `time=all`, `id=<filter.list.size + filter enabled? → استخدم filter.enabled? لا: id = macFilterNum>` (المصدر `FilterData` يجب أن يحمل `macFilterNum`؛ أضف الحقل `count: Int?` من `macFilterNum` في نموذج `FilterData` عبر تعديل 2.3 إن لم يكن موجوداً)، `comment=<b64>`, `macAddr=<mac>`؛ `newSummary` يذكر الاسم/المدة «دائم (حتى الفك)»؛ `verify` يعيد Confirmed عند وجود القاعدة بعد إعادة `readFilter`، وMismatch عند عدمها؛ `planUnblock`: غير موجود → NotBlocked؛ خطة del تحتوي `id=<entry.id>&macAddr&rule=0&day=127&time=all&comment=<entry.commentRawB64 أو \"\">`؛ `verify` يؤكد الغياب؛ `isBlocked` يطابق MAC بحروف مختلفة.
  - `BlockingRepositoryTest` (MockWebServer + `OperationExecutor` حقيقي + DAO وهمي + `RouterApi` على الخادم): `block` في وضع صالح وقراءة `filter` تُظهر القاعدة الجديدة → `Verified`، تُخزَّن `filter` جديد في snapshot، وhistory SUCCESS؛ إن أعاد `verify` Mismatch → `Failed` ولا تغيير في `isBlocked` (يبقى false وفق القراءة)؛ `block` في وضع Whitelist → `Refused`→`Failed(SEND, detail=WHITELIST_MODE)` ولا طلب `skk_set` يُرسل إطلاقاً؛ الجهاز المحمي → لا طلب؛ `unblock` ينجح فقط بعد اختفاء القاعدة من قراءة `filter`؛ `isMacBlocked` عند فشل قراءة `filter` يعيد null.
- [ ] **Step 2: شغّل الاختبارات وتأكد من الفشل.**
- [ ] **Step 3: نفّذ.**
  - `LocalDeviceIdentity.localIps()`: لكل شبكة نشطة (Wi-Fi/Ethernet) من `ConnectivityManager.allNetworks` اقرأ `LinkProperties.linkAddresses` واستخرج عناوين IPv4/IPv6 المحلية (بدون loopback/link-local). لا تعتمد على عنوان MAC للهاتف.
  - `ProtectedDevices`: `localIps` + `routerMacs/routerIps/gatewayIps` من `RouterOwned` الحالي (WAN MAC/nic/LAN IP/بوابة).
  - `MacFilterPlanner.planBlock`: ملفات fields كما في الاختبار؛ `commentB64` يُستخدم كما مُرِّر إن كان Base64 صالحاً غير فارغ وإلا `Base64Codec.encodeUtf8(displayName ?: \"*\")`؛ `verify` يقرأ `api.readFilter()` عبر `session.authorized` (يُمرَّر `api` إلى verify) ويتحقق من وجود القاعدة بـ MAC وقاعدة `rule==0`؛ يعيد `Confirmed(\"blocked: <maskedName>\")` أو `Mismatch`.
  - `BlockingRepository`: يقرأ `filter` طازجاً من `api.readFilter()` قبل التخطيط (وليس من الكاش فقط) لتجنّب القرار على حالة قديمة؛ إن فشلت القراءة → `Unverified(READ_BACK)`/`Failed` دون كتابة (لا تخمّن). يمرّر خطة `OperationExecutor`؛ بعد `Verified` يحدّث `RouterRepository.setFilter(...)`/snapshot؛ `unblock` يجد القاعدة من `denyEntries`.
  - لا تنفّذ `del_all` ولا تعديل الوضع في هذه المهمة (إظهار الوضع للقراءة فقط؛ تبديل الوضع في المرحلة 4 إن ثبت).
- [ ] **Step 4: شغّل الاختبارات وتأكد من النجاح ثم `git commit -am \"feat: add verified MAC-filter blocking with mode and managed-device protection\"`.**

### المهمة 3.3 — الحجب المؤقت (Pause 15m/30m/1h/2h/مخصص) عبر WorkManager + إفصاح + استعادة

**Files:**
- Create: `app/src/main/java/com/qusay/netiscontroller/domain/blocking/TempBlockPolicy.kt`
- Create: `app/src/main/java/com/qusay/netiscontroller/domain/blocking/TempBlockScheduler.kt` (`interface TempBlockScheduler` + `@Singleton class WorkManagerTempBlockScheduler`)
- Create: `app/src/main/java/com/qusay/netiscontroller/worker/TempUnblockWorker.kt` (CoroutineWorker، `@HiltWorker`)
- Create: `app/src/main/java/com/qusay/netiscontroller/worker/TempBlockRecovery.kt` (يُستدعى من `NetisApplication.onCreate` وليس من `RouterApp`: يعيد جدولة صفوف `SCHEDULED`/`RESTORING` الناقصة بعد إعادة التشغيل/التحديث)
- Create: `app/src/main/java/com/qusay/netiscontroller/platform/AndroidOperationNotifier.kt` (قناة `temp_block` + قناة `errors`)
- Modify: `app/src/main/java/com/qusay/netiscontroller/NetisApplication.kt` (HiltWorkerFactory + `TempBlockRecovery`؛ `Configuration.Provider` موجود)
- Modify: `app/src/main/java/com/qusay/netiscontroller/data/local/ScheduledUnblockDao.kt` (أضف `getAll()`, `observePending()`, `delete(mac)`, `updateState(mac, state)`)
- Modify: `app/src/main/java/com/qusay/netiscontroller/di/` (ربط `TempBlockScheduler` و`AndroidOperationNotifier`)
- Modify: `app/src/main/java/com/qusay/netiscontroller/data/repository/BlockingRepository.kt` (أضف `pause(mac, displayName, commentB64, durationMs)` و`cancelScheduled(mac)` و`recoverPending()`)
- Modify: `app/build.gradle.kts` (أضف `androidx.hilt:hilt-work:1.1.0` + KSP `androidx.hilt:hilt-compiler:1.1.0` إن لم تكونا موجودتين)
- Test: `app/src/test/java/com/qusay/netiscontroller/domain/blocking/TempBlockPolicyTest.kt`
- Test (androidTest): `app/src/androidTest/java/com/qusay/netiscontroller/worker/TempUnblockWorkerTest.kt` (WorkManagerTestInitHelper + MockWebServer)
- Test: `app/src/test/java/com/qusay/netiscontroller/domain/blocking/TempBlockSchedulingTest.kt` (WorkManager وهمي/`WorkRequest` inspection)

**Interfaces:**
```kotlin
object TempBlockPolicy {
    val PRESETS_MS = listOf(15*60_000L, 30*60_000L, 60*60_000L, 120*60_000L)
    const val MIN_CUSTOM_MS = 60_000L; const val MAX_CUSTOM_MS = 7L*24*60*60_000L
    fun isValidDuration(ms: Long): Boolean
    fun fireAt(now: Long, durationMs: Long): Long
    fun workName(mac: String): String = \"temp_unblock_\" + mac.replace(\":\", \"_\")
}
interface TempBlockScheduler {
    suspend fun schedule(mac: String, entryId: Int?, commentB64: String?, fireAt: Long)
    suspend fun cancel(mac: String)
    fun isScheduled(mac: String): Boolean
}
@HiltWorker class TempUnblockWorker @AssistedInject constructor(
    @Assisted context: Context, @Assisted params: WorkerParameters,
    private val blocking: BlockingRepository, private val dao: ScheduledUnblockDao,
    private val notifier: AndroidOperationNotifier, private val clock: Clock
) : CoroutineWorker(context, params)
// BlockingRepository additions:
suspend fun pause(mac: String, displayName: String?, commentB64: String?, durationMs: Long): WriteOutcome
suspend fun cancelScheduled(mac: String)
suspend fun recoverPending()
```
- [ ] **Step 1: اكتب الاختبارات الفاشلة.**
  - `TempBlockPolicyTest`: القيم المسبقة 4 بالترتيب؛ `isValidDuration`: 60s true، 59_999 false، 7d true، 7d+1 false، سالب false؛ `fireAt(1000, 900000)=901000`؛ `workName` فريد لكل MAC.
  - `TempBlockSchedulingTest`: بعد `pause` ناجح: `scheduled_unblocks` فيه صف `SCHEDULED` بـ `fireAt = now + duration`؛ WorkManager unique work بالاسم الصحيح مع initialDelay؛ `pause` على جهاز محجوب مسبقاً → `Failed(AlreadyBlocked)` ولا عمل جديد؛ `pause` بمدة غير صالحة → رفض قبل أي كتابة؛ بعد `Verified` فقط يُنشأ الصف/العمل؛ فشل الحجب → لا صف ولا عمل؛ `cancelScheduled` يلغي العمل ويحذف الصف (الجهاز يبقى محجوباً حتى الفك اليدوي).
  - `TempUnblockWorkerTest`: (MockWebServer يمثل الراوتر، `TestListenableWorkerBuilder` مع Hilt أو منشئ مباشر + Fake DAO): (أ) يبدأ والصف `SCHEDULED` والجهاز موجود في `filter` → يرسل `mac_filter del`، `result/verify` ناجح → الصف يُحذف/`DONE`، إشعار نجاح، WorkResult.success؛ (ب) الجهاز غير موجود أصلاً (فُك يدوياً) → لا `skk_set`، الصف يُغلق، success؛ (ج) `verify` Mismatch/شبكة → WorkResult.retry()، الحالة `RESTORING`، عند استنفاد المحاولات (3) → `FAILED` + إشعار «تعذّر الفك التلقائي — افتح التطبيق»؛ (د) لا كلمة مرور محفوظة (CredentialStore فارغ) → `NEEDS_AUTH` + إشعار، retry/فشل دون ادعاء نجاح؛ (هـ) `recoverPending` يعيد إدراج الصفوف `SCHEDULED/RESTORING` في WorkManager بعد «إعادة تشغيل» (قائمة أعمال فارغة) دون تكرار الموجود.
  - `BlockingRepository.pause` اختبار إضافي في `BlockingRepositoryTest`: `pause` ينفّذ block ثم يجدول؛ لا يعلن «تمت الجدولة» إن لم يكن `Verified`.
- [ ] **Step 2: شغّل الاختبارات وتأكد من الفشل.**
- [ ] **Step 3: نفّذ.**
  - `WorkManagerTempBlockScheduler`: `OneTimeWorkRequestBuilder<TempUnblockWorker>()` مع `setInitialDelay(fireAt - now, MILLISECONDS)` و`setInputData(mac, fireAt)` و`setBackoffCriteria(EXPONENTIAL, 30s)` و`ExistingWorkPolicy.REPLACE`/tag `temp_unblock` + `enqueueUniqueWork(workName)`؛ `isScheduled` عبر `getWorkInfosForUniqueWork`.
  - `TempUnblockWorker.doWork`: `ini` الصف؛ إن لم يكن موجوداً → success؛ `blocking.unblock(mac)` (الذي ينفّذ القراءة ثم الكتابة ثم التحقق)؛ `Verified` → حذف الصف + إشعار + success؛ `Failed(NotBlocked)` (لم يعد موجوداً) → حذف الصف + success؛ فشل شبكة/جلسة → إن `runAttemptCount < 2` أعِد `Result.retry()` وعلّم `RESTORING`، وإلا `FAILED` + إشعار؛ `Busy` → retry. يحتاج الـ worker لتسجيل الدخول: يستدعي `session.bootstrap()` إن كانت `LoggedOut` (بكلمة المرور المحفوظة فقط)؛ إن لم توجد → `NEEDS_AUTH` + إشعار «افتح التطبيق لفك الحجب».
  - `NetisApplication`: `TempBlockRecovery.recover()` في نطاق تطبيق خفيف؛ لا إنشاء أي `Activity`.
  - **الإفصاح:** `pause` يضبط `WritePlan.disclosure = \"الحجب المؤقت يعتمد على هذا الهاتف؛ إن أُغلق التطبيق أو أُعيد تشغيل الهاتف فسيُفك الحجب تلقائياً عند الموعد عبر WorkManager ما دام الهاتف متصلاً بالراوتر. الراوتر نفسه لا يملك مؤقتاً.\"` (يُعرض في نافذة التأكيد؛ انظر 3.4).
- [ ] **Step 4: شغّل الاختبارات وتأكد من النجاح ثم `git commit -am \"feat: add verified timed pause via WorkManager with restore and recovery\"`.**

### المهمة 3.4 — واجهة الحجب/الفك/الوقت المؤقت + حوار التأكيد الموحّد + سجل العمليات

**Files:**
- Create: `app/src/main/java/com/qusay/netiscontroller/ui/components/ConfirmChangeDialog.kt`
- Create: `app/src/main/java/com/qusay/netiscontroller/ui/screens/devices/BlockingUiState.kt` (أو داخل `DeviceDetailViewModel.kt`)
- Modify: `app/src/main/java/com/qusay/netiscontroller/ui/screens/devices/DeviceDetailViewModel.kt` (أضف `blockingState`, `requestBlock()`, `requestPause(ms)`, `requestUnblock()`, `confirmPending()`, `dismissDialog()`)
- Modify: `app/src/main/java/com/qusay/netiscontroller/ui/screens/devices/DeviceDetailScreen.kt` (أزرار الحجب/الفك/الإيقاف المؤقت + حالة الحجب المؤكدة بالقراءة + عرض المؤقت المتبقي)
- Modify: `app/src/main/java/com/qusay/netiscontroller/ui/screens/devices/DeviceDetailScreen.kt` + `DevicesTabScreen.kt` (شارة «محجوب» في القائمة من `filter` فقط، «غير معروف» عند تعذّر القراءة)
- Create: `app/src/main/java/com/qusay/netiscontroller/ui/screens/settings/OperationHistoryScreen.kt` + `OperationHistoryViewModel.kt`
- Modify: `app/src/main/java/com/qusay/netiscontroller/ui/screens/settings/SettingsScreen.kt` + `ui/navigation/AppDestinations.kt` + `ui/screens/RouterApp.kt` (مسار `settings/history`)
- Modify: `app/src/main/java/com/qusay/netiscontroller/data/repository/RouterRepository.kt` (حدّث `filter` snapshot بعد عمليات 3.2/3.3؛ وفّر `latestFilter()` للـ ViewModel)
- Modify: `values/strings.xml` + `values-ar/strings.xml`
- Test: `app/src/test/java/com/qusay/netiscontroller/ui/screens/devices/DeviceDetailViewModelTest.kt` (إن أمكن بدون Android؛ وإلا androidTest)
- Test (androidTest): `app/src/androidTest/java/com/qusay/netiscontroller/ui/BlockingUiContentTest.kt`

**Interfaces:**
```kotlin
data class ConfirmChangeState(
    val title: String, val currentMasked: String?, val newMasked: String?, val disclosure: String?,
    val isDestructive: Boolean, val confirmLabel: String, val onConfirm: () -> Unit
)
@Composable fun ConfirmChangeDialog(state: ConfirmChangeState, isWorking: Boolean, onDismiss: () -> Unit)
data class PendingBlockAction(val kind: PendingBlockKind, val mac: String, val displayName: String?, val commentB64: String?, val targetIp: String?, val durationMs: Long? = null)
enum class PendingBlockKind { BLOCK, UNBLOCK, PAUSE }
sealed interface BlockingUiPhase { data object Idle; data class Confirming(val action: PendingBlockAction); data class Working(val action: PendingBlockAction); data class Done(val outcome: WriteOutcome); data class Refused(val reason: BlockRefusal) }
```
- [ ] **Step 1: اكتب الاختبارات الفاشلة.**
  - `BlockingUiContentTest`: زر «حجب» لا يُنفّذ شيئاً قبل التأكيد؛ حوار التأكيد يعرض الاسم الحالي والحالة الجديدة «محجوب (دائم — حتى الفك)» ولا يحتوي أي سر؛ زر التأكيد يعيد استدعاء `onConfirm` مرة واحدة؛ زر الإلغاء لا يستدعي شيئاً؛ أثناء `Working` الأزرار معطّلة؛ بعد `Verified` تظهر «محجوب — مؤكد من الراوتر»؛ بعد `Failed` تظهر رسالة فشل ولا تتغير الحالة إلى محجوب؛ في وضع Whitelist يظهر `Refused` مع تفسير «وضع القائمة الحالية Whitelist — الحجب غير متاح» ولا زر تأكيد؛ خيارات الإيقاف المؤقت تعرض 15د/30د/ساعة/ساعتين/مخصص + **نص الإفصاح** داخل نافذة التأكيد إلزامياً؛ سجل العمليات يعرض الحالات (نجح/فشل/غير مؤكد) والقيم المقنّعة فقط؛ جهاز محمي (IP الهاتف) يُظهر «لا يمكن حجب هذا الجهاز — إنه الجهاز الذي يدير الراوتر» أو يُخفى الزر.
  - `DeviceDetailViewModelTest`: `requestBlock` ينتقل `Confirming`؛ `confirmPending` يستدعي `blockingRepository.block`؛ عند `Refused` ينتقل `Refused` دون استدعاء المستودع؛ بعد النجاح تُحدَّث الحالة من قراءة `filter` التالية.
- [ ] **Step 2: شغّل الاختبارات وتأكد من الفشل.**
- [ ] **Step 3: نفّذ.**
  - `ConfirmChangeDialog`: Material3 `AlertDialog` يعرض صف «الحالي» و«الجديد» (القيم من الخطة/الجهاز) + `disclosure` في سطح مميز + تأكيد/إلغاء؛ في `Working` مؤشر تقدم وتعطيل؛ لا يُغلق بالنقر خارجه أثناء العمل.
  - `DeviceDetailViewModel`: يجمع `device`, `routerState`, `scheduled` (من `ScheduledUnblockDao.observeAll`)؛ حالة الحجب = `MacFilterInspector.isBlocked(mac, routerState.filter)` فقط إن كان `filterUpdatedAt` موجوداً و`lastError` ليس `SessionExpired`؛ خلاف ذلك «غير معروف»؛ الأزرار: إن كان `mode != BLACKLIST` يُسمح بالفك فقط إن كانت القاعدة موجودة وإلا تُعرض رسالة الوضع؛ الحجب يبني `PendingBlockAction` ثم بعد التأكيد ينادي `BlockingRepository`؛ الإيقاف المؤقت يتحقق من `TempBlockPolicy.isValidDuration` قبل الحوار؛ `Working` يمنع أي إجراء ثانٍ (single-flight)؛ المتبقي للمؤقت من `fireAt - clock.now()`.
  - `OperationHistoryScreen`: `OperationDao.observeRecent(200)` مع تنسيق التاريخ بالمنطقة المحلية؛ حالات ملوّنة؛ القيم المقنّعة فقط؛ حالة فارغة صادقة.
- [ ] **Step 4: شغّل الاختبارات وتأكد من النجاح ثم `git commit -am \"feat: add blocking UI, confirm-change dialog and operation history\"`.**

### المهمة 3.5 — تعديل إعدادات Wi‑Fi (SSID/كلمة المرور/الإخفاء/النمط/القناة/العرض/الأمان) مع تأكيد وتحقق

**Files:**
- Create: `app/src/main/java/com/qusay/netiscontroller/domain/wifi/WifiEditModels.kt`
- Create: `app/src/main/java/com/qusay/netiscontroller/domain/wifi/WifiEditPlanner.kt`
- Create: `app/src/main/java/com/qusay/netiscontroller/domain/wifi/WifiEditRepository.kt`
- Modify: `app/src/main/java/com/qusay/netiscontroller/data/router/NetisRouterApi.kt` (أضف `suspend fun readWlanRawPsk(slotIndex: Int): ApiResult<String?>` يقرأ `wpaPsk` الطازج في الذاكرة فقط دون تخزين/تسجيل؛ أو أعد `wpaPsk` داخل نموذج انتقالي خاص `WlanSecretSnapshot` غير قابل للتسلسل ولا يُخزَّن في snapshot)
- Modify: `app/src/main/java/com/qusay/netiscontroller/data/router/RouterContracts.kt` (`ApiFailure.VerificationPending` أو استخدم `WriteOutcome.Unverified`)
- Modify: `app/src/main/java/com/qusay/netiscontroller/ui/screens/wifi/WifiScreen.kt` + `SettingsViewModel.kt` (زر «تعديل» للشبكة الرئيسية يفتح نموذجاً + حوار تأكيد): أضف `WifiEditSheet`/`WifiEditScreen`
- Modify: `app/src/main/java/com/qusay/netiscontroller/ui/screens/RouterApp.kt` (مسار `settings/wifi/edit/{slotIndex}`)
- Modify: `values/strings.xml` + `values-ar/strings.xml`
- Test: `app/src/test/java/com/qusay/netiscontroller/domain/wifi/WifiEditPlannerTest.kt`
- Test: `app/src/test/java/com/qusay/netiscontroller/domain/wifi/WifiEditRepositoryTest.kt`
- Test (androidTest): `app/src/androidTest/java/com/qusay/netiscontroller/ui/WifiEditContentTest.kt`

**Interfaces:**
```kotlin
data class WifiEditInput(
    val ssid: String? = null,              // null = بلا تغيير
    val password: String? = null,          // null = بلا تغيير؛ \"\" = إزالة كلمة المرور فقط عند encrypt=0
    val hidden: Boolean? = null, val enabled: Boolean? = null,
    val security: WifiSecurity? = null, val mode: WifiMode? = null,
    val channel: ChannelOption? = null, val width: WifiWidth? = null
)
sealed interface WifiEditPlanResult {
    data class Ready(val plan: WritePlan) : WifiEditPlanResult
    data class Invalid(val reason: WifiEditError) : WifiEditPlanResult
}
enum class WifiEditError { SSID_EMPTY, SSID_TOO_LONG, PASSWORD_TOO_SHORT, PASSWORD_TOO_LONG, PASSWORD_REQUIRED, PASSWORD_NOT_ALLOWED, NO_CHANGES, UNSUPPORTED_VALUE }
object WifiEditPlanner {
    fun currentSummary(slot: WlanSlot): String // \"Elia110 — WPA2-PSK — b/g/n — 40M — تلقائي — مرئي\"
    fun plan(
        slotIndex: Int, wl2gIdx: Int, current: WlanSlot, input: WifiEditInput,
        currentPskRaw: String?, // من قراءة طازجة في الذاكرة فقط
        verify: suspend (RouterApi) -> Verification
    ): WifiEditPlanResult
}
@Singleton class WifiEditRepository @Inject constructor(
    private val api: RouterApi, private val executor: OperationExecutor, private val routerRepository: RouterRepository, private val clock: Clock
) {
    suspend fun edit(slotIndex: Int, input: WifiEditInput): WriteOutcome
}
```
- [ ] **Step 1: اكتب الاختبارات الفاشلة.**
  - `WifiEditPlannerTest`: (current = الفتحة الرئيسية الحيّة `Elia110`, WPA2, BGN(11), channel 0, width 1, hidden false, enabled true)
    - تغيير SSID فقط إلى `Elia110-New` مع `currentPskRaw=\"secretPsk\"`: الحقول النهائية بالترتيب `app=base`, `wl_base_set=save`, `wscConfigured=1`, `wl_idx=0`, `wlanEnabled=1`, `broadSSID=0`, `ssid=base64(Elia110-New)`, `encrypt=4`, `wpaPsk=secretPsk` (يُعاد كما هو من القراءة الطازجة لأن الحقل مطلوب)، `wlanBand=11`, `channel=0`, `channelWidth=1` (و`wl_link=0` يضيفه `writeForm`)؛ `secretFields` تحتوي `wpaPsk`؛ `newSummary` لا تحتوي كلمة المرور (تُظهر «كلمة المرور: دون تغيير»)؛ `currentSummary` تعرض `Elia110 — WPA2-PSK — b/g/n — 40M — تلقائي — مرئي`.
    - تغيير كلمة المرور فقط إلى `newPass123`: `wpaPsk == base64(newPass123)`، `newSummary` تقول «كلمة المرور: تم التغيير (مقنّعة)» ولا تحتوي القيمة؛ `ssid` يبقى `base64(Elia110)`؛ باقي الحقول تُنسخ كما هي.
    - تغيير إلى `encrypt=0` (مفتوح): `wpaPsk` **غير موجود** في الحقول؛ `password` مع open → `PASSWORD_NOT_ALLOWED`؛ `encrypt=4/6` مع `password=null` و`currentPskRaw=null` → `Invalid(PASSWORD_REQUIRED)` (لا نخترع كلمة).
    - `ssid=\"\"` → SSID_EMPTY؛ SSID 33 بايت → SSID_TOO_LONG؛ كلمة مرور 7 أحرف → PASSWORD_TOO_SHORT؛ 64 حرفاً → PASSWORD_TOO_LONG (WPA-PSK 8..63)؛ SSID عربي 32 بايت مسموح؛ input فارغ → NO_CHANGES؛ `channel=Fixed(13)`, `width=M40`, `security=WPA_PSK(2)` مدعومة (من التعدادات المثبتة)؛ `security` غير مدعومة (مثل WPA3) لا تُمثَّل في `WifiEditInput` أصلاً.
    - `verify` يقرأ `readWlan` ويقارن: `ssid`, `hidden`, `enabled`, `encrypt`, `wlanBand`, `channel`, `channelWidth` مع القيم المطلوبة (وليس `st_channel` الفعلي)؛ عند تغيير كلمة المرور يقارن `wpaPsk` من قراءة طازجة داخل الذاكرة (لا يُخزَّن/يُسجَّل)؛ تطابق → `Confirmed` مع ملخص منقّح، عدم تطابق → `Mismatch`؛ ملاحظة: اختلاف `st_channel` (القناة الفعلية) عن `channel` المُعدّ (Auto=0 مقابل 3) لا يُعدّ فشلاً.
  - `WifiEditRepositoryTest` (MockWebServer: GET `wlan` ثم `skk_set.cgi` ثم GET `wlan` للتحقق): `edit` ناجح → `Verified`، `routerRepository` يستقبل `WlanData` جديد ويحفظ snapshot **بلا** `wpaPsk`؛ كلمة مرور خاطئة/قديمة في `currentPskRaw` → الخادم يرد `SUCCESS` لكن قراءة التحقق لا تطابق → `Failed(COMPARE)` وhistory FAILED؛ `SETTING` ثم `result.cgi SUCCESS` ثم تحقق ناجح → Verified؛ **انقطاع الشبكة بعد الإرسال (محاكاة تغيّر SSID/فصل الهاتف):** الخادم يغلق الاتصال ثم يعود بعد إعادة المحاولة → `WifiEditRepository` يعيد محاولة القراءة حتى 6 مرات بفاصل 5 ثوانٍ (injectable)؛ إن نجحت → Verified، وإن بقيت الشبكة مقطوعة → `Unverified(READ_BACK, Network)` مع history UNVERIFIED ورسالة صريحة «لم نتمكن من تأكيد التغيير — قد يكون طُبّق؛ تحقق بعد إعادة الاتصال»؛ عند أول قراءة ناجحة لاحقاً تُطابَق الخطة المعلّقة وتُحدَّث history إلى SUCCESS/FAILED (`reconcilePendingWifi` يُستدعى من `refreshWlan`).
  - `WifiEditContentTest`: النموذج يعرض القيم الحالية، حقول كلمة المرور masked مع إظهار/إخفاء، والفتحة 5/5GHz غير قابلة للتعديل/غير معروضة؛ زر الحفظ يفتح حوار التأكيد الذي يعرض الملخص الحالي والجديد مع «كلمة المرور: •••• (مقنّعة)»؛ الإلغاء لا يرسل؛ أثناء الحفظ الأزرار معطّلة؛ بعد `Unverified` تظهر رسالة عدم التأكيد لا رسالة نجاح.
- [ ] **Step 2: شغّل الاختبارات وتأكد من الفشل.**
- [ ] **Step 3: نفّذ.**
  - `WifiEditPlanner`: تحقق المدخلات أولاً؛ ادمج الحقول الإلزامية كلها من `current` مع التعديلات؛ `broadSSID = if (hidden==true) 1 else if (hidden==false) 0 else current.rawBroadSsid` (احتفظ بالقيمة الخام في `WlanSlot` عبر حقل `hidden` Boolean — `0` مرئي/`1` مخفي)؛ `wpaPsk` = Base64 الجديد إن تغيّر، وإلا `currentPskRaw` إن كان `encrypt != 0` (الـ raw في الراوتر أصلاً Base64 حسب الاستجابة الحيّة `RWxpYTExMA==`؛ **تحقق من ترميز `wpaPsk` في الاستجابة الحيّة:** إن كان Base64 فمرّره كما هو، وإن كان نصاً صريحاً فشفّره — ثبّت ذلك في `router-api.md` واختبار الوحدة)؛ `plan.secretFields = setOf(\"wpaPsk\")`؛ `verify` عبر `api.readWlan()`.
  - `WifiEditRepository.edit`: اقرأ `wlan` طازجاً + `readWlanRawPsk` (في الذاكرة فقط)؛ ابنِ الخطة؛ نفّذ عبر `OperationExecutor` (single-flight مشترك مع الحجب)؛ إن `Unverified` بسبب الشبكة أعد محاولة `readWlan` مع انتظار (6×5s)؛ بعد `Verified` حدّث `RouterRepository` (snapshot)؛ لا تُخزَّن كلمة المرور في أي مكان (لا Room، لا DataStore، لا سجل)؛ `reconcilePendingWifi` يقارن آخر خطة Wi‑Fi معلّقة (تُحفظ بلا `wpaPsk` — Metadata فقط: الحقول غير السرية + hash لكلمة المرور الجديدة إن لزم للمقارنة دون كشفها؛ `SHA-256(Base64(psk))` غير قابل للعكس) عند أول قراءة ناجحة.
  - `WifiEditContent`/`SettingsViewModel`: زر «تعديل» يظهر فقط للشبكة الرئيسية 2.4G والفتحات المدعومة؛ لا تعديل للفتحة 5/الراديو الثاني/5GHz.
- [ ] **Step 4: شغّل الاختبارات وتأكد من النجاح ثم `git commit -am \"feat: add verified Wi-Fi edit flow with masked confirmation and reconnect reconciliation\"`.**

### بوابة خروج المرحلة 3 (على الراوتر الحقيقي — إلزامية)

- [ ] كل اختبارات المراحل 1–3 تمر و`assembleDebug` ينجح.
- [ ] **إثبات الحجب:** حجب جهاز اختبار حقيقي (غير الهاتف المُدار) من التطبيق ← نافذة تأكيد ← نجاح ← إعادة قراءة `filter` تُظهر القاعدة، ويظهر الجهاز «محجوب — مؤكد من الراوتر» ← تحقق من صفحة Access Control في متصفح الراوتر/أو فقدان الجهاز للإنترنت ← فك الحجب من التطبيق ← القراءة تؤكد الاختفاء.
- [ ] **فشل متعمد لا يُسجَّل نجاحاً:** افصل Wi‑Fi/أوقف الراوتر بعد لحظة الإرسال (أو استخدم اختبار MockWebServer) → النتيجة «غير مؤكدة» وhistory UNVERIFIED، ولا تظهر حالة «محجوب» إلا بعد قراءة ناجحة.
- [ ] **الحماية:** زر الحجب غير متاح/مرفوض لهاتف الإدارة (IP الهاتف) ولعناوين/ماك الراوتر؛ في وضع Whitelist/القائمة المعطلة يُرفض الحجب برسالة واضحة (جرّب القراءة فقط دون تغيير الوضع إن لم ترغب).
- [ ] **الحجب المؤقت:** فعّل وقفة 1–2 دقيقة تجريبية على جهاز اختبار (أو استخدم أقصر مدة مسموحة 5 دقائق/المخصص) ← أُغلق التطبيق من الـ recents ← عند انتهاء الموعد يُفك الحجب تلقائياً من العامل، ويصل إشعار، وسجل العملية يقول نجح بعد تحقق القراءة. أعد تشغيل الهاتف أثناء المؤقت وتحقق أن WorkManager استعاد المهمة (أو أن الشاشة تذكر عدم ضمان إعادة التشغيل بوضوح).
- [ ] **Wi‑Fi (SSID):** غيّر SSID الرئيسي إلى قيمة اختبار (مثل `Elia110-Test`) مع إبقاء كلمة المرور ← أكّد ← تحقق من القراءة ← الاتصال بالاسم الجديد ← أعد الاسم الأصلي `Elia110` وتأكد. **لا تختبر تغيير كلمة المرور إلا بحضور المستخدم وبمعرفته بكلمة المرور الأصلية للاسترجاع؛ إن تعذّر، وثّقها كـ «غير مختبرة حياً» ولا تدّعِ نجاحها.**
- [ ] **قص/إخفاء:** غيّر القناة/العرض/الإخفاء إن رغبت مع التحقق والاسترجاع، أو وثّقها غير مختبرة.
- [ ] **الأسرار:** فحص `adb logcat` أثناء كل العمليات لا يُظهر كلمة مرور الراوتر/SSID password/Base64/الكوكيز؛ جداول Room (`router_snapshots`, `operation_history`, `scheduled_unblocks`) لا تحتوي أسراراً.
- [ ] سجل العمليات يعرض كل عملية بنتيجتها الصحيحة (نجح/فشل/غير مؤكد) والقيم المقنّعة فقط.
- [ ] تحديث `docs/router-api.md` (صيغ الكتابة المُثبتة فعلياً + `macFilterMode` + شكل استجابات `skk_set`/`result.cgi` + ترميز `wpaPsk`) و`docs/WORK_STATUS.md` و`docs/TEST_REPORT.md` وقائمة «مختبر/غير مختبر» ثم إبلاغ المستخدم قبل المرحلة 4.

## المرحلة 4 — الجدولة الخلفية، الإشعارات، الميزات الإضافية المُثبتة، Learn Mode، النسخ الاحتياطي، AR/EN الكامل

> **قاعدة هذه المرحلة:** لا تُضاف أي ميزة إضافية (WPS/QoS/تشخيص/إعادة تشغيل/وقت/ضيف/تبديل وضع الفلتر/كلمة مرور المدير) إلا بعد إثبات صيغة أمرها على الراوتر الحقيقي وتسجيلها في `docs/router-api.md` مع اختبار حي. ما لم يثبت: يُخفى تماماً من الواجهة ويُدرج في «غير مدعوم/غير مُتحقق». **الميزات المؤجلة في المرحلة 4 لا تمنع إغلاق المرحلة إن وثّقت كـ Hidden/Unverified، لكن لا يُسمح بادعاء دعمها.**

### المهمة 4.1 — التحديث الدوري في الخلفية (بدون تقدير استهلاك)

**Files:**
- Create: `app/src/main/java/com/qusay/netiscontroller/worker/BackgroundRefreshWorker.kt` (`@HiltWorker CoroutineWorker`)
- Create: `app/src/main/java/com/qusay/netiscontroller/domain/background/BackgroundRefreshPolicy.kt` (`const val INTERVAL_MINUTES = 15L; const val WORK_NAME = \"background_refresh\"`)
- Create: `app/src/main/java/com/qusay/netiscontroller/data/repository/BackgroundRefreshRepository.kt`
- Modify: `app/src/main/java/com/qusay/netiscontroller/data/prefs/RouterPreferences.kt` (أضف `backgroundRefreshEnabled: Boolean = false`, `newDeviceNotifications`, `operationNotifications: Boolean = true`, `tempBlockNotifications: Boolean = true`)
- Create: `app/src/main/java/com/qusay/netiscontroller/platform/BackgroundRefreshScheduler.kt` (`fun sync(enabled: Boolean)` يستخدم `PeriodicWorkRequestBuilder<BackgroundRefreshWorker>(15, MINUTES)` مع `NetworkType.CONNECTED` و`ExistingPeriodicWorkPolicy.UPDATE`/`KEEP`)
- Modify: `app/src/main/java/com/qusay/netiscontroller/NetisApplication.kt` (استدعِ `sync` حسب التفضيل في بدء التطبيق)
- Test: `app/src/androidTest/java/com/qusay/netiscontroller/worker/BackgroundRefreshWorkerTest.kt`
- Test: `app/src/test/java/com/qusay/netiscontroller/data/repository/BackgroundRefreshRepositoryTest.kt`

**Interfaces:**
```kotlin
@Singleton class BackgroundRefreshRepository @Inject constructor(
    private val session: SessionManager, private val repository: RouterRepository, private val deviceRepository: DeviceRepository,
    private val notifier: AndroidDeviceNotifier, private val credentials: CredentialStore
) {
    suspend fun refreshOnce(): BackgroundResult // يعيد استخدام refreshTick(recordUsage = false) — لا يسجّل عينات استهلاك
}
sealed interface BackgroundResult { data object Updated; data object NoCredentials; data class Failed(val failure: ApiFailure) }
@Singleton class BackgroundRefreshScheduler @Inject constructor(@ApplicationContext context: Context, prefs: RouterPreferences) {
    suspend fun sync(enabled: Boolean)
}
```
- [ ] **Step 1: اكتب الاختبارات الفاشلة.**
  - `BackgroundRefreshRepositoryTest`: بكلمة مرور محفوظة + MockWebServer: `refreshOnce` يسجّل الدخول إن لزم، ينفّذ قراءة `routerState/routerInfo/wlan/wan_lan/filter` (بنفس جدولة refreshTick دون تسجيل `conn_speed` في `UsageRepository` — تحقق أن `UsageStore` لم يُستدعَ)، يحدّث snapshots والأجهزة، ويُشعر بالأجهزة الجديدة مرة واحدة؛ بدون كلمة مرور → `NoCredentials` دون طلب؛ شبكة مقطوعة → `Failed` دون مسح الكاش؛ عند `newDeviceNotifications=false` لا إشعار.
  - `BackgroundRefreshWorkerTest`: PeriodicWorkRequest interval = 15 دقيقة، constraint شبكة، work name فريد؛ `sync(false)` يلغي العمل؛ `sync(true)` يجدوله؛ Worker يستدعي `refreshOnce` ويعيد `success`/`retry` عند فشل الشبكة.
- [ ] **Step 2: شغّل الاختبارات وتأكد من الفشل.**
- [ ] **Step 3: نفّذ.**
  - أضف معامل `recordUsage: Boolean = true` إلى `RouterRepository.refreshTick`؛ مرّر `false` من `BackgroundRefreshRepository` (تصميم §6: العامل الدوري لا يقدّر الاستهلاك).
  - Worker: تحقق `prefs.settings.first().backgroundRefreshEnabled` وإلا success؛ `session.bootstrap()` إن لزم؛ `refreshOnce`؛ عند `Failed(Network)` → `Result.retry()`؛ لا إشعارات أخطاء متكررة (مرة واحدة كحد أقصى لكل تغيّر حالة).
  - `BackgroundRefreshScheduler.sync`: `ExistingPeriodicWorkPolicy.UPDATE` مع tag `background`. عند تعطيل التفضيل `cancelUniqueWork`.
- [ ] **Step 4: شغّل الاختبارات وتأكد من النجاح ثم `git commit -am \"feat: add background periodic refresh worker without usage estimation\"`.**

### المهمة 4.2 — إعدادات الإشعارات والجدولة الخلفية + شاشة الإعدادات الكاملة

**Files:**
- Modify: `app/src/main/java/com/qusay/netiscontroller/ui/screens/settings/SettingsScreen.kt` (أقسام: عام/الإشعارات/الجدولة الخلفية/الخصوصية والأمان/متقدم/حول)
- Create: `app/src/main/java/com/qusay/netiscontroller/ui/screens/settings/SettingsMainViewModel.kt` (أو وسّع `SettingsViewModel`)
- Modify: `app/src/main/java/com/qusay/netiscontroller/ui/screens/RouterApp.kt` (طلب صلاحية الإشعارات عند تفعيل أي إشعار؛ فتح إعدادات النظام عند الرفض الدائم)
- Modify: `app/src/main/java/com/qusay/netiscontroller/platform/AndroidDeviceNotifier.kt` + `AndroidOperationNotifier.kt` (احترام تفضيلات الإشعارات)
- Modify: `values/strings.xml` + `values-ar/strings.xml`
- Test (androidTest): `app/src/androidTest/java/com/qusay/netiscontroller/ui/SettingsScreenContentTest.kt`

**Interfaces:**
```kotlin
data class NotificationPrefs(val newDevice: Boolean, val operation: Boolean, val tempBlock: Boolean, val backgroundRefresh: Boolean)
// SettingsViewModel:
val notificationPrefs: StateFlow<NotificationPrefs>
fun setNewDeviceNotifications(on: Boolean); fun setOperationNotifications(on: Boolean)
fun setTempBlockNotifications(on: Boolean); fun setBackgroundRefresh(on: Boolean)
```
- [ ] **Step 1: اكتب الاختبارات الفاشلة** (`SettingsScreenContentTest`): تُعرض مفاتيح الإشعارات الثلاثة والجدولة الخلفية مع شرح صادق «الفحص كل ~15 دقيقة على الأقل بواسطة Android؛ قد يتأخر حسب توفير الطاقة ولا يقدّر الاستهلاك»؛ تبديل مفتاح الجدولة يستدعي `onBackgroundRefresh`؛ سجل العمليات وروابط Wi‑Fi/الشبكة/معلومات الراوتر ظاهرة؛ لا تظهر عناصر لميزات غير مُنفذة/غير مُتحققة؛ لا يوجد أي عرض لكلمة المرور.
- [ ] **Step 2: تأكد من الفشل.**
- [ ] **Step 3: نفّذ** ربط المفاتيح بـ `RouterPreferences` و`BackgroundRefreshScheduler.sync` وطلبات الصلاحية؛ الشاشة تُترجم بالكامل.
- [ ] **Step 4: شغّل الاختبارات وتأكد من النجاح ثم `git commit -am \"feat: add notification and background refresh settings\"`.**

### المهمة 4.3 — حدود QoS لكل جهاز + تفعيل QoS العام (فقط بعد إثبات الوحدات على الجهاز)

**Files:**
- Create: `app/src/main/java/com/qusay/netiscontroller/domain/qos/QosModels.kt` + `QosPlanner.kt` + `QosRepository.kt`
- Create: `app/src/main/java/com/qusay/netiscontroller/ui/screens/qos/QosScreen.kt` + `QosViewModel.kt`
- Modify: `app/src/main/java/com/qusay/netiscontroller/ui/screens/RouterApp.kt` + `SettingsScreen.kt` (رابط «حدود السرعة (QoS)» **يظهر فقط** إذا أثبتت البوابة صحة الصيغة/الوحدات)
- Modify: `docs/router-api.md` (سجّل نتيجة التحقق: هل `ceil_up/ceil_down` بالـ kbps؟ هل `qosSpeed_up/down` مطلوبان؟)
- Test: `app/src/test/java/com/qusay/netiscontroller/domain/qos/QosPlannerTest.kt` + `QosRepositoryTest.kt`
- Test (androidTest): `app/src/androidTest/java/com/qusay/netiscontroller/ui/QosContentTest.kt`

**Interfaces:**
```kotlin
data class QosLimitInput(val mac: String, val commentB64: String, val uploadKbps: Long?, val downloadKbps: Long?) // null = بلا حد (0)
sealed interface QosPlanResult { data class Ready(val plan: WritePlan); data class Invalid(val reason: String); data class Refused(val reason: String) }
object QosPlanner {
    fun isSupported(qos: QosData?): Boolean // يضبط true فقط بعد VerificationGate.QOS == true
    fun planLimit(device: MergedClient, existing: QosData, input: QosLimitInput, gate: VerificationGate): QosPlanResult
}
enum class VerificationGate { QOS, WPS, GUEST_WIFI, DIAGNOSTICS, TIME_WRITE, FILTER_MODE_WRITE, REBOOT } // تُثبت يدوياً بعد اختبار الجهاز وتُكتب في docs/router-api.md؛ تُخفى الميزة ما لم تكن true
@Singleton class QosRepository @Inject constructor(executor: OperationExecutor, api: RouterApi, routerRepository: RouterRepository) {
    suspend fun setLimit(mac: String, displayName: String?, commentB64: String?, uploadKbps: Long?, downloadKbps: Long?): WriteOutcome
    suspend fun removeLimit(mac: String): WriteOutcome
    suspend fun setGlobalEnabled(enabled: Boolean): WriteOutcome
}
```
- [ ] **Step 0 (تحقق حي):** على جهاز اختبار، طبّق حداً صغيراً (مثلاً 1024) عبر الصيغة الموثقة: `app=qos&qosList=add|mod&id=<is_qos_idx==0 ? qosRuleNum : is_qos_idx>&macAddr&comment(b64)&rate_up=0&rate_down=0&ceil_up&ceil_down&wl_link=0`؛ أعد قراءة `app=qos`؛ تحقق من القيم المحفوظة وما إذا كانت القاعدة تحتاج `qosEnabled=1` (`app=qos&qos_arg_set=save&qosEnabled=1&qosSpeed_up&qosSpeed_down&wl_link=0`). إن لم تستطع إثبات أن القيم ستُطبَّق فعلياً ووحداتها، أبقِ `VerificationGate.QOS=false` وأخفِ الميزة (سجّلها غير متحقق).
- [ ] **Step 1: اكتب الاختبارات الفاشلة.** `QosPlannerTest`: gate=false → `Refused(\"UNVERIFIED\")`؛ قيمة سالبة/0 في حد >0 → Invalid؛ حد يتجاوز `qosSpeed_up/down` العام إن كانا >0 → Refused؛ خطة add بالحقول والترتيب أعلاه، `verify` يقرأ `readQos()` ويطابق `macAddr/ceil_up/ceil_down`؛ del يستخدم `is_qos_idx`؛ `setGlobalEnabled` يستخدم `qos_arg_set=save` ويُتحقق من `qosEnabled` بعد القراءة؛ `QosRepository` لا يعلن نجاحاً قبل المطابقة. `QosContentTest`: عند gate=false لا يظهر رابط QoS؛ عند true يظهر مع شرح «الوحدات kbps وفق ما يدعمه الإصدار»؛ حوار تأكيد يعرض الحد الحالي/الجديد.
- [ ] **Step 2: تأكد من الفشل.** (إن كانت البوابة مغلقة، تبقى الاختبارات بمنطق الرفض والإخفاء فقط.)
- [ ] **Step 3: نفّذ** حسب النتائج؛ `QosRepository` يجدد `qos` snapshot بعد كل نجاح.
- [ ] **Step 4: شغّل الاختبارات وتأكد من النجاح ثم commit.** `git commit -am \"feat: add verified QoS limits (gated)\"`

### المهمة 4.4 — إعادة التشغيل، الوقت/NTP، سجل النظام، تبديل وضع الفلتر (بوابات متحقق منها)

**Files:**
- Create: `app/src/main/java/com/qusay/netiscontroller/domain/extras/ExtrasPlanners.kt` (`RebootPlanner`, `TimePlanner`, `FilterModePlanner`)
- Create: `app/src/main/java/com/qusay/netiscontroller/domain/extras/ExtrasRepository.kt`
- Create: `app/src/main/java/com/qusay/netiscontroller/ui/screens/settings/SysLogScreen.kt` (+ ViewModel)
- Modify: `SettingsScreen.kt`, `RouterInfoScreen.kt`, `RouterApp.kt` (روابط «سجل النظام»، «إعادة تشغيل الراوتر»، «الوقت/NTP»، «وضع قائمة MAC» — كلها مشروطة بـ gate)
- Modify: `docs/router-api.md` (سجّل الحقول الفعلية لـ `sys_time` من `js_time_setting.js` قبل التنفيذ، ونتيجة اختبار `reboot`)
- Test: `app/src/test/java/com/qusay/netiscontroller/domain/extras/ExtrasPlannersTest.kt` + `ExtrasRepositoryTest.kt`
- Test (androidTest): `app/src/androidTest/java/com/qusay/netiscontroller/ui/ExtrasContentTest.kt`

**Interfaces:**
```kotlin
sealed interface PlanResult { data class Ready(val plan: WritePlan) : PlanResult; data class Refused(val reason: String) : PlanResult }
object RebootPlanner { fun plan(api: RouterApi, gate: Boolean, beforeUptime: Long?, clock: Clock): PlanResult } // fields: app=reboot, reboot_set=1 (بلا wl_link)؛ verify: انتظار عودة الراوتر (محاولات متباعدة 5s × 36 ≈ 3 دقائق) ثم قراءة routerInfo: uptime أصغر من قبل + الوصول ناجح
object TimePlanner { fun plan(current: TimeData, ntpEnabled: Boolean?, zoneB64: String?, dateTime: ..., gate: Boolean): PlanResult } // الحقول الفعلية من js_time_setting.js — لا تُخترع
object FilterModePlanner { fun plan(filter: FilterData, enabled: Boolean, blacklist: Boolean, gate: Boolean): PlanResult } // app=mac_filter&mac_filter_arg_set=save&macFilterEnabled&macFilterMode&wl_link=0؛ verify: readFilter يطابق
@Singleton class ExtrasRepository {...} // reboot(), setTime(...), setFilterMode(...), readLogs()
```
- [ ] **Step 0 (تحقق حي/JS):** أكمل قراءة `js_time_setting.js` لتثبيت قائمة حقول `sys_time` كاملة في `router-api.md`، وافحص HTML صفحة `diagnose.html`/JS لاستخراج قيم `diagnose_type` إن وُجدت. لا تُنفَّذ `sys_time` بدون قائمة حقول كاملة مثبتة.
- [ ] **Step 1: اكتب الاختبارات الفاشلة.**
  - `RebootPlannerTest`: gate=false → مخفي/مرفوض؛ خطة fields `app=reboot&reboot_set=1` فقط؛ `verify` يعيد `Confirmed` عند نجاح `routerInfo` بـ `uptime` أقل من `beforeUptime`؛ إن بقي الراوتر مقطوعاً → `Unverified(READ_BACK, Network)` وليس Failed/Verified؛ إن عاد بنفس الـ uptime → `Mismatch`.
  - `TimePlannerTest`: gate=false مرفوض؛ الحقول الكاملة تُنسخ من النموذج الحالي مع التعديل؛ `ntpTimeZone` Base64؛ التحقق يطابق `ntpEnabled/ntpTimeZone/timeNow` ضمن تسامح دقيقة (تنسيق الوقت من الراوتر).
  - `FilterModePlannerTest`: تبديل الوضع/التفعيل يرسل الحقول الصحيحة؛ التحقق يقرأ `filter` ويطابق `enabled/mode`؛ تحذير صريح في الحوار عند الانتقال إلى Whitelist («كل الأجهزة غير المدرجة في القائمة ستُمنع من الاتصال»)؛ gate=false مرفوض.
  - `ExtrasRepositoryTest` (MockWebServer): كل عملية تنجح فقط بعد التحقق؛ سجل النظام يُقرأ من `sys_log` ولا يُخزَّن في Room (تحقق من `router_snapshots` و`operation_history` أن نص السجل غير موجود؛ فقط عملية القراءة إن سُجّلت بنوع READ بلا محتوى).
  - `ExtrasContentTest`: روابط الميزات تظهر فقط عند فتح بواباتها؛ شاشة سجل النظام تعرض الوقت/الرسالة مع حالة فارغة/فشل صادقة؛ حوار إعادة التشغيل يوضح انقطاع متوقع ~90 ثانية ويمنع الإغلاق أثناء الانتظار.
- [ ] **Step 2: تأكد من الفشل.**
- [ ] **Step 3: نفّذ**؛ `RebootPlanner` يستخدم `session.authorized` للقراءة بعد العودة مع إعادة مصادقة تلقائية؛ أثناء الانتظار تظهر حالة «جارٍ إعادة التشغيل…» مع إمكانية الإلغاء (العملية تبقى Unverified). `FilterModePlanner` يستخدم `OperationExecutor` مع `WriteType` جديد `FILTER_MODE` (أضفه). عند تبديل الوضع للـ Whitelist يتطلب الحوار إدخال كلمة «WHITELIST»/«القائمة البيضاء» أو تأكيداً إضافياً صريحاً.
- [ ] **Step 4: شغّل الاختبارات وتأكد من النجاح ثم `git commit -am \"feat: add gated reboot, time, syslog and filter-mode extras\"`.**

### المهمة 4.5 — WPS والضيف Wi‑Fi والتشخيص (بوابات متحقق منها فقط)

**Files:**
- Create: `app/src/main/java/com/qusay/netiscontroller/domain/extras/WpsPlanner.kt`, `GuestWifiPlanner.kt`, `DiagnosticsPlanner.kt`
- Create: `app/src/main/java/com/qusay/netiscontroller/ui/screens/extras/{WpsSection.kt,GuestWifiSection.kt,DiagnosticsScreen.kt}` (+ ViewModels)
- Modify: `WifiScreen.kt`, `SettingsScreen.kt`, `RouterApp.kt` (الأقسام تظهر فقط عند `VerificationGate.<X> == true`)
- Modify: `docs/router-api.md` (أكمل استخراج `diagnose_type` من HTML/JS؛ سجّل حقل `app` لطلبات WPS؛ صيغة `multiple_ssid` الكاملة)
- Test: `app/src/test/java/com/qusay/netiscontroller/domain/extras/{WpsPlannerTest,GuestWifiPlannerTest,DiagnosticsPlannerTest}.kt`
- Test (androidTest): `app/src/androidTest/java/com/qusay/netiscontroller/ui/ExtrasGatedContentTest.kt`

**Interfaces:**
```kotlin
object WpsPlanner { fun planEnable(slot: WlanSlot, wlIdx: Int, enabled: Boolean, gate: VerificationGate): PlanResult; fun planPbc(wlIdx: Int, gate: VerificationGate): PlanResult; fun planNewPin(wlIdx: Int, gate: VerificationGate): PlanResult }
object GuestWifiPlanner { fun planGuest(slot: WlanSlot, wl2gIdx: Int, input: WifiEditInput, existingPskRaw: String?, gate: VerificationGate): PlanResult }
object DiagnosticsPlanner {
    fun supportedTypes(htmlOrJsEvidence: Set<String>): List<String> // فارغة حتى إثبات القيم
    fun planStart(host: String, type: String, gate: VerificationGate): PlanResult // app=diagnostic&IpAddr&type&tools_set=1&wl_link=0
    fun planStop(gate: VerificationGate): PlanResult // tools_set=0
}
```
- [ ] **Step 0:** لا تُملأ `diagnose_type` بالتخمين؛ إن لم توجد قيم مؤكدة تبقى `supportedTypes` فارغة وتُخفى التشخيصات. تحقق حي لـ WPS/الضيف؛ أي بند غير قابل للتحقق يبقى gate=false ومخفياً.
- [ ] **Step 1: اكتب الاختبارات الفاشلة.** كل planner مع gate=false → `Refused(\"UNVERIFIED\")`؛ WPS PBC fields `app=wps&wps_set=ap&wps_mode=pbc&wl_idx&wl_link=0` مع `verify` بقراءة `wlan` (تغيّر `wscConfigured`/حالة WPS إن وُثّقت؛ إن لم توجد إشارة قراءة قابلة للتحقق فلا يُعلن نجاح إلا بقراءة مؤكدة وإلا Unverified — وثّق ذلك)؛ PBC لا يمكن أن يُتحقق منه بالقراءة دوماً → يُعرض كـ «أُرسل الطلب؛ الاقتران يجري على الراوتر» مع حالة غير مؤكدة (لا ادعاء نجاح)؛ Guest Wi‑Fi يتحقق بقراءة `wlan` للفتحة الصحيحة (ssid/encrypt/enabled)؛ التشخيص يقرأ `app=diagnostic` كل ثانية حتى `tools_set=0`/انتهاء، ويعرض النص كما وصل، وزر الإيقاف؛ لا يُسمح بعناوين غير IP/اسم نطاق معقول؟ (اذكر: مضيف وجهة الـ ping يُرسل للراوتر كنص، ارفض الفواصل/الأسطر وفّر 1..253 محرفاً). `ExtrasGatedContentTest`: عند gate=false لا تظهر أي عناصر WPS/ضيف/تشخيص.
- [ ] **Step 2: تأكد من الفشل.**
- [ ] **Step 3: نفّذ** حسب البوابات؛ أي قسم غير متحقق يُزال من الواجهة ويُوثَّق في قائمة «غير متحقق/مخفي».
- [ ] **Step 4: اختبارات + commit:** `git commit -am \"feat: add gated WPS, guest Wi-Fi and diagnostics extras\"`.

### المهمة 4.6 — Learn Mode (داخل قسم المتقدمين فقط، آمن، بلا تنفيذ تلقائي)

**Files:**
- Create: `app/src/main/java/com/qusay/netiscontroller/learn/LearnModeStore.kt` (`data class LearnEntry(id, at, method, path, sanitizedFields: Map<String,String>, responseCode: Int?, highlighted: Boolean, classification: LearnClassification)`)
- Create: `app/src/main/java/com/qusay/netiscontroller/learn/LearnModeInterceptor.kt` (OkHttp Interceptor يُركَّب فقط على عميل منفصل أو يُفعَّل بعلَم؛ يلتقط الطلبات الصادرة من التطبيق إلى مضيف الراوتر فقط)
- Create: `app/src/main/java/com/qusay/netiscontroller/learn/LearnSanitizer.kt` (قائمة مفاتيح سرية + تنقية Cookie/Set-Cookie وAuthorization وأي قيمة Base64 قد تكون سراً لكلمة المرور/`wpaPsk`/`pppPassword`/`wscPin`/`wepKey`؛ لا يحفظ body كاملاً للاستجابات)
- Create: `app/src/main/java/com/qusay/netiscontroller/ui/screens/settings/LearnModeScreen.kt` + `LearnModeViewModel.kt` (داخل «متقدم للمطورين» في الإعدادات، مع مفتاح تشغيل/إيقاف)
- Modify: `NetworkModule.kt` (client اختياري بـ interceptor عند `LearnModeStore.enabled`؛ **لا** يلتقط عندما يكون معطلاً؛ الحد الأقصى 200 مدخل في الذاكرة فقط، يُمحى عند إيقاف المفتاح/تسجيل الخروج/إغلاق التطبيق)
- Modify: `values/strings.xml` + `values-ar/strings.xml`
- Test: `app/src/test/java/com/qusay/netiscontroller/learn/LearnModeInterceptorTest.kt` + `LearnSanitizerTest.kt`
- Test: `app/src/test/java/com/qusay/netiscontroller/learn/LearnNoSecretExportTest.kt`
- Test (androidTest): `app/src/androidTest/java/com/qusay/netiscontroller/ui/LearnModeContentTest.kt`

**Interfaces:**
```kotlin
enum class LearnClassification { MAC_FILTER_WRITE, WIFI_WRITE, READ, OTHER_WRITE, AUTH }
data class LearnUiState(val enabled: Boolean, val entries: List<LearnEntry>, val query: String, val filter: LearnClassification?)
@Singleton class LearnModeStore @Inject constructor(clock: Clock) {
    val enabled: StateFlow<Boolean>
    val entries: StateFlow<List<LearnEntry>>
    fun setEnabled(on: Boolean) // عند false يفرّغ القائمة
    fun record(req: LearnRequest) // ring buffer 200
    fun clear()
    fun setQuery(q: String); fun setFilter(c: LearnClassification?)
    val filtered: StateFlow<List<LearnEntry>>
}
object LearnSanitizer {
    val SECRET_KEYS: Set<String> // password, wpaPsk, wepKey, wepKey1..4, wscPin, wpsPin, pppUsername, pppPassword, pwd, passwd, new_pwd_confirm, cookie, set-cookie, authorization
    fun sanitizeForm(fields: Map<String,String>): Map<String,String> // القيمة → \"••••\"
    fun sanitizeRequest(method: String, path: String, fields: Map<String,String>, host: String): LearnEntry?
    fun classification(path: String, fields: Map<String,String>): LearnClassification
}
```
- [ ] **Step 1: اكتب الاختبارات الفاشلة.**
  - `LearnSanitizerTest`: كل مفاتيح `SECRET_KEYS` تُستبدل بـ «••••» أياً كان موضعها/حالة أحرفها؛ `comment` (Base64 لاسم جهاز) لا يُعتبر سراً لكن لا يُفكّ إلى نص في Learn Mode (يبقى كما أُرسل)؛ `password=cHc=` → «••••» ولا يظهر `cHc=`؛ طلب إلى مضيف غير الراوتر (نظرياً) لا يُلتقط؛ استجابة/HTML لا تُحفظ؛ `classification`: `skk_set` + `app=mac_filter` → MAC_FILTER_WRITE؛ `app=base&wl_base_set=save` → WIFI_WRITE؛ `login.cgi` → AUTH؛ `skk_get` → READ.
  - `LearnModeInterceptorTest` (MockWebServer): عندما `enabled=true` يلتقط الطلب الصادر من `NetisCgiClient` بعد التنقية (path/method/حقول منقّاة/كود الاستجابة)؛ `enabled=false` لا يلتقط شيئاً؛ عند 201 طلب يُحتفظ بآخر 200 فقط؛ `setEnabled(false)` يفرّغ كل شيء؛ لا يوجد Cookie في أي مدخل؛ التصنيف يبرز طلبات add/del الخاصة بـ mac_filter (`highlighted=true`).
  - `LearnNoSecretExportTest`: بعد سلسلة طلبات تتضمن login وwifi edit وblock، `entries.value` JSON لا يحتوي أي قيمة سرية ولا Base64 لها ولا كوكيز.
  - `LearnModeContentTest`: القسم يظهر تحت «متقدم للمطورين» فقط؛ مفتاح التشغيل معطّل افتراضياً مع شرح «يلتقط طلبات هذا التطبيق فقط، منقّاة من الأسرار، ولا ينفّذ أي طلب»؛ حقل بحث وفلاتر بالتصنيف؛ طلبات MAC/الحجب مميزة بلون؛ زر مسح؛ **لا يوجد زر «إعادة إرسال/تنفيذ» إطلاقاً**؛ عند إيقاف المفتاح تفرغ القائمة.
- [ ] **Step 2: تأكد من الفشل.**
- [ ] **Step 3: نفّذ.** `LearnModeInterceptor`: يقرأ `enabled.value`؛ إن false يمرر الطلب دون حفظ؛ يستخرج الحقول من `FormBody` (لا bodies أخرى)، ينقّي، يستدعي `store.record`، يمرر الطلب ثم يعيد `responseCode` دون تعديل الاستجابة (لأن الاستجابة لا تُقرأ إلا للكود). **لا يُخزَّن أي مدخل في Room/الملفات.** `LearnModeScreen` يقرأ `entries` فقط ويستدعي `setQuery/setFilter/clear/setEnabled`؛ لا API تنفيذ.
- [ ] **Step 4: اختبارات + commit:** `git commit -am \"feat: add secure in-memory Learn Mode under advanced settings\"`.**

### المهمة 4.7 — النسخ الاحتياطي/الاستعادة (JSON) ومسح السجل بتأكيد صريح

**Files:**
- Create: `app/src/main/java/com/qusay/netiscontroller/domain/backup/BackupModels.kt` (`@Serializable`? استخدم Gson مع `schemaVersion=1`؛ `BackupPayload(schemaVersion, exportedAt, deviceMetadata: List<BackupDeviceMeta>, usageBuckets: List<BackupUsageBucket>?, operations: List<BackupOperation>?, settings: BackupSettings?)`)
- Create: `app/src/main/java/com/qusay/netiscontroller/domain/backup/BackupCodec.kt` (encode/decode + تحقق صارم + رفض الإصدارات الأعلى/الحقول غير المعروفة بهدوء أو خطأ واضح)
- Create: `app/src/main/java/com/qusay/netiscontroller/data/repository/BackupRepository.kt` (`exportJson(): String`, `restore(json: String, mode: RestoreMode): RestoreResult`)
- Create: `app/src/main/java/com/qusay/netiscontroller/ui/screens/settings/BackupScreen.kt` (+ViewModel) — SAF CreateDocument/OpenDocument
- Modify: `app/src/main/java/com/qusay/netiscontroller/data/repository/UsageRepository.kt` (أضف `suspend fun importBuckets(list: List<UsageBucketEntity>)` يستخدم `insert or ignore/add` مع منطق واضح)، `DeviceRepository` (`restoreMetadata(...)`)، `OperationDao` (`insertAll(...)`)
- Modify: `SettingsScreen.kt` (قسم «البيانات والخصوصية»: نسخ احتياطي/استعادة + مسح السجل + مسح كل البيانات المحلية)
- Modify: `values/strings.xml` + `values-ar/strings.xml`
- Test: `app/src/test/java/com/qusay/netiscontroller/domain/backup/BackupCodecTest.kt`
- Test: `app/src/test/java/com/qusay/netiscontroller/data/repository/BackupRepositoryTest.kt`
- Test (androidTest): `app/src/androidTest/java/com/qusay/netiscontroller/ui/BackupScreenContentTest.kt`

**Interfaces:**
```kotlin
data class BackupSettings(val billingCycleStartDay: Int, val language: String?, val newDeviceNotifications: Boolean, val operationNotifications: Boolean, val tempBlockNotifications: Boolean, val backgroundRefreshEnabled: Boolean)
data class BackupDeviceMeta(val mac: String, val customName: String?, val category: String?, val icon: String?)
sealed interface RestoreMode { data object Merge; data object ReplaceLocalData }
sealed interface RestoreResult { data class Success(val devicesUpdated: Int, val bucketsImported: Int, val operationsImported: Int); data class Invalid(val reason: String) }
@Singleton class BackupRepository @Inject constructor(deviceRepo, usageRepo, operationDao, prefs, clock) {
    suspend fun exportJson(includeUsage: Boolean, includeOperations: Boolean): String
    suspend fun restore(json: String, mode: RestoreMode): RestoreResult
    suspend fun clearUsageHistory(); suspend fun clearOperations(); suspend fun clearDeviceObservations(); suspend fun clearAllLocalData()
}
```
- [ ] **Step 1: اكتب الاختبارات الفاشلة.**
  - `BackupCodecTest`: round-trip كامل؛ JSON لا يحتوي أي مفتاح/قيمة حساسة (اختبر مع `router_snapshots`/prefs التي فيها أسرار وهمية: `password`, `enc_router_password`, `rememberPassword=false` غير موجود)؛ رفض JSON تالف/إصدار 2/أنواع خاطئة/حجم ضخم (حد أقصى 5MB) → `Invalid`؛ أسماء أجهزة عربية تنجو؛ عمليات مقنّعة فقط.
  - `BackupRepositoryTest`: export/restore مع DAOs/Fake stores: `Merge` يحدّث metadata المطابقة بـ MAC ويضيف الجديد دون حذف أسماء محلية غير موجودة في الملف؛ `ReplaceLocalData` يستبدل مجموعات البيانات المحلية (مع بقاء كلمة مرور الراوتر غير ممسوسة)؛ `importBuckets` لا يضاعف دلاء موجودة بنفس `bucketStart`؛ **لا** إرسال أي شيء للراوتر؛ `clearUsageHistory` يمسح الدلاء والعينة فقط؛ `clearAllLocalData` يمسح كل الجداول لكن **لا** يمسح كلمة المرور (المسح الأمني المنفصل في الإعدادات) — وضّح النص للمستخدم.
    - ملاحظة: اختبار أن `BackupRepository` لا يعتمد على `SecurityManager`/`CredentialStore` إطلاقاً (بنيته لا تحويهما).
  - `BackupScreenContentTest`: كل عملية مسح تفتح حوار تأكيد صريح («لا يمكن التراجع») ولا تُنفَّذ عند الإلغاء؛ الاستعادة تعرض ملخص ما سيُستورد وتطلب تأكيداً؛ بعد نجاح/فشل رسالة واضحة.
- [ ] **Step 2: تأكد من الفشل.**
- [ ] **Step 3: نفّذ.** استخدم SAF؛ لا تكتب في تخزين خارجي عام؛ الاستعادة داخل معاملات Room؛ تحقق من صحة البيانات قبل أي كتابة؛ لا تحذف أبجدياً دون تأكيد.
- [ ] **Step 4: اختبارات + commit:** `git commit -am \"feat: add JSON backup/restore and explicit clear-history flows\"`.**

> **تبسيط مقصود:** أسماء المفاتيح أعلاه قد تُختصر إلى أقسام `settings` للتطبيق فقط مع أسماء الأجهزة المخصصة كما في تصميم §11؛ يكفي أن يظل العقد: JSON بلا أي سر، مع إصدار مخطط، واستعادة بتحقق وتأكيد.

### المهمة 4.8 — AR/EN الكامل + RTL + تبديل اللغة داخل التطبيق

**Files:**
- Modify: `app/src/main/java/com/qusay/netiscontroller/MainActivity.kt` (اجعلها `AppCompatActivity` — أضف تبعية `androidx.appcompat:appcompat:1.6.1` — واستخدم `AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(\"ar\"|\"en\"))`؛ لا إعادة تشغيل يدوية)
- Modify: `app/src/main/java/com/qusay/netiscontroller/ui/AppViewModel.kt` + `SettingsViewModel.kt` (لغة التطبيق من `AppCompatDelegate.getApplicationLocales()`/DataStore `language` مع افتراضي لغة النظام إن كانت ar/en وإلا en)
- Modify: كل شاشات Compose: أخرج أي نص ثابت إلى `strings.xml`، استخدم `LocalLayoutDirection`/`start/end` و`Arrangement.Start/End` و`TextAlign.Start` (لا `Left/Right`)، أضف `contentDescription` مترجمة، أرقام/تواريخ بتنسيق محلي سليم داخل RTL
- Create: `app/src/main/res/values/strings.xml` + `values-ar/strings.xml` — تغطية 100% (تحقق بسكربت/اختبار: مفاتيح متطابقة، لا مفاتيح ناقصة)
- Modify: `AndroidManifest.xml` (`android:supportsRtl=\"true\"`، `localeConfig` إن توفر؛ يجب أن يكون موجوداً)
- Test: `app/src/test/java/com/qusay/netiscontroller/i18n/StringsParityTest.kt` (يفكّ XML للملفين ويقارن المفاتيح)
- Test (androidTest): `app/src/androidTest/java/com/qusay/netiscontroller/ui/LocalizationRtlTest.kt` (تبديل اللغة → النصوص العربية واتجاه RTL في الشاشات الرئيسية والإعدادات؛ `RouterAppContent` لا يحتوي نصوصاً إنجليزية ثابتة عند العربية)

- [ ] **Step 1: اكتب الاختبارات الفاشلة** (parity: أي مفتاح في `values/strings.xml` مفقود في `values-ar` أو العكس يفشل؛ RTL test: `layoutDirection == Rtl` عند `Locale(\"ar\")` وعناصر التنقل الثلاثة بالعربية؛ لا نصوص hard-coded: يمكن إضافة اختبار ثابت بسيط يفحص absence لأنماط لاتينية معروفة مثل \"Device\"/\"Settings\" داخل ملفات الشاشات — أو راجعه يدوياً ووثّق).
- [ ] **Step 2: تأكد من الفشل.**
- [ ] **Step 3: نفّذ.** اجعل `MainActivity` `AppCompatActivity` مع ثيم متوافق (لا يكسر Material3)؛ خيار اللغة في الإعدادات (العربية/الإنجليزية) يطبّق فوراً؛ أعد فحص اتجاه الأرقام والمخططات (مخطط الاستهلاك LTR داخلياً كما في 2.7).
- [ ] **Step 4: اختبارات + commit:** `git commit -am \"feat: complete Arabic/English localization, RTL and in-app language switch\"`.**

### بوابة خروج المرحلة 4 (على الراوتر الحقيقي — إلزامية)

- [ ] كل اختبارات المراحل 1–4 تمر و`assembleDebug` ينجح.
- [ ] **الخلفية:** عيّن رجوع التطبيق للخلفية 16+ دقيقة على Wi‑Fi (أو استخدم `adb shell cmd jobscheduler run -f <pkg> <jobId>`/WorkManager test) مع تفعيل الجدولة الخلفية → يُحدَّث snapshot الأجهزة/اللوحة ويتغير وقت التحديث؛ لا تُضاف دلاء استهلاك من العامل الدوري (تحقق من `usage_buckets`).
- [ ] **إشعارات:** جهاز جديد → إشعار؛ إيقاف التفضيل → لا إشعار؛ إشعار فك الحجب المؤقت يظهر بعد التنفيذ.
- [ ] **الميزات الإضافية:** لكل ميزة فُتحت بوابتها: اختبار حي موثق (QoS: ضبط حد على جهاز ثم إعادته؛ إعادة التشغيل: عودة الراوتر وتغيّر uptime؛ الوقت/NTP قراءة وتعديل إن ثبتت الحقول؛ سجل النظام يظهر؛ وضع الفلتر يظهر الحالة فقط إن لم يُختبر التبديل). كل ميزة مغلقة البوابة مخفية وموثقة «غير متحقق/مخفي».
- [ ] **Learn Mode:** يلتقط طلبات التطبيق فقط عند التفعيل؛ بعد تنفيذ حجب/تعديل Wi‑Fi لا يظهر في الالتقاط أي سر/كوكي؛ التنقيح ظاهر في الاختبارات؛ لا يوجد أي زر تنفيذ؛ إيقاف المفتاح يفرّغ القائمة؛ لا جدول Room له.
- [ ] **النسخ الاحتياطي:** تصدير JSON واستعادة على نفس الجهاز/جهاز آخر تُظهر أسماء الأجهزة المخصصة والتفضيلات؛ الملف لا يحتوي أي سر/كلمة مرور؛ مسح الاستهلاك/السجل يطلب تأكيداً ويُفرغ البيانات فعلاً.
- [ ] **اللغة:** تبديل AR/EN فوري، RTL كامل في كل الشاشات، لا نصوص إنجليزية/عربية صلبة متبقية (لقطة شاشة لكل شاشة رئيسية بلغتين).
- [ ] تحديث `docs/router-api.md` و`docs/WORK_STATUS.md` و`docs/TEST_REPORT.md` وقائمة «مختبر/غير مختبر» ثم إبلاغ المستخدم قبل المرحلة 5.

## المرحلة 5 — الصقل والأداء والأمان النهائي وتسليم APK والتوثيق

### المهمة 5.1 — صقل UI/UX والاتساق البصري والوصولية

**Files:**
- Modify: `app/src/main/java/com/qusay/netiscontroller/ui/theme/*` (تحقق من لوحة «أخضر مزرق داكن + أصفر»؛ أضف ألوان حالات النجاح/الفشل/التحذير/غير المؤكد بتباين AA؛ Shapes/Typography موحدة)
- Modify: شاشات Compose كافة (حالات فارغة/تحميل/خطأ/قديم موحدة عبر `StateComponents.kt`؛ `AnimatedContent`/`AnimatedVisibility` خفيفة؛ Splash/شعار Netis الحالي)
- Modify: `values/strings.xml`, `values-ar/strings.xml` (صياغة نهائية واضحة)
- Test (androidTest): `app/src/androidTest/java/com/qusay/netiscontroller/ui/ScreenshotScreensTest.kt` (لقطات مرجعية للشاشات الرئيسية بالعربية والإنجليزية إن أمكن) + مراجعة يدوية

- [ ] **Step 1:** راجع كل الشاشات على هاتف حقيقي بالوضع الفاتح/الداكن/النهاري، خط كبير (200%)، RTL/LTR، شاشة صغيرة/كبيرة؛ سجّل العيوب.
- [ ] **Step 2:** أصلح: قص النصوص، تباين، أهداف اللمس ≥48dp، `contentDescription` لكل أيقونة تفاعلية، حالات `Unavailable` موحدة، لا أرقام مختلقة في أي حالة.
- [ ] **Step 3:** تحقق من الحركات (لا تجميد، تحترم «إزالة الحركة» في النظام إن أمكن) وبناء `assembleDebug` + لقطات.
- [ ] **Step 4:** `git commit -am \"polish: refine UI states, theme consistency and accessibility\"`.

### المهمة 5.2 — الأداء ودورة الحياة والمرونة (تبديل الشبكة/VPN/إعادة التشغيل)

**Files:**
- Modify: `ui/screens/RouterApp.kt` (تأكد من `repeatOnLifecycle` وأن حلقة polling تتوقف تماماً في الخلفية؛ لا مؤقتات تعمل بلا داعٍ)
- Modify: `RouterRepository.kt` (مراجعة: قفل/معاملات/تحديثات StateFlow؛ لا استعلام Room على Main؛ حجم snapshots؛ `distinctUntilChanged`)
- Modify: `ui/AppViewModel.kt` (تبديل Wi‑Fi ↔ Tailscale: `observeNetworkChanges` يعيد الاكتشاف عند تغيّر الشبكة؛ الجلسة المنتهية تُعيد المصادقة تلقائياً؛ لا فقدان للحالة)
- Modify: `di/*` (Singleton scope صحيح، لا تسريبات Context؛ OkHttp client مشترك)
- Test: `app/src/test/java/com/qusay/netiscontroller/data/repository/RouterRepositoryResilienceTest.kt` (تبديل endpoint، انقطاع/عودة، إعادة bootstrap بعد Network error، إلغاء coroutine أثناء refresh)

- [ ] **Step 1:** اكتب اختبارات المرونة الفاشلة (تغيير `setEndpoint` لمضيف ثانٍ بعد فشل الأول، عودة الشبكة → refresh ناجح، عدم بقاء `isRefreshing=true` بعد إلغاء/استثناء، عدم تشغيل حلقة polling بعد `STOPPED`).
- [ ] **Step 2:** نفّذ الإصلاحات؛ شغّل كل الاختبارات.
- [ ] **Step 3:** قياس عملي على جهاز حقيقي: زمن الإقلاع البارد، ذاكرة، استهلاك بطارية تقديري، حجم APK؛ سجّل النتائج في `docs/TEST_REPORT.md`. استخدم `adb shell dumpsys meminfo <pkg>`/Android Studio Profiler.
- [ ] **Step 4:** `git commit -am \"perf: harden lifecycle, polling and network switching\"`.

### المهمة 5.3 — التدقيق الأمني والخصوصية النهائي

**Files:**
- Modify: `app/src/main/AndroidManifest.xml` (`android:allowBackup=\"false\"` أو `dataExtractionRules` تستثني `secure_router_prefs` وكل قواعد البيانات إن أردت منع النسخ السحابي؛ `android:usesCleartextTraffic` حسب الحاجة؛ `android:exported` فقط لنشاط الإقلاع؛ أزل أي صلاحية غير مستخدمة)
- Create: `app/src/main/res/xml/backup_rules.xml` + `data_extraction_rules.xml` إن استُخدم `allowBackup=true` (الأفضل `allowBackup=false` لأن البيانات محلية حساسة)
- Modify: `app/build.gradle.kts` (release: `isMinifyEnabled = true` + `isShrinkResources = true` مع `proguard-rules.pro` يحافظ على نماذج Gson/Hilt/Room/WorkManager؛ تحقق أن البناء المُصغَّر يعمل على الجهاز!)
- Modify: `proguard-rules.pro` (قواعد الحفاظ اللازمة فقط)
- Review: كل الكود — لا `Log.d/e` تحمل أسراراً؛ لا `println`؛ لا `HttpLoggingInterceptor`؛ لا Retrofit
- Test (androidTest): `app/src/androidTest/java/com/qusay/netiscontroller/security/NoCleartextToPublicHostTest.kt` (محاولة `NetisCgiClient.setEndpoint(\"1.1.1.1\")` → false ولا اتصال)

- [ ] **Step 1:** افحص بـ `rg -n \"HttpLoggingInterceptor|netcore_|println\\(|Log\\.[dve]|password|wpaPsk|Cookie\" app/src/main` وراجع كل نتيجة؛ أي طباعة قد تكشف سراً تُزال.
- [ ] **Step 2:** اضبط Manifest وقواعد النسخ الاحتياطي وR8؛ ابنِ `assembleRelease` وثبّته وتأكد أن التطبيق يعمل كاملاً (الدخول، القراءات، الكتابة، WorkManager، Learn Mode، التصدير) — R8 قد يكسر Gson/الانعكاس.
- [ ] **Step 3:** فحص تخزين الجهاز (جهاز مع debug/root أو نسخة احتياطية): لا كلمة مرور صريحة في SharedPreferences/DB/logcat؛ الكوكيز في الذاكرة فقط؛ تصدير CSV/PDF/JSON بلا أسرار.
- [ ] **Step 4:** `git commit -am \"security: harden manifest, backup rules, R8 and release build\"`.

### المهمة 5.4 — التوثيق النهائي والتسليمات

**Files:**
- Create/Modify: `README.md` (وصف، المزايا المدعومة، قائمة «مختبر على الراوتر/غير مختبر»، القيود المعروفة، المعمارية، بناء/تشغيل، روابط الوثائق)
- Create: `docs/TEST_REPORT.md` (سجل كل جولات الاختبار: التاريخ، الراوتر/الجهاز، ما اختُبر حياً بأوامر/نتائج مختصرة بلا أسرار، اختبارات آلية، نتائج فشل/إصلاح، لقطات)
- Create/Modify: `docs/KNOWN_LIMITATIONS.md` (كل القيود: لا حرارة/DSL/ألياف، لا 5GHz، لا استهلاك لكل جهاز، الحجب المؤقت يعتمد على الهاتف، الجلسة قد ترتبط بـ IP، وحدات QoS إن لم تُثبت، الميزات المخفية)
- Create: `docs/SUPPORTED_FEATURES.md` (جدول: الميزة | مدعومة في WF2409E-V4.0.1.4296؟ | حالة الاختبار الحي | ملاحظات) — مصدره `router-api.md` + نتائج البوابات
- Create: `docs/INSTALL.md` (متطلبات Android 8+، تثبيت APK من الإصدار/CI، إعداد Wi‑Fi المنزلي، استخدام Tailscale دون كشف الراوتر للإنترنت، استكشاف الأخطاء: كلمة مرور، عنوان مختلف، VPN، إلغاء تذكر كلمة المرور)
- Modify: `docs/router-api.md` (تحديث نهائي: كل الصيغ المُتحققة + غير المتحققة معلّمة)
- Modify: `docs/WORK_STATUS.md` (الحالة النهائية)

- [ ] **Step 1:** اكتب/حدّث الوثائق أعلاه بدقة؛ لا ادعاء نجاح لميزة لم تُختبر حياً (استخدم عمود «مُختبر آلياً فقط»).
- [ ] **Step 2:** دليل التثبيت: اختبر التثبيت من APK نظيف على هاتف ثانٍ إن توفر.
- [ ] **Step 3:** راجع `README` أن قائمة مختبر/غير مختبر محدثة.
- [ ] **Step 4:** `git add -A && git commit -m \"docs: final test report, supported features, limitations and install guide\"`.

### المهمة 5.5 — بناء APK النهائي + CI + اختبار الترقية

**Files:**
- Modify: `.github/workflows/build-apk.yml` (تأكد أن CI يبني `assembleDebug` + `testDebugUnitTest` + `assembleRelease`؛ يرفع APK كـ artifact/release؛ إصدار جديد `v2.0.0` أو حسب ما يراه المستخدم)
- Modify: `app/build.gradle.kts` (الإصدار النهائي `versionName`/`versionCode`؛ توقيع release: إن لم يوجد keystore للإصدار استخدم debug signing مؤقت مع توضيح للمستخدم — لا تخترع مفاتيح)
- Modify: `CHANGELOG.md` إن وُجد

- [ ] **Step 1:** `.\gradlew.bat clean testDebugUnitTest assembleDebug assembleRelease --console=plain` ونجاح الكل (سجّل زمن/حجم APK).
- [ ] **Step 2:** **اختبار الترقية:** ثبّت نسخة قديمة `v1.0.0` (APK من الإصدار الحالي) ثم ثبّت الجديد فوقها `adb install -r`؛ تحقق عدم فقدان النصوص المحلية القديمة (جهاز بالاسم المخصص) وعدم الانهيار، وأن ترحيل v1→v2 عمل على جهاز حقيقي.
- [ ] **Step 3:** ارفع الـ commits ووسم الإصدار الجديد وانتظر/راقب CI؛ نزّل APK من GitHub Release وثبّته على الهاتف وتحقق من نفس البوابة النهائية.
- [ ] **Step 4:** حدّث `docs/WORK_STATUS.md` و`docs/TEST_REPORT.md` بالنتائج والروابط ثم أبلغ المستخدم بهذا التقرير النهائي.

### بوابة خروج المرحلة 5 (نهائية — على الراوتر الحقيقي)

- [ ] APK النهائي (من CI) مثبّت على هاتف حقيقي ويعمل عبر **Wi‑Fi المنزلي** وعبر **Tailscale VPN** (مع إثبات أن الراوتر غير مكشوف للإنترنت العام: فحص سريع من شبكة خارجية/بيانات الجوال أن `192.168.1.1` غير قابل للوصول).
- [ ] كل بوابات المراحل 1–4 أُعيد التحقق منها على البناء النهائي (دخول، لوحة، أجهزة، Wi‑Fi قراءة، استهلاك تقديري وفجوات، حجب/فك + مؤقت، Wi‑Fi كتابة إن اختُبرت، إعادة تشغيل/إضافات المتحققة فقط، Learn Mode، نسخ احتياطي، AR/EN/RTL).
- [ ] لا تسريب أسرار في logcat/التخزين/التصدير/النسخ الاحتياطي؛ `allowBackup=false` (أو قواعد استثناء صحيحة)؛ بناء release مُصغَّر يعمل.
- [ ] `docs/TEST_REPORT.md` و`docs/SUPPORTED_FEATURES.md` و`docs/KNOWN_LIMITATIONS.md` و`docs/INSTALL.md` و`README.md` محدّثة، وكل ميزة إما «مُختبرة حياً» بدليل أو «غير مختبرة/مخفية» بوضوح.
- [ ] `docs/WORK_STATUS.md` يقول: **مكتمل** — مع قائمة المتبقي المعروف (إن وجد) والخطوات لأي جولة لاحقة.

---

## قائمة التحقق السريعة لأي وكيل منفّذ

1. اقرأ `docs/WORK_STATUS.md` أولاً؛ منه تعرف آخر مهمة مكتملة والتالية.
2. اقرأ `docs/router-api.md` قبل لمس أي endpoint/حقل؛ إن احتجت حقيقة غير موجودة، اكتشفها على الراوتر ووثّقها أولاً.
3. لكل مهمة: اختبار فاشل → تنفيذ → اختبار ناجح → commit → تحديث `WORK_STATUS.md`.
4. لا تبدأ مرحلة/مهمة كتابة قبل تحقق البوابة السابقة على الراوتر الحقيقي (أو تسجيل سبب تعذّر الاختبار الحي وموافقة المستخدم على المتابعة).
5. لا تخترع أرقاماً أو ميزات؛ «Unavailable» و«غير مختبر» و«مخفي» إجابات مقبولة، والاختلاق مرفوض.
6. بعد كل مرحلة أبلغ المستخدم بالعربية بملخص: ما نُفّذ، ما اختُبر حياً (بالأرقام)، ما بقي غير مختبر، وما التالي.

*انتهت الخطة.*

