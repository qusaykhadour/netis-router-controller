# أرشيف جرد WF2409E الحي — 2026-12-30

## 1. الهدف وحدود الدليل

الجرد من جهاز `WF2409E` على Firmware `WF2409E-V4.0.1.4296`. أُنجزت دورة القراءة لكل استعلامات `skk_get.cgi` المعروفة في قائمة هذه الجولة (`wl_link=0`) وجرد HTML لكل الوحدات الـ36 المسجّلة. **المقروء** يعني أن مسار الحقل شوهد في JSON حيّ. **عنصر نموذج** يعني أن واجهة الويب تحتوي عليه، لا أن الراوتر يقبله في طلب حفظ. **عقد كتابة موثّق ساكناً** يعني أن مساراً أو حمولةً وُثّقا في جرد مصدر البرنامج السابق ضمن هذا التسليم، وليس أن الكتابة اختُبرت في هذه الجولة. لا تُستنتج قابلية الكتابة من وجود الحقل في JSON، ولا يُعامل قالب مخفي أو حقل شرطي كميزة مدعومة.

## 2. التحقّق الفعلي

- PowerShell وHTTP مباشر إلى `192.168.1.1` فقط: محاولة دخول عادية واحدة (`HTTP 200`) ثم تحقق ناجح من الهوية في استجابة `routerInfo` المحمية، لا من كود HTTP وحده. استُخدم محتوى الحافظة في عملية محلية واحدة، ومسحنا محتواها الحالي قبل الإرسال؛ لم نحفظ كلمة المرور، الكوكيز، الاستجابات الخام أو قيم الاعتماد. لم نشغّل متصفحاً في هذه الجولة.
- **32** طلب قراءة: **23** أعادت JSON فيه حقول، و**9** أعادت جسماً فارغاً رغم `HTTP 200`. مجموع مسارات الحقول عبر الاستجابات 1293 (455 اسماً مسارياً مميّزاً عبر الوحدات؛ المسارات المشتركة ليست حقولاً متطابقة دلالياً بالضرورة). كل استجابات JSON الـ23 احتاجت معالجة فاصلة زائدة على مستوى البنية قبل التحليل. لا تُحذف فواصل النصوص داخل علامات الاقتباس.
- من 43 صفحة HTML جرى طلبها، رجعت 42 صفحة وبينها الوحدات الـ36 كلها؛ `upnp.html` وحدها أعادت `302`. القائمة المنشورة فيها 29 وحدة معلّمة `display=true` و7 معلّمة `display=false` (`bridge`, `tr069`, `openvpn_client`, `openvpn_server`, `network_mode_4g`, `sms`, `restart`)؛ العلم لا يثبت الظهور الشرطي وقت التشغيل. عناصر UPnP موجودة في قالب `developer` وبياناتها في قراءة `wlan`؛ ليس الرد الفارغ من `app=upnp` دليلاً على غياب الميزة.
- مراجع JS العامة وملف `module_list.js` أفادت في التغطية. ملفات JS التي يحملها التطبيق ديناميكياً لم تُلتقط ضمن جرد الجلسة المصادَق عليها، وتجربة قراءة `js/js_wlan_setup.js` بعد التخلص من الجلسة أعادت `302` بلا اتباعه. تفاصيل الإرسال الخاصة بكل فرع تُرجع إلى جرد المصادر التاريخي أدناه، لا إلى إعادة رصد حيّ لكل حمولة.
- **صفر طلبات كتابة للإعدادات:** لم يُرسل `skk_set.cgi` أو تشغيل تشخيص أو مسح أو إعادة تشغيل أو رفع أو استعادة. لم نفتح بوابات الكتابة ولم نشغّل Gradle أو ADB. لا يوجد دليل على قبول الراوتر لأي كتابة أو نجاح تحقق ما بعد الحفظ.

## 3. دلائل إصلاح المحللات في الجلسة القادمة

| البند | ما شوهد وكيف يستخدم |
|---|---|
| الفاصلة الزائدة | `routerInfo` وغيره لا يُقبل بصرامة قبل إزالة الفاصلة الزائدة خارج السلاسل. احتفظ بمعالج JSON المتسامح واختبره بعينة منقّاة؛ لا تغيّر النصوص داخل الحقول. |
| مدة التشغيل | `routerState.uptime` موجود كسلسلة؛ `routerInfo` لا يحتوي `uptime`. الاستجابة المجمَّعة بدون `app` تحتويه أيضاً، لكنها ليست المصدر المخصص للتطبيق. أظهر عدم التوافر عند الغياب، لا الصفر. |
| إخفاء SSID | القيمة سلسلة في `wlan[].broadSSID`. العينات الحيّة فيها `0` و`1` من دون تغيير الإعداد؛ تفسير الواجهة الموثّق: `1` → **مخفي / Hidden** و`0` → ظاهر. عدم وجود القيمة غير حالة `0`. |
| WPS | `wlan[].wscEnabled` سلسلة؛ شوهد `1` في أول سجل و`0` في باقي سجلات المصفوفة. اعرض `0` → **معطّل / Disabled** و`1` → مفعّل للسجل الصحيح، وليس لسجل ضيف بدلاً من الرئيسي. لا تقرأ PIN للعرض الوصفي أو تحفظه. |
| Guest / Multiple SSID | المصدر `app=wlan` وفيه `wl2g_idx=0` وخمسة سجلات `wlan[]` بهيكل `id`, `ssid`, `wlanEnabled`, `broadSSID`, `encrypt`. وفق عقد الويب الموثّق في الجرد السابق محرّر الضيف المقصود يستخدم `wl2g_idx + 2`، أي الفتحة 2 بهذه القراءة؛ لا تعامل كل السجلات كمحررات ضيف. `broadSSID` وحقلا MAC في قالب الضيف `hidden`، لا مفاتيح مستخدم. لا نعرض اسم الشبكة أو المفتاح من الجرد. |
| قياسات غير مدعومة | `routerInfo` لا يعرض بيانات ألياف أو حالة خط DSL. `wan[].ipv6DsliteMode` إعداد IPv6/DS-Lite، وليس دليلاً على خط DSL. أخفِ صفّي الألياف وDSL عند عدم التوافر؛ لا تستبدل الغياب بقيمة مختلقة. |
| القيم المفقودة | جسـم CGI فارغ غير كائن حالة صالح، و`[]` لا يثبت بنية الصفوف الغائبة. لا تستخدم Mock أو Fallback لإنتاج حالة راوتر؛ ميّز غير المتاح عن `0` أو `false` أو سجل قديم. |

## 4. حقول الكتابة: مصدر كل حكم

الأسماء في ملحق HTML أدناه أسماء `name` أو `id` لعناصر القالب. بعض الأسماء تظهر أكثر من مرة في الفروع، ولا تكشف الجداول أو المكونات المنشأة بالـJS كاملةً. فرّق بين اسم العنصر واسم معامل CGI. المجموعات التالية تستند إلى جرد JavaScript التاريخي ضمن هذا الملف؛ راجع عقود ذلك الجرد قبل إضافة أي إرسال:

| القسم | التغطية المعروفة من مصدر الويب؛ لم تُختبر الكتابة |
|---|---|
| Wi‑Fi الرئيسي | `app=base` و`wl_base_set=save`: `wl_idx`, `wlanEnabled`, `ssid`, `broadSSID`, `encrypt`, `wpaPsk` عند التأمين، `wlanBand`, `channelWidth`, `channel`، و`wscConfigured` كمعامل بروتوكول. وجود قالب 5GHz لا يثبت دعم الجهاز. |
| الضيف وWPS وRF ومتقدم | `app=multiple_ssid`: `wl_idx`, `wlanMacAddr`, `ssid`, `wlanEnabled`, `encrypt`, المفتاح عند التأمين، `broadSSID` مخفي، و`access`/`multiple_sele` بروتوكول؛ `wscEnabled` مسار WPS منفصل، وPBC وPIN إجراءات لا حقول حفظ عادية. مسار `advance` لـ`rfPower`, `fragThreshold`, `rtsThreshold`, `regDomain`, `preambleType`, `aggregation`, `blockRelay`, `shortGI`, `wmm`, `protection`. مسار `upnp` مستقل لـ`upnpEnabled`. |
| WAN / LAN / الحجوزات | نماذج WAN مشروطة بنوع الوصلة وIPv4/IPv6، وفيها الاعتماد والعناوين وDNS وMTU وMAC Clone وسرعة المنفذ بمسار منفصل حيث يثبته المصدر. لا تعتبر TTL أو DS-Lite أو 6RD قابلة للحفظ من HTML وحده. LAN: `lanIpAddr`, `lanSubMask`, `dhcpEnabled`, `dhcpClientStart`, `dhcpClientEnd`, `dhcpLeaseTime`, `lanAutoDns`، وDNS حسب الوضع، وإعداد IPv6 منفصل. الحجوزات: الاسم وIP وMAC مع عمليات السجل؛ لا تنفّذ تغيير LAN أو إعادة ضبط دون تحقق وتأكيد منفصلين. |
| IPTV / التشغيل / Mesh | نموذج IPTV يبين الوضع والمنفذ وحقول VID/priority وProxy/Snooping؛ أوضاع Router/AP/WISP/Range Extender لها فروع مختلفة. حقول Mesh وBridge مشروطة؛ مجرد قالب أو رد مجمّع لا يثبت إمكانية تشغيلها على هذه الوحدة. |
| التطبيقات | Port Mapping وDMZ (البروتوكول، مجالات المنافذ، عنوان الوجهة)، DDNS (التفعيل، المزود، الحساب، النطاق)، Remote ACL (LAN/WAN والمنفذ للخدمات المثبتة)، IGMP وVPN passthrough. إجمالي QoS `qosEnabled`, `qosSpeed_up/down` بوحدة Mbps؛ حدود الأجهزة منفصلة في `qosList`، وواجهة العملاء تستخدم KB/s. Access Control يفصل MAC/IPv4/IPv6/DNS وقواعدها عن تبديل حالة الفلتر ووضعه. القوالب المخفية لـTR-069 وOpenVPN و4G/SMS ليست دليلاً كافياً لتفعيلها. |
| النظام | نموذج كلمة الإدارة، Watchdog (التفعيل والهدف والدورة والتأخير والعدد)، الجدولة بإعادة تشغيل، والوقت (`ntpEnabled`, `ntpTimeZone` أو التاريخ والوقت اليدويان؛ تحرير خادم NTP غير مثبت من رد القراءة). التشخيص وإعادة التشغيل وسجل النظام والتحديث والنسخ/الاستعادة وإعادة الضبط إجراءات منفصلة؛ مظهر زر أو عنصر ملف لا يجيز تشغيله. |

## 5. أول خطوة عند الاستئناف

ابدأ من هذا الجرد والملاحق، ثم راجع محوّلات قراءة Wi‑Fi ومعلومات الراوتر والملخصات؛ أضف اختبارات على عينات منقّاة للغياب والصفر وحالة الضيف والفاصلة الزائدة. خلّي بوابات الكتابة مغلقة إلى أن تُثبَت حمولة كل إجراء وتُؤذن تجربته منفصلاً. **توقّفنا قبل تعديل كود التطبيق.** ما يلي بعد الفاصل سجل تسليم سابق تُقرأ منه عقود المصدر، لا تعليمات بتنفيذ عمليات جهاز الآن.

## ملحق أ — الاستجابات وحقول القراءة المرصودة

المسار مسبوق ضمنياً باسم `app` في عنوان كل مجموعة. `[]` عنصر من المصفوفة؛ الأنواع أدناه هي ما شوهد في الرد الحالي فقط. لا قيم للحقول الحسّاسة.

| app | HTTP | النتيجة | عدد المسارات | فاصلة زائدة |
|---|---:|---|---:|---|
| `routerInfo` | 200 | JSON بحقول | 91 | نعم |
| `routerState` | 200 | JSON بحقول | 39 | نعم |
| `base` | 200 | JSON بحقول | 25 | نعم |
| `wlan` | 200 | JSON بحقول | 124 | نعم |
| `wan_lan` | 200 | JSON بحقول | 104 | نعم |
| `dhcpInfo` | 200 | JSON بحقول | 16 | نعم |
| `filter` | 200 | JSON بحقول | 25 | نعم |
| `qos` | 200 | JSON بحقول | 22 | نعم |
| `time` | 200 | JSON بحقول | 19 | نعم |
| `iptv` | 200 | JSON بحقول | 23 | نعم |
| `mode` | 200 | JSON بحقول | 200 | نعم |
| `portMapping` | 200 | JSON بحقول | 35 | نعم |
| `ddns` | 200 | JSON بحقول | 15 | نعم |
| `remoteACL` | 200 | JSON بحقول | 15 | نعم |
| `igmp` | 200 | JSON بحقول | 11 | نعم |
| `vpn` | 200 | JSON بحقول | 13 | نعم |
| `tr069` | 200 | JSON بحقول | 26 | نعم |
| `pingWatchdog` | 200 | JSON بحقول | 14 | نعم |
| `rebootSchedule` | 200 | JSON بحقول | 11 | نعم |
| `sys_log` | 200 | JSON بحقول | 5 | نعم |
| `upgrade` | 200 | JSON بحقول | 13 | نعم |
| `diagnostic` | 200 | JSON بحقول | 1 | نعم |
| `wan` | 200 | جسم فارغ | 0 | لا |
| `lan` | 200 | جسم فارغ | 0 | لا |
| `address_reservation` | 200 | جسم فارغ | 0 | لا |
| `upnp` | 200 | جسم فارغ | 0 | لا |
| `remote_access` | 200 | جسم فارغ | 0 | لا |
| `schedule` | 200 | جسم فارغ | 0 | لا |
| `easymesh` | 200 | جسم فارغ | 0 | لا |
| `ovpn` | 200 | جسم فارغ | 0 | لا |
| `modem` | 200 | جسم فارغ | 0 | لا |
| `(no app)` | 200 | JSON بحقول | 446 | نعم |

<details>
<summary>كل المسارات المرصودة وأنواعها، مرتبة بحسب الاستجابة</summary>

