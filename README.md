<p align="center">
  <a href="https://qusaykhadour.github.io/netis-router-controller/"><img src="docs/assets/banner.png" width="100%" alt="Netis Router Controller v2.1.3 — adaptive speed fallback and biometric cold-start restore · العربية / English"></a>
</p>
<p align="center">
  <a href="https://www.facebook.com/QUSAY.KHADOUR"><img alt="Facebook — QUSAY KHADOUR" src="https://img.shields.io/badge/Facebook-QUSAY%20KHADOUR-0866FF?style=for-the-badge&amp;logo=facebook&amp;logoColor=white"></a>
  <a href="https://github.com/qusaykhadour"><img alt="GitHub — QUSAY KHADOUR" src="https://img.shields.io/badge/GitHub-QUSAY%20KHADOUR-24292F?style=for-the-badge&amp;logo=github&amp;logoColor=white"></a>
</p>
<p align="center">
  <a href="https://github.com/qusaykhadour/netis-router-controller/releases/tag/v2.1.3"><img alt="Release: v2.1.3" src="https://img.shields.io/badge/Release-v2.1.3-1588bc?style=flat-square"></a>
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
  <b><a href="https://github.com/qusaykhadour/netis-router-controller/releases/download/v2.1.3/NetisRouterController-v2.1.3-release.apk">تحميل النسخة الموقّعة · Download signed APK v2.1.3</a></b>
</p>

## جولة في التطبيق · App tour

<p dir="rtl">في محاكي الويب، اضغط «ابدأ القياس» في الرئيسية، أو جرّب فحص التحديث والإشعار من «النظام ← حول التطبيق». يمكنك أيضاً تجربة الدخول بالبصمة وإعدادات الواي فاي. كل النتائج تجريبية؛ المحاكي ما بيقيس اتصالك، وما بيفحص تحديثات حقيقية أو يتصل براوترك. الموقع مستضاف على GitHub Pages والروابط الخارجية بتفتح المواقع المختارة.</p>

In the web simulator, tap **GO** on Home, or try checking for an update and previewing an alert under **System → About app**. You can also try simulated fingerprint sign-in and Wi-Fi settings. These actions use samples, not real speed tests, release checks or router requests. GitHub Pages hosts the site; external links open the selected sites.

| الدخول · Sign in | شبكتي · Dashboard | الواي فاي · Wi-Fi |
| :---: | :---: | :---: |
| [![Sign-in preview](docs/assets/preview-login.svg)](docs/assets/preview-login.svg) | [![لوحة التحكم بالعربية](docs/assets/preview-dashboard-ar.svg)](docs/assets/preview-dashboard-ar.svg) | [![إعدادات الواي فاي بالعربية](docs/assets/preview-wifi-ar.svg)](docs/assets/preview-wifi-ar.svg) |
| **الأجهزة · Devices** | **الأدوات · Tools** | **الوضع الفاتح · Light mode** |
| [![Connected clients](docs/assets/preview-devices.svg)](docs/assets/preview-devices.svg) | [![System tools](docs/assets/preview-tools.svg)](docs/assets/preview-tools.svg) | [![Light dashboard](docs/assets/preview-light-en.svg)](docs/assets/preview-light-en.svg) |

<sub>معاينات توضيحية مرسومة ببيانات تجريبية، وليست لقطات من جهاز فعلي. · Illustrated previews with sample data, not device captures.</sub>

## الخدمات والمزايا · What you can do

