<p align="center">
  <a href="https://qusaykhadour.github.io/netis-router-controller/"><img src="docs/assets/banner.png" width="100%" alt="Netis Router Controller v2.1.0 — GO Speed Test · GitHub Releases update alerts · العربية / English"></a>
</p>
<p align="center">
  <a href="https://www.facebook.com/QUSAY.KHADOUR"><img alt="Facebook — QUSAY KHADOUR" src="https://img.shields.io/badge/Facebook-QUSAY%20KHADOUR-0866FF?style=for-the-badge&amp;logo=facebook&amp;logoColor=white"></a>
  <a href="https://github.com/qusaykhadour"><img alt="GitHub — QUSAY KHADOUR" src="https://img.shields.io/badge/GitHub-QUSAY%20KHADOUR-24292F?style=for-the-badge&amp;logo=github&amp;logoColor=white"></a>
</p>
<p align="center">
  <a href="https://github.com/qusaykhadour/netis-router-controller/releases/tag/v2.1.0"><img alt="Release: v2.1.0" src="https://img.shields.io/badge/Release-v2.1.0-1588bc?style=flat-square"></a>
  <a href="https://github.com/qusaykhadour/netis-router-controller/actions/workflows/build-apk.yml"><img alt="Build status on main" src="https://img.shields.io/github/actions/workflow/status/qusaykhadour/netis-router-controller/build-apk.yml?branch=main&amp;label=Build&amp;style=flat-square"></a>
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-087e65?style=flat-square&amp;logo=android&amp;logoColor=white">
  <img alt="Kotlin and Jetpack Compose" src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-3165b4?style=flat-square&amp;logo=kotlin&amp;logoColor=white">
  <a href="https://qusaykhadour.github.io/netis-router-controller/#demo"><img alt="Live Demo" src="https://img.shields.io/badge/Live%20Demo-AR%20%2F%20EN-087b96?style=flat-square"></a>
  <a href="COPYRIGHT.md"><img alt="© Qusay Khadour" src="https://img.shields.io/badge/%C2%A9-Qusay%20Khadour-182d47?style=flat-square"></a>
</p>

<h1 align="center">Netis Router Controller</h1>
<p align="center" dir="rtl">تابع سرعة شبكتك، واعرف من يتصل بها، واضبط راوتر <b>Netis WF2409E</b> من هاتفك.</p>
<p align="center">See who’s connected, follow traffic as it changes and manage your <b>Netis WF2409E</b> from Android.</p>
<p align="center">
  <b><a href="https://qusaykhadour.github.io/netis-router-controller/#demo">جرّب المحاكي · Try the live demo</a></b>
  &nbsp; · &nbsp;
  <b><a href="https://github.com/qusaykhadour/netis-router-controller/releases/download/v2.1.0/NetisRouterController-v2.1.0-release.apk">تحميل النسخة الموقّعة · Download signed APK v2.1.0</a></b>
</p>

## جولة في التطبيق · App tour

<p dir="rtl">في المحاكي، اضغط «ابدأ القياس» في الرئيسية، أو جرّب فحص التحديث والإشعار من «النظام ← حول التطبيق». يمكنك أيضاً تجربة الدخول بالبصمة وإعدادات الواي فاي. كل النتائج تجريبية؛ المحاكي ما بيقيس اتصالك، وما بيستعلم من GitHub أو يتصل براوترك.</p>

In the simulator, tap **GO** on Home, or try checking for an update and previewing an alert under **System → About app**. You can also try simulated fingerprint sign-in and Wi-Fi settings. Results are samples only: the demo never measures your connection, queries GitHub or contacts your router.

| الدخول · Sign in | شبكتي · Dashboard | الواي فاي · Wi-Fi |
| :---: | :---: | :---: |
| [![Sign-in preview](docs/assets/preview-login.svg)](docs/assets/preview-login.svg) | [![لوحة التحكم بالعربية](docs/assets/preview-dashboard-ar.svg)](docs/assets/preview-dashboard-ar.svg) | [![إعدادات الواي فاي بالعربية](docs/assets/preview-wifi-ar.svg)](docs/assets/preview-wifi-ar.svg) |
| **الأجهزة · Devices** | **الأدوات · Tools** | **الوضع الفاتح · Light mode** |
| [![Connected clients](docs/assets/preview-devices.svg)](docs/assets/preview-devices.svg) | [![System tools](docs/assets/preview-tools.svg)](docs/assets/preview-tools.svg) | [![Light dashboard](docs/assets/preview-light-en.svg)](docs/assets/preview-light-en.svg) |