```text
[routerInfo]
appFlags: string
ax_support: string
conn_speed: string
connected: string
connectedv6: string
cpu: string
deviceName: string
dhcpClientEnd: string
dhcpClientStart: string
dhcpEnabled: string
flash: string
mem: string
model: string
opMode: string
passwd: string
st_dns1: string
st_dns2: string
st_ipv6LanIpAddr: string
st_ipv6LanLinkLocalAddr: string
st_ipv6WanList: array
st_lanDefGw: string
st_lanIpAddr: string
st_lanSubMask: string
st_wanDefGw: string
st_wanDefGw2: string
st_wanIpAddr: string
st_wanIpAddr2: string
st_wanMacAddr: string
st_wanSubMask: string
st_wanSubMask2: string
tr069: string
vender: string
version: string
w24g_showchannellist: string
w5g_showchannellist: string
wan: array
wan[]: object
wan[].acName: string
wan[].connType: string
wan[].ctype: string
wan[].defGw: string
wan[].dhcp: string
wan[].hostName: string
wan[].id: string
wan[].idleTime: string
wan[].ifidx: string
wan[].ifIndex: string
wan[].ifname: string
wan[].igmp: string
wan[].ipAddr: string
wan[].ipoeMtu: string
wan[].ipv6AcName: string
wan[].ipv6AftrAddr: string
wan[].ipv6ConnType: string
wan[].ipv6Dhcp: string
wan[].ipv6DsliteMode: string
wan[].ipv6IdleTime: string
wan[].ipv6MtuSize: string
wan[].ipv6Password: string
wan[].ipv6RapidCommitEnable: string
wan[].ipv6rdBrAddr: string
wan[].ipv6rdMaskLen: string
wan[].ipv6rdOption: string
wan[].ipv6rdPrefix: string
wan[].ipv6ServName: string
wan[].ipv6Type: string
wan[].ipv6Username: string
wan[].ipv6WanDefGw: string
wan[].ipv6WanIpAddr: string
wan[].l2tpMtu: string
wan[].mac: string
wan[].map: string
wan[].mppe: string
wan[].napt: string
wan[].pppMtu: string
wan[].pppPassword: string
wan[].pppUsername: string
wan[].pptpMtu: string
wan[].qos: string
wan[].route: string
wan[].servDomain: string
wan[].servName: string
wan[].subMask: string
wan[].type: string
wan[].ver: string
wan[].vlan: string
wan[].vlanId: string
wan[].vlanPri: string
wire_rate: string
wireless_rate: string
wl2g_idx: string

[routerState]
appFlags: string
arpList: array
arpList[]: object
arpList[].arp_host_name: string
arpList[].arp_ip: string
arpList[].arp_mac: string
arpList[].id: string
arpList[].is_qos_idx: string
arpList[].qos_down_limit: string
arpList[].qos_up_limit: string
ax_support: string
conn_speed: string
connected: string
macFilterList: array
macFilterNum: string
model: string
opMode: string
passwd: string
qosEnabled: string
qosRuleNum: string
st_dns1: string
st_dns2: string
st_wanDefGw: string
st_wanDefGw2: string
st_wanIpAddr: string
st_wanIpAddr2: string
st_wanMacAddr: string
st_wanSubMask: string
st_wanSubMask2: string
tr069: string
uptime: string
vender: string
version: string
wl2g_idx: string
wlan: array
wlan[]: object
wlan[].id: string
wlan[].wlanEnabled: string
wlan[].wlanMode: string

[base]
appFlags: string
ax_support: string
conn_speed: string
connected: string
model: string
opMode: string
passwd: string
st_dns1: string
st_dns2: string
st_wanDefGw: string
st_wanDefGw2: string
st_wanIpAddr: string
st_wanIpAddr2: string
st_wanMacAddr: string
st_wanSubMask: string
st_wanSubMask2: string
tr069: string
vender: string
version: string
wl2g_idx: string
wlan: array
wlan[]: object
wlan[].id: string
wlan[].wlanEnabled: string
wlan[].wlanMode: string

[wlan]
appFlags: string
ax_support: string
model: string
opMode: string
passwd: string
tr069: string
upnpEnabled: string
vender: string
version: string
wl2g_idx: string
wlan: array
wlan[]: object
wlan[].access: string
wlan[].ackTimeout: string
wlan[].acl: array
wlan[].aclEnabled: string
wlan[].aclMode: string
wlan[].aclNum: string
wlan[].aggregation: string
wlan[].authType: string
wlan[].basicRates: string
wlan[].beaconInterval: string
wlan[].blockRelay: string
wlan[].broadSSID: string
wlan[].channel: string
wlan[].channelBand: string
wlan[].channelWidth: string
wlan[].CoexistEnabled: string
wlan[].CountryStr: string
wlan[].defaultSSID: string
wlan[].dtimPeriod: string
wlan[].enable1X: string
wlan[].encrypt: string
wlan[].fixedTxRate: string
wlan[].fragThreshold: string
wlan[].iapp: string
wlan[].id: string
wlan[].inactivityTime: string
wlan[].LDPCEnabled: string
wlan[].lockDown: string
wlan[].lowestMlcstRate: string
wlan[].macAuthEnabled: string
wlan[].macclone: string
wlan[].macPhyMode: string
wlan[].mc2u_disable: string
wlan[].meshAcl: array
wlan[].meshAclEnabled: string
wlan[].meshAclNum: string
wlan[].meshEnabled: string
wlan[].meshEncrypt: string
wlan[].meshID: string
wlan[].meshWpaAuth: string
wlan[].meshWpaPSK: string
wlan[].meshWpaPSKFormat: string
wlan[].networkType: string
wlan[].phyBand: string
wlan[].preambleType: string
wlan[].protection: string
wlan[].rateAdaptiveEnabled: string
wlan[].regDomain: string
wlan[].retryLimit: string
wlan[].rfPower: string
wlan[].rtsThreshold: string
wlan[].rx_restrict: string
wlan[].scheduleRuleArray: array
wlan[].scheduleRuleEnabled: string
wlan[].scheduleRuleNum: string
wlan[].sha256: string
wlan[].shortGI: string
wlan[].ssid: string
wlan[].STBCEnabled: string
wlan[].supportedRates: string
wlan[].tdls_cs_prohibited: string
wlan[].tdls_prohibited: string
wlan[].tx_restrict: string
wlan[].TxBeamforming: string
wlan[].TxbfMu: string
wlan[].uapsd: string
wlan[].wds: array
wlan[].wdsEnabled: string
wlan[].wdsEncrypt: string
wlan[].wdsNum: string
wlan[].wdsPsk: string
wlan[].wdsWepKey: string
wlan[].wdsWepKeyFormat: string
wlan[].wepKey: string
wlan[].wepKeyFormat: string
wlan[].wepKeySize: string
wlan[].wlanBand: string
wlan[].wlanEnabled: string
wlan[].wlanMacAddr: string
wlan[].wlanMode: string
wlan[].wmm: string
wlan[].wpa11w: string
wlan[].wpa2Cipher: string
wlan[].wpaAuth: string
wlan[].wpaGroupRekeyTime: string
wlan[].wpaPsk: string
wlan[].wpaPskFormat: string
wlan[].wpaPskType: string
wlan[].wscAuth: string
wlan[].wscConfigByExtReg: string
wlan[].wscConfigured: string
wlan[].wscEnabled: string
wlan[].wscEnc: string
wlan[].wscManualEnabled: string
wlan[].wscMethod: string
wlan[].wscPin: string
wlan[].wscRegistrarEnabled: string
wlan[].wscUpnpEnabled: string
wlanInfo: array
wlanInfo[]: object
wlanInfo[].apLinkList: array
wlanInfo[].apLinkList[]: object
wlanInfo[].apLinkList[].host: string
wlanInfo[].apLinkList[].id: string
wlanInfo[].apLinkList[].mac: string
wlanInfo[].apLinkList[].rssi: string
wlanInfo[].apLinkList[].rx_packets: string
wlanInfo[].apLinkList[].ssid: string
wlanInfo[].apLinkList[].tx_packets: string
wlanInfo[].st_channel: string
wlanInfo[].st_wlconn: string
wlanNum: string

[wan_lan]
appFlags: string
ax_support: string
conn_speed: string
connected: string
connectedv6: string
deviceName: string
dhcpClientEnd: string
dhcpClientStart: string
dhcpEnabled: string
dhcpLeaseTime: string
dns1: string
dns2: string
domainName: string
ipv6Dns1: string
ipv6Dns2: string
ipv6DnsAuto: string
ipv6LanDhcp: string
ipv6LanDhcpMax: string
ipv6LanDhcpMin: string
ipv6LanIpAddr: string
ipv6PdEnable: string
lanAutoDns: string
lanDefGw: string
lanDns1: string
lanDns2: string
lanIpAddr: string
lanSubMask: string
macClone: string
model: string
nic0Addr: string
nic1Addr: string
opMode: string
passwd: string
st_dns1: string
st_dns2: string
st_ipv6LanIpAddr: string
st_ipv6LanLinkLocalAddr: string
st_ipv6WanList: array
st_wanDefGw: string
st_wanDefGw2: string
st_wanIpAddr: string
st_wanIpAddr2: string
st_wanMacAddr: string
st_wanSubMask: string
st_wanSubMask2: string
stpEnabled: string
tr069: string
vender: string
version: string
wan: array
wan[]: object
wan[].acName: string
wan[].connType: string
wan[].ctype: string
wan[].defGw: string
wan[].dhcp: string
wan[].hostName: string
wan[].id: string
wan[].idleTime: string
wan[].ifidx: string
wan[].ifIndex: string
wan[].ifname: string
wan[].igmp: string
wan[].ipAddr: string
wan[].ipoeMtu: string
wan[].ipv6AcName: string
wan[].ipv6AftrAddr: string
wan[].ipv6ConnType: string
wan[].ipv6Dhcp: string
wan[].ipv6DsliteMode: string
wan[].ipv6IdleTime: string
wan[].ipv6MtuSize: string
wan[].ipv6Password: string
wan[].ipv6RapidCommitEnable: string
wan[].ipv6rdBrAddr: string
wan[].ipv6rdMaskLen: string
wan[].ipv6rdOption: string
wan[].ipv6rdPrefix: string
wan[].ipv6ServName: string
wan[].ipv6Type: string
wan[].ipv6Username: string
wan[].ipv6WanDefGw: string
wan[].ipv6WanIpAddr: string
wan[].l2tpMtu: string
wan[].mac: string
wan[].map: string
wan[].mppe: string
wan[].napt: string
wan[].pppMtu: string
wan[].pppPassword: string
wan[].pppUsername: string
wan[].pptpMtu: string
wan[].qos: string
wan[].route: string
wan[].servDomain: string
wan[].servName: string
wan[].subMask: string
wan[].type: string
wan[].ver: string
wan[].vlan: string
wan[].vlanId: string
wan[].vlanPri: string
wanNum: string
wl2g_idx: string

[dhcpInfo]
appFlags: string
ax_support: string
dhcpClientEnd: string
dhcpClientStart: string
dhcpRsvdIpEnabled: string
dhcpRsvdIpList: array
dhcpRsvdIpNum: string
lanIpAddr: string
lanSubMask: string
model: string
opMode: string
passwd: string
tr069: string
vender: string
version: string
wl2g_idx: string

[filter]
appFlags: string
ax_support: string
ipFilterEnabled: string
ipFilterList: array
ipFilterMode: string
ipFilterNum: string
ipv6FilterEnabled: string
ipv6FilterList: array
ipv6FilterMode: string
ipv6FilterNum: string
macFilterEnabled: string
macFilterList: array
macFilterMode: string
macFilterNum: string
model: string
opMode: string
passwd: string
tr069: string
urlFilterEnabled: string
urlFilterList: array
urlFilterMode: string
urlFilterNum: string
vender: string
version: string
wl2g_idx: string

[qos]
appFlags: string
ax_support: string
model: string
opMode: string
passwd: string
qosEnabled: string
qosList: array
qosList[]: object
qosList[].ceil_down: string
qosList[].ceil_up: string
qosList[].comment: string
qosList[].id: string
qosList[].macAddr: string
qosList[].rate_down: string
qosList[].rate_up: string
qosRuleNum: string
qosSpeed_down: string
qosSpeed_up: string
tr069: string
vender: string
version: string
wl2g_idx: string

[time]
appFlags: string
ax_support: string
model: string
ntpEnabled: string
ntpServIp: string
ntpTimeZone: string
opMode: string
passwd: string
sys_date: string
sys_date2: string
sys_date3: string
sys_time: string
sys_time2: string
sys_time3: string
time_now: string
tr069: string
vender: string
version: string
wl2g_idx: string

[iptv]
appFlags: string
ax_support: string
iptvLan1Mode: string
iptvLan2Mode: string
iptvLan3Mode: string
iptvLan4Mode: string
iptvLanNumber: string
iptvMode: string
iptvPort: string
iptvTagEnabled: string
model: string
opMode: string
passwd: string
tr069: string
vender: string
version: string
vlanIptvPri: string
vlanIptvVid: string
vlanNetPri: string
vlanNetVid: string
vlanVoipPri: string
vlanVoipVid: string
wl2g_idx: string

[mode]
appFlags: string
ax_support: string
deviceName: string
dhcpClientEnd: string
dhcpClientStart: string
dhcpEnabled: string
dhcpLeaseTime: string
dns1: string
dns2: string
domainName: string
ipv6Dns1: string
ipv6Dns2: string
ipv6DnsAuto: string
ipv6LanDhcp: string
ipv6LanDhcpMax: string
ipv6LanDhcpMin: string
ipv6LanIpAddr: string
ipv6PdEnable: string
lanAutoDns: string
lanDefGw: string
lanDns1: string
lanDns2: string
lanIpAddr: string
lanSubMask: string
model: string
opMode: string
passwd: string
stpEnabled: string
tr069: string
vender: string
version: string
wan: array
wan[]: object
wan[].acName: string
wan[].connType: string
wan[].ctype: string
wan[].defGw: string
wan[].dhcp: string
wan[].hostName: string
wan[].id: string
wan[].idleTime: string
wan[].ifidx: string
wan[].ifIndex: string
wan[].ifname: string
wan[].igmp: string
wan[].ipAddr: string
wan[].ipoeMtu: string
wan[].ipv6AcName: string
wan[].ipv6AftrAddr: string
wan[].ipv6ConnType: string
wan[].ipv6Dhcp: string
wan[].ipv6DsliteMode: string
wan[].ipv6IdleTime: string
wan[].ipv6MtuSize: string
wan[].ipv6Password: string
wan[].ipv6RapidCommitEnable: string
wan[].ipv6rdBrAddr: string
wan[].ipv6rdMaskLen: string
wan[].ipv6rdOption: string
wan[].ipv6rdPrefix: string
wan[].ipv6ServName: string
wan[].ipv6Type: string
wan[].ipv6Username: string
wan[].ipv6WanDefGw: string
wan[].ipv6WanIpAddr: string
wan[].l2tpMtu: string
wan[].mac: string
wan[].map: string
wan[].mppe: string
wan[].napt: string
wan[].pppMtu: string
wan[].pppPassword: string
wan[].pppUsername: string
wan[].pptpMtu: string
wan[].qos: string
wan[].route: string
wan[].servDomain: string
wan[].servName: string
wan[].subMask: string
wan[].type: string
wan[].ver: string
wan[].vlan: string
wan[].vlanId: string
wan[].vlanPri: string
wanNum: string
wl2g_idx: string
wlan: array
wlan[]: object
wlan[].access: string
wlan[].ackTimeout: string
wlan[].acl: array
wlan[].aclEnabled: string
wlan[].aclMode: string
wlan[].aclNum: string
wlan[].aggregation: string
wlan[].authType: string
wlan[].basicRates: string
wlan[].beaconInterval: string
wlan[].blockRelay: string
wlan[].broadSSID: string
wlan[].channel: string
wlan[].channelBand: string
wlan[].channelWidth: string
wlan[].CoexistEnabled: string
wlan[].CountryStr: string
wlan[].defaultSSID: string
wlan[].dtimPeriod: string
wlan[].enable1X: string
wlan[].encrypt: string
wlan[].fixedTxRate: string
wlan[].fragThreshold: string
wlan[].iapp: string
wlan[].id: string
wlan[].inactivityTime: string
wlan[].LDPCEnabled: string
wlan[].lockDown: string
wlan[].lowestMlcstRate: string
wlan[].macAuthEnabled: string
wlan[].macclone: string
wlan[].macPhyMode: string
wlan[].mc2u_disable: string
wlan[].meshAcl: array
wlan[].meshAclEnabled: string
wlan[].meshAclNum: string
wlan[].meshEnabled: string
wlan[].meshEncrypt: string
wlan[].meshID: string
wlan[].meshWpaAuth: string
wlan[].meshWpaPSK: string
wlan[].meshWpaPSKFormat: string
wlan[].networkType: string
wlan[].phyBand: string
wlan[].preambleType: string
wlan[].protection: string
wlan[].rateAdaptiveEnabled: string
wlan[].regDomain: string
wlan[].retryLimit: string
wlan[].rfPower: string
wlan[].rtsThreshold: string
wlan[].rx_restrict: string
wlan[].scheduleRuleArray: array
wlan[].scheduleRuleEnabled: string
wlan[].scheduleRuleNum: string
wlan[].sha256: string
wlan[].shortGI: string
wlan[].ssid: string
wlan[].STBCEnabled: string
wlan[].supportedRates: string
wlan[].tdls_cs_prohibited: string
wlan[].tdls_prohibited: string
wlan[].tx_restrict: string
wlan[].TxBeamforming: string
wlan[].TxbfMu: string
wlan[].uapsd: string
wlan[].wds: array
wlan[].wdsEnabled: string
wlan[].wdsEncrypt: string
wlan[].wdsNum: string
wlan[].wdsPsk: string
wlan[].wdsWepKey: string
wlan[].wdsWepKeyFormat: string
wlan[].wepKey: string
wlan[].wepKeyFormat: string
wlan[].wepKeySize: string
wlan[].wlanBand: string
wlan[].wlanEnabled: string
wlan[].wlanMacAddr: string
wlan[].wlanMode: string
wlan[].wmm: string
wlan[].wpa11w: string
wlan[].wpa2Cipher: string
wlan[].wpaAuth: string
wlan[].wpaGroupRekeyTime: string
wlan[].wpaPsk: string
wlan[].wpaPskFormat: string
wlan[].wpaPskType: string
wlan[].wscAuth: string
wlan[].wscConfigByExtReg: string
wlan[].wscConfigured: string
wlan[].wscEnabled: string
wlan[].wscEnc: string
wlan[].wscManualEnabled: string
wlan[].wscMethod: string
wlan[].wscPin: string
wlan[].wscRegistrarEnabled: string
wlan[].wscUpnpEnabled: string
wlanInfo: array
wlanInfo[]: object
wlanInfo[].apLinkList: array
wlanInfo[].apLinkList[]: object
wlanInfo[].apLinkList[].host: string
wlanInfo[].apLinkList[].id: string
wlanInfo[].apLinkList[].mac: string
wlanInfo[].apLinkList[].rssi: string
wlanInfo[].apLinkList[].rx_packets: string
wlanInfo[].apLinkList[].ssid: string
wlanInfo[].apLinkList[].tx_packets: string
wlanInfo[].st_channel: string
wlanInfo[].st_wlconn: string
wlanNum: string

[portMapping]
appFlags: string
ax_support: string
deviceName: string
dhcpClientEnd: string
dhcpClientStart: string
dhcpEnabled: string
dhcpLeaseTime: string
dmzEnabled: string
dmzHost: string
domainName: string
ipv6Dns1: string
ipv6Dns2: string
ipv6DnsAuto: string
ipv6LanDhcp: string
ipv6LanDhcpMax: string
ipv6LanDhcpMin: string
ipv6LanIpAddr: string
ipv6PdEnable: string
lanAutoDns: string
lanDefGw: string
lanDns1: string
lanDns2: string
lanIpAddr: string
lanSubMask: string
model: string
opMode: string
passwd: string
portFwEnabled: string
portFwList: array
portFwNum: string
stpEnabled: string
tr069: string
vender: string
version: string
wl2g_idx: string

[ddns]
appFlags: string
ax_support: string
ddnsDomainName: string
ddnsEnabled: string
ddnsInfo: string
ddnsPassword: string
ddnsType: string
ddnsUsername: string
model: string
opMode: string
passwd: string
tr069: string
vender: string
version: string
wl2g_idx: string

[remoteACL]
appFlags: string
ax_support: string
model: string
opMode: string
passwd: string
remoteFTP: string
remoteHTTP: string
remoteHTTPS: string
remotePING: string
remoteSSH: string
remoteTR069: string
tr069: string
vender: string
version: string
wl2g_idx: string

[igmp]
appFlags: string
ax_support: string
igmpProxyEnabled: string
igmpSnoopEnabled: string
model: string
opMode: string
passwd: string
tr069: string
vender: string
version: string
wl2g_idx: string

[vpn]
appFlags: string
ax_support: string
model: string
opMode: string
passwd: string
tr069: string
vender: string
version: string
vpnPassthruIPsecEnabled: string
vpnPassthruL2TPEnabled: string
vpnPassthruPPTPEnabled: string
vpnPassthruSIPEnabled: string
wl2g_idx: string

[tr069]
appFlags: string
ax_support: string
cwmpAcsPassword: string
cwmpAcsUrl: string
cwmpAcsUsername: string
cwmpConnReqPassword: string
cwmpConnReqPath: string
cwmpConnReqPort: string
cwmpConnReqUsername: string
cwmpEnabled: string
cwmpInformEnabled: string
cwmpInformInterval: string
cwmpInformTime: string
cwmpStunEnabled: string
cwmpStunKeepAlive: string
cwmpStunPassword: string
cwmpStunServAddr: string
cwmpStunServPort: string
cwmpStunUsername: string
model: string
opMode: string
passwd: string
tr069: string
vender: string
version: string
wl2g_idx: string

[pingWatchdog]
appFlags: string
ax_support: string
model: string
opMode: string
passwd: string
pingWdogDelay: string
pingWdogEnable: string
pingWdogInterval: string
pingWdogIp: string
pingWdogLost: string
tr069: string
vender: string
version: string
wl2g_idx: string

[rebootSchedule]
appFlags: string
ax_support: string
model: string
opMode: string
passwd: string
scheduleList: array
scheduleRuleNum: string
tr069: string
vender: string
version: string
wl2g_idx: string

[sys_log]
sys_log_list: array
sys_log_list[]: object
sys_log_list[].id: string
sys_log_list[].msg: string
sys_log_list[].time: string

[upgrade]
appFlags: string
autoUpdate: string
autoUrgentUpdate: string
ax_support: string
curr_ver: string
model: string
new_ver: string
opMode: string
passwd: string
tr069: string
vender: string
version: string
wl2g_idx: string

[diagnostic]
result: string

[(no app)]
appFlags: string
arpList: array
arpList[]: object
arpList[].arp_host_name: string
arpList[].arp_ip: string
arpList[].arp_mac: string
arpList[].id: string
arpList[].is_qos_idx: string
arpList[].qos_down_limit: string
arpList[].qos_up_limit: string
autoUpdate: string
autoUrgentUpdate: string
conn_speed: string
connected: string
connectedv6: string
cpu: string
curr_ver: string
cust_deftime: string
cwmp_ACS_DownloadURL: string
cwmp_ACS_KickURL: string
cwmp_CERT_Password: string
cwmp_Flag: string
cwmp_Flag2: string
cwmp_LAN_EthIFDisable: string
cwmp_LAN_IPIFEnable: string
cwmp_ParameterKey: string
cwmp_ProvisioningCode: string
cwmp_UDPConnReqAddr: string
cwmp_UpgradesManaged: string
cwmp_WAN_EthIFDisable: string
cwmpAcsPassword: string
cwmpAcsUrl: string
cwmpAcsUsername: string
cwmpConnReqPassword: string
cwmpConnReqPath: string
cwmpConnReqPort: string
cwmpConnReqUsername: string
cwmpDebugLevel: string
cwmpDebugModule: string
cwmpEnabled: string
cwmpInformEnabled: string
cwmpInformEventCode: string
cwmpInformInterval: string
cwmpInformTime: string
cwmpStunEnabled: string
cwmpStunKeepAlive: string
cwmpStunPassword: string
cwmpStunServAddr: string
cwmpStunServPort: string
cwmpStunUsername: string
date: string
date2: string
date3: string
ddnsDomainName: string
ddnsEnabled: string
ddnsInfo: string
ddnsPassword: string
ddnsType: string
ddnsUsername: string
deviceName: string
dhcpClientEnd: string
dhcpClientStart: string
dhcpEnabled: string
dhcpLeaseTime: string
dhcpList: array
dhcpList[]: object
dhcpList[].host: string
dhcpList[].id: string
dhcpList[].ip: string
dhcpList[].mac: string
dhcpList[].type: string
dhcpRsvdIpEnabled: string
dhcpRsvdIpList: array
dhcpRsvdIpNum: string
dmzEnabled: string
dmzHost: string
dns1: string
dns2: string
dnsMode: string
domainName: string
dosEnabled: string
firstSetup: string
flash: string
igmpProxyEnabled: string
igmpSnoopEnabled: string
intervalRebootEnalbe: string
intervalRebootTime: string
IPblockTime: string
ipFilterEnabled: string
ipFilterList: array
ipFilterMode: string
ipFilterNum: string
ipfloodFINcount: string
ipfloodICMPcount: string
ipfloodSYNcount: string
ipfloodUDPcount: string
iptvLan1Mode: string
iptvLan2Mode: string
iptvLan3Mode: string
iptvLan4Mode: string
iptvMode: string
iptvPort: string
iptvTagEnabled: string
ipv6Dns1: string
ipv6Dns2: string
ipv6DnsAuto: string
ipv6FilterEnabled: string
ipv6FilterList: array
ipv6FilterMode: string
ipv6FilterNum: string
ipv6LanDhcp: string
ipv6LanDhcpMax: string
ipv6LanDhcpMin: string
ipv6LanIpAddr: string
ipv6Passthrough: string
ipv6PdEnable: string
ipv6StaticRouteList: array
ipv6StaticRouteNum: string
lan1PortMode: string
lan2PortMode: string
lan3PortMode: string
lanAutoDns: string
lanDefGw: string
lanDns1: string
lanDns2: string
language: string
lanIpAddr: string
lanSubMask: string
login_date: string
login_hour: string
login_min: string
login_month: string
login_sec: string
login_status: string
login_year: string
macClone: string
macFilterEnabled: string
macFilterList: array
macFilterMode: string
macFilterNum: string
mem: string
mibVer: string
mldProxyEnabled: string
mldSnoopEnabled: string
model: string
modelName: string
ndp_list: array
ndp_list[]: object
ndp_list[].id: string
ndp_list[].ndp_ip6: string
ndp_list[].ndp_mac: string
new_ver: string
nic0Addr: string
nic1Addr: string
ntpEnabled: string
ntpServIp: string
ntpTimeZone: string
opMode: string
password: string
pingWdogDelay: string
pingWdogEnable: string
pingWdogInterval: string
pingWdogIp: string
pingWdogLost: string
portFwEnabled: string
portFwList: array
portFwNum: string
qosEnabled: string
qosList: array
qosList[]: object
qosList[].ceil_down: string
qosList[].ceil_up: string
qosList[].comment: string
qosList[].id: string
qosList[].macAddr: string
qosList[].rate_down: string
qosList[].rate_up: string
qosRuleNum: string
qosSpeed_down: string
qosSpeed_up: string
remoteFTP: string
remoteHTTP: string
remoteHTTPS: string
remotePING: string
remoteSSH: string
remoteTR069: string
rid: string
routeTable: array
routeTable[]: object
routeTable[].dstip: string
routeTable[].gw: string
routeTable[].mask: string
rtoken: string
scheduleList: array
scheduleRuleNum: string
scrlogEnabled: string
serialNo: string
st_dns1: string
st_dns2: string
st_ipv6LanIpAddr: string
st_ipv6LanLinkLocalAddr: string
st_ipv6WanList: array
st_lanDefGw: string
st_lanIpAddr: string
st_lanSubMask: string
st_wanDefGw: string
st_wanDefGw2: string
st_wanIpAddr: string
st_wanIpAddr2: string
st_wanMacAddr: string
st_wanSubMask: string
st_wanSubMask2: string
staticRouteList: array
staticRouteNum: string
statsList: array
statsList[]: object
statsList[].rx_bytes: string
statsList[].rx_packets: string
statsList[].tx_bytes: string
statsList[].tx_packets: string
statsList[].type: string
stpEnabled: string
sys_date: string
sys_date2: string
sys_date3: string
sys_time: string
sys_time2: string
sys_time3: string
sysfloodFINcount: string
sysfloodICMPcount: string
sysfloodSYNcount: string
sysfloodUDPcount: string
time: string
time_now: string
time2: string
time3: string
tr069: string
tr143Enable: string
tr143Itftype: string
tr143Plus: string
tr143Port: string
tr143Srcip: string
upnpEnabled: string
uptime: string
urlFilterEnabled: string
urlFilterList: array
urlFilterMode: string
urlFilterNum: string
username: string
vender: string
venderName: string
version: string
vlanIptvPri: string
vlanIptvVid: string
vlanNetPri: string
vlanNetVid: string
vlanVoipPri: string
vlanVoipVid: string
vpnPassthruIPsecEnabled: string
vpnPassthruL2TPEnabled: string
vpnPassthruPPTPEnabled: string
vpnPassthruSIPEnabled: string
w24g_showchannellist: string
w5g_showchannellist: string
wan: array
wan[]: object
wan[].acName: string
wan[].connType: string
wan[].ctype: string
wan[].defGw: string
wan[].dhcp: string
wan[].hostName: string
wan[].id: string
wan[].idleTime: string
wan[].ifidx: string
wan[].ifIndex: string
wan[].ifname: string
wan[].igmp: string
wan[].ipAddr: string
wan[].ipoeMtu: string
wan[].ipv6AcName: string
wan[].ipv6AftrAddr: string
wan[].ipv6ConnType: string
wan[].ipv6Dhcp: string
wan[].ipv6DsliteMode: string
wan[].ipv6IdleTime: string
wan[].ipv6MtuSize: string
wan[].ipv6Password: string
wan[].ipv6RapidCommitEnable: string
wan[].ipv6rdBrAddr: string
wan[].ipv6rdMaskLen: string
wan[].ipv6rdOption: string
wan[].ipv6rdPrefix: string
wan[].ipv6ServName: string
wan[].ipv6Type: string
wan[].ipv6Username: string
wan[].ipv6WanDefGw: string
wan[].ipv6WanIpAddr: string
wan[].l2tpMtu: string
wan[].mac: string
wan[].map: string
wan[].mppe: string
wan[].napt: string
wan[].pppMtu: string
wan[].pppPassword: string
wan[].pppUsername: string
wan[].pptpMtu: string
wan[].qos: string
wan[].route: string
wan[].servDomain: string
wan[].servName: string
wan[].subMask: string
wan[].type: string
wan[].ver: string
wan[].vlan: string
wan[].vlanId: string
wan[].vlanPri: string
wanConfList: array
wanConfList[]: object
wanConfList[].connected: string
wanConfList[].ifname: string
wanConfList[].ipAddr: string
wanConfList[].remoteIp: string
wanConfList[].type: string
wanNum: string
wanPortMode: string
wifiSpecific: string
wire_rate: string
wireless_rate: string
wl2g_idx: string
wlan: array
wlan[]: object
wlan[].access: string
wlan[].ackTimeout: string
wlan[].acl: array
wlan[].aclEnabled: string
wlan[].aclMode: string
wlan[].aclNum: string
wlan[].aggregation: string
wlan[].authType: string
wlan[].basicRates: string
wlan[].beaconInterval: string
wlan[].blockRelay: string
wlan[].broadSSID: string
wlan[].channel: string
wlan[].channelBand: string
wlan[].channelWidth: string
wlan[].CoexistEnabled: string
wlan[].CountryStr: string
wlan[].defaultSSID: string
wlan[].dtimPeriod: string
wlan[].enable1X: string
wlan[].encrypt: string
wlan[].fixedTxRate: string
wlan[].fragThreshold: string
wlan[].iapp: string
wlan[].id: string
wlan[].inactivityTime: string
wlan[].LDPCEnabled: string
wlan[].lockDown: string
wlan[].lowestMlcstRate: string
wlan[].macAuthEnabled: string
wlan[].macclone: string
wlan[].macPhyMode: string
wlan[].mc2u_disable: string
wlan[].meshAcl: array
wlan[].meshAclEnabled: string
wlan[].meshAclNum: string
wlan[].meshEnabled: string
wlan[].meshEncrypt: string
wlan[].meshID: string
wlan[].meshWpaAuth: string
wlan[].meshWpaPSK: string
wlan[].meshWpaPSKFormat: string
wlan[].networkType: string
wlan[].phyBand: string
wlan[].preambleType: string
wlan[].protection: string
wlan[].rateAdaptiveEnabled: string
wlan[].regDomain: string
wlan[].retryLimit: string
wlan[].rfPower: string
wlan[].rtsThreshold: string
wlan[].rx_restrict: string
wlan[].scheduleRuleArray: array
wlan[].scheduleRuleEnabled: string
wlan[].scheduleRuleNum: string
wlan[].sha256: string
wlan[].shortGI: string
wlan[].ssid: string
wlan[].STBCEnabled: string
wlan[].supportedRates: string
wlan[].tdls_cs_prohibited: string
wlan[].tdls_prohibited: string
wlan[].tx_restrict: string
wlan[].TxBeamforming: string
wlan[].TxbfMu: string
wlan[].uapsd: string
wlan[].wds: array
wlan[].wdsEnabled: string
wlan[].wdsEncrypt: string
wlan[].wdsNum: string
wlan[].wdsPsk: string
wlan[].wdsWepKey: string
wlan[].wdsWepKeyFormat: string
wlan[].wepKey: string
wlan[].wepKeyFormat: string
wlan[].wepKeySize: string
wlan[].wlanBand: string
wlan[].wlanEnabled: string
wlan[].wlanMacAddr: string
wlan[].wlanMode: string
wlan[].wmm: string
wlan[].wpa11w: string
wlan[].wpa2Cipher: string
wlan[].wpaAuth: string
wlan[].wpaGroupRekeyTime: string
wlan[].wpaPsk: string
wlan[].wpaPskFormat: string
wlan[].wpaPskType: string
wlan[].wscAuth: string
wlan[].wscConfigByExtReg: string
wlan[].wscConfigured: string
wlan[].wscEnabled: string
wlan[].wscEnc: string
wlan[].wscManualEnabled: string
wlan[].wscMethod: string
wlan[].wscPin: string
wlan[].wscRegistrarEnabled: string
wlan[].wscUpnpEnabled: string
wlanBandMode: string
wlanInfo: array
wlanInfo[]: object
wlanInfo[].apLinkList: array
wlanInfo[].apLinkList[]: object
wlanInfo[].apLinkList[].host: string
wlanInfo[].apLinkList[].id: string
wlanInfo[].apLinkList[].mac: string
wlanInfo[].apLinkList[].rssi: string
wlanInfo[].apLinkList[].rx_packets: string
wlanInfo[].apLinkList[].ssid: string
wlanInfo[].apLinkList[].tx_packets: string
wlanInfo[].st_channel: string
wlanInfo[].st_wlconn: string
wlanNum: string
wscLock: string

```