| القسم · Area | بالعربية | English |
| --- | --- | --- |
| **اختبار السرعة · GO Speed Test** | اختبار اختياري عبر Cloudflare يحفظ آخر نتيجة. الحدّ المخطّط لبيانات القياس 64.5 MiB (نحو 65 MiB)، وقد يزيد الاستهلاك الفعلي بسبب بيانات الاتصال الإضافية أو تكرار الاختبار. | Optional Cloudflare test; the last result is saved. Planned payload up to 64.5 MiB (about 65 MiB) per run; network overhead and repeats can increase actual use. |
| **تحديثات التطبيق · App updates** | النسخة المباشرة تفحص GitHub Releases بعد تسجيل الدخول للراوتر، وقد يستمر الفحص المجدول بعد تسجيل الخروج. الفحص اليدوي وملاحظات الإصدار في «حول التطبيق». الإشعار بإذن، ولا تثبيت تلقائياً. يدير Google Play تحديثات نسخته. | The Direct APK checks GitHub Releases after sign-in to the router. Scheduled checks can continue after logout. Check manually and read release notes in About app. Alerts require permission; nothing installs automatically. Google Play handles its edition’s updates. |
| **الأجهزة · Devices** | ابحث عن الأجهزة السلكية واللاسلكية، وراجع العناوين والإشارة وآخر ظهور، وعدّل الأسماء محلياً. | Find wired and wireless clients, check addresses, signal and last seen time, and assign local names. |
| **التحكم · Access** | راجع قائمة حظر MAC وحدود السرعة لكل جهاز عبر QoS. | Manage MAC blocking and per-device QoS limits. |
| **الواي فاي · Wi-Fi** | اضبط اسم الشبكة وكلمة المرور والإخفاء والقناة وشبكات الضيوف على نطاق 2.4 GHz. | Change the SSID, password, visibility and channel, or configure guest networks on 2.4 GHz. |
| **الشبكة · Network** | راجع إعدادات WAN وLAN وDHCP وحجوزات العناوين وDNS وأوضاع التشغيل. | Review WAN, LAN, DHCP reservations, DNS and operating modes. |
| **التطبيقات · Applications** | تحكّم بتحويل المنافذ وفلاتر العناوين وDMZ وDDNS وIGMP وIPTV وتمرير VPN وفق دعم الراوتر. | Explore port forwarding, address filters, DMZ, DDNS, IGMP, IPTV and VPN passthrough where supported. |
| **الاستهلاك · Usage** | راجع التقديرات ودورة الفوترة، وصدّر تقارير CSV وPDF، واضبط تنبيهات الأجهزة الجديدة وحدّ الاستهلاك اليومي. | Review estimates and billing cycles, export CSV/PDF reports, and manage new-device and daily usage alerts. |
| **النظام · System** | اطّلع على إصدار الراوتر والمعالج والذاكرة والسجل، وافحص الاتصال عبر Ping وTraceroute أو أعد التشغيل بعد التأكيد. | Check firmware, CPU, memory and logs. Run Ping or Traceroute, or confirm a restart. |
| **المظهر · Appearance** | العربية من اليمين إلى اليسار والإنجليزية بالاتجاه المعاكس. وضع داكن أو فاتح أو حسب النظام في التطبيق. | Arabic (RTL) and English (LTR). Dark, light or system theme in the Android app. |

> الاستهلاك تقديري من عيّنات السرعة المتاحة. لا تُحتسب فترات غياب القراءات ولا تمثّل الأرقام فاتورة المزوّد.
>
> Usage is estimated from available speed samples. Gaps are excluded; these figures are not your ISP’s billing records.

## التثبيت والتوافق · Installation & compatibility

**Android 8.0+ (API 26) · Netis WF2409E · `WF2409E-V4.0.1.4296` · `com.qusay.netiscontroller`**

<div dir="rtl" lang="ar">