<sub>معاينات توضيحية مرسومة ببيانات تجريبية، وليست لقطات من جهاز فعلي. · Illustrated previews with sample data, not device captures.</sub>

## الخدمات والمزايا · What you can do

| القسم · Area | بالعربية | English |
| --- | --- | --- |
| **اختبار السرعة · GO Speed Test** | قِس زمن الاستجابة وسرعة التنزيل والرفع من الرئيسية عبر Cloudflare. يحتفظ التطبيق بآخر نتيجة مكتملة، وقد ينقل الاختبار حتى 65 MiB من بيانات القياس. | Measure internet latency, download and upload from Home using Cloudflare. The app keeps the last completed result; a test can transfer up to 65 MiB of measurement data. |
| **تحديثات التطبيق · App updates** | فحص تلقائي عند فتح التطبيق ودورياً بالخلفية عبر GitHub Releases، مع إشعار إذا كان مسموحاً. يمكنك الفحص يدوياً وقراءة ملاحظات الإصدار وفتح صفحته من «حول التطبيق». ما في تثبيت تلقائي. | Automatically check GitHub Releases on open and periodically in the background, with alerts when notifications are allowed. Check manually, read release notes and open the release from About app. Nothing installs automatically. |
| **الأجهزة · Devices** | ابحث عن الأجهزة السلكية واللاسلكية، وراجع العناوين والإشارة وآخر ظهور، وعدّل الأسماء محلياً. | Find wired and wireless clients, check addresses, signal and last seen time, and assign local names. |
| **التحكم · Access** | راجع قائمة حظر MAC وحدود السرعة لكل جهاز عبر QoS. | Manage MAC blocking and per-device QoS limits. |
| **الواي فاي · Wi-Fi** | اضبط اسم الشبكة وكلمة المرور والإخفاء والقناة وشبكات الضيوف على نطاق 2.4 GHz. | Change the SSID, password, visibility and channel, or configure guest networks on 2.4 GHz. |
| **الشبكة · Network** | راجع إعدادات WAN وLAN وDHCP وحجوزات العناوين وDNS وأوضاع التشغيل. | Review WAN, LAN, DHCP reservations, DNS and operating modes. |
| **التطبيقات · Applications** | تحكّم بتحويل المنافذ وفلاتر العناوين وDMZ وDDNS وIGMP وIPTV وتمرير VPN وفق دعم الراوتر. | Explore port forwarding, address filters, DMZ, DDNS, IGMP, IPTV and VPN passthrough where supported. |
| **الاستهلاك · Usage** | راجع التقديرات ودورة الفوترة، وصدّر تقارير CSV وPDF، وفعّل تنبيهات الأجهزة الجديدة وحد الاستهلاك اليومي. | Review estimates and billing cycles, export CSV/PDF reports, and opt into new-device and daily usage alerts. |
| **النظام · System** | اطّلع على إصدار الراوتر والمعالج والذاكرة والسجل، وافحص الاتصال عبر Ping وTraceroute أو أعد التشغيل بعد التأكيد. | Check firmware, CPU, memory and logs. Run Ping or Traceroute, or confirm a restart. |
| **المظهر · Appearance** | العربية من اليمين إلى اليسار والإنجليزية بالاتجاه المعاكس. وضع داكن أو فاتح أو حسب النظام في التطبيق. | Arabic (RTL) and English (LTR). Dark, light or system theme in the Android app. |

> الاستهلاك تقديري من عيّنات السرعة المتاحة. لا تُحتسب فترات غياب القراءات ولا تمثّل الأرقام فاتورة المزوّد.
>
> Usage is estimated from available speed samples. Gaps are excluded; these figures are not your ISP’s billing records.

## التثبيت والتوافق · Installation & compatibility

**Android 8.0+ (API 26) · Netis WF2409E · `WF2409E-V4.0.1.4296` · `com.qusay.netiscontroller`**

<div dir="rtl" lang="ar">