</details>

## ملحق ب — عناصر HTML المرجّحة للإدخال، وليست حقول CGI مثبتة

نوع العنصر مكتوب بعد `:`. `hidden` أو `restricted` ليس حقلاً تحريرياً افتراضياً. عدم وجود عناصر ثابتة لا ينفي واجهة تُنشأ ديناميكياً.

<details>
<summary>جرد عناصر كل صفحة</summary>

```text
[/index.html]
(no static input/select/textarea/button with id or name)

[/network.html]
(no static input/select/textarea/button with id or name)

[/application.html]
(no static input/select/textarea/button with id or name)

[/system.html]
(no static input/select/textarea/button with id or name)

[/host_list.html]
(no static input/select/textarea/button with id or name)

[/wlan_setup.html]
wlan_2g_enable: checkbox
ssid: text
ssid_broadcast: checkbox
ap_mode: select
wpa_key: text
wlan_band: select
channel_width: select
channel_num: select
wlan_5g_enable: checkbox

[/lan_setup.html]
lan_ip: text
lan_mask: text
dhcpEnabled: checkbox
dhcp_start: text
dhcp_end: text
dhcp_lease_time: text
lan_dns_mode: radio
lan_dns1: text
lan_dns2: text
lan_ipv6_dhcp_sel: select
ipv6LanDhcpMin: text
ipv6LanDhcpMax: text

[/wan_setup.html]
ipv4_wan_type: select
user: text
pass: password
mac: text
ttl: text
mtu: text
dns1: text
dns2: text
work_mode: radio
ppp_wan_port_link_rate: select
server_name: text
ac_name: text
dhcp_wan_port_link_rate: select
ip: text
mask: text
gw: text
static_wan_port_link_rate: select
ru_user: text
ru_pass: password
ru_pppoe_link_type: radio
ru_pppoe_wan_port_link_rate: select
domain: text
ru_l2tp_link_type: radio
ru_l2tp_wan_port_link_rate: select
ru_pptp_link_type: radio
ru_pptp_wan_port_link_rate: select
pptp_mppe: select
dslite_mode: radio
aftr_addr: text
ipv6_enable: checkbox
ipv6_wan_type: select
ppp_in_one: checkbox
ipv6_user: text
ipv6_pass: password
ipv6_server_name: text
ipv6_ac_name: text
ipv6_conn_type: select
ipv6_idleTime: text
wan_ipv6_ip: text
wan_ipv6_prefix: text
wan_ipv6_gw: text
ipv6PdEnable: radio
ipv6LanIpAddr: text
ipv6LanIpAddrprefix: text
ipv6rdOption: radio
ipv6rdMask: text
ipv6rdMaskLen: text
ipv6rdPrefix: text
ipv6rdPrefix_p: text
ipv6_dns: radio
ipv6_dns1: text
ipv6_dns2: text

[/rf_power.html]
(no static input/select/textarea/button with id or name)

[/multiple_ssid.html]
wlanEnabled: checkbox
wlan_2g_ssid: text
wlan_5g_ssid: text
encrypt: select
wpaPsk: text
wlan_2g_mac: hidden
wlan_5g_mac: hidden
broadSSID: hidden

[/iptv.html]
iptv_mode: select
snooping_radio: radio
proxy_radio: radio
iptv_port: select
internet_vid: text
internet_prio: select
iptv_vid: text
iptv_prio: select
voip_vid: text
voip_prio: select

[/wps.html]
wps_enable: checkbox
pin_code: text(restricted)

[/mesh.html]
mesh_enable: checkbox
mesh_role: select
mesh_prio: select
wps_mesh_select: select

[/ip_mac_binding.html]
name: text
ip: text
mac: text
action: hidden
index: hidden

[/wlan_mode.html]
wlan_mode: select
dhcpEnabled: select
ip: text
mask: text
gw: text
dns1: text
dns2: text
wifi-name: text
wifi-pwd: password
type: hidden
encrypt: hidden
wpaPskType: hidden

[/developer.html]
fragThreshold: text
rtsThreshold: text
preamble: select
regDomain: select
aggregation: checkbox
blockRelay: checkbox
shortGI: checkbox
wmm: checkbox
protection: checkbox
upnp_enable: checkbox

[/bridge.html]
bridge_enable: checkbox
dhcpEnabled: select
ip: text
mask: text
gw: text
dns1: text
dns2: text

[/port_mapping.html]
name: text
in_ip: text
proto: select
external_port_template: select
ext_port_a: text
ext_port_b: text
in_port_a: text
in_port_b: text
action: hidden
index: hidden
dmz_enable: checkbox
dmz_ip: text

[/ddns.html]
ddns_enable: checkbox
ddns_name: select
user_id: text
password: password
domain_name: text

[/remote_access.html]
http_lan: checkbox
http_wan: checkbox
http_port: text
tr069_lan: checkbox
tr069_wan: checkbox
tr069_port: text
ssh_lan: checkbox
ssh_wan: checkbox
ssh_port: text
ping_lan: checkbox
ping_wan: checkbox

[/igmp.html]
igmp_proxy_enable: checkbox
igmp_snooping_enable: checkbox

[/qos.html]
qos_enable: checkbox
speed_up: text
speed_down: text

[/vpn.html]
vpn_pptp_enable: checkbox
vpn_l2tp_enable: checkbox
vpn_ipsec_enable: checkbox
vpn_sip_enable: checkbox

[/access_control.html]
comment: text
src_host: select
ip: text
dest_host: select
rule: select
proto: select
ip_start_port: text
ip_end_port: text
hour: text
minute: text
ip_id: hidden
ip_action: hidden
ip_filter_status: radio
ip_filter_mode: radio
mac: text
mac_id: hidden
mac_action: hidden
mac_filter_status: radio
mac_filter_mode: radio
key: text
dns_id: hidden
dns_action: hidden
dns_filter_status: radio
dns_filter_mode: radio
host: select
ipv6_addr: text
ipv6_prefix: text
ipv6_start_port: text
ipv6_end_port: text
ipv6_id: hidden
ipv6_action: hidden
ipv6_filter_status: radio
ipv6_filter_mode: radio

[/tr069.html]
cwmp_enable: checkbox
data_mode: select
acs_url: text
acs_username: text
acs_password: password
access_path: text
access_username: text
access_password: password
access_port: text
inform_enable: checkbox
inform_interval: text
stun_enable: checkbox
stun_url: text
stun_port: text
stun_username: text
stun_password: password

[/openvpn_client.html]
openvpn_client_enable: checkbox
openvpn_client_ip: text
openvpn_client_port: text
openvpn_file_name: text(restricted)
rsa: file

[/openvpn_server.html]
openvpn_server_enable: checkbox
openvpn_server_type: select
openvpn_server_port: text
openvpn_server_ip: text
openvpn_server_mask: text
openvpn_server_internet: select

[/network_mode_4g.html]
mode3g4gonly: select
usb3gOperManual: select

[/sms.html]
name: text
sms_add_content: textarea
btn-send: button
sms_status_off: hidden
Inbox_action: hidden
index: hidden
sms_action: hidden
sms_index: hidden

[/password.html]
pwd: password
new-pwd: password

[/watch_dog.html]
wd_enable: checkbox
wdog_ip: text
wd_pkcycle: text
wd_delay: text
wd_lost: text

[/schedule_setting.html]
comment: text
type: select
hour: text
minute: text
id: hidden
action: hidden

[/time_setting.html]
time_mode: radio
time_zone_sel: select
server: text
year: text
month: text
day: text
hour: text
minute: text
second: text

[/reset.html]
(no static input/select/textarea/button with id or name)

[/upgrade.html]
update_file_name: text(restricted)
update: file
autoUpdate: checkbox
autoUrgentUpdate: checkbox

[/backup.html]
recover_file_name: text(restricted)
recover: file

[/dial_up_log.html]
log_delete_btn: button

[/diagnose.html]
diagnose_type: radio
ip: text

[/router_info.html]
(no static input/select/textarea/button with id or name)

[/restart.html]
(no static input/select/textarea/button with id or name)

[/phone_control_router.html]
(no static input/select/textarea/button with id or name)

[/network_4g.html]
usb_enable: checkbox
usb3gPinCode: text
lte_errPin: text
usb3gApn: text
pdp_type: select

```

</details>

التغطية: 274 عنصر قالب بحسب الصفحة؛ 4 ملفات JS عامة أمكن قراءتها خلال الجولة، إضافةً إلى `module_list.js` الذي تحققنا منه لاحقاً بطلب قراءة مستقل.


---

# تسليم دفعة الواجهة الثانية — Credential Manager وSystem Splash · 2026-12-30

## 1. الهدف ومعيار القبول

إكمال مهام التصميم: اختيار كلمة المرور من Android Credential Manager عند النقر على الحقل الحقيقي، حفظها اختيارياً بعد نجاح دخول يدوي ومؤكّد، وتغيير أيقونة بداية Android إلى `/// Netis` وحدها مع إبقاء مشهد Compose للراوتر وحركته دون تعديل.

## 2. المنجَز بالكود