1. نزّل [النسخة الموقّعة v2.1.3](https://github.com/qusaykhadour/netis-router-controller/releases/tag/v2.1.3) وافتح ملف التثبيت على هاتفك. إذا لزم إذن التثبيت من هذا المصدر، ألغِه بعد الانتهاء.
2. اتصل بشبكة الراوتر الموثوقة وتحقّق من عنوان البوابة والطراز. أدخل كلمة مرور **الإدارة**، فقد تختلف عن كلمة مرور الواي فاي.
3. بعد الدخول على هاتف مدعوم، اختر «حفظ» وأكّد بالبصمة. في المرة التالية، المس أيقونة البصمة أو الحقل الفارغ لتعبئة كلمة المرور وإخفاء لوحة المفاتيح، ثم اضغط تسجيل الدخول.
4. راجع التغييرات قبل تأكيدها. تغيير اسم الشبكة أو كلمة المرور قد يفصل هاتفك، وقد تختلف الخيارات مع إصدار البرنامج الثابت.

</div>

1. Open the [signed v2.1.3 release](https://github.com/qusaykhadour/netis-router-controller/releases/tag/v2.1.3) and install the APK. If Android requires a source-specific installation permission, revoke it afterwards.
2. Join the router’s trusted local network and check the detected gateway and model. Use the **admin password**, which may differ from the Wi-Fi password.
3. After signing in on a supported phone, choose **Save** and confirm with your biometric. Next time, tap the fingerprint icon or the empty field to fill the password and hide the keyboard, then tap **Sign in**.
4. Review changes before confirming. Changing the network name or password may disconnect your phone. Available settings depend on the firmware.

**SHA-256** · يُضاف بعد اكتمال artifact النسخة الموقّعة من GitHub Actions.

[سجل الإصدار · Changelog](CHANGELOG.md) · [فحص التوقيع والبناء · Build & signature checks](https://github.com/qusaykhadour/netis-router-controller/actions/workflows/build-apk.yml)

## الخصوصية والتقنيات · Privacy & engineering

[سياسة الخصوصية · Privacy policy](https://qusaykhadour.github.io/netis-router-controller/privacy.html)

<p dir="rtl">قد يبدأ اكتشاف الراوتر قبل تسجيل الدخول. اتّصال الراوتر عبر <b>HTTP غير مشفّر</b>، فاستعمل شبكة موثوقة وتحقّق من العنوان. بعد الدخول يمكنك حفظ كلمة المرور محلياً على هاتف مدعوم، بتشفير <b>AES-256-GCM</b> ومفتاح عتادي لكل راوتر في <b>Android Keystore</b> يتطلّب مصادقة بيومترية قوية لكل استخدام. إذا لم تتوفّر الخزنة، قد يعرض <b>Credential Manager</b> حفظ نسخة منفصلة لدى مزوّد قد يزامنها. التعبئة لا تسجّل الدخول، وتسجيل الخروج لا يمحو النسخ المحفوظة.</p>

Discovery can start before sign-in. **Router traffic uses unencrypted HTTP**: use a trusted network and verify the address. After sign-in, supported phones offer optional local saving with a hardware-backed, per-router AES-256-GCM key in Android Keystore and strong biometric authentication per use. If the vault is unavailable, Credential Manager may offer to save a separate copy with a provider that may sync it. Filling the field does not sign you in. Logout does not erase saved passwords.

- **Kotlin + Jetpack Compose** — Pulse Glass, native Arabic and English resources, mirrored navigation.
- **Room + DataStore + WorkManager** — local history, preferences and optional background monitoring.
- **OkHttp + Hilt** — local gateway access, authenticated changes and read-back verification where supported.
- **Cloudflare + GitHub Releases (Direct updates only)** — these HTTPS requests use a separate client and do not include router credentials.

[مرجع الراوتر · Firmware reference](docs/router-api.md) · [سجل الاختبارات السابقة · Historical test report](docs/TEST_REPORT.md) · [الأرشيف · Archive](docs/archive/)

## شهادة الملكية الفكرية وحقوق النشر · Copyright & ownership

**© 2026 قصي خضور (Qusay Khadour) — All Rights Reserved — Proprietary & Copyrighted Software**

<p dir="rtl">قصي خضور هو المطوّر والمالك الوحيد لحقوق الأعمال الأصلية لهذا المشروع. يُسمح بالاستخدام الشخصي غير التجاري للنسخة الرسمية الموقّعة وفق الترخيص. يُحظر النسخ التجاري وإعادة التوزيع والتعديل دون إذن خطي مسبق، ويُمنع انتحال الملكية. التطبيق مستقل عن الشركة المصنّعة للراوتر.</p>

Qusay Khadour is the developer and sole rights holder of the original work. The signed APK is available for personal, non-commercial use under the license. Commercial copying, redistribution and modification require prior written permission. False attribution is prohibited. This independent app is not affiliated with Netis; third-party marks and libraries remain their owners’ property.

**[شهادة وإشعار الملكية · Ownership notice](COPYRIGHT.md) · [الترخيص · License](LICENSE) · [المستودع الرسمي · Official repository](https://github.com/qusaykhadour/netis-router-controller)**