1. نزّل [النسخة الموقّعة v2.1.0](https://github.com/qusaykhadour/netis-router-controller/releases/tag/v2.1.0) وافتح ملف التثبيت على هاتفك. إذا لزم إذن التثبيت من هذا المصدر، ألغِه بعد الانتهاء.
2. اتصل بشبكة الراوتر الموثوقة وتحقّق من عنوان البوابة والطراز. أدخل كلمة مرور **الإدارة**، فقد تختلف عن كلمة مرور الواي فاي.
3. راجع التغييرات قبل تأكيدها. تغيير اسم الشبكة أو كلمة المرور قد يفصل هاتفك، وقد تختلف الخيارات مع إصدار البرنامج الثابت.

</div>

1. Open the [signed v2.1.0 release](https://github.com/qusaykhadour/netis-router-controller/releases/tag/v2.1.0) and install the APK. If Android requires a source-specific installation permission, revoke it afterwards.
2. Join the router’s trusted local network and check the detected gateway and model. Use the **admin password**, which may differ from the Wi-Fi password.
3. Review changes before confirming. Changing the network name or password may disconnect your phone. Available settings depend on the firmware.

**SHA-256** · `NetisRouterController-v2.1.0-release.apk` · يُضاف بعد التحقق من الملف المنشور / Pending verification of the published file.

[سجل الإصدار · Changelog](CHANGELOG.md) · [فحص التوقيع والبناء · Build & signature checks](https://github.com/qusaykhadour/netis-router-controller/actions/workflows/build-apk.yml?query=branch%3Av2.1.0)

## الخصوصية والتقنيات · Privacy & engineering

<p dir="rtl">على جهاز يدعم توثيقاً بيومترياً قوياً، أدخل كلمة مرور الإدارة وسجّل الدخول مرة، ثم وافق بالبصمة على حفظها. يشفّرها التطبيق بـ<b>AES-256-GCM</b> بمفتاح عتادي في <b>Android Keystore</b> خاصّ بهذا الراوتر. في كل شاشة دخول جديدة يبدأ الحقل فارغاً؛ المسه أو اضغط البصمة داخله، وبعد التعبئة اضغط تسجيل الدخول بنفسك. إلغاء البصمة يفتح الكتابة اليدوية، ويبقى <b>Credential Manager</b> خياراً إضافياً بلا زر مستقل. راوتر Netis يستخدم HTTP؛ استخدم شبكة موثوقة ولا تكشف لوحة الإدارة على الإنترنت.</p>

On a device with a supported strong biometric, enter the admin password and sign in, then approve saving it. The per-router AES-256-GCM key is hardware-backed in Android Keystore and requires a biometric per use. Each new sign-in starts with an empty field; tap it or its fingerprint icon, then tap **Sign in** yourself. Cancel the prompt to type instead. Credential Manager remains an optional fallback without a separate button. **The router uses plain HTTP**: storage encryption does not protect traffic in transit. Use a trusted network and keep its admin interface off the public internet.

- **Kotlin + Jetpack Compose** — Pulse Glass, native Arabic and English resources, mirrored navigation.
- **Room + DataStore + WorkManager** — local history, preferences and optional background monitoring.
- **OkHttp + Hilt** — local gateway access, authenticated changes and read-back verification where supported.
- **Cloudflare + GitHub Releases** — public HTTPS requests use a separate client; router credentials are never included.

[مرجع الراوتر · Firmware reference](docs/router-api.md) · [سجل الاختبارات السابقة · Historical test report](docs/TEST_REPORT.md) · [الأرشيف · Archive](docs/archive/)

## شهادة الملكية الفكرية وحقوق النشر · Copyright & ownership

**© 2026 قصي خضور (Qusay Khadour) — All Rights Reserved — Proprietary & Copyrighted Software**

<p dir="rtl">قصي خضور هو المطوّر والمالك الوحيد لحقوق الأعمال الأصلية لهذا المشروع. يُسمح بالاستخدام الشخصي غير التجاري للنسخة الرسمية الموقّعة وفق الترخيص. يُحظر النسخ التجاري وإعادة التوزيع والتعديل دون إذن خطي مسبق، ويُمنع انتحال الملكية. التطبيق مستقل عن الشركة المصنّعة للراوتر.</p>

Qusay Khadour is the developer and sole rights holder of the original work. The signed APK is available for personal, non-commercial use under the license. Commercial copying, redistribution and modification require prior written permission. False attribution is prohibited. This independent app is not affiliated with Netis; third-party marks and libraries remain their owners’ property.

**[شهادة وإشعار الملكية · Ownership notice](COPYRIGHT.md) · [الترخيص · License](LICENSE) · [المستودع الرسمي · Official repository](https://github.com/qusaykhadour/netis-router-controller)**
