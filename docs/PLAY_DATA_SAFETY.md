# Netis Router Controller — Google Play owner guide

> **2027-01-01 · Working owner draft · NO-GO — not a Console submission.** Evidence: reviewed source, two recovered Play Release manifest intermediates, local bilingual policy and the dated public [source register](#sources). Reconstructed coverage from the audit and recovery requirements, not a recovered original numbered prompt. No final artifact, runtime SDK, legal or Play approval.

**Play only:** `com.qusay.netiscontroller`. Start with `playRelease`, then build **one package-wide union** of all versions currently distributed through Play across closed testing, open testing and production, including rollouts, countries, audiences and configurations. Inventory actual versions; no track status is assumed. Internal testing is excluded for G1 (exclusively internal: no form); check **all active tracks including internal** for G6 permission alerts. Do not assume the narrow old-artifact exception (effective target below 21 and ≥90% of active installs targeting 21+). Outside an exemption, even a no-data app needs the form and policy. A shared package ID does not import off-Play Direct traffic.

**EN — decision in brief:** Answer Yes to collection or sharing, No to all-data encryption. Device IDs have a positive collection path; user IDs, authentication under Other info and submitted content are proposed mappings. Hold seven more collection decisions and all eleven related sharing decisions. No app signup found; no verified deletion route. Access is restricted. Stop for sensitive HTTP, consent and identifier linkage, native Cloudflare eligibility and handling, provider/SDK and track evidence, public policy/contact and hardware review.

**بالسوري — القرار المختصر:** هالمسوّدة لنسخة Play بس. اجمع كل النسخ المشمولة بكل البلدان، مو بس آخر إصدار. مبدئياً جاوب «نعم» لسؤال الجمع أو المشاركة و«لا» لتشفير كل النقل. في إرسال لمعرّفات أجهزة، وتصنيف معرّفات المستخدم وبيانات الدخول ومحتوى القواعد لسه مقترح. خلّي ٧ قرارات جمع و١١ مشاركة معلّقة. ما لقينا إنشاء حساب للتطبيق ولا مسار مؤكّد لطلب الحذف، والوصول مقيّد. **لا تقدّم** قبل حلّ HTTP والموافقة وربط المعرّفات، وتأكيد سماح Cloudflare ومعالجة المزوّدين والمكتبات والنسخ، وفحص رابط السياسة والتواصل ووصول المراجِع للميزات الفعلية.

Use [form decisions](#form-decisions) → [type matrix](#type-matrix) → [flow evidence](#flow-evidence) → [permissions](#permissions-justification) → [review instructions](#app-access--sign-in-details) → [owner checklist](#owner-checklist). Record the version, recipient, evidence date and decision for each unresolved route before answering the live questions.

**Privacy policy URL** — verify public access without sign-in before submission:

```text
https://qusaykhadour.github.io/netis-router-controller/privacy.html
```

## Form decisions

**Confidence** in the reviewed facts or mapping, not in unseen builds or third parties: **H** high (direct source or strong boundary), **M** medium (conditional use or absence), **L** low (classification or provider facts missing). Match the live wording; G1s is a legacy example, not an answer sheet. A Hold is an instruction to stop, not a Console option.

| Decision | Answer | Confidence | Owner check |
| --- | --- | --- | --- |
| Collect or share | Yes | H | G1: live credentials and outbound MACs leave the phone even without a developer backend. This does not establish third-party sharing. |
| All encrypted in transit | No | H | G1/G2: unencrypted HTTP on the LAN includes sensitive traffic. HTTPS for GO does not cover it. Check every path, including SDKs. |
| App-account creation | No | H | G3: no developer identity creation or directed signup found. Router setup, PPP/DDNS, saving a password and demo are not registration. Check external onboarding and SDKs before ruling out creation methods. |
| Existing login | Hold | M | People do sign in with existing router credentials. If asked separately, disclose this where covered; clarify whether Play means a developer-provided app identity. Do not assume an offline-account exception. |
| Account deletion URL | Not triggered | H | Conditional on no app signup. If any version enables creation, stop: provide discoverable in-app initiation and a working public web route, give Play the URL and verify associated-data deletion. |
| Other deletion requests | Proposed No | M | No verified developer-operated request mechanism. Answer applicable deletion questions even without accounts. Verify any real private process before changing this. |
| 90-day initiation | Unverified | M | G1: no evidence of automatic initiation for all relevant data. Do not claim the 90-day alternative or deletion badge. |
| Contains ads | Proposed No | M | G5: no ad placement or ad SDK identified. Inspect paid promotions, native, banner, display and SDK-rendered content per region. Profile links and DNS settings are not themselves ads. |
| Advertising ID | Proposed No | H | G11: no use found; no `com.google.android.gms.permission.AD_ID` in the recovered merge. Verify API and SDK use even for non-ad purposes. Router MACs are not Advertising IDs. |
| SDK behavior | Hold | L | Check resolved direct and transitive versions, defaults, opt-ins and actual transfers. Absence of an identified analytics, attribution or crash SDK is not proof of silence. |
| App access | Restricted | H | G4/G5: preview cannot test hardware management. Agree a safe route for full review before filing. |
| Release | NO-GO | H | Sensitive HTTP blocks release independently of the form. Resolve all open gates; no security badge or certification from self-review. |

**للمالك:** طابق صيغة كل سؤال مع النسخة الحالية من Console. دخول الراوتر مو تسجيل حساب عند المطوّر. إذا في تسجيل بأي نسخة، وقّف ووفّر طلب حذف من التطبيق ومن صفحة ويب شغّالة. افحص الإعلانات ومعرّف الإعلانات وسلوك المكتبات كل واحد لحاله.

## How to decide each type

1. **Collected (G1).** Trace data leaving the phone, including LAN and library traffic. Pure local processing and loopback alone do not count. Qualifying sender/recipient-only end-to-end encryption can be excluded; none established here. Pseudonyms are not anonymous. An incoming list alone is not an outbound disclosure.
2. **Shared (G1).** Identify the receiving organization, even for a transfer to another app on the same phone. A privately controlled router alone is not another organization. A private address does **not** establish ownership: check ISP, employer, managed and unintended endpoints, provider apps and later sync separately. For each organizational transfer document an applicable exception or mark the type shared. One non-exempt transfer wins.
3. **Exceptions.** Verify an instructions-only service provider, a specific legal obligation, an expected transfer following a specific user action or compliant prominent disclosure and consent, or fully anonymous data. No blanket exception is established. Explain recipient, fields, timing and downstream uses. A tap does not cover unrelated reuse, earlier requests or background work. A sharing exception changes neither collection nor G2.
4. **Choice and ephemeral** refer to collection, conditional on inclusion. Required for primary use or if required for any covered users; Optional only if everyone can decline. Demo cannot administer hardware. **Optional?** means verify automatic/required paths before selecting. Report even ephemeral collection; say Yes only for memory-only processing limited to the real-time request across all qualifying paths. A durable included setting, save or report means No; reassess if excluded. Client RAM, transient use before logging or unknown retention proves neither answer for the whole type.
5. **Purposes** are independent for collection and sharing. **F** = App functionality (including authentication); **F?** = consider that purpose only if reportable and supported; **?** = obtain the purpose. Check all applicable purposes separately: Analytics, Developer communications, Advertising or marketing, Fraud prevention, security, and compliance, Personalization, Account management. Do not infer analytics from commands, server security from local lockout prevention or developer account management from router login.

**مفتاح الجدول:** `Yes` في مسار واضح، `Proposed Yes` التصنيف مقترح وبدّه تأكيد، `No` ما لقينا مسار ضمن الفحص، `Hold` لا تختار قبل ما تتأكّد، و`—` ما بينطبق حالياً. الثقة H عالية، M وسط، L منخفضة. إذا البيانات طلعت من الموبايل للراوتر فهي مو معالجة محليّة بس. حدّد مين مستلمها، خصوصي إذا الراوتر تابع لشركة. افحص غرض الجمع وغرض المشاركة بشكل منفصل. إذا أي نسخة بتفرض الجمع اختار Required؛ لا تعتبره مؤقّت لمجرّد إنّ التطبيق ما خزّنه.

## Type matrix

G1 names and audit IDs 01–38. **Collected: 1 Yes, 3 Proposed Yes, 7 Hold, 27 No. Shared: 11 Hold, 27 No.** No confirmed sharing selection yet. Yes = evidenced path, Proposed Yes = confirm category first, No = no relevant path found, Hold = unresolved, — = not applicable. For **every No** also apply R10: recheck all builds, SDKs, actual derived uses and recipients; reopen conflicting rows and both disclosures. Free text alone does not establish every conceivable type. See [R1–R10](#flow-evidence) for evidence and owners’ next steps.

| ID | Category | Type | Collected | Shared | Choice | Ephemeral | Collection purpose | Sharing purpose | Confidence | Evidence and decision |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 01 | Location | Approximate location | Hold | Hold | Optional? | Hold | ? | ? | L | R8/R1/R2: verify IP inference ≥3 km², recipients and automatic uses. |
| 02 | Location | Precise location | Hold | Hold | Optional? | Hold | ? | ? | L | R8: no coordinates identified. Check actual inference below 3 km²; do not tick both by default. |
| 03 | Personal info | Name | No | No | — | — | — | — | M | R4/R7: device labels are not solicited personal names. Check intentional identification in reports. |
| 04 | Personal info | Email address | Hold | Hold | Optional | No | F? | F? | L | R3: verify whether a service requires an email as such rather than an opaque username. |
| 05 | Personal info | User IDs | Proposed Yes | Hold | Optional? | No | F | F? | M | R3/R5: check account-identifying PPP, IPv6 and DDNS names and required use. A router label need not identify a person. |
| 06 | Personal info | Address | No | No | — | — | — | — | H | R1/R3: network addresses and domains are not postal addresses. Check physical address fields. |
| 07 | Personal info | Phone number | No | No | — | — | — | — | M | R3: no number field found. Check whether any ISP requires a subscriber phone number as such. |
| 08 | Personal info | Race and ethnicity | No | No | — | — | — | — | H | R10: no ethnicity profile. Recheck demographic inference. |
| 09 | Personal info | Political or religious beliefs | No | No | — | — | — | — | H | R10: no belief fields. Recheck profiling. |
| 10 | Personal info | Sexual orientation | No | No | — | — | — | — | H | R10: no such profile. Recheck inference by providers. |
| 11 | Personal info | Other info | Proposed Yes | Hold | Required | No | F | F? | L | R2/R3/R5: ask Play how to map authentication, cookies, admin changes, Wi-Fi and service secrets. No dedicated password type. Live login is required even if saves are optional. |
| 12 | Financial info | User payment info | No | No | — | — | — | — | H | R6: billing day and quota are not payment instruments. Check payment integrations. |
| 13 | Financial info | Purchase history | No | No | — | — | — | — | H | R6: usage buckets are not transactions. Check purchase or subscription records. |
| 14 | Financial info | Credit score | No | No | — | — | — | — | H | R10: no credit scoring. Recheck external scoring. |
| 15 | Financial info | Other financial info | No | No | — | — | — | — | H | R6: traffic estimates are not balances. Check currency or income fields. |
| 16 | Health and fitness | Health info | No | No | — | — | — | — | H | R5: system authorization, not biometric templates or health records. Check health integrations. |
| 17 | Health and fitness | Fitness info | No | No | — | — | — | — | H | R8: network speed is not physical activity. Check activity sensors. |
| 18 | Messages | Emails | No | No | — | — | — | — | H | R3: a login name is not mailbox content. Check message access separately from 04. |
| 19 | Messages | SMS or MMS | No | No | — | — | — | — | H | R6: local alerts are not texts. Verify any SDK messaging access. |
| 20 | Messages | Other in-app messages | No | No | — | — | — | — | H | R6/R9: no chat. Check embedded support rather than external Issues. |
| 21 | Photos and videos | Photos | No | No | — | — | — | — | H | R7/R8: generated reports and test bytes, not pictures. Verify photo inputs. |
| 22 | Photos and videos | Videos | No | No | — | — | — | — | H | R7/R8: no video transfer. Check camera and picker routes. |
| 23 | Audio files | Voice or sound recordings | No | No | — | — | — | — | H | R10: no recorder or speech upload. Check microphone use. |
| 24 | Audio files | Music files | No | No | — | — | — | — | H | R7/R8: no music uploads. Check audio library access. |
| 25 | Audio files | Other audio files | No | No | — | — | — | — | H | R7/R8: no sound file route. Recheck report attachments. |
| 26 | Files and docs | Files and docs | Hold | Hold | Optional | No | F? | F? | M | R7: verify generated filenames, contents, provider upload and expected handoff. Local save alone is different. |
| 27 | Calendar | Calendar events | No | No | — | — | — | — | H | R4/R6: schedules and billing dates are not calendar events. Check calendar access. |
| 28 | Contacts | Contacts | No | No | — | — | — | — | H | R4/R7: router clients are not an address book. Check contact or social graph matching. |
| 29 | App activity | App interactions | Hold | Hold | Optional? | No | F? | F? | M | R2/R6/R7: check identifiable interaction history in reports, command logging and SDK events. No tap analytics found. |
| 30 | App activity | In-app search history | No | No | — | — | — | — | M | R10: local device filter. Check query transmission or export. |
| 31 | App activity | Installed apps | No | No | — | — | — | — | H | R9: URL dispatch is not an app inventory upload. Check package enumeration. |
| 32 | App activity | Other user-generated content | Proposed Yes | Hold | Optional | No | F | F? | M | R3/R4/R7: confirm submitted SSIDs, rule comments and exported labels; separate automatic names and local-only edits. |
| 33 | App activity | Other actions | Hold | Hold | Optional? | No | F? | F? | L | R2/R7: check operation type, target, outcome and automatic paths. Distinguish residual actions from 29 without double counting. |
| 34 | Web browsing | Web browsing history | No | No | — | — | — | — | M | R9/R4: links and filter rules are not visited-site history. Check outbound logs. |
| 35 | App info and performance | Crash logs | No | No | — | — | — | — | M | R10: no crash reporter found. Check SDK uploads, not router system logs. |
| 36 | App info and performance | Diagnostics | Hold | Hold | Optional? | Hold | ? | ? | L | R8/R6: check server timing, SDK reports and backup attribution. Network quality alone need not diagnose the app. |
| 37 | App info and performance | Other app performance data | No | No | — | — | — | — | M | R2/R8: router counters and rates are not app performance reports. Reopen for SDK metrics. |
| 38 | Device or other IDs | Device or other IDs | Yes | Hold | Optional? | No | F | F? | H | R3/R4/R5/R7: outbound MACs in settings and rules. Check derived IDs and exports, plus R1/R2/R8 IP, headers and session IDs by use. Required if any qualifying path is mandatory. |

## Flow evidence

Read each route in both [policy languages](privacy.html) using the `en-` and `ar-` section suffixes below. These are source paths, not captured traffic. Owner decisions are checks to perform, not controls already implemented.

| Route | Policy sections | What happens | Owner decision |
| --- | --- | --- | --- |
| R1 | router, storage | `GatewayDiscovery` may probe numeric candidates over HTTP at startup before sign-in or demo, on network change or retry. Each sees the source IP and request, even on an unintended LAN. WAN MAC can come back; discovery needs no admin password. | Identify actual operators and IP use. Check prior notice and a no-probe decline/preview path; later cancellation cannot undo contact. |
| R2 | router, alerts, deletion | `NetisCgiClient` sends live admin data and returns matching session cookies over HTTP. Foreground polling and eligible monitoring send requests; device lists, counters and settings come back. | Separate private control from ISP or managed logging and periodic requests. Verify peer, operator retention and authority for other clients. A login tap is not ongoing consent. |
| R3 | router | `NetworkSettings` can send WAN MAC even on non-PPP IPv4, SSID and Wi-Fi password, ISP credentials for PPP/tunnels, separate IPv6 PPP credentials only for an unshared session; `ApplicationPreview` can send DDNS username, password and domain. | Supported edits go to the router, not on every login. Check persisted settings and downstream service use; no direct ISP/DDNS API inferred. |
| R4 | router, storage | `PulseLiveStore` matches local IPv4 against router ARP for lockout prevention. This is not a factory-MAC read or automatic repost. Rules, limits and reservations can send IP, MAC, names or comments; single reservation deletion includes name, IP and MAC. | Separate Room labels from outbound data. Identify this phone and other clients in reports and settings; verify linkage and consent, not just permission names. |
| R5 | password, deletion | `RouterCredentials`: first eligible tap on an empty unfocused field can start vault fill or Credential Manager lookup with ID, not password. Returned ID is checked; fill is not login. In v2.1.3, a successful local vault save also records only the last biometric router key/address/model metadata so the login identity can be restored on cold start; the encrypted password remains in Android Keystore-backed storage. If the vault is unavailable after verified login, only an explicit in-app choice sends a create request with ID and password before the provider’s save confirmation. | Biometric cancellation is not that fallback. Dismissal at the provider can prevent saving, not prior processing. Verify which provider sees what and when, local app handoff, off-device sync, retention and removal independently. |
| R6 | storage, alerts, deletion | `MonitoringScheduler`: background off by default, new-device alerts on. Enabled checks need a live session, roughly every 15 minutes subject to delay. Device checks also need alerts and the same directly connected gateway without VPN. Daily estimates use local samples. | Android 13+ may prompt on enabled live login before settings. Posting denial blocks ordinary alerts, not checks. Review channel state, lock-screen names/limits, expiry and the separate monitoring switch, including upgrades. |
| R7 | exports, deletion | `ExportSection` uses Android CreateDocument for devices, estimated usage or operations CSV, or a short PDF. Cancel to skip. The chosen local or cloud provider receives generated output, potentially including names, MAC/IP, SSIDs, model, usage or operations. | A local write is not off-device collection; a third-party handoff may still be sharing. Check cloud sync, file and contents, partial writes, user expectation and deletion there. The app handles the data: no blanket never-accessed-upload exception. |
| R8 | speed, storage | Optional live GO → `CloudflareSpeedTest` HTTPS GET `__down` and POST `__up` at `speed.cloudflare.com`. Public IP and headers are visible. Generated bytes, not user files, credentials, client lists or saved results. Successful readings and time are stored locally. | Obtain provider confirmation for native `__down` and `__up`, including failed or interrupted attempts. Hold location, identification by IP, diagnostics, authorization, purposes, retention and onward transfer pending evidence. |
| R9 | updates, deletion | Play handles updates; `DistributionUpdates` cancels legacy work locally. Only Direct checks GitHub Releases after live login and schedules checks that may outlast logout. User-selected links launch an external browser without appended router fields. | Exclude Direct-only updater traffic. Verify each Play variant and intent extras. Browser/site IP, history and cookies are separate; opening a link is not uploading browsing history. |
| R10 | demo | `DemoNavigation` uses in-memory samples and local filtering. Preview actions do not initiate live reads, GO, exports, password saves or update checks. Exit discards the sample. | Check independent startup discovery, observers, existing jobs and SDK initialization. Preview is not proof of network silence or full reviewer access. |

**Local storage vs providers (R5/R6).** The optional vault uses a hardware-backed per-router AndroidKeyStore key and AES-256-GCM on supported phones. Strong biometric authentication is required per use; Android supplies authorization, not face or fingerprint templates. Enrollment changes can invalidate the key. Manual entry remains possible; it does not prove no lookup occurred. Room holds profiles, snapshots, observations, usage and operation history; DataStore holds preferences. Reviewed backup/transfer rules exclude databases, DataStore, legacy password preferences and the vault, not every transfer method. Android may restore separate last-GO preferences. Check OS transfer attribution separately from app uploads and credential-provider sync.

**Native service hold (R8; C1–C7).** Initial display reads saved results. The named live GO action can start immediately; the idle volume caption below the metrics does not establish prior understanding of metadata. Fourteen planned requests total up to 64.5 MiB of test payload, not a wire cap. Cancellation cannot retract metadata. The documented account flow requires authorization per request; the reviewed native builder shows no explicit authorization or separate result submission. GET specifies `bytes`, POST does not. In the authorized flow omission reserves 4 GB of token budget, not proof of 4 GB sent. Confirm permitted use, eligibility, required authorization and limits for this exact client before promising availability. Do not infer success, failure or permission, or embed a service secret.

Ask about raw or truncated IP, headers, ASN, inference and precision, timing, identifier linkage, logs vs memory, retention/deletion, processors, independent reuse and recipients **without** a JavaScript completion report. Anycast, IP visibility and absence of an Android location permission do not establish location use or absence. Apply G1 to actual derived types and purposes. Neither the website, C7 JavaScript results logging nor C6 general policy establishes native endpoint practices or an instructions-only role.

**قبل ما تحسم:** فرّق بين خزنة الموبايل وطلب البحث اللي بيبعت المعرّف، وطلب الحفظ اللي ممكن يضم كلمة المرور قبل قرار الحفظ. اسأل مين بيشوف الطلب ومين بيزامنه. افحص وجهة التقرير ومحتواه حتى لو المستخدم اختارها. رفض الإشعارات ما بيوقف الفحوص، والمعاينة ما بتلغي اكتشاف بدأ قبلها. اطلب جواب خاص بطلبات التطبيق من Cloudflare، مو شرح الموقع؛ ظهور IP لحاله ما بيثبت الموقع.

## Security and consent gates

- **Transport — blocker (G1/G2).** `NetisRouterApi` encodes login data; Base64 is not encryption. Cleartext HTTP can expose or allow modification of passwords, cookies and settings. Private addresses, read-back, a local vault, notice and consent neither authenticate the peer nor secure the channel. G1's qualified transfer example does not establish a LAN exemption. Require authenticated encrypted transport without insecure fallback and verify refusal of unsupported peers, or withhold sensitive flows from Play and reassess usefulness and review access under separate approval.
- **Persistent identifiers — Hold (G2).** `PasswordManagerAccount` exposes the host plus a short fingerprint derived from host, port and WAN MAC. It can be linked to a secret locally or in a create request. Separately, client MACs can link profiles and observations. These may change and are not necessarily factory phone IDs. Verify persistence, reset, linkage to sensitive or resettable data and applicability to external/derived IDs with Play. No SIM telephony or enterprise device-owner exception established. Hashing, local storage or consent alone does not exempt linkage. Remove prohibited associations if applicable; reassess isolation, migration, lookups, exports and deletion independently of type 38.
- **Timing (G2/G7).** For unexpected sensitive handling, explain data, recipients, access, uses and sharing prominently in the normal flow immediately before the relevant permission or consent, with separate affirmative choice **before access**. Check discovery before UI, sign-in and polling, provider dispatch before prompts, background activation, lock-screen content, GO and report dispatch. A menu, policy link, default, Back, timeout or unrelated permission is not consent. Verify refusal, dismissal, rotation, retry and withdrawal in EN/AR, including manual/no-save options. Do not assume other LAN users agreed.

## Deletion boundaries

- Real System → Logout ends the in-process session and clears cookies and the current usage sample, **not saved passwords or history**. It does not revoke remote access or clear historical usage buckets. Demo Logout/Exit only ends the preview. A router password change or legacy cleanup does not update every saved copy.
- Android Settings → Apps → Netis Router Controller → Storage → **Clear storage** (not cache), or uninstall, removes local records, preferences and the vault. Eligible preferences can return on restore. Only detailed observations older than seven days are pruned at sync; if sync stops even that cleanup may not run. No general timer for histories or the last result.
- Remove credentials with each provider and check synced devices. Manage exports, cloud copies, backups, browser records, router settings and operator logs separately. Reset is not evidence of erasure elsewhere. No verified automatic initiation of deletion or anonymization within 90 days across applicable data (G1 badge guidance, not a universal retention deadline).
- G3: do not substitute the policy, router page, profile or Issues for a deletion URL. If signup appears, identify the app/developer, explain steps, data deleted, justified retention and duration, and verify fulfillment including processors; freezing or logout is not deletion. For any other request route verify private intake, identity checks, scope and actual fulfillment.

**الحذف:** تسجيل الخروج بينهي الجلسة، ما بيمسح كلمات المرور المحفوظة ولا السجلّ. لمسح النسخة المحلية اختار «مسح مساحة التخزين» مو الكاش. احذف النسخ عند مزوّد كلمات المرور والتقارير والنسخ السحابية بمكانها. تنظيف بعض القراءات وقت المزامنة مو ضمان ٩٠ يوم.

## Permissions justification

Recovered `playRelease` main/final merge intermediates and merger reports, 2.1.0 (6), min 26 / target 36. Five Main requests plus four additions; Work = AndroidX work-runtime 2.10.1, Bio = biometric 1.1.0, Core = core 1.16.0. Normal = install-time, no runtime grant dialog (G10/G12). Limits below are source expectations, not denial tests. Names alone do not prove use, a separate declaration or approval (G6/G7).

| Permission | Protection | Origin | Caller | Need | Denial or limits | Declaration |
| --- | --- | --- | --- | --- | --- | --- |
| `INTERNET` | Normal | Main | GatewayDiscovery, NetisCgiClient, CloudflareSpeedTest | Live LAN management; optional GO | No connectivity prevents live service, not sample navigation | Explain pre-login traffic, IP/headers and HTTP blocker; check LAN rules. |
| `ACCESS_NETWORK_STATE` | Normal | Main + Work | NetworkUtils, GatewayDiscovery | Route and gateway matching | Missing network facts limit discovery and checks | Explain network state, not evidence of location or Wi-Fi scanning. |
| `POST_NOTIFICATIONS` | Dangerous (33+) | Main | NotificationPermissionEffect, AndroidDeviceNotifier | Optional new-device and limit alerts | Denial or blocked channels stop ordinary alerts, not checks; system settings | Explain lock-screen content at live login; not monitoring consent. |
| `RECEIVE_BOOT_COMPLETED` | Normal | Main + Work | WorkManager RescheduleReceiver, MonitoringScheduler | Reschedule enabled work | Initially disabled receiver; OS delays possible, live session still required | Explain restart behavior, not automatic login or guaranteed reads. |
| `USE_BIOMETRIC` | Normal | Main + Bio | RouterCredentials, BiometricCredentialStore | Strong per-use optional vault access | Cancel or type instead; unavailable vault differs | Explain local challenge vs provider; no templates received. |
| `USE_FINGERPRINT` | Normal | Bio | AndroidX biometric compatibility prompt | Legacy support, deprecated API 28 | Hardware/enrollment limits; manual entry remains | No separate fingerprint collection feature identified. |
| `WAKE_LOCK` | Normal | Work | WorkManager infrastructure; no app lock caller found | May keep CPU awake during checks | Disable monitoring separately; no timing guarantee | Explain background cost, not a new data type. |
| `FOREGROUND_SERVICE` | Normal | Work | SystemForegroundService, non-exported | Generic library capability, no app foreground call found | Not controlled by notification grant; periodic work alone proves no type | No type justified here; check actual use and G8 alerts. |
| `com.qusay.netiscontroller.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | Signature | Core | AndroidX receiver compatibility; no explicit app registration found | Protect non-exported receivers; defined and requested | Signature restricted, no user grant | Internal guard, not automatic evidence of a separate form. |

**FGS / full-screen (G8):** no merged foreground service type, app foreground/expedited call, `USE_FULL_SCREEN_INTENT` request or full-screen call identified. Periodic work is not proof of a running FGS. Check library behavior and final declarations separately. If used, verify eligibility, applicable permissions and Console forms; for target 34+ declare actual FGS types with core feature, user benefit, deferral/interruption impact, use case and video. Do not invent data sync or assume full-screen eligibility.

**LAN (G7/G9):** at target 36, INTERNET implicitly covers local networking; no `ACCESS_LOCAL_NETWORK` request or current declaration inferred. Android 16 opt-in guidance using NEARBY_WIFI_DEVICES is deprecated. Recheck Android 17 protections for target 37+, system pickers vs runtime access, and the announced **25 August 2027** declaration for target 37+ using the permission where core need exceeds pickers. Recheck effective rules at launch.

No merged location, nearby Wi-Fi, Bluetooth, broad storage/media, phone/SMS/call log, contacts, camera/microphone, package enumeration, install, exact alarm or typed FGS request identified. Component guards are not requested permissions. No phone VPN or accessibility service identified; a router VPN control is not a phone service. Check G6 alerts by version, including internal releases. If triggered, document supported core use, instructions, video and approved test access or resolve unnecessary use separately.

**الصلاحيات:** قارن كل سطر مع النسخة النهائية وتنبيهات كل المسارات حتى الداخلي. وجود خدمة بالمكتبة مو إثبات إنّ التطبيق شغّلها. لا تختار نوع FGS من عندك، وراجع شرط الشبكة المحلية إذا تغيّر target أو موعد السياسة.

## App access / Sign-in details

**Selection:** All or some functionality is restricted. **Instruction name:** Router preview without hardware. **Username and password:** Leave blank for the demo; confirm the Console accepts blank fields. If not, seek Play guidance rather than inventing credentials.

**Choose one** English text for the review instructions. Use PRIMARY if it fits; otherwise replace it with FALLBACK. Do not combine them or assume two fields exist. Check the current Console prompts and both languages in the Play build first. The internal budget of 500 characters per alternative is **not a verified Console limit**. Counts cover the text alone, including spaces and punctuation.

### PRIMARY — 407 characters

```text
On the login screen, tap Try Demo Mode. No credentials or router are needed for this read-only preview. From Home, tap Applications, then Usage to see sample data. The speed card shows examples only; it does not run a live speed test. Tap Exit in the banner or open System and tap Logout to return to login. Live management requires a compatible Netis router on the same local network and authorized access.
```

### FALLBACK — 225 characters

```text
Tap Try Demo Mode on the login screen. No credentials or router needed for the read-only preview. Open Applications → Usage for sample data. Tap Exit or use System → Logout. Live management requires a compatible Netis router.
```

### ملاحظات المالك بالعربي

اختار إنّ في ميزات وصولها مقيّد. انسخ **نص واحد** بالإنكليزي: الأساسي إذا بيتّسع، أو المختصر بداله. لا تجمعهن ولا تفترض وجود حقلين. الـ 500 محرف سقف داخلي، مو حدّ مؤكّد من Play Console. تأكّد من الحقول الحالية ومن الأزرار باللغتين بنسخة Play.

من شاشة الدخول اضغط `جرّب الوضع التجريبي` (`Try Demo Mode`). ما بدك راوتر ولا بيانات دخول للمعاينة. افتح `التطبيقات` (`Applications`) وبعدين `الاستهلاك` (`Usage`) لتشوف بيانات تجريبية للقراءة فقط. للرجوع اضغط `إنهاء` (`Exit`) بالشريط، أو افتح `النظام` (`System`) واضغط `تسجيل الخروج` (`Logout`). خلّي بيانات الدخول فاضية للمعاينة، ولا تشارك كلمة مرور راوتر شخصي أو أي بيانات شخصية. المعاينة ما بتغطّي الإدارة الفعلية؛ بدها راوتر Netis متوافق على نفس الشبكة وصلاحية إدارة. رتّب وصول آمن ومنفصل للمراجعة إذا لزم.

**Release check:** The preview does not exercise live controls. Google requires access to all functionality (G4). Arrange an approved, maintained, reusable, always-available and location-independent review route for hardware-only features with English instructions, or hold submission. Never supply personal credentials or a personal router password. G5 describes up to five instruction sets, not five required fields or proof that preview alone suffices.

## Owner checklist

Keep each item open until supported by dated evidence. If a fact changes, revisit the affected types, both policy languages and actual Console wording. **لا تعلّم أي بند كمكتمل بلا دليل وتاريخ. إذا ضلّ شي معلّق، لا تقدّم.**

- [ ] Inventory covered builds, countries and rollouts; inspect permission alerts on all active tracks including internal. **احصر النسخ والبلدان وراجع التنبيهات حتى بالمسار الداخلي.**
- [ ] Compare final Play permissions, services, FGS, full-screen eligibility and LAN target rules with the nine rows. **طابق الصلاحيات والخدمات مع النسخة النهائية.**
- [ ] Resolve direct and transitive SDK versions and verify runtime defaults, startup, refusal, opt-ins and background behavior. **راجع كل مكتبة وشو بتبعت قبل وبعد الموافقة.**
- [ ] Resolve sensitive HTTP with authenticated secure transport or withhold those flows and reassess. **حلّ النقل المكشوف أو استبعد المسارات الحسّاسة وراجع النتيجة.**
- [ ] Obtain Play guidance on persistent identifier linkage and authentication mapping; verify reset and removal. **احسم ربط المعرّفات بكلمات المرور والسجلّات.**
- [ ] Verify timely disclosures and consent where required, including decline and withdrawal in both languages. **جرّب الرفض والتراجع قبل أي وصول غير متوقّع.**
- [ ] Confirm Cloudflare eligibility, authorization, POST size handling and native privacy facts; resolve recipient and retention evidence for routers, credentials, exports and backups. **ثبّت سماح المزوّدين ومين بيحتفظ بشو وقدّيش.**
- [ ] Reconcile all 38 rows, purposes, exceptions, duration and required paths; verify signup and deletion questions privately. **راجع كل نوع وغرضه والحذف، ولا تحوّل المعلّق لـ«لا».**
- [ ] Verify the public URL, both languages, listing identity and monitored contact below. **افتح الرابط بلا تسجيل دخول وطابق اللغتين ووسيلة التواصل.**
- [ ] Confirm restricted access, one English alternative, current fields and approved hardware review coverage. **اختار نص واحد وأمّن طريقة مقبولة لمراجعة الميزات الفعلية.**
- [ ] Verify ads and Advertising ID separately, listing claims, audience/Families, rating and any conditional App content prompts. **راجع الإعلانات ومعرّفها والجمهور والتصنيف حسب الأسئلة الفعلية.**

**SDK evidence to request:** the merge includes AndroidX Startup, Work, Room, the credentials bridge and Google components. Reported contributors include credentials-play-services-auth 1.5.0, play-services-auth 21.1.1, auth-blockstore 16.4.0 and auth-api-phone 18.0.2. Names alone prove neither signup, SMS access nor transfers. Check version-specific disclosures, enabled modules, identifiers, recipients, purposes, security, retention and consent timing against actual release behavior, including lookup/save. Target 36 needs the normal AD_ID permission for Advertising ID access (G11); do not add it just to clear a warning. No evidence of sale or independent certification here; do not infer unseen questionnaire answers from traffic quotas or absence of billing.

**Policy and contact (G2/G5):** the prior public check returned **404**; this is historical, not a fresh result. Verify the exact URL above from About and the designated Console field. Record redirects, final URL, valid HTTPS certificate, successful public response without login or geofencing, globally accessible non-editable HTML (not PDF/download), actual EN/AR text and revision against [the local policy](privacy.html). Check app/listing identity, developer details, recipients, security, retention and deletion. Confirm Qusay Khadour monitors the inquiry channel. GitHub Issues requires an account to post and is public, for general questions only; never request secrets, reports or personal data there. A local page or working browser intent does not establish publication.

## Sources

Public primary-source register accessed **2027-01-01 UTC+03** (audit §§2B.1, 2B.5C); URLs preserved, not refetched here. G1 controls type names over the sample. C2a labels the second link under C2. Recheck changes at filing. R1–R10 are implementation references from §§2B.3–8, not provider observations.

- G1 [Google Play Data safety](https://support.google.com/googleplay/android-developer/answer/10787469?hl=en) — scope, taxonomy, exceptions, purposes and deletion FAQ.
- G1s [Public sample CSV](https://storage.googleapis.com/support-kms-prod/b5v9It2EgwrgyY1gPFVB3jPUypc5lL3oNg2G) — wording reference only; do not import.
- G2 [User Data](https://support.google.com/googleplay/android-developer/answer/10144311?hl=en) — secure handling, identifiers, disclosure and privacy policy.
- G3 [App account deletion](https://support.google.com/googleplay/android-developer/answer/13327111?hl=en).
- G4 [Sign-in details for review](https://support.google.com/googleplay/android-developer/answer/15748846?hl=en).
- G5 [Prepare your app for review](https://support.google.com/googleplay/android-developer/answer/9859455?hl=en).
- G6 [Declare permissions](https://support.google.com/googleplay/android-developer/answer/9214102?hl=en).
- G7 [Permissions and sensitive APIs](https://support.google.com/googleplay/android-developer/answer/16558241?hl=en).
- G8 [Foreground services and full-screen intents](https://support.google.com/googleplay/android-developer/answer/13392821?hl=en).
- G9 [Android local network permission](https://developer.android.com/privacy-and-security/local-network-permission?hl=en&auto_signin=false).
- G10 [Android Manifest.permission](https://developer.android.com/reference/android/Manifest.permission?hl=en&auto_signin=false).
- G11 [Advertising ID](https://support.google.com/googleplay/android-developer/answer/6048248?hl=en).
- G12 [Permissions overview](https://developer.android.com/guide/topics/permissions/overview?hl=en&auto_signin=false).
- C1 [Cloudflare measurement endpoints](https://developers.cloudflare.com/network-quality/reference/measurement-endpoints/).
- C2 [Network Quality overview](https://developers.cloudflare.com/network-quality/).
- C2a [Get started](https://developers.cloudflare.com/network-quality/get-started/).
- C3 [Limits](https://developers.cloudflare.com/network-quality/platform/limits/).
- C4 [Error codes](https://developers.cloudflare.com/network-quality/reference/error-codes/).
- C5 [Authorization tokens](https://developers.cloudflare.com/network-quality/guides/authorization-tokens/).
- C6 [Cloudflare privacy policy](https://www.cloudflare.com/privacypolicy/) — general, not endpoint-specific.
- C7 [Speedtest JavaScript README](https://raw.githubusercontent.com/cloudflare/speedtest/main/README.md) — mutable main; not the Android implementation.