- [RouterCredentials.kt](../../app/src/main/java/com/qusay/netiscontroller/ui/screens/RouterCredentials.kt) يطلب `GetCredentialRequest` بخيار كلمات المرور فقط، ويعرض `CreatePasswordRequest` بعد نجاح الدخول. أُضيفت حزم AndroidX Credentials وGoogle Play Services ‏`1.2.2` في [app/build.gradle.kts](../../app/build.gradle.kts#L110-L119)، بدون رفع `compileSdk`.
- [LoginScreen.kt](../../app/src/main/java/com/qusay/netiscontroller/ui/screens/LoginScreen.kt#L148-L197) و[RouterAutofill.kt](../../app/src/main/java/com/qusay/netiscontroller/ui/screens/RouterAutofill.kt): لا حقل وهمي بحجم `1.dp` ولا `AutofillManager` القديم. النقر على الحقل الفارغ يفتح منتقي النظام عند توفّر حساب الراوتر. الإلغاء أو غياب نتيجة مطابقة يرجّع الإدخال اليدوي. قبول التعبئة لا يضغط زر الدخول. [RouterApp.kt](../../app/src/main/java/com/qusay/netiscontroller/ui/screens/RouterApp.kt#L91-L109) يعرض حفظ كلمة المرور من نطاق يبقى موجوداً بعد خروج مشهد الدخول.
- [PasswordManagerAccount.kt](../../app/src/main/java/com/qusay/netiscontroller/data/router/PasswordManagerAccount.kt) يربط المعرف بعنوان الراوتر ومنفذه وبصمة الـMAC، ولا يعرض عنوان الـMAC الخام للمزوّد. [SessionManager.kt](../../app/src/main/java/com/qusay/netiscontroller/data/router/SessionManager.kt#L73-L92) يعيد مطابقة الراوتر قبل إرسال كلمة معبّأة، ولا يقدّم الحفظ إلا بعد تأكيد الدخول وهوية الجهاز. سجلات النموذج القديم المرتبطة بعنوان IP وحده لا تُطابق المعرّف الجديد؛ يلزم دخول يدوي وحفظ أول مرة بالحساب الجديد. هذا فصل بين الراوترات، مو مصادقة تشفيرية للـFirmware اللي يستخدم HTTP.
- [pulse_launch_router.xml](../../app/src/main/res/drawable/pulse_launch_router.xml) صار شعار `/// Netis` داخل مساحة أمان قناع Android. تغيّر مورد `System Splash` فقط من ناحية الرسم؛ لا تعديل على رسم الراوتر الثلاثي أو مراحل وتوقيت حركته في [LoginScreen.kt](../../app/src/main/java/com/qusay/netiscontroller/ui/screens/LoginScreen.kt#L118-L148). مراجع التنفيذ: [Android Credential Manager — Passwords](https://developer.android.com/identity/passwords) و[Android Splash Screen](https://developer.android.com/develop/ui/views/launch/splash-screen).

## 3. الفحوص والنتائج الفعلية

- `:app:checkDebugAarMetadata` نجح بعد جلب حزم الاعتماد من المستودع الرسمي، ثم شُغّل الأمر المطلوب `./gradlew.bat testDebugUnitTest --offline` باستخدام الـSDK المحلي: **BUILD SUCCESSFUL**. تقارير JUnit: **306 اختباراً من 39 مجموعة، 0 فشل، 0 أخطاء، 0 تخطّي**. نجحت الحالات الثلاث الجديدة في [SessionManagerTest.kt](../../app/src/test/java/com/qusay/netiscontroller/data/router/SessionManagerTest.kt#L374-L423): منع إرسال الكلمة لراوتر مختلف، اقتراح الحفظ بعد نجاح موثّق فقط، وعدم اقتراح حفظ محاولة مرفوضة.
- فحص `git diff --check` مرّ. ما شغّلنا ADB أو اختبارات الواجهة على جهاز؛ تشغيل JVM لا يثبت ظهور البصمة أو شكل الأيقونة فعلياً.

## 4. الباقي وأول خطوة

**توقّف بانتظار توجيه قصي.** إذا طلب اختبار جهاز لاحقاً، تحقّق من حفظ وتعبئة وإلغاء Google Password Manager، وبقاء الزر يدوياً، ثم ظهور شعار البداية وانتقاله لمشهد الراوتر. نوع توثيق الجهاز (بصمة/قفل شاشة أو ما يتيحه المزوّد) يحدّده Android ومزوّد كلمات المرور، وليس التطبيق.

## 5. الحدود

بلا وكلاء فرعيين، Commit أو Push أو تغيير بوابات الكتابة. لا اتصال بالراوتر الحقيقي؛ اختبارات المصادقة استعملت خادماً وهمياً محلياً. الأقسام التالية سجلّ سابق، وليست توجيهاً لاستئناف أي دفعة أخرى.

---

# تسليم دفعة الواجهة الأولى — الطي التلقائي والكيبورد · 2026-12-30

## 1. الهدف ومعيار القبول

تنفيذ البندين 1 و2 فقط: بطاقة واحدة مفتوحة بكل من النظام والشبكة والتطبيقات، مع طيّ متحرك، وبقاء الحقل النشط وإجراء الدخول أو الحفظ ظاهرين فوق لوحة المفاتيح في الدخول وحوارات الإدخال.

## 2. المنجَز بالكود

- [PulseEditors.kt:66–113](../../app/src/main/java/com/qusay/netiscontroller/ui/screens/settings/PulseEditors.kt#L66-L113): `EditorAccordion` يحفظ بطاقة واحدة مختارة لكل قائمة في النظام والتطبيقات ويستخدم `PulseCard`. [NetworkEditor.kt:62–144](../../app/src/main/java/com/qusay/netiscontroller/ui/screens/settings/NetworkEditor.kt#L62-L144) كان يعمل أصلاً بحالة `selected` واحدة و`AnimatedVisibility`؛ أُبقي مسار الطي فيه كما هو. ما تغيّر سلوك بطاقات Wi-Fi أو روابط التنقّل. طي البطاقة يتبع عمر المسودة المؤقتة الموجود مسبقاً؛ لم يُضف حفظ لمسودات الحقول.
- [LoginScreen.kt:152–174](../../app/src/main/java/com/qusay/netiscontroller/ui/screens/LoginScreen.kt#L152-L174) و[LoginScene](../../app/src/main/java/com/qusay/netiscontroller/ui/screens/LoginScreen.kt#L373-L437): زر الدخول ينتقل إلى مساحة ثابتة خارج التمرير عندما يكون حقل كلمة المرور مركّزاً والكيبورد ظاهراً. [RouterAutofill.kt:94–144](../../app/src/main/java/com/qusay/netiscontroller/ui/screens/RouterAutofill.kt#L94-L144) يبلّغ عن تركيز الحقل الأصلي، بدون طلب تركيز تلقائي أو تغيير منطق المصادقة/التعبئة.
- [FocusedInput.kt](../../app/src/main/java/com/qusay/netiscontroller/ui/components/FocusedInput.kt) يمرّر للحقل المركّز بـ`BringIntoViewRequester` عند التركيز وتغيّر مساحة الكيبورد. [PulseOverlays.kt:90–153](../../app/src/main/java/com/qusay/netiscontroller/ui/components/PulseOverlays.kt#L90-L153) يطبّق `imePadding` و`verticalScroll` على نوافذ الإدخال مع إبقاء زر الإجراء خارج التمرير. النوافذ المغطّاة: [عنوان الراوتر](../../app/src/main/java/com/qusay/netiscontroller/ui/screens/LoginScreen.kt#L291-L343)، [Wi-Fi](../../app/src/main/java/com/qusay/netiscontroller/ui/screens/wifi/WifiSettingsEditor.kt#L124-L201)، [اسم الجهاز](../../app/src/main/java/com/qusay/netiscontroller/ui/screens/devices/DeviceDetailScreen.kt#L226-L285)، [حد الاستهلاك](../../app/src/main/java/com/qusay/netiscontroller/ui/screens/settings/MonitoringSettings.kt#L90-L117)، و[يوم الفوترة وإدخال التاريخ](../../app/src/main/java/com/qusay/netiscontroller/ui/screens/usage/UsageScreen.kt#L315-L410). أُضيف تمرير التركيز أيضاً لحقول [المحررات المشتركة](../../app/src/main/java/com/qusay/netiscontroller/ui/screens/settings/NetworkEditor.kt#L159-L172)، [QoS](../../app/src/main/java/com/qusay/netiscontroller/ui/screens/BandwidthScreen.kt#L145-L152)، [التشخيص](../../app/src/main/java/com/qusay/netiscontroller/ui/screens/tools/RouterToolsScreen.kt#L119-L130) و[بحث الأجهزة](../../app/src/main/java/com/qusay/netiscontroller/ui/screens/devices/DevicesTabScreen.kt#L135-L153).

## 3. الفحوص والنتائج الفعلية

- مراجعة ثابتة لاستدعاءات حقول النص والحوار، ولحالة الطيّ؛ مرّ `git diff --check` على تغييرات الواجهة المتتبّعة، وفُحصت الملفات الجديدة بـ`git diff --no-index --check` دون أخطاء مسافات.
- أُضيف اختبارا Compose في [PulseAccordionTest.kt](../../app/src/androidTest/java/com/qusay/netiscontroller/ui/PulseAccordionTest.kt) واختبار لحقل Wi-Fi وزر المراجعة في [WifiSettingsEditorTest.kt:70–76](../../app/src/androidTest/java/com/qusay/netiscontroller/ui/WifiSettingsEditorTest.kt#L70-L76). لم تُبنَ أو تُشغّل الاختبارات. لا إثبات تشغيل للكيبوبورد أو الرسم أو الطي على جهاز في هذه الدفعة.
- مراجع APIs: [BringIntoViewRequester](https://developer.android.com/reference/kotlin/androidx/compose/foundation/relocation/BringIntoViewRequester)، [Insets in Compose](https://developer.android.com/develop/ui/compose/system/insets-ui)، [DialogProperties](https://developer.android.com/reference/kotlin/androidx/compose/ui/window/DialogProperties).

## 4. الباقي وأول خطوة

**التوقّف بانتظار رسالة قصي الثانية في نفس الجلسة.** إذا طلب التحقق لاحقاً، افحص سلوك التبويبات الثلاثة، ثم الدخول وكل نوافذ الإدخال على جهاز معزول بلوحة مفاتيح فعلية، خصوصاً الشاشة القصيرة/الوضع الأفقي والعربية وإدخال التاريخ. لا تُعتبر مهام الدفعات السابقة أمراً بالمتابعة الآن.

## 5. الحدود

ما شغّلنا Gradle أو ADB، وما استخدمنا وكلاء فرعيين أو اتصلنا بالراوتر. ما صار Commit أو Push أو Worktree، وما تغيّرت بوابات الكتابة. الأقسام اللي تحت محفوظة كسجل سابق.

---

# متابعة التنفيذ — تثبيت الموديل وتصحيح تحقق إعادة التشغيل · 2026-12-30

## 1. الهدف ومعيار القبول

أكمل الخطة المعتمدة أدناه بالترتيب، من دون وكلاء فرعيين. الحفظ لمسارات موثقة فقط، بعد تأكيد عربي، وإرسال واحد ثم تحقق. لا تُعلن اكتمال الجرد الحيّ أو نجاح الكتابة على الجهاز قبل توفر دليل لكل مسار.

## 2. المنجَز

- سجّل قصي الدخول بنفسه في Chrome؛ فتحنا Home وWi-Fi وRouter Information في نفس الجلسة. بدون Console أو نقل الجلسة. أكد `routerInfo` الموديل `WF2409E` والنسخة `WF2409E-V4.0.1.4296`. رصدنا `HTTP 200` والمعاينة لـ`wlan` و`routerInfo` فقط. ظهر في `wlan` كلٌّ من `wl2g_idx`, `broadSSID`, `wscEnabled`, `wlanEnabled`, `channelWidth` و`encrypt`؛ لم نتأكد من جميع الحالات الشرطية. `routerInfo` أعطى 90 مسار حقل مع أنواعها، وفاصلة زائدة يعالجها `LenientJson` الموجود. لم يرد `uptime` فيه؛ مرجع §2.2 و§7 يوثّق `uptime` في `routerState`. ظهرت واجهة تسجيل الدخول مجدداً عند محاولة متابعة الجرد؛ لا دليل على السبب.
- [RouterToolsGateway.kt:121–123](../../app/src/main/java/com/qusay/netiscontroller/data/operations/RouterToolsGateway.kt#L121-L123): غيّرنا مصدر مدة التشغيل إلى `routerState` قبل الإرسال وبعد العدّ، وخليّنا شرط الإقرار ثم انخفاض المدة كما هو. [RouterToolsGatewayTest.kt:88–107](../../app/src/test/java/com/qusay/netiscontroller/data/operations/RouterToolsGatewayTest.kt#L88-L107): الاختبار يفرض مصدر القراءة الصحيح ويثبت عدم الإرسال إذا تعذر الحصول على مدة مرجعية.

## 3. الفحوص والنتائج الفعلية

- قبل التعديل: `gradlew.bat :app:testDebugUnitTest --offline --console=plain` → `BUILD SUCCESSFUL`.
- `gradlew.bat :app:testDebugUnitTest --tests '*RouterToolsGatewayTest' --offline --console=plain`: RED: فشل اختباران من 10 لأن الطلب استخدم `routerInfo` بدل `routerState`؛ GREEN: `BUILD SUCCESSFUL` بعد التصحيح. `git diff --check` لمساري التعديل انتهى بنجاح، مع تحذير LF/CRLF فقط. لم يُشغّل Lint أو اختبار جهاز بعد التصحيح.

## 4. الباقي وأول خطوة

1. تابع **الحفظ أولاً**. اربط البوابات في `OperationsModule.kt` بجلسة مؤكدة لنفس الراوتر والموديل/الـFirmware، وباختبارات للحالة غير المصادَق عليها أو المخالفة؛ لا تستبدل الأقفال بـ`true` عام. اربط إعادة التشغيل في `SystemForms.kt` بمسار الأدوات الموجود بدل زر المعاينة الفارغ؛ أعد استخدام التأكيد ونتيجته. افصل مسار Wi-Fi الرئيسي والضيف، ولا تفتح الحقول غير المثبتة. بعدها وحّد مسار تنفيذ نماذج Pulse الأخرى بعقود §7 واختبارات عدم الإرسال عندما تكون القراءة ناقصة أو تغيّرت.
2. انتقل بعدها لجميع القراءات وموارد العربية حسب آخر خطة أدناه. استخدم [المصدر الموثّق §7](../../docs/router-api.md#L417-L438) والعينات المنقّاة، وميّزها عن التحقق الحيّ. لاستئناف جرد القراءات الحيّة الناقصة فقط، قصي يدخل مجدداً بنفسه في المتصفح، ولا تسترجع الكوكيز أو بيانات الاعتماد.

## 5. القيود والدروس

- وافق قصي على قراءة ملفات التنفيذ اللازمة في `app/` و`docs/` وعلى العمل في المجلد الحالي فوق التعديلات القديمة في `main`، **بلا Commit أو Push أو Worktree**. لا تمسح شيئاً من الشغل السابق. ما استُعمل أي وكيل فرعي.
- بوابات الإنتاج كلها ما زالت مغلقة. لا تغيير إعدادات ولا إعادة تشغيل فعلية ولا طلب `skk_set.cgi` للراوتر؛ اختبارات النقل وهمية. لا أسرار أو ردود خام محفوظة. تبويب Chrome أعاد عرض صفحة الدخول؛ اتركه للمستخدم.

---

# التسليم المعتمد — القراءة والكتابة الحيّة على WF2409E · 2026-12-30

## 1. الهدف ومعيار القبول

وافق قصي على التصميم المعماري. المطلوب بالتسلسل، ضمن مشروع `wifi router` ومن دون وكلاء فرعيين: **(1)** تفعيل الحفظ الفعلي للحقول والإجراءات المدعومة بواجهة الويب على هذا الإصدار، مع تأكيد عربي ونتيجة مثبتة؛ **(2)** تدقيق قراءات جميع التبويبات على الراوتر، وعدم عرض قيمة مخمّنة أو حقل غير مدعوم. لا يُعلن تطابق 100% إلا بعد جرد الحقول المشروطة ومطابقتها بالأدلة.

## 2. المنجَز بهالجلسة

- اكتملت مراجعة المسارات الأولية واعتماد التصميم، **ولم يبدأ تنفيذ التغييرات**. يوجد تعديلات سابقة غير مودَعة في المشروع، منها تغييرات Wi‑Fi؛ حافظ عليها وراجع الفرق الحالي قبل أي تعديل.
- [OperationsModule.kt:49–67](../../app/src/main/java/com/qusay/netiscontroller/di/OperationsModule.kt#L49-L67) فيه خمس بوابات إنتاج مطفّية: العامة (حجب MAC)، `@WifiWrites`، `@ToolsWrites`، `@QosWrites`، `@NetworkWrites`.
- [PulseEditors.kt:129–159](../../app/src/main/java/com/qusay/netiscontroller/ui/screens/settings/PulseEditors.kt#L129-L159) يغذّي بعض النماذج بقيم معاينة محلية؛ [زر تطبيق Pulse](../../app/src/main/java/com/qusay/netiscontroller/ui/screens/settings/PulseEditors.kt#L185-L228) مربوط بقفل منفصل و`onClick` فارغ. [PulsePreview.kt:16–30](../../app/src/main/java/com/qusay/netiscontroller/data/operations/PulsePreview.kt#L16-L30) ينتج عرضاً محجوب الأسرار وليس طلباً صالحاً للإرسال. [RouterInfoScreen.kt:94–104](../../app/src/main/java/com/qusay/netiscontroller/ui/screens/settings/RouterInfoScreen.kt#L94-L104) يعرض صفوف الألياف وDSL رغم عدم دعمها.

## 3. الفحوص والنتائج الفعلية

- `gradlew.bat :app:testDebugUnitTest --tests '*WlanFieldMappingTest' --offline --console=plain` انتهى بـ`BUILD SUCCESSFUL`: [7 اختبارات](../../app/build/test-results/testDebugUnitTest/TEST-com.qusay.netiscontroller.data.router.WlanFieldMappingTest.xml#L2-L10)، صفر فشل/خطأ/تخطٍّ. تؤكد العينات `broadSSID=1` للإخفاء، و`wscEnabled=0` للتعطيل، وفصل فتحة الضيف والقيمة المفقودة عن القيمة `0`؛ لا تثبت حالة الراوتر الحالية.
- فحص `GET http://192.168.1.1/index.html` بلا جلسة أعاد `302` إلى تسجيل الدخول. لم تُقرأ إعدادات محمية، ولم يُرسل أي `skk_set.cgi` أو أمر إعادة تشغيل، ولم يُشغَّل اختبار على هاتف.

## 4. التنفيذ بالجلسة القادمة — بالترتيب

1. **البدء:** راجع [عقود الراوتر وحدودها](../../docs/router-api.md#L417-L438) والتصميم المعتمد أعلاه. عند الحاجة لقراءة `skk_get.cgi` الحيّة، اطلب من قصي **يدخل كلمة مرور إدارة الراوتر بنفسه بصفحة الدخول المحلية** على `192.168.1.1`، أو يستخدم جلسة إدارة مسجّلة ومتاحة؛ لا تطلب إرسالها بالمحادثة. تحقّق من المصادقة والموديل عبر المسار الطبيعي قبل قراءة الإعدادات. إذا لم تتوفر الجلسة، استخدم العينات المنقّاة للاختبار وعلّم التحقق الحيّ كمعلّق.
2. **الحفظ الفعلي أولاً:** جرد الحقول القابلة للتحرير والإجراءات لكل قسم وحالة في §7 من [مرجع الراوتر](../../docs/router-api.md#L417)، ثم فعّل البوابات الخمس ضمن مساراتها الموثّقة واربط أزرار `PulseEditors` بالحفظ، بدل مجرد إلغاء القفل. افصل عرض التأكيد المحجوب عن بناء الطلب الفعلي الموثّق. أعد استخدام بوابات التنفيذ الموجودة ووحّد تسلسل الكتابة: قراءة حديثة للحالة → تأكيد عربي يعرض قبل/بعد ويحذّر من الانقطاع أو تعريض خدمة للشبكة عند اللزوم → إرسال واحد عبر `skk_set.cgi` بالغلاف الصحيح لكل إجراء → استطلاع `result.cgi` فقط عند `SETTING` → إعادة قراءة ومطابقة. اختبر Wi‑Fi والشبكة والحجب وQoS والأدوات ثم التطبيقات والنظام، بما فيها IPTV وDMZ وتحويل المنافذ وDDNS والوقت ومراقب الاتصال. إعادة التشغيل بتأكيد منفصل وتحقق من عودة الراوتر وانخفاض `uptime`، لا من انتهاء العدّاد وحده. أضف النصوص للمفاتيح المقابلة في `values-ar` مع اختبارات للحالات الناقصة أو المتضاربة.
3. **تدقيق القراءات ثانياً:** طابق المحللات والشاشات مع الاستجابات المصادَق عليها في الرئيسية، الأجهزة، Wi‑Fi، الشبكة، التطبيقات والنظام. أزل `defaults(page)` وأي fallback يؤلف حالة للراوتر؛ فرّق بين المفقود والصفر/المعطّل، وأبقِ القيم القديمة موسومة كقديمة إن عُرضت. أخفِ الألياف وDSL والقياسات غير المدعومة، وتحقّق من حالات WPS والإخفاء والضيف وسائر مفاتيح التفعيل ومن اكتمال النص العربي. شغّل اختبارات الوحدة وLint، وسجّل لكل قسم ما تحقق محلياً وما ثبت فعلياً على الجهاز وما بقي غير موثّق.

## 5. القيود والاستنتاجات

- لا تتجاوز المصادقة ولا تسجّل كلمات المرور أو الردود الخام أو الكوكيز. اجعل القراءة الحية منفصلة عن اختبارات الكتابة؛ لا ترسل أوامر تغيّر إعدادات الراوتر لمجرد الاختبار من دون موافقة محددة على العملية، ولا تضف إعادة إرسال تلقائية بعد خطأ أو انقطاع.
- `HTTP 200` ليس نجاحاً. استخدم نتيجة غير مؤكدة عند غياب إقرار الراوتر أو تعذّر إثبات الحالة بعده. حافظ على حماية جهاز الإدارة من الحجب. لا تفتح زر حقل غير مدعوم أو مجهول العقد؛ رفع البرنامج الثابت واستعادة ملف إعدادات أو إعادة ضبط المصنع ليست حفظ إعداد عادي ولها عقود منفصلة.
- هذا القسم هو نقطة الاستئناف المعتمدة؛ الأقسام التالية سجل سابق محفوظ. لا وكلاء فرعيين، ولا تنفيذ إضافي حتى يبدأ قصي الجلسة القادمة.

---

# القسم 3 — قراءة الراوتر ومحرّر Wi-Fi · 2026-12-30
- توحّدت قراءة `skk_get.cgi`: ‏`broadSSID=1` يعني الاسم مخفي، وWPS من `wscEnabled`، والضيف من فتحة `wl2g_idx + 2`؛ الحقول الغائبة ما بتنحسب مطفّاة.
- اكتمل محرّر Wi-Fi بالإخفاء والأمان والنمط وعرض القناة وقنوات المنطقة، وتعبئة كلمة المرور الحالية عند توفّرها، مخفيّة افتراضياً ومن دون تخزين.
- الفحص الثابت أكّد وجود 57 نصّ باللغتين. ما اتشغّلت الاختبارات أو Gradle أو ADB، وما صار اتصال بالراوتر أو بناء APK؛ الخطوة التالية بانتظار أمر قصي.

# القسم 2 — حركة شاشة الدخول وتنسيقها · 2026-12-30

- [LoginScreen.kt](../../app/src/main/java/com/qusay/netiscontroller/ui/screens/LoginScreen.kt) يوسّط عنوان كلمة مرور الإدارة بالعربي والإنجليزي. [RouterAutofill.kt](../../app/src/main/java/com/qusay/netiscontroller/ui/screens/RouterAutofill.kt) يبقي معرّف Autofill بحجم `1.dp` وشفافية كاملة، من دون تعطيل التعبئة التلقائية.
- عند الفتح، تظهر رسمة الراوتر وحدها في وسط خلفية Pulse لمدة `1.4 ثانية` ثم تصعد مع ظهور النموذج بتلاشٍ. عند نجاح الدخول، يتلاشى النموذج؛ ترجع الرسمة للوسط وتكبر وتتلاشى لتكشف الرئيسية. [RouterApp.kt](../../app/src/main/java/com/qusay/netiscontroller/ui/screens/RouterApp.kt) ينهي طبقة الدخول بعد اكتمال الحركة.
- **التحقّق:** `.\gradlew.bat testDebugUnitTest lintDebug --offline` → `BUILD SUCCESSFUL`. نجح **295/295** اختبار JVM، بلا فشل أو أخطاء أو تخطّي. Lint: **0 أخطاء، 108 تحذيرات**. أُضيفت اختبارات Compose للحركة والتوسيط لكن ما تشغّلت ضمن هالأمر؛ ما شغّلنا ADB ولا عملنا فحص بصري على جهاز.
- **التالي:** التوقف بانتظار توجيه قصي.

---

# فحص واجهة Pulse — 2026-12-30

- **النطاق:** التحقق من قوائم وحوارات Pulse، والـHero الموحّد، وتظليل البطاقات وشريط التنقّل، من دون تشغيل التطبيق على جهاز.
- **إصلاح التجميع:** نقل شريط أدوات الدخول إلى `LoginUtilitySlot` داخل `app/src/main/java/com/qusay/netiscontroller/ui/screens/LoginScreen.kt` لحل تعارض نطاق `AnimatedVisibility`، مع إبقاء الحركة والقياسات كما هي. جرى تعريف `ANDROID_HOME` للـSDK المثبّت لهالعملية فقط؛ ما تغيّر ضبط المشروع أو النظام.
- **النتيجة:** `.\gradlew.bat testDebugUnitTest lintDebug --offline` انتهى بـ`BUILD SUCCESSFUL`. تقارير JVM: **295/295**، بلا فشل أو أخطاء أو تخطّي. تقرير Lint: **0 أخطاء، 108 تحذيرات** (`app/build/reports/lint-results-debug.html`).
- **التالي:** التوقف بانتظار توجيه قصي. لم يُشغّل ADB ولم يُجرَ اختبار بصري أو اتصال بالراوتر.

---

# تسليم Pulse النهائي — 2026-12-29

## 1. الهدف ومعيار القبول
اكتمل تنفيذ تصميم Pulse وإعدادات التبويبات بالكامل ضمن نطاق التحرير والمعاينة المتفق عليه، بما فيه Wireless المتقدّم وApplication وSystem، مع إبقاء الكتابة على الراوتر مقفلة. اجتازت الدفعة اختبارات JVM وLint. التحقق البصري على الجهاز الفعلي مرحلة منفصلة لم تُنفّذ بعد.

## 2. المنجَز
- ضمن `app/src/main/java/com/qusay/netiscontroller/`: مشاركة `PulseCard` و`Glass` من `ui/screens/settings/NetworkEditor.kt`، وربط `PulseEditors.kt` و`ApplicationForms.kt` و`SystemForms.kt` بالتبويبات والضيوف وإعدادات Wi-Fi مع الحفاظ على الأدوات وQoS. موارد `app/src/main/res/values{,-ar}/pulse_editors.xml`.
- `data/operations/{PulsePreview,ApplicationPreview,SystemPreview,PulseSnapshot}.kt`: تحقق ومعاينة محجوبة الأسرار. `data/router/NetisRouterApi.kt` يقرَأ الوحدات المحددة عند طلب المستخدم، دون إضافة منفّذ كتابة. تحديث السجل وحده يضيف الطابع الزمني ويرفض الرد الناقص.

## 3. التحقّق
بعد إضافة 39 اختباراً ضمن `ApplicationPreviewTest` و`SystemPreviewTest` و`NetisRouterApiReadsTest`، نجح `gradlew.bat testDebugUnitTest --offline --console=plain` (292/292، دون أخطاء أو فشل أو تخطٍّ) ثم `gradlew.bat lintDebug --offline --console=plain` (0 أخطاء، 101 تحذير). تطابق 112 مفتاحاً جديداً في اللغتين. `git diff --check -- app` نظيف.

## 4. الخطوة التالية
الخطوة التالية هي بناء APK ثم تثبيته للمعاينة البصرية على الجهاز الفعلي، ومراجعة بطاقات التبويبات وحركاتها في الوضعين الفاتح والداكن وبالعربية والإنكليزية. أبقِ بوابات الكتابة مقفلة. الأقسام التالية بعد الفاصل تاريخية وليست تعليمات لتنفيذ دفعات سابقة.

## 5. حدود التحقّق
لا اختبار مرئي على هاتف أو محاكي ولا طلبات للراوتر الحقيقي. المكرّر Range Extender يدوي لا WDS مستقل؛ جدول Wi-Fi معاينة محلية بلا مؤقّت، والجدولة الموثّقة لإعادة التشغيل فقط. منتقي الاستعادة والتحديث يفحص الاسم فقط، بلا فتح محتويات أو رفع ملفات.

---

# تسليم تصميم Pulse — 2026-12-29

**تم رفع دفعة Network بالكامل ضمن النطاق المتفق عليه إلى `origin/main`** في [52f35da](https://github.com/qusaykhadour/netis-router-controller/commit/52f35daf343b577b5f962c947529efe0b41443b2). تأكّد تطابق `HEAD` مع الفرع البعيد عبر `git ls-remote`. المتبقّي للتصميم هو الجلسة الثانية والأخيرة: **التطبيقات Application ثم النظام System**.

هذا هو التسليم الحالي. الأقسام المؤرّخة أدناه سجلّ تاريخي؛ لا تُعِد خطوات الرفع القديمة.

## 1. الهدف ومعيار القبول

تسليم النطاق المتفق عليه لتبويب Network مع Pulse على `origin/main`، وإبقاء الكتابة الفعلية على الراوتر مغلقة. الدفعة الأولى Home/Login وQoS موجودة على `origin/main` في `1e7670a`.

## 2. المنجَز في دفعة Network

- [محرّر الشبكة](../../app/src/main/java/com/qusay/netiscontroller/ui/screens/settings/NetworkEditor.kt) و[النماذج](../../app/src/main/java/com/qusay/netiscontroller/ui/screens/settings/NetworkForms.kt): بطاقات Pulse فاتحة وداكنة، مداخل موحّدة من Home وNetwork والإعدادات، ونصوص عربية وإنكليزية.
- [نماذج الطلبات](../../app/src/main/java/com/qusay/netiscontroller/data/operations/NetworkSettings.kt): WAN بأنواعه الستة ومنها Dual Access PPPoE، MTU وMAC Clone وDNS، LAN وDHCP، IPv4 وIPv6، الحجوزات، وأوضاع التشغيل ومنها WISP. ربط IP/MAC حجز عنوان، والمنع عبر MAC Blacklist وليس حظراً مستقلاً للـIP.
- [بوابة الشبكة](../../app/src/main/java/com/qusay/netiscontroller/data/operations/NetworkGateway.kt): قراءة الإعدادات والتحقق من الحالة والردّ والقراءة الراجعة. [PulseArt](../../app/src/main/java/com/qusay/netiscontroller/ui/screens/PulseArt.kt) يستخدم `androidx.compose.ui.graphics.vector.PathParser` العام دون تعطيل `RestrictedApi`.

## 3. الفحوص الفعلية

- `gradlew.bat lintDebug`: نجح، 0 أخطاء و102 تحذير. `gradlew.bat testDebugUnitTest --rerun`: نجح 253/253، منها 27 [اختبار شبكة](../../app/src/test/java/com/qusay/netiscontroller/data/operations/NetworkSettingsTest.kt)، بلا فشل أو أخطاء أو تخطّي. تطابق 78 مفتاح موارد بين اللغتين.

## 4. الجلسة الثانية والأخيرة للتصميم

المتبقّي للتصميم: **التطبيقات Application ثم النظام System**. ابدأ بالقسمين 7.3 و7.4 من [مرجع الراوتر](../../docs/router-api.md)، وطابقهما مع المسارات الحالية. عمّم بطاقات Pulse وحركاتها مع الحفاظ على ترتيب الويب والمزايا الموجودة، ثم شغّل اختبارات الوحدة وLint.

## 5. حدود التحقّق

التسليم للكود والاختبارات، لا إثبات لتطبيق الإعدادات على جهاز فعلي. لم يُختبر العرض على هاتف أو محاكي، ولم تُرسل طلبات للراوتر. أبقِ البوابات مغلقة. إدخال WISP يدوي؛ المسح اللاسلكي غير منفّذ. لا تحفظ أسراراً أو تسجّلها، ولا تستنتج نجاح الكتابة من HTTP 200.

---

# Phase 4A handoff — 2026-12-28

## Goal and acceptance criteria

Deliver the gated Netis diagnostic/reboot tools and UI polish, verify in Gradle, then push the verified commit to `origin/main` using the user-specified Git.

## Completed changes

- Commit `32772d4` is on local `main`: documented Ping/Tracert forms and polling, 90-second reboot countdown and uptime verification, independently closed `@ToolsWrites` production gate, localized confirmation/results UI, updated login/panels/bottom navigation, and `docs/WORK_STATUS.md` evidence.
- New tests: `RouterToolsGatewayTest` (10 JVM) and `RouterToolsContentTest` (4 Compose). No live router requests were sent. The pre-existing untracked `AGENTS.md` and this handoff were not included in the commit.

## Checks and actual results

- RED: unit and Compose compilation failed on missing tools code as intended. GREEN: `testDebugUnitTest assembleDebugAndroidTest lintDebug --console=plain` succeeded; 203 tests, zero failures/errors/skips. Compose APK built; runtime tests not run because no device/AVD was available.
- `git status --short --branch` last showed `main...origin/main [ahead 1]`. GitHub push through `%LOCALAPPDATA%\Programs\@codebufffreebuff-desktop\resources\git\bin\git.exe` hung in `git-credential-manager`. The managed job was cancelled; the noninteractive retry refused to start while processes from the first attempt were still present. Remote push **not verified**.

## Remaining work and first action

1. Confirm the previous Git/GCM process tree has exited; verify whether `origin/main` already contains `32772d4`. If not, resolve the GitHub sign-in via the user’s credential manager, then push local `HEAD` to `refs/heads/main` and verify the remote commit. Do not force-push or duplicate a still-running push.
2. When an isolated Android emulator/device is available, run only `com.qusay.netiscontroller.ui.RouterToolsContentTest` and verify the light/dark and RTL layout. Do not connect to the live router or uninstall the user’s app without permission.

## Constraints and lessons learned

Main session only, zero subagents, no context compaction. Stopped at the 65-tool cap. Keep all production write gates closed. Compose compilation is not runtime verification. `GIT_TERMINAL_PROMPT=0` alone did not prevent GCM from waiting for interactive authentication.

---

# Phase 3B handoff — 2026-12-28

## Goal and acceptance criteria

Ship the Netis-style Wi-Fi editor and documented main/guest planning without sending any live-router writes. Verify JVM and Compose tests separately.

## Completed changes

- Main Wi-Fi editor: `app/src/main/java/com/qusay/netiscontroller/ui/screens/wifi/WifiSettingsEditor.kt` and `WifiScreen.kt`, with AR/EN resources, SSID, password visibility, channel, enable toggle, masked review, and disconnect warning.
- `WifiSettings.kt` and `WifiOperationGateway.kt`: documented §3.7/§3.8 forms, baseline verification, one save, bounded polling and readback; the production Wi-Fi gate is closed independently of MAC, and guest editing is hidden. `NetisCgiClient` does not retry or follow redirects for `skk_set.cgi`.
- RED checkpoint `8fffa1d` and GREEN `adca1519af89618766b1ac3104aaf8aeecb2ba14` were pushed to `origin/main` with the user-specified Git. `docs/WORK_STATUS.md` documents verification and remaining work. The pre-existing untracked `AGENTS.md` was not staged.

## Checks and actual results

- TDD RED: unit/Compose targets intentionally failed to compile on missing editor/planner/gateway; the loopback-only regression also failed before the HTTP resend guard was implemented.
- `gradlew.bat testDebugUnitTest assembleDebugAndroidTest --offline --console=plain`: BUILD SUCCESSFUL; 193 JVM tests, zero failures/errors/skips (12 new Wi-Fi JVM tests); the test APK assembled with 3 new Compose tests. `lintDebug` also passed.
- `adb devices` had no devices; emulator AVD discovery had no usable entries. The Android Compose tests were not run on a device. No request was sent to `192.168.1.1`.

## Remaining work and first action

1. When an isolated Android device or emulator is available, run only `com.qusay.netiscontroller.ui.WifiSettingsEditorTest` and document its actual runtime result. It uses a fake UI callback, never a router. Do not uninstall the user's existing app or clear their data without permission.
2. Do not activate either real Wi-Fi write gate without the separately approved device-verification process. Do not activate the guest write gate together with the main Wi-Fi gate.

## Constraints

Work in the main session, no subagents and no context compaction. The later tool-call limit is 55; this local note is the handoff at the cap. Do not send a write to `192.168.1.1`. Use only documented write fields, never log or persist Wi-Fi credentials, and do not treat a compiled Compose test or HTTP 200 as success evidence.

---

# Phase 4B + 5.1 handoff - 2026-12-28

## Goal and acceptance criteria
Add read-only periodic device and estimated daily-usage alerts, check AR/EN, run unit tests and lint, and verify the push.

## Completed changes
Commit 72a2897: MonitoringScheduler, MonitoringWorker, RouterRepository.refreshDevicesInBackground, MonitoringSettings, locale resources, and docs/WORK_STATUS.md. The opt-in worker uses an active session and only checks devices on its original direct LAN. Usage alerts use stored foreground samples; no background estimates.

## Checks and actual results
Previous baseline 32772d4 matched origin/main at the start. RED failed compilation on intended missing monitoring symbols. GREEN: testDebugUnitTest lintDebug --offline --console=plain passed; 208 tests, zero failures/errors/skips; lint zero errors and 99 warnings; 316 AR/EN keys matched; Hilt worker bindings generated. No on-device run.
Verified directly: origin/main and local main both point to 72a28977f7147b01811be408e392bc81cee270b9.

## Remaining work and first action
On an isolated emulator with a fake gateway, verify notification delivery, cancellation and deduplication, plus light/dark and RTL. Remaining Phase 5 release gates are separate.

## Constraints and lessons learned
No network request to 192.168.1.1, no production write gate changes, no subagents or context compaction. This handoff is local. The configured GCM fallback points to a nonexistent path; no credential store was changed.

---

# جرد لوحة Netis WF2409E مقابل واجهات التطبيق — 2026-12-28

## 1. الهدف وحدود التغطية

جرد كل ما وثّقته [وثيقة الراوتر:1–358](<../../docs/router-api.md#L1-L358>) للـ`WF2409E-V4.0.1.4296`، وتصنيف ما يظهر في التطبيق، وما يعمل مساره برمجياً ضمن الواجهة، وما ينقصه. التغطية تشمل **36 وحدة مسجلة في قائمة هذا الإصدار: 29 ظاهرة و7 مخفية**، إضافة إلى الروابط العليا، المصادقة، وأوامر وحقول الويب المذكورة خارج قائمة الوحدات. هذا **جرد للوثيقة** وليس إثباتاً أن كل خيار محتمل في كل إصدار Firmware موثّق. «قراءة حيّة» و«أمر من JS» أدناه هما مستوى الدليل في الوثيقة، لا فحص جديد. وجود زر مربوط لا يعني أن الكتابة مفعّلة في النسخة المثبّتة أو ناجحة على الجهاز.

## 2. الشاشات الحالية وما يقابلها من الويب

مسار التطبيق: Login خارج التنقّل الداخلي؛ بعده `devices` (البداية)، `usage`، `settings`؛ تفاصيل `device/{mac}`؛ وتحت `settings/`: `router-info`، `wifi`، `network`، `router-tools`. المصدر: [RouterApp.kt:157–183](<../../app/src/main/java/com/qusay/netiscontroller/ui/screens/RouterApp.kt#L157-L183>) و[RouterApp.kt:225–317](<../../app/src/main/java/com/qusay/netiscontroller/ui/screens/RouterApp.kt#L225-L317>).

| القسم | المقابل الموجود في الواجهة | دليل التطبيق |
|---|---|---|
| Status / الرئيسية / `router_info` | الحالة والسرعة اللحظية **المجمّعة التقديرية** (`conn_speed`)، وموديل/Firmware واسم الجهاز ومدة التشغيل وCPU/RAM و`wireless_rate` و`flash`، وبعض حالة WAN/LAN وDNS ووقت الراوتر. مقابلات القراءة `base`/`routerState`/`routerInfo`. | [DashboardScreen.kt:53–110](<../../app/src/main/java/com/qusay/netiscontroller/ui/screens/DashboardScreen.kt#L53-L110>)، [RouterInfoScreen.kt:48–97](<../../app/src/main/java/com/qusay/netiscontroller/ui/screens/settings/RouterInfoScreen.kt#L48-L97>) |
| `host_list` / الأجهزة | بحث، اسم المضيف أو الاسم المحلي وIP وMAC وحالة Online/Offline/Stale؛ في التفاصيل نوع الاتصال وSSID وRSSI وعدّادات الحزم TX/RX عند توفرها. أول/آخر ظهور، تسمية وتصنيف وأيقونة وتنبيه MAC عشوائي: محليّة وليست إعدادات بالراوتر. القراءة من `routerState.arpList` و`wlan.apLinkList`؛ ليست شاشة عقود DHCP. | [DevicesTabScreen.kt:96–155](<../../app/src/main/java/com/qusay/netiscontroller/ui/screens/devices/DevicesTabScreen.kt#L96-L155>)، [DeviceDetailScreen.kt:99–137](<../../app/src/main/java/com/qusay/netiscontroller/ui/screens/devices/DeviceDetailScreen.kt#L99-L137>) |
| `host_list` / MAC Filter | حظر/فك حظر جهاز من **قائمة الأجهزة** بتأكيد وفي وضع Blacklist فقط؛ التنفيذ مربوط بالمخطّط والمنفّذ ويحدّث الفلتر بعد نجاح العملية. المقابل `macFilterList=add`/`del` لقاعدة منع. أزرار التفاصيل موجودة شكلياً لكن الدوال الافتراضية فارغة ولا تمرَّر لها إجراءات في مسار التنقّل الحالي. | [DevicesTabScreen.kt:146–194](<../../app/src/main/java/com/qusay/netiscontroller/ui/screens/devices/DevicesTabScreen.kt#L146-L194>)، [DevicesTabViewModel.kt:59–84](<../../app/src/main/java/com/qusay/netiscontroller/ui/screens/devices/DevicesTabViewModel.kt#L59-L84>)، [DeviceDetailScreen.kt:54–83](<../../app/src/main/java/com/qusay/netiscontroller/ui/screens/devices/DeviceDetailScreen.kt#L54-L83>) |
| `wlan_setup` | للشبكة الرئيسية 2.4 GHz: عرض SSID والتفعيل والإخفاء ونوع التشفير وWireless Mode وعرض القناة والقناة المختارة والفعلية. محرّر مربوط لـSSID، والتفعيل، والقناة Auto/1–13، و**كلمة مرور Wi‑Fi جديدة للشبكة المؤمّنة**؛ يتطلب إدخالها للمراجعة عند تحرير شبكة مؤمّنة. لا يعرض كلمة المرور الحالية ولا يغيّر نوع التشفير. الحفظ مشروط بالاتصال وبوابة `WifiWrites`؛ المقابل الموثّق `app=base&wl_base_set=save`. | [WifiScreen.kt:46–67](<../../app/src/main/java/com/qusay/netiscontroller/ui/screens/wifi/WifiScreen.kt#L46-L67>)، [WifiScreen.kt:97–127](<../../app/src/main/java/com/qusay/netiscontroller/ui/screens/wifi/WifiScreen.kt#L97-L127>)، [WifiSettingsEditor.kt:75–143](<../../app/src/main/java/com/qusay/netiscontroller/ui/screens/wifi/WifiSettingsEditor.kt#L75-L143>)، [SettingsViewModel.kt:23–53](<../../app/src/main/java/com/qusay/netiscontroller/ui/screens/settings/SettingsViewModel.kt#L23-L53>) |
| `multiple_ssid` / `wps` / `rf_power` | قراءة فقط: SSID وحالة التفعيل لكل فتحة ضيف ظاهرة، حالة WPS، ونسبة RF Power؛ وقائمة عملاء Wi‑Fi وعددهم وRSSI من `wlan`. | [WifiScreen.kt:113–158](<../../app/src/main/java/com/qusay/netiscontroller/ui/screens/wifi/WifiScreen.kt#L113-L158>)، [WifiScreen.kt:184–199](<../../app/src/main/java/com/qusay/netiscontroller/ui/screens/wifi/WifiScreen.kt#L184-L199>) |
| `wan_setup` / `lan_setup` / DHCP / `time_setting` | قراءة فقط: اتصال WAN وIP وGateway وMAC وDNS؛ LAN IP وقناع LAN وقيمة DHCP الخام ونطاقه ومدته وSTP وDomain Name؛ حالة NTP والخادم والمنطقة ووقت الراوتر. القراءة `wan_lan` و`time`. | [NetworkScreen.kt:40–110](<../../app/src/main/java/com/qusay/netiscontroller/ui/screens/settings/NetworkScreen.kt#L40-L110>) |
| `diagnose` / `restart` | أدوات Ping وTracert: هدف، بدء/إيقاف، متابعة نتائج، نسخ ومسح عرض النتائج محلياً. إعادة تشغيل فورية: تأكيد وعدّ تنازلي وحالة نتيجة. مسارا التشغيل مربوطان لكن مشروطان بـ`gateway.canWrite`؛ لم يُختبرا على الراوتر في هذه الجلسة. `restart` مخفي في قائمة الويب على هذه الوحدة لا في مسار التطبيق. | [RouterToolsScreen.kt:101–225](<../../app/src/main/java/com/qusay/netiscontroller/ui/screens/tools/RouterToolsScreen.kt#L101-L225>)، [RouterToolsViewModel.kt:33–111](<../../app/src/main/java/com/qusay/netiscontroller/ui/screens/tools/RouterToolsViewModel.kt#L33-L111>) |
| Login / Logout | دخول بكلمة إدارة فقط، عرض المضيف والموديل والنسخة وتغيير المضيف، إظهار/إخفاء الإدخال، خيار التذكّر، وحالتا انتهاء الجلسة وطلب التعيين الأول. تسجيل خروج عادي أو مع نسيان كلمة المرور. التعيين الأول **تنبيه وإعادة محاولة فقط**. | [LoginScreen.kt:129–273](<../../app/src/main/java/com/qusay/netiscontroller/ui/screens/LoginScreen.kt#L129-L273>)، [SettingsScreen.kt:59–77](<../../app/src/main/java/com/qusay/netiscontroller/ui/screens/settings/SettingsScreen.kt#L59-L77>) |
| وظائف التطبيق المحلية | Usage مجمّع تقديري: مدد 7/30/60 أو مخصّصة ودورة فواتير، وتصدير CSV/PDF؛ إعدادات مراقبة خلفية وإشعارات أجهزة جديدة وحد استهلاك يومي. ليست أوامر في لوحة الراوتر. | [UsageViewModel.kt:57–76](<../../app/src/main/java/com/qusay/netiscontroller/ui/screens/usage/UsageViewModel.kt#L57-L76>)، [ExportSection.kt:35–45](<../../app/src/main/java/com/qusay/netiscontroller/ui/screens/export/ExportSection.kt#L35-L45>)، [MonitoringSettings.kt:53–85](<../../app/src/main/java/com/qusay/netiscontroller/ui/screens/settings/MonitoringSettings.kt#L53-L85>) |

## 3. خريطة الويب والفجوات بالتفصيل

أسماء الوحدات وحالتها من [router-api.md:161–176](<../../docs/router-api.md#L161-L176>):

| القائمة | ظاهرة (T) | مخفية (F) |
|---|---|---|
| `index.html` | `host_list`, `wlan_setup`, `lan_setup`, `wan_setup` | — |
| `network.html` | `rf_power`, `multiple_ssid`, `iptv`, `wps`, `mesh`, `ip_mac_binding`, `wlan_mode`, `developer` | `bridge` |
| `application.html` | `port_mapping`, `ddns`, `remote_access`, `igmp`, `qos`, `vpn`, `access_control` | `tr069`, `openvpn_client`, `openvpn_server`, `network_mode_4g`, `sms` |
| `system.html` | `password`, `watch_dog`, `schedule_setting`, `time_setting`, `reset`, `upgrade`, `backup`, `dial_up_log`, `diagnose`, `router_info` | `restart` |

كل وحدة تقابل `<id>.html` و`js_<id>.js`. الرأس يذكر `sms.html` و`phone_control_router.html` كروابط مطفأة/شرطية، ويدعم تبديل لغة الويب (`switch_language=true`، ملفات EN/AR). لا تظهر وجهات مقابلة لها في التطبيق. الصفحة العليا الواحدة لا تعني ميزة مستقلة إذا كانت تجمع وحدات الجدول.

**طريقة قراءة الأوامر:** `GET app=…` أدناه تسمية لعملية القراءة؛ وسيلة النقل فعلياً `POST /cgi-bin/skk_get.cgi` مع `mode_name=skk_get&wl_link=0&app=…`. أوامر التعديل، ما لم يُذكر خلاف ذلك، تتجه بـ`POST` إلى `/cgi-bin/skk_set.cgi`؛ الأشكال العامة أو حقول الرد لا تثبت طلب كتابة للوحدات التي لا تفصّلها الوثيقة. مسار النتيجة `POST /cgi-bin/result.cgi` عند `SETTING`؛ `SUCCESS` هو النجاح وفق البروتوكول، وليس HTTP 200 وحده، ثم إعادة قراءة الحالة حيث أمكن. `LOCK` يعني الراوتر مشغول. تسجيل الدخول بـ`POST /cgi-bin/login.cgi` و`password=Base64(UTF-8)` بلا اسم مستخدم، والخروج بـ`POST /cgi-bin/login_exit.cgi` و`app=exit&wl_link=0` بلا `mode_name`. HTTP فقط؛ Base64 ليست تشفيراً. راجع [router-api.md:15–85](<../../docs/router-api.md#L15-L85>).

| الويب / الوحدة | الفجوة في التطبيق، ومسار القراءة أو الأمر المتاح بالدليل |
|---|---|
| Status / `router_info.html` | جزئي: غير معروضة تفاصيل WAN مثل القناع وعناوين WAN الإضافية وIPv6، وIPv6 LAN وبعض حقول حالة LAN (مثل Gateway)، وبقية `routerInfo` مثل `wire_rate` وقوائم القنوات. الهوية الخام (`vender`, `opMode`, `appFlags` وغيرها) جاهزة في الرد بحسب الوثيقة وليست كلها عناصر ضبط. القراءة: `routerState` / `routerInfo` / `base`. [الدليل:99–114](<../../docs/router-api.md#L99-L114>) |
| `host_list.html` | قائمة الأجهزة موجودة لكن ليست عارضاً مستقلاً لتبويب Blacklist بكل سجلاته ولا لمؤشرات وحدود QoS لكل عميل؛ الفلتر من `routerState`/`filter`، والحدود من `routerState.arpList` و`qos`. أزرار التفاصيل غير مربوطة. [الدليل:103–109](<../../docs/router-api.md#L103-L109>)، [الدليل:197–230](<../../docs/router-api.md#L197-L230>) |
| `wan_setup.html` — IPv4/IPv6 وWAN DNS | مفقود محرر نوع/وضع WAN وإعداد عنوان IP/قناع/Gateway وDNS، ومعلمات DHCP/اسم المضيف وPPP وMTU وVLAN وما يظهر من حقول NAPT/QoS/IGMP/Route وIPv6 في `wan[]`. GET `wan_lan`؛ GET `wan` فارغ. SET `app=wan&wan=mod&id=1&ifIndex=1&wanType=…`؛ تفاصيل النموذج الطويل محالة إلى `js_wan_setup.js:400–470`، ووجود الحقل لا يثبت تحكماً أو أمراً مستقلاً. `route` ليس دليلاً على جدول Static Routing. [الدليل:132–136](<../../docs/router-api.md#L132-L136>)، [الدليل:281–282](<../../docs/router-api.md#L281-L282>) |
| MAC Clone / ضمن بيانات WAN/LAN | عرض WAN MAC فقط، لا استنساخه. GET `wan_lan` يرجع `macClone`, `nic0Addr`, `nic1Addr`؛ لا توثيق لصفحة أو أمر حفظ مستقل للاستنساخ. [الدليل:132–136](<../../docs/router-api.md#L132-L136>) |
| `lan_setup.html` — LAN/DHCP وIPv6 LAN | مفقود حفظ `lanIpAddr`, `lanSubMask`, `dhcpEnabled` (bits), `dhcpClientStart/End`, `dhcpLeaseTime`, `lanAutoDns` عبر `app=lan&lan_ip_set=save`؛ الحفظ يعيد تشغيل الراوتر بحسب JS. حقول `lanDns1/2`, `lanDefGw`, `stpEnabled`, `deviceName`, `domainName` موجودة في القراءة ولا يوجد في الوثيقة نموذج حفظ مستقل لها. أمر IPv6 مذكور باسم `app=ipv6_lan` بلا نموذج كامل. قراءة `wan_lan`؛ GET `lan` فارغ. [الدليل:132–136](<../../docs/router-api.md#L132-L136>)، [الدليل:277–283](<../../docs/router-api.md#L277-L283>) |
| DHCP Clients / Address Reservation / `ip_mac_binding.html` | لا شاشة DHCP مخصصة ولا عرض/إدارة الحجوزات وربط IP/MAC. GET `dhcpInfo` مثبت ويشمل `dhcpRsvdIpList`؛ `address_reservation` (GET فارغ) و`ip_mac_binding` مذكوران في JS، بلا حقول كتابة موثقة. [الدليل:167–174](<../../docs/router-api.md#L167-L174>)، [الدليل:285–287](<../../docs/router-api.md#L285-L287>) |
| `wlan_setup.html` — تعديل Wi‑Fi الرئيسي المتبقي | لا تغيير لنوع التشفير (`encrypt=0/2/4/6`)، إظهار/إخفاء SSID (`broadSSID=0` ظاهر، `1` مخفي)، `wlanBand` ‏(b/g/n وخلطاتها)، أو `channelWidth` ‏(20/40 MHz). كلها في نموذج `app=base&wl_base_set=save` مع `wscConfigured`, `wl_idx`, `wlanEnabled`, `ssid`, `channel` و`wpaPsk` عند التأمين. GET `wlan`. [الدليل:232–243](<../../docs/router-api.md#L232-L243>) |
| `multiple_ssid.html` — Guest | لا محرر للفتحات 1–4: تفعيل/تعطيل، اسم SSID، التشفير/كلمة المرور، إخفاء/إظهار. SET `app=multiple_ssid&multiple_ssid_set=save` مع `wl_idx`, `wlanMacAddr`, `ssid`, `wlanEnabled`, `encrypt`, `wpaPsk` عند الحاجة، `broadSSID`, `access=0`, `multiple_sele=1`. القراءة من `wlan` لا `multiple_ssid`. [الدليل:116–126](<../../docs/router-api.md#L116-L126>)، [الدليل:245–252](<../../docs/router-api.md#L245-L252>) |
| `wps.html` | الحالة فقط. SET التفعيل `mode_name=skk_set&wps_set=ap&wscEnabled=…&wl_link=0` بلا `app`؛ PBC `wps_set=ap&wps_mode=pbc&app=wps&wl_link=0` بلا `mode_name`؛ PIN جديد `mode_name=skk_set&wps_set=mkpin&wl_link=0` بلا `app`/`wl_idx`. القراءة `wlan`؛ PIN سرّ وPBC بلا read-back لحالة الاقتران. تفاصيل §3.9 هي المرجع؛ وصف PIN المختصر في §5 متعارض معها. [الدليل:254–258](<../../docs/router-api.md#L254-L258>) |
| `rf_power.html` / `developer.html` | RF قراءة فقط؛ التعديل `app=advance&multiple_ssid_set=save&rfPower=…&wl_idx=…`. لا محرر إعدادات متقدمة: `fragThreshold`, `rtsThreshold`, `regDomain`, `preambleType`, `aggregation`, `blockRelay`, `shortGI`, `wmm`, `protection` عبر `app=advance&wl_advance_set=save&wl_idx=…`. القراءة `wlan`. بقية مفاتيح الرد المذكورة مثل WEP وWDS وMesh و802.1X وBeacon/DTIM لا تُحسب أوامر واجهة مستقلة بمجرد ظهورها في الرد. [الدليل:116–126](<../../docs/router-api.md#L116-L126>)، [الدليل:277–280](<../../docs/router-api.md#L277-L280>) |
| `iptv.html` / `mesh.html` / `wlan_mode.html` / `bridge.html` | لا واجهات مقابلة. IPTV/VLAN/وضع المنافذ: GET `iptv` واسم `app=iptv` في JS بلا نموذج كتابة. EasyMesh: GET الصفحة بلا `app=`؛ GET `easymesh` العادي فارغ، و`easymesh` اسم مُشار إليه دون نموذج تعديل. وضع الشبكة/المكرر: GET `mode`، ومسح AP عبر `/cgi-bin/skk_survey.cgi` (`survey`)؛ لا نموذج حفظ موثّق للوضع. Bridge مخفي، مرجع JS `bridge` فقط. لا صفحة/أمر WDS مستقل مثبت رغم حقول `wds*`. [الدليل:149–150](<../../docs/router-api.md#L149-L150>)، [الدليل:165–174](<../../docs/router-api.md#L165-L174>)، [الدليل:285–287](<../../docs/router-api.md#L285-L287>) |
| `port_mapping.html` / Virtual Server / DMZ | لا عرض أو إدارة Port Forwarding/Virtual Server وDMZ؛ GET `portMapping` يشمل `portFw*`, `dmzEnabled`, `dmzHost`؛ مراجع JS `portMapping`, `virtual`, `dmz` بلا نماذج كتابة كاملة. لا صفحة/أمر Port Triggering مثبت في الوثيقة. [الدليل:169–174](<../../docs/router-api.md#L169-L174>)، [الدليل:285–287](<../../docs/router-api.md#L285-L287>) |
| UPnP | لا قراءة ظاهرة ولا تبديل؛ GET `wlan.upnpEnabled` (GET `upnp` فارغ)، SET `app=upnp&upnp_set=save&upnpEnabled=…`. [الدليل:116–117](<../../docs/router-api.md#L116-L117>)، [الدليل:277–281](<../../docs/router-api.md#L277-L281>) |
| `ddns.html` / `remote_access.html` | لا شاشتان. GET `ddns` (يتضمن سرّاً)؛ GET `remoteACL` للوصول عبر FTP/TR069/HTTP/HTTPS/PING/SSH؛ GET `remote_access` فارغ. مراجع `ddns`, `remoteACL`, `remote_access` بالـJS بلا نماذج كتابة كاملة. [الدليل:169–174](<../../docs/router-api.md#L169-L174>)، [الدليل:285–287](<../../docs/router-api.md#L285-L287>) |
| `igmp.html` / `vpn.html` | لا تحكم أو عرض لـIGMP Proxy/Snooping أو VPN passthrough؛ GET `igmp` و`vpn` مثبتان، والاسمان مذكوران في JS دون نماذج كتابة كاملة. Tailscale للوصول للتطبيق ليس VPN passthrough في الراوتر. [الدليل:169–176](<../../docs/router-api.md#L169-L176>)، [الدليل:285–287](<../../docs/router-api.md#L285-L287>) |
| `qos.html` / Bandwidth Control | لا عرض/محرر لإعداد QoS العام أو حدود الأجهزة؛ وجود `refreshQos()` بلا شاشة ليس تغطية. GET `qos`؛ SET `app=qos&qos_arg_set=save` مع `qosEnabled`, `qosSpeed_up/down`؛ القواعد `qosList=add/mod/del/del_all` مع MAC/معرّف/تعليق و`rate_*`/`ceil_*` حسب العملية. القيم Mbps، و0 بلا حد وفق الوثيقة. [الدليل:142–144](<../../docs/router-api.md#L142-L144>)، [الدليل:223–230](<../../docs/router-api.md#L223-L230>) |
| `access_control.html` — MAC | الموجود حظر وفك فرديان فقط؛ ينقص تفعيل الفلتر والوضع Whitelist/Blacklist، وعرض وإدارة كل القواعد (سماح/منع/تعليق/يوم/وقت، تعديل ومسح الكل). GET `filter`؛ SET `app=mac_filter&mac_filter_arg_set=save&macFilterEnabled=…&macFilterMode=…`، و`macFilterList=add/mod/del/del_all` (`macFilterList_set=del_all` في المسح العام). `rule=0` منع/`1` سماح؛ نمط `0` Whitelist/`1` Blacklist؛ `day` bitmask و`time` توقيت القاعدة، ليس مؤقّت فك حظر تلقائي. [الدليل:138–140](<../../docs/router-api.md#L138-L140>)، [الدليل:197–221](<../../docs/router-api.md#L197-L221>) |
| `access_control.html` — IP/IPv6/URL أو Domain/DNS Filter | لا واجهات. GET `filter` لـ`ipFilter*`, `ipv6Filter*`, `urlFilter*`. الوثيقة تثبت التفعيل ونمط Whitelist/Blacklist في HTML، وتذكر نمط `del_all` المماثل، لكن لا تسرد حمولة حفظ/تعديل كاملة لكل نوع. DNS Filter هون اسم في خيارات فلترة الدومينات، غير خادم DNS ضمن WAN/LAN. [الدليل:138–140](<../../docs/router-api.md#L138-L140>)، [الدليل:214–221](<../../docs/router-api.md#L214-L221>) |
| `tr069.html`, `openvpn_client.html`, `openvpn_server.html`, `network_mode_4g.html`, `sms.html` | مخفية ولا واجهات مقابلة. GET `tr069` حيّ ويحتوي حقول اعتماد حساسة؛ `ovpn` و`modem` GET فارغان ومذكوران في JS؛ لا حمولة كتابة كاملة، ولا أمر SMS مثبت. `diagnose_at` تشخيص مودم مخفي بلا وحدة قائمة، لا تضيفه. `phone_control_router.html` رابط شرطي/مطفأ بلا أمر مثبت. [الدليل:161–176](<../../docs/router-api.md#L161-L176>)، [الدليل:263–264](<../../docs/router-api.md#L263-L264>)، [الدليل:285–287](<../../docs/router-api.md#L285-L287>) |
| `password.html` / التعيين الأول على `login.html` | لا تغيير لكلمة إدارة الراوتر ولا إكمال التعيين الأول ضمن التطبيق. SET `app=passwd&passwd_set=passwd_set` مع `password` و`new_pwd_confirm` مرمّزين بـBase64 (وليس مشفّرين) و`wl_link=0`؛ يعود إلى صفحة الدخول. شرط أول تعيين `base.passwd == 0`. هذا غير كلمة مرور Wi‑Fi وغير تخزين كلمة الدخول محلياً. [الدليل:67–75](<../../docs/router-api.md#L67-L75>)، [الدليل:266–267](<../../docs/router-api.md#L266-L267>) |
| `watch_dog.html` / `schedule_setting.html` | لا شاشة Ping Watchdog أو الجداول. GET `pingWatchdog` (يتضمن `pingWdogEnable`)، ومراجع `pingWatchdog`/`watchdog` بلا نموذج حفظ كامل. GET `rebootSchedule`؛ مراجع الكتابة `app=schedule` لقائمة `scheduleList` (إضافة/تعديل/حذف؛ `comment` Base64 و`day,time,type`)، و`app=rebootSchedule`، و`app=wifi` مع `scheduleRuleArray`؛ هذه جداول إعادة تشغيل/Wi‑Fi/مكرر، وليست جدولة لفك حظر جهاز. GET `schedule` فارغ. [الدليل:170–174](<../../docs/router-api.md#L170-L174>)، [الدليل:283–287](<../../docs/router-api.md#L283-L287>) |
| `time_setting.html` | لا حفظ لـNTP أو المنطقة أو الوقت اليدوي. GET `time`؛ SET `app=sys_time&time_set=1` مع `ntpEnabled`: عند التفعيل `ntpTimeZone` Base64 (إزاحة GMT معكوسة وفق الوثيقة)؛ عند إيقافه `date,date2,date3,time,time2,time3`. `ntpServIp` مقروء، لا حقل تحرير خادم ضمن الحمولة المثبتة. [الدليل:146–147](<../../docs/router-api.md#L146-L147>)، [الدليل:269–275](<../../docs/router-api.md#L269-L275>) |
| `dial_up_log.html` — Syslog | لا عارض سجل؛ `refreshSysLog()` وحدها ليست شاشة. GET `sys_log` يرجع `sys_log_list[id,time,msg]`؛ لا أوامر حذف/تصدير لسجل الراوتر موثّقة. [الدليل:152–153](<../../docs/router-api.md#L152-L153>)، [SettingsViewModel.kt:60–66](<../../app/src/main/java/com/qusay/netiscontroller/ui/screens/settings/SettingsViewModel.kt#L60-L66>) |
| `restart.html` / `diagnose.html` | **مغطّى من حيث مسار الواجهة**، مع بوابة تشغيل. Restart: `app=reboot&reboot_set=1` مع `mode_name`/`wl_link`؛ عدّ الويب 90 ثانية. Diagnostics: `app=diagnostic&tools_set=1/0&type=1/2&IpAddr=…&wl_link=0` بلا `mode_name`؛ GET `diagnostic` للنتائج، 1=Ping و2=Tracert. الجدولة وWatchdog ليسا جزءاً من هاتين الميزتين. [الدليل:158–159](<../../docs/router-api.md#L158-L159>)، [الدليل:260–264](<../../docs/router-api.md#L260-L264>) |
| `reset.html`, `upgrade.html`, `backup.html` | غير موجودة **عمداً** حسب تصنيف المنتج: Factory Reset (صفحة مثبتة؛ الأمر غير مفصّل)، Firmware Upgrade (GET `upgrade` لحقول `autoUpdate,curr_ver,new_ver`؛ `upload_fw.cgi` و`app=update`/`update.cgi`)، Backup/Restore (`upload_config.cgi` للاستعادة، ومسار تنزيل النسخة غير مفصّل). عرض نسخة Firmware الحالية موجود، لا عرض حالة التحديث أو التحكم فيه. [الدليل:170–176](<../../docs/router-api.md#L170-L176>)، [الدليل:284–284](<../../docs/router-api.md#L284) |

غير مثبتة كصفحة/أمر: Static Routing، Port Triggering، MAC Clone مستقل، WDS مستقل. غير مدعوم بحسب مصفوفة الوثيقة: 5 GHz/WPA3 على هذه الوحدة، قياس سرعة Internet مستقل في الراوتر، حرارة/ألياف/DSL/SNR، مدة الاتصال وسرعة الرابط والاستهلاك بالبايت لكل عميل، وتقسيم `conn_speed` لتنزيل ورفع. أعمال التطبيق المحلية المقترحة مثل مؤقّت فك الحظر، سجل إجراءات الحظر/التحقق المخصص وLearn Mode غير مثبتة كشاشات في المسارات الحالية، وليست ميزات Firmware. لا تخزّن أسرار PSK/WPS/PPP/DDNS/TR‑069 أو سجل النظام. [الدليل:302–349](<../../docs/router-api.md#L302-L349>)

## 4. جاهزية الميزتين والعمل بعد الموافقة

1. **التذكّر المشفّر والدخول التلقائي — واجهة جزئية، التنفيذ غير مثبت في هذا النطاق.** خيار التذكّر موجود ومحدّد افتراضياً في `LoginScreen` بحالة محلية، يمرّر مع كلمة المرور إلى `AppViewModel.login` ثم `repo.login(password, remember)`. يوجد `AppUiState.rememberPassword` آتٍ من التفضيلات لكنه غير موصول بالحالة الابتدائية لمربّع الخيار، و`repo.start()` يُطلب عند البدء أو إعادة المحاولة دون أن يثبت ذلك إعادة المصادقة، أو التشفير، أو ربط السرّ بالمضيف. بعد الموافقة فقط: فحص طبقة الجلسة والتفضيلات والتخزين؛ استخدام تخزين مشفّر بمفتاح Android Keystore إذا لم يكن موجوداً؛ التحقق من فتح التطبيق مجدداً، انتهاء الجلسة، المضيف المختلف، التعطيل والخروج والنسيان، وفشل كلمة المرور. تشفير التخزين لا يغيّر أن نقل Firmware هو HTTP. المصادر: [LoginScreen.kt:78–80](<../../app/src/main/java/com/qusay/netiscontroller/ui/screens/LoginScreen.kt#L78-L80>)، [RouterApp.kt:172–183](<../../app/src/main/java/com/qusay/netiscontroller/ui/screens/RouterApp.kt#L172-L183>)، [AppViewModel.kt:48–111](<../../app/src/main/java/com/qusay/netiscontroller/ui/AppViewModel.kt#L48-L111>)، [AppViewModel.kt:144–149](<../../app/src/main/java/com/qusay/netiscontroller/ui/AppViewModel.kt#L144-L149>).
2. **اللغة والمظهر — أساس UI موجود، الاختيار اليدوي غير موجود.** نصوص تستخدم `stringResource` وبعض العناصر تراعي RTL؛ لا مُبدّل لغة في التنقّل المراجع، ولا تحقق من اكتمال موارد العربية/الإنجليزية أو إعدادات RTL خارج النطاق. يوجد Day/Night والاختيار بالمظهر النظامي `isSystemInDarkTheme()` فقط؛ لا إعداد يدوي محفوظ فاتح/داكن. بعد الموافقة فقط: فحص الموارد وإعدادات Locale، وإضافة اختيار لغة ومظهر محفوظين (اتباع النظام خيار قابل للنقاش)، والتحقق من RTL وتطبيق الاختيارات في الدخول وبعده وعند إعادة الفتح. المصادر: [Theme.kt:14–52](<../../app/src/main/java/com/qusay/netiscontroller/ui/theme/Theme.kt#L14-L52>)، [StateComponents.kt:90–98](<../../app/src/main/java/com/qusay/netiscontroller/ui/components/StateComponents.kt#L90-L98>)، [SettingsScreen.kt:54–77](<../../app/src/main/java/com/qusay/netiscontroller/ui/screens/settings/SettingsScreen.kt#L54-L77>).

## 5. التحقق وحالة التسليم

- المراجعة كانت ثابتة للوثيقة المحددة والتنقّل وملفات الواجهة ذات الصلة؛ لم يُفحص المستودع/مخزن الاعتماد أو ملفات موارد التطبيق أو JavaScript الراوتر خارج الوثيقة. لا بناء، لا تشغيل تطبيق، لا اتصال أو تعديل للراوتر، ولا ادّعاء نجاح لأي كتابة على الجهاز. `§3` يصف الأوامر المستخرجة من JS؛ `§6` يؤجل تحقق الكتابة على الجهاز. لا تُنفذ أوامر الإعدادات عالية الأثر ولا تتجاوز بوابات الكتابة.
- الجلسة الرئيسية فقط، بلا Subagents وبلا ضغط سياق. التغيير الوحيد إضافة هذا القسم إلى ملف التسليم مع إبقاء ما قبله.
- **الحالة: متوقف بانتظار مراجعة قصي وموافقته الصريحة. لا يبدأ تنفيذ أو فحص طبقات إضافية قبل الموافقة.**

---

# جرد الويب الحي من لوحة DeepSeek Harness اليمنى — 2026-12-28

**التقدّم: جزئي، مو 100%.** اشتغلت بـ`computer-use` على نفس جلسة الويب اللي سجّل قصي الدخول فيها داخل النافذة اليمنى، من دون Playwright أو نقل الكوكيز. ثبّتُّ أسماء الحقول والـIDs، التصحيحات، مراجع أوامر الـJS السابقة، والباقي غير المؤكّد تحت قسم **Full Web UI Live Audit & Missing Settings** في [وثيقة الراوتر](<../../docs/router-api.md#full-web-ui-live-audit--missing-settings>).

| المسار | نتيجة هالجولة |
|---|---|
| Home / `index.html` | الحالة وأربع بطاقات: Connected Clients، Wireless Settings، LAN، Internet. زر Restart **ظاهر في Home** رغم إخفاء الوحدة المستقلة من System. ما انضغط. |
| Connected Clients / `host_list.html` | رُصد تبويب Blacklist وأزرار Speed limit وBlacklist؛ ما انفتحت نماذج الإجراءات وما انضغطت الأزرار. تفاصيل التبويب لسه باقي. |
| Wireless Settings / `wlan_setup.html` | Wi‑Fi، SSID، Hidden network name، Security، Password، Mode، Channel Width، Channel، Save. الحقول تميّز العرض الموجود بالتطبيق عن التعديل الناقص. |
| LAN / `lan_setup.html` | IPv4 وIPv6. IPv4: IP/Mask، DHCP، بداية ونهاية النطاق، Lease Time ‏60–2592000 ثانية، DNS Auto/Manual. IPv6: IP address assignment method. حقول الاعتماد على اختيار Manual غير مفحوصة. |
| Internet / `wan_setup.html` | IPv4 وIPv6. Advanced settings تحت نموذج PPP فيه فعلاً **MAC address clone** وRouter MAC، مع MAC وMTU ‏576–1492 وDNS أساسي/ثانوي وServer name وAC name. IPv6 فيه نوع الاتصال وPrefix Authorization وDNS (Auto/Manual). أدوات الوصول ما كشفت قائمة أنواع WAN من دون اختيار؛ ما غيّرنا أي قيمة. |
| Network / `network.html` | رُصدت بطاقات Transmit Power وGuest network وIPTV وIP/MAC binding وOperation Mode وAdditional Settings، ونص WPS. اتفتحت وحدات `rf_power`, `multiple_ssid`, `iptv`, `wps`, `mesh` بنجاح. RF فيه Low/Middle/High محتملة التطبيق الفوري؛ Guest فيه SSID/Security؛ IPTV فيه IPTV state؛ WPS فيه حالة وRouter’s PIN وGET NEW PIN؛ EasyMesh فيه Network/Topology وCurrent Mode وWireless Networking Link وأزرار Save/WPS. لم تُنشر قيمة PIN أو يُستخدم أي إجراء. |
| الباقي | عند محاولة فتح `ip_mac_binding.html` رجعت اللوحة إلى `login.html`، والسبب ما اتثبت. بقي IP/MAC binding وOperation Mode وAdditional Settings وتفاصيل بعض التبويبات، وكل Application وSystem. زر ≡ غير معرّف لشجرة الوصول، والنموذج ما بيدعم لقطة CUA؛ استُخدمت الروابط الآمنة وشريط عنوان اللوحة نفسها. |

**مستوى الدليل:** 11 صفحة HTML authenticated (صفحتا فئة و9 صفحات وحدات)، مو 11 تبويب فرعي مكتمل. أسماء وحقول الواجهة من هالجولة؛ أوامر الشبكة من الجرد السابق، لا التقاط Network ولا إعادة إرسال أمر كتابة. ما انضغط Save/Apply/Delete/Restart ولا Clone أو Get New PIN أو أي خيار يبدّل ضبط. ما تغيّر كود التطبيق.

**أول خطوة للجلسة القادمة:** يفتح قصي نفس اللوحة ويسجّل الدخول بنفسه إذا لزم من دون مشاركة الكلمة؛ نبدأ من `ip_mac_binding.html` ونكمل Network ثم Application ثم System. لتوثيق الحقول الشرطية من دون لمس القيم، افحص HTML/JS المأذون أو اكتفِ بوسم «غير مثبت»؛ لا تغيّر WAN أو DHCP أو أي حقل لكشف خياراته. لا تبدأ تنفيذ قبل موافقة صريحة.

**ترتيب التنفيذ بعد الموافقة:** (1) Home/Status والأجهزة والـBlacklist، (2) Wi‑Fi وNetwork وDHCP والحجوزات ثم أدوات كتابة موثّقة ببوابات تأكيد منفصلة؛ أجّل WAN/MAC Clone وGuest وWPS لما يثبت مسارها، (3) Application بدءاً بعرض QoS وAccess Control ثم أدواتها بعد التحقق، ومتابعة Port Mapping وDDNS وRemote Access وIGMP/VPN حسب الدليل، (4) System: عارض Syslog والوقت، ثم إجراءات الوقت والتشخيص وإعادة التشغيل والجداول بعد موافقة واختبار منفصلين. استبعاد Factory Reset ورفع Firmware واستعادة الكونفيغ يضلّ ساري، (5) تحقق مستقل من حفظ كلمة الإدارة بمفتاح Android Keystore والدخول التلقائي لنفس الراوتر، والخروج/النسيان، ثم إضافة تفضيل اللغة العربية/الإنجليزية مع RTL والمظهر الفاتح/الداكن/النظام. هاي خطة فقط، مو تنفيذ.

---

# استكمال جرد HTML وJS بعد عودة الكهرباء — 2026-12-28

## الهدف والحالة

توثيق حقول وقيم خيارات وأوامر لوحة `WF2409E-V4.0.1.4296` حسب شجرة الويب، من المصدر المستلَم بعد مصادقة شرعية. **الجرد الكامل غير منجَز.** بهالجولة انقرا الملفّان المطلوبان فقط من المشروع؛ أدلة HTML/JS أدناه مرجعها [دليل الراوتر الحالي](<../../docs/router-api.md#full-web-ui-live-audit--missing-settings>) وليست استخلاصاً جديداً من الراوتر. وصف «لا عناصر قراءة متبقية» في §6 خاص بنتائج الجولة الأقدم، وليس اكتمال جرد الواجهة.

## شو ثبت وشو بقي، حسب شجرة الويب

| الفرع | المثبت من الوثيقة | المتبقي من المصدر |
|---|---|---|
| Home — `wlan_setup.html` | §3.7 يوثّق حفظ Wi‑Fi الرئيسي وخيارات التشفير والوضع وعرض القناة والقناة. | مطابقة كل حقول HTML وقيودها وتفرعات JS مع المصدر المباشر. |
| Home — `wan_setup.html`، ومعه `lan_setup.html` و`host_list.html` عند الحاجة | الحالة تُقرأ من `wan_lan`؛ شوهد إجراء MAC Clone داخل WAN PPP، وأزرار Speed limit وBlacklist في Clients. | جلب `wan_setup.html` و`js_wan_setup.js` صراحةً رغم غياب WAN عن قائمة الصفحات الـ25: قيم وتسميات **كل أنواع WAN IPv4 وIPv6** والحقول الشرطية وشكل كل طلب، وسلوك MAC Clone. راجع نماذج IPv6/DNS في LAN ونموذج Speed limit في Clients كمراجع مرتبطة، بلا تغيير أي اختيار. |
| Network — `rf_power.html`، `multiple_ssid.html`، `iptv.html`، `wps.html`، `mesh.html`، `ip_mac_binding.html`، `wlan_mode.html`، `developer.html` | §§3.8–3.9 و§3.14 توثّق ضيف وWPS وبعض Advanced/RF؛ §2.12 يذكر `iptv` و`dhcpInfo` وقراءة EasyMesh بلا `app=`. | قيم Low/Middle/High، خيارات الضيف وشروطها، VLAN/المنافذ في IPTV، خيارات EasyMesh وTopology، حقول/أوامر IP/MAC binding والحجوزات، أوضاع الشبكة وحقول Additional Settings. أول صفحة معلّقة من الجولة السابقة هي IP/MAC binding. |
| Application — `port_mapping.html`، `upnp.html`، `ddns.html`، `remote_access.html`، `igmp.html`، `qos.html`، `vpn.html`، `access_control.html` | §§2.5–2.6 و§2.12 تسمي قراءات الإعدادات؛ §3.6 يوثّق QoS العام وقواعد MAC بوحدة Mbps، و§3.14 أمر UPnP. موضع `upnp.html` في القائمة أو وجوده كصفحة مستقلة غير مثبت. | جرد Port Mapping/DMZ وDDNS وRemote Access وIGMP/VPN، والأوامر الدقيقة لكل نوع Access Control. في **QoS** افصل حدود الرفع والتنزيل لكل عميل (`ceil_up/down` و`rate_up/down` حيث يستخدمها المصدر) عن إجمالي الوصلة (`qosSpeed_up/down`). ثبّت معنى كل حقل، وما تعرضه واجهة QoS أو نموذج Clients، وأي حد أدنى/أقصى وتحقق JS من المصدر؛ لا تعتبر قيمة الضبط الحالية حداً مسموحاً. |
| System — `password.html`، `watch_dog.html`، `schedule_setting.html`، `time_setting.html`، `reset.html`، `upgrade.html`، `backup.html`، `dial_up_log.html` | §§3.12–3.14 توثّق كلمة الإدارة والوقت وبعض أسماء الجدولة والرفع؛ §2.9 يثبت بنية Syslog و§2.12 يذكر قراءات Watchdog/Upgrade. | كل خيارات Watchdog والجدولة والمنطقة الزمنية، حقول واجهات السجل والتحديث والنسخ، وأسماء المسارات/النماذج كما تظهر بالمصدر فقط. توثيق Reset/Restore/Upgrade ليس إذناً بتشغيلها أو إضافتها للتطبيق. |

## التحقق الفعلي بهالجولة

- Playwright قرأ الجذر بـ`GET` بلا اتباع التحويل؛ النتيجة `302` إلى صفحة الدخول، وتبويبه كان عند نموذج الدخول وفيه حقل غير معبّأ. لم يرسل طلب مصادقة أو طلب CGI، ولم يجلب دفعة صفحات أو ملفات JS محمية. لم تُرسل أوامر تغيير إعدادات، ولم تُكتب بيانات اعتماد في ملفات أو مخرجات. لم يتغيّر دليل الـAPI.

## أول خطوة عند الاستئناف

1. بعد عودة الكهرباء وطلب الاستئناف، استخدم جلسة Playwright مصادق عليها، أو خلّي صاحب الراوتر يعبّي حقل الدخول مباشرةً بالمستعرض حتى يعالجه السكربت في ذاكرته، بدون تمرير السر وسيطاً للأداة أو حفظه/تسجيله. إذا رجعت صفحة الدخول أو تعذّر التأكد من الجلسة، توقّف ولا تعتبر HTTP 200 بحد ذاته دليل وصول.
2. داخل نفس السكربت والجلسة، اجلب الصفحات الـ25 أعلاه والمصادر التابعة لها، ولا تنسَ `wan_setup.html` لـWAN. طابق هيكل القوائم مع `module_list.js` ونصوص الخيارات مع ملفات اللغة. اقرأ المصادر كنص خامل، وسجّل ملف ودالة دليل الحقول، القيم، الحالات الشرطية، وأي نقص؛ لا تُنفّذ JS المستخرج.
3. اسمح فقط بقراءة HTML/JS من نفس الأصل؛ لو صار لازم فحص استجابة قراءة حيّة، `skk_get.cgi` يستخدم HTTP `POST` رغم كونه قراءة. اعزل المصادقة عن قائمة طلبات الجرد، وامنع إرسال `skk_set.cgi` وأي طلب حفظ/حذف/إعادة تشغيل/رفع/استعادة. وثّق صيغة الأمر كما تظهر في المصدر من دون إرساله. لا تحفظ قيم الحقول الحساسة أو بيانات العملاء؛ حدّث الدليل والتسليم بالنتائج الفعلية، وميّز ما بقي غير مثبت.

---

# تذكّر كلمة المرور المشفّر والدخول التلقائي — 2026-12-28

## الهدف وحالة التسليم

الميزة الأولى من §4 أعلاه منفّذة محلياً ومتحقّق منها باختبارات Login على JVM. ما تغيّرت ميزة اللغة والمظهر ولا استُكمل جرد الويب.

## شو اتنفّذ

- خيار باللغتين في شاشة الدخول والإعدادات، مطفأ افتراضياً. الحفظ بعد دخول يدوي ناجح ومؤكّد. تفعيله من الإعدادات يطبّق عند الدخول الناجح القادم؛ إيقافه ينسى الكلمة بدون إنهاء الجلسة. الخروج العادي يمنع إعادة الدخول بنفس عملية التطبيق، و«الخروج والنسيان» يعطّل الخيار ويمسح الكلمة. واجهة الدخول تبقي الإدخال اليدوي بالذاكرة فقط.
- [SessionManager.kt](<../../app/src/main/java/com/qusay/netiscontroller/data/router/SessionManager.kt>): محاولة تلقائية واحدة بعد الاكتشاف عند فتح عملية جديدة؛ وإعادة مصادقة عند انتهاء جلسة نشطة فقط بعد مطابقة المضيف والمنفذ وMAC المعلن للراوتر. رفض الكلمة المحفوظة ينسّاها، وعدم تطابق الهوية أو تعذّر القراءة ما بيرسل الكلمة. طلب الدخول لا يتّبع التحويلات.
- [SecurityManager.kt](<../../app/src/main/java/com/qusay/netiscontroller/data/security/SecurityManager.kt>): AES‑256‑GCM بمفتاح [Android Keystore](https://developer.android.com/reference/kotlin/android/security/keystore/KeyGenParameterSpec) وربط بيانات المصادقة بعنوان الراوتر ومنفذه وMAC. استُثني مخزن الاعتماد من النسخ الاحتياطي ونقل الأجهزة؛ النسخة القديمة غير المربوطة لا تُستخدم للدخول التلقائي.

## الاختبارات والنتيجة الفعلية

- الأمر المطلوب: `.\gradlew.bat testDebugUnitTest --tests "*Login*"`. احتاجت العملية تعريف `ANDROID_HOME` للـSDK الموجود محلياً، بدون تعديل إعدادات المشروع. RED: 3 حالات فشلت من أصل 20 للأسباب المقصودة. GREEN: `BUILD SUCCESSFUL`، **22 اختباراً، 0 فشل، 0 أخطاء، 0 تخطّي** (`LoginSessionManagerTest`). شمل التحقّق نفس الراوتر، اختلاف MAC بنفس العنوان، الرفض دون التكرار، تعطيل الحفظ، النسيان، وتجديد الجلسة والتحويلات. `git diff --check -- app/src` مرّ دون أخطاء مسافات.

## شو بقي وأول خطوة

على جهاز أو محاكي معزول وبإذن منفصل، تحقّق من `SecurityManagerInstrumentedTest` فعلياً، ثم جرّب خيار الدخول والإعدادات باللغتين مع إعادة فتح التطبيق. اختبارات الجهاز وCompose لم تُشغّل بهالجولة. جرد الراوتر يبقى بالجولة الموضّحة بالقسم السابق.

## الحدود

ما صار اتصال بالراوتر الحقيقي، ولا تعديل إعدادات، ولا دفع. التشفير للتخزين فقط، والـHTTP وMAC المُعلن ما بيوثّقوا هوية الخادم تشفيرياً. التعديلات بقيت محلية، وتعديل دليل الراوتر الموجود مسبقاً ما انلمس.

---

# رفع ميزة الدخول وتسليم اللغة والمظهر — 2026-12-29

## الهدف ومعيار القبول

رفع ميزة تذكّر كلمة المرور المشفّرة والدخول التلقائي بعد نجاح اختبارات الوحدة الكاملة؛ ثم إضافة العربية/الإنجليزية مع RTL/LTR والنظام/الفاتح/الداكن في شاشة الدخول والإعدادات، وتطبيقهما فوراً وحفظ الخيارين واسترجاعهما عند الفتح.

## شو اتنفّذ

- **ميزة الدخول:** رُفعت وحدها بالـcommit [014c34e](https://github.com/qusaykhadour/netis-router-controller/commit/014c34e2c641502ec3ffe514147f6cf881b340a1)، بالرسالة `feat(auth): add encrypted remember password and auto-login bound to router identity`. أكّد `git ls-remote` أن `origin/main` يشير لنفس الـSHA. انحلّ تعذّر مساعد الاعتماد باستخدام جلسة GitHub CLI الموجودة لهالرفع فقط، بدون تغيير إعدادات Git. ملف التعليمات، ملاحظات التسليم وتعديل دليل الراوتر السابق ما دخلوا بالـcommit.
- **ميزة اللغة والمظهر — مرفوعة بالكامل على `origin/main`:** الـcommit [b6cf2d6](https://github.com/qusaykhadour/netis-router-controller/commit/b6cf2d6cc15d09a15f909a4458fa0584631a1960) بالرسالة `feat(ui): add instant Arabic/English language and theme switcher`. [AppearanceSettings.kt](<../../app/src/main/java/com/qusay/netiscontroller/ui/components/AppearanceSettings.kt>) يعرض الخيارين والقيم الحالية في شاشتي `LoginScreen` و`SettingsScreen`، مع أسماء اللغات بلغتها الأصلية وخيارات راديو وفق [Material 3](https://developer.android.com/reference/kotlin/androidx/compose/material3/RadioButton.composable). [RouterPreferences.kt](<../../app/src/main/java/com/qusay/netiscontroller/data/prefs/RouterPreferences.kt>) يحفظ الخيارين منفصلين، و[RouterPresentation.kt](<../../app/src/main/java/com/qusay/netiscontroller/ui/theme/RouterPresentation.kt>) يطبّق الموارد واتجاه الواجهة والألوان من جذر Compose بدون إعادة إنشاء شاشة. قبل أي اختيار، العربية للغة جهاز عربية وإلا الإنجليزية، والمظهر يتبع النظام. [app/build.gradle.kts](<../../app/build.gradle.kts>) يعطّل فصل اللغات حتى تتوفر الترجمتان معاً في [Android App Bundle](https://developer.android.com/guide/app-bundle/configure-base#handling_language_changes).

## الفحوص والنتائج الفعلية

- قبل الرفع: `.\gradlew.bat testDebugUnitTest` — **214 اختبار JVM ناجح، 0 فشل/خطأ/تخطّي**. مراجعة وفحص الـdiff والـstaging (19 ملفاً) ما كشف أسرار مكشوفة ولا أخطاء مسافات.
- للميزة الثانية: `.\gradlew.bat testDebugUnitTest --tests "*AppAppearancePreferencesTest" --console=plain` أعطى RED متوقع عند ترجمة الرموز غير المنفّذة. أول تشغيل بعد الربط كشف أن `File.renameTo` في DataStore 1.0 على Windows ما بيستبدل ملف اختبار موجود؛ اختبار القرص النهائي يكتب كل خيار ويعيد فتحه بملف مستقل، واختبار الـFlow يغطي التغيير المتتابع للخيارين بمخزن واحد.
- الفحص النهائي (مع إعادة تشغيل مهام الاختبار وlint صراحة): **220 اختبار JVM ناجح، منهم 6 جديدة** في [AppAppearancePreferencesTest.kt](<../../app/src/test/java/com/qusay/netiscontroller/data/prefs/AppAppearancePreferencesTest.kt>)، **0 فشل/خطأ/تخطّي**. `lintDebug`: صفر أخطاء، 97 تحذير، وتحذير التبديل الديناميكي اختفى. تطابقت مفاتيح الترجمة الثمانية، ونجح `git diff --check` لتغييرات الميزة.
- بالخطوة الختامية: انراجعت ملفات ميزة اللغة والمظهر الـ14 وفحصنا التغييرات المجهّزة للـcommit؛ ما ظهر أي نمط سرّ أو خطأ مسافات. نجح الـpush بدون force، وأكّد `git ls-remote` أن `refs/heads/main` على `origin` يشير إلى `b6cf2d6cc15d09a15f909a4458fa0584631a1960`. ما أُعيد تشغيل Gradle بهالخطوة؛ نتيجة الـ220 من التحقق السابق بنفس الجلسة. بقي تعديل دليل الراوتر السابق وملفّا التعليمات والتسليم خارج الـcommit.

## شو بقي وأول خطوة

ما بقي شي للرفع. ما صار اختبار واجهة على جهاز أو محاكي. إذا انطلب لاحقاً، جرّب التبديل المباشر بالشاشتين وإعادة فتح التطبيق على جهاز معزول، من دون اتصال بالراوتر الحقيقي.

## الحدود

ما انستخدم أي وكيل فرعي، وما اتغيّرت بوابات الراوتر أو ضبطه أو تعديل الدليل السابق. تبديل اللغة هون لواجهة Compose داخل التطبيق، مو لتغيير لغة الجهاز أو خدمات الخلفية.

---

## جرد Netis Headless ومقارنة التطبيق — 2026-12-29 · المرجع الأحدث

### 1. الهدف ومعيار القبول

مطابقة شجرة `WF2409E-V4.0.1.4296` مع الخيارات وعقود الطلب في الواجهة، ثم تحديد الفرق مع آخر شاشات Android **الموثّقة**. شمل الجرد مصادر الوحدات الـ36 دون إرسال أي تعديل. لم تُثبت كل حالات التشغيل؛ لا تعتبر النتيجة 100% تفاعلياً. [الدليل المعتمد §7](<../../docs/router-api.md#ui-4296>) يصحّح الجردين الأقدم، ولا سيما وحدات QoS ومكان WISP والجدولة وحقول WAN وGuest. لا حاجة لإعادة البدء من IP/MAC binding؛ وصلنا إلى الصفحة وفحصنا نموذجها.

### 2. شو تغيّر وكيف نقرأ المقارنة

التعديلات محصورة بـ`docs/router-api.md` و`HANDOFF.md`. مرجع واجهة التطبيق هو جدول هذا الملف في الأسطر 83–97 والفجوات في 114–142، مع التحديثات في 207–257 حتى `b6cf2d6`. لم نفتح ملفات Android أو نجرّب التطبيق؛ «ناقص» يعني غير موجود في آخر جرد شاشة متاح، **لا** إثبات غيابه عن أي نسخة أحدث. «جزئي» يعني أن هناك عرضاً أو مساراً محدوداً لا كل خيارات الويب. «مقيّد» لا يعني نجاح الكتابة. ترتيب الأولوية أدناه مقترح للمراجعة وليس موافقة تنفيذ.

#### P0 — Home / Status والأجهزة والسرعة

| # | الويب | المقابل الحالي والفجوة القابلة للمراجعة |
|---|---|---|
| 01 | `index`, `router_info` | **جزئي**: Dashboard وRouter Info يعرضان الهوية والحالة وCPU/RAM والسرعة المجمعة والمدة. ينقص جمع بطاقات الاختصار الأربع، نوع WAN الفعلي وقناعه والوصلة الثانية وحقول WAN/LAN IPv6 وDNSv6 وLAN Gateway و`wire_rate` عند توفرها. اختصار Restart في Home يحيل لصفحة؛ ليس ميزة أخرى غير Tools. |
| 02 | `host_list` → Online / Blacklist | **جزئي**: الأجهزة والتفاصيل وRSSI والحزم والحظر الفردي من القائمة موجودة. ينقص تبويب مستقل لقواعد المنع بما فيها الأجهزة غير المتصلة، وربط أزرار التفاصيل بحسب الجرد السابق، وإظهار حالة الفلتر ووضعه قبل الإجراء. لا تعتبر ARP جدول عقود DHCP. |
| 03 | `host_list` → Speed limit | **ناقص**: شارة حدّ لأحد الاتجاهين، قراءة `is_qos_idx,qos_up_limit,qos_down_limit`، لوحة رفع وتنزيل منفصلين **KB/s** لكل MAC، ‏0–65535 وصفر بلا حد، إضافة/تعديل/إلغاء، وحالة QoS مطفأ. ربط الصف بـ`qosList` بالـMAC، وعدم افتراض أن حدّاً باتجاه واحد يُظهر Cancel في الويب. لا يوجد دليل على حد IP مستقل أو ضمان حد أدنى؛ `rate_up/down=0` ثابتان. |
| 04 | `qos` → إجمالي الخط | **ناقص**: التفعيل، إجمالي Upload وDownload **Mbps**، عرض القواعد وبيان اختلاف وحداتها عن الخط. `refreshQos()` ليس شاشة. سقف الواجهة `parseInt(wire_rate)` مع بديل 1000، لا قياس سرعة. عند التعطيل قد يضاف `qosList=del_all`؛ لازم فصل تعطيل الخدمة عن حذف القواعد وعدم الاعتماد على `arpList` في رد QoS. |

#### P1 — Wireless وNetwork

| # | الويب | المقابل الحالي والفجوة القابلة للمراجعة |
|---|---|---|
| 05 | `wlan_setup` | **جزئي، مقيّد**: المحرر الرئيسي فيه الاسم والتفعيل والقناة وكلمة جديدة لشبكة مؤمّنة. ينقص تغيير البث/الإخفاء، التشفير 0/2/4/6، Mode و20/40 MHz مع تبعية الخيارات والمنطقة. 40M يحصر Mode بـ8/10/11. لا تنفيذ 5G أو WPA3 من القالب. |
| 06 | `multiple_ssid` | **عرض فقط**: ينقص تحرير الضيف الفعلي (التفعيل والاسم والتشفير والمفتاح). الصفحة تستهدف `wl2g_idx+2`، وليست محرر أربع فتحات. `broadSSID` مخفي و`access` ثابت؛ لا تحوّلهما تلقائياً إلى خيارات. راجع مخطط Guest القديم قبل التفكير بتفعيل البوابة. |
| 07 | `rf_power`, `wps` | **حالة فقط**: مستويات RF ‏2/50/100 مباشرة، وتفعيل WPS وتوليد PIN غير موجودة كمحررات. PIN لا يُخزّن. وجود دالة PBC لا يثبت زرها على صفحة WPS، وهي غير إضافة عقدة Mesh. |
| 08 | `developer` وUPnP | **ناقص**: Fragment/RTS، المنطقة، Preamble، Aggregation، عزل العملاء، Short GI، WMM، Protection، وحالة/تبديل UPnP. حفظ الويب عمليتان متتاليتان، لا عملية واحدة مضمونة. |
| 09 | `lan_setup` → IPv4 وDHCP وDNS | **قراءة جزئية**: ينقص محرر IP/Mask، تفعيل DHCP مع حفظ باقي البتات، Pool Start/End، Lease، DNS تلقائي/يدوي وخادمان. تغيير IP وحده يختار فرع restart ويغيّر عنوان الوصول. لا دليل أن كل حفظ LAN يعيد التشغيل. |
| 10 | `lan_setup` → IPv6 | **ناقص**: SLAAC+RDNSS وSLAAC وStateful DHCP، وحدّا المجال بالـhex في الحالة الثالثة. ليس Prefix Authorization الخاص بـWAN. |
| 11 | `ip_mac_binding` | **ناقص**: قائمة الحجوزات وعددها وحالتها من `dhcpInfo`، نافذة اسم/IP/MAC، ضبط نطاق DHCP ومنع التكرار، تعديل وحذف صف أو الكل. لا شاشة ويب مستقلة مثبتة لكل عقود DHCP. |
| 12 | `wan_setup` → IPv4 | **حالة فقط**: ينقص اختيار PPPoE وDHCP وStatic IP وDual Access PPPoE وL2TP وPPTP. حقول الاعتماد والخادم وAC وMPPE، العنوان/القناع/Gateway حسب الفرع، MTU وDNS، Clone وRouter MAC ضمن Advanced. `wanType` يُحذف قبل الإرسال، وسرعة المنفذ لها طلب منفصل مشروط. لا تفترض VLAN أو TTL أو Static Routing لمجرد مفاتيح الرد. |
| 13 | `wan_setup` → IPv6 | **ناقص**: التفعيل، Auto/Static/PPPoEv6، مشاركة الجلسة، الاتصال التلقائي/عند الطلب/اليدوي، المهلة، Prefix وDNS التلقائي/اليدوي. DS-Lite و6RD ليسا خيارين مؤكدين هنا. |
| 14 | `wlan_mode` | **ناقص**: Router / Access Point (DHCP أو Static) / WISP / Range Extender، مسح نقاط الوصول، نموذج الربط وحالته وإعادة المحاولة. WISP ليس ضمن WAN. لا دليل على نموذج WDS مستقل. لا مسح تلقائي عند عرض الشاشة. |
| 15 | `iptv` | **ناقص**: Auto/Bridge/VLAN، منفذ LAN1 أو LAN1+2، VID والأولوية لكل من الإنترنت وIPTV والهاتف، ونمط كل من المنافذ الأربعة. |
| 16 | `mesh`, `bridge` | **مشروط/مخفي**: لا مقابل لـEasyMesh Network وTopology وController/Agent، الربط والمساعدة؛ لم تظهر بطاقة Mesh في إعادة العرض. `bridge` المستقل مخفي وله مسار reboot، فلا تكرّر Access Point أو تعتبره مطلباً مؤكداً. |

#### P2 — Application بعد QoS

| # | الويب | المقابل الحالي والفجوة القابلة للمراجعة |
|---|---|---|
| 17 | `access_control` → MAC | **جزئي**: الحظر الفردي لا يغطي تشغيل الفلتر وتغيير Whitelist/Blacklist، القواعد الكاملة والتعليقات والسماح والمنع والأيام والفترات والتعديل والمسح. احمِ الجهاز المدير من فقدان الوصول. |
| 18 | `access_control` → IP / DNS / IPv6 | **ناقص**: التفعيل والوضع لكل تبويب، المصدر والوجهة IPv4 (كل/محدد/شبكة/مجال)، مضيف IPv6 وPrefix، البروتوكول والمنافذ، كلمة النطاق، اليوم والوقت وعمليات الصفوف. DNS هنا فلترة؛ `dns_filter` للضبط والإضافة و`url_filter` للحذف. لا مؤقّت مستقل لفك الحظر. |
| 19 | `port_mapping` | **ناقص**: Virtual Server مع البروتوكول والقوالب ومجالات المنافذ المتطابقة وعنوان الوجهة، قائمة القواعد وإدارتها؛ تبويب DMZ وتفعيل وعنوان Host. لا Port Triggering مثبت. |
| 20 | `ddns` | **ناقص**: المزودان DynDNS/No-IP وحالة الاتصال والتفعيل وبيانات الحساب والنطاق. لا تُرجع بيانات الاعتماد للعرض أو السجل. |
| 21 | `remote_access` | **ناقص**: إدارة LAN/WAN والمنفذ لـHTTP وSSH وTR069 وPing بلا منفذ. بعض الخدمات مشروطة؛ لا تفترض محرر HTTPS/FTP من مفاتيح الرد. |
| 22 | `igmp`, `vpn` | **ناقص**: Proxy وSnooping منفصلان، وPassthrough لكل PPTP/L2TP/IPsec/SIP. هذه غير وصول التطبيق عبر VPN. |
| 23 | `tr069`, `openvpn_client`, `openvpn_server`, `network_mode_4g`, `sms`، والروابط `network_4g`, `phone_control_router` | **غير مغطاة ومشروطة**: ظهرت بطاقة TR-069 بعد شرط JavaScript رغم علمها الأولي، لا دليل تشغيل. بقية القوالب مخفية أو لنماذج أخرى/ربط خارجي. لا تُحسب ضمن نطاق التنفيذ الافتراضي أو تُطلب أسرارها. |

#### P3 — System / Tools

| # | الويب | المقابل الحالي والفجوة القابلة للمراجعة |
|---|---|---|
| 24 | `dial_up_log` | **ناقص**: عارض سجل وتحديث وحالة فارغة؛ `refreshSysLog()` ليس شاشة. المسح الجماعي أمر منفصل عالي الأثر وليس مسح عرض محلياً. لا حفظ للرسائل. |
| 25 | `time_setting` | **عرض جزئي**: ينقص اختيار NTP و25 منطقة زمنية أو التاريخ والوقت اليدويين؛ لا محرر NTP server مثبت في العقد. |
| 26 | `watch_dog`, `schedule_setting` | **ناقص**: Watchdog مع الهدف ودورة الإرسال والتأخير وعدد الحزم، وقواعد **إعادة التشغيل فقط** (اسم، أيام، وقت، عمليات صف). Wireless Schedule غير مثبت في القوائم، وليس ميزة ناقصة مؤكدة. |
| 27 | `password` و`login` | **ناقص**: تغيير كلمة الإدارة وتأكيد التعيين الأول بدل التنبيه فقط. **منفّذ سابقاً**: التذكّر المشفر والدخول التلقائي والخروج/النسيان، والعربية/الإنجليزية واتجاه الواجهة ومظهر النظام/الفاتح/الداكن. هذه ليست تغيير كلمة الراوتر أو لغة واجهة الويب نفسها. |
| 28 | `diagnose`, `restart` | **مسار واجهة موجود ومقيّد**: Ping وTracert والنتيجة، وتأكيد إعادة التشغيل والعدّ. ليس المطلوب إنشاء شاشتين بديلتين. لا يوجد اختبار حي أو إذن بتفعيل الكتابة. |
| 29 | `reset`, `upgrade`, `backup` | **مستبعدة عمداً**: Factory Reset وFirmware وBackup/Restore. عرض النسخة الحالية موجود؛ حالة توافر التحديث والسياسات غير معروضة. حتى Backup و`default_get` يمران بمسار الكتابة. لا توسّع النطاق تلقائياً. |

### 3. الفحص والنتائج الفعلية

- Playwright Chromium Headless، دخول واحد مؤكد، قراءة متسلسلة لـ43 HTML و58 JS و6 CSS. لكل وحدة مسجلة صفحة وسكربت مطابقان. 383 عنصر إدخال/اختيار/نص في HTML، منها 53 قائمة، لا يعني 383 إعداداً. 20 قراءة `skk_get.cgi` أعادت كائنات قابلة للتحليل. لم يُرسل `skk_set.cgi` أو إجراء تغيير أو مسح أو تشخيص أو طلب نسخ/تحديث. لا كلمة مرور أو قيم سجل أو بيانات زبائن في الإضافات.
- أُعيد عرض الحالات محلياً دون شبكة، ومنها حقلا السرعة وقوائم WAN الست وIPv6 الثلاث وIPTV وLAN IPv6 ونوافذ الإضافة. اكتمل فحص 2.4GHz المنفرد بعد تعذّر تبويب 5GHz المخفي. `tr069,sms,phone_control_router` لم تكتمل تعبئتها محلياً (`TypeError`). لا إثبات لطوبولوجيا حية أو بيانات `ovpn`، ولا تفاعل مؤكد مع كل حالة صف/تأكيد. راجع [حدود الجرد](<../../docs/router-api.md#coverage-4296>).
- لا فحص لمصادر التطبيق، لا Gradle أو جهاز، لا تغيير كود أو Git push. لا تستعمل الجرد لإعلان نجاح عمليات كتابة أو إثبات كل الشاشات بآخر نسخة مثبتة.

### 4. الباقي وأول خطوة

**توقّف هنا بانتظار موافقة قصي قبل التصميم أو البرمجة.** بعد الموافقة على توسيع نطاق القراءة، طابق أولاً `Devices` وتفاصيل الجهاز وواجهات `QoS` ومخططات MAC وGuest مع الكود الحالي؛ انتبه لاختلاف `mode_name` و`wl_idx` والوحدات. بعدها يمكن ترتيب التصميم بدءاً من P0، دون لمس الراوتر.

### 5. الحدود والدروس

جلسة رئيسية فقط وبالتسلسل. لا تحفظ أسراراً أو تنقل جلسات. لا تُدخل كلمة الإدارة في كود أدوات يعيد عرض نفسه، ولا تطلبها في رسالة. بوابات الإنتاج تبقى مغلقة؛ حتى الأزرار التي لا تحمل `Save` قد تغيّر الحالة فوراً. احفظ الفرق بين **القالب، الظهور الشرطي، القراءة الحية، والطلب الذي يصفه JS**.
