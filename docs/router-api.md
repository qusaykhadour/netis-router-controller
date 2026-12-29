# Netis WF2409E — [Current web tree & corrected API contracts · 2026-12-29](#ui-4296)

Firmware: `WF2409E-V4.0.1.4296` · Hardware model: `WF2409E` · Vendor: `NETIS` · Web server: `Boa/0.94.14rc21`

> **Evidence legend**
> - **[LIVE]** — observed directly from the physical router during read-only probing (2026-12-27/28; deep re-scan 2026-12-28: live `module_list.js`, `header.js`, `lib.js`, `myTrip.js`, `language_EN/AR.js` fetched fresh + CGI GET probes for 33 `app=` values).
> - **[JS]** — read from the router's own front-end JavaScript served at `http://192.168.1.1/js/*.js` (authoritative for commands; write calls were **not** executed during discovery).
> - **[INFERRED]** — deduced from JS/UI text, still needs confirmation on device.
> - **[UNKNOWN]** — no evidence yet.
>
> The old app's `netcore_get.cgi` / `netcore_set.cgi` + invented JSON models are **wrong** for this firmware and are discarded.

---

## 1. Protocol basics

| Item | Value | Source |
|---|---|---|
| Base URL | `http://<gateway>` (currently `http://192.168.1.1`) | [LIVE] |
| Read endpoint | `POST /cgi-bin/skk_get.cgi` | [LIVE] |
| Write endpoint | `POST /cgi-bin/skk_set.cgi` | [JS] |
| Write-completion poll | `POST /cgi-bin/result.cgi` (empty form body) | [JS] `js_publicPlugin_lib.js` `handleResponse` |
| Login | `POST /cgi-bin/login.cgi` | [JS] `js_login.js` |
| Logout | `POST /cgi-bin/login_exit.cgi` form `app=exit&wl_link=0` | [LIVE] `js/publicPlugin/header.js` `signOut()` fetched 2026-12-28 |
| Content-Type | `application/x-www-form-urlencoded; charset=UTF-8` | [JS] |
| Transport | Plain HTTP only | [LIVE] |

### Read request shape [LIVE]

```
POST /cgi-bin/skk_get.cgi
mode_name=skk_get&wl_link=0&app=<app>
```

Headers used by the router UI: `X-Requested-With: XMLHttpRequest`, `Referer: http://<router>/index.html`. Sending them worked for all probes.

### Write request shape [JS]

```
POST /cgi-bin/skk_set.cgi
mode_name=skk_set&wl_link=0&app=<app>&<command fields...>
```

Some apps have their own `app=` value (e.g. `base`, `mac_filter`, `qos`, `reboot`, `diagnostic`, `passwd`, `sys_time`, `wps`, `advance`, `lan`, `wan`, `multiple_ssid`, `schedule`).

**Exceptions [JS]**: neither envelope is universal. The per-page contracts in [§7](#ui-4296) supersede older sketches. The old `js_<id>.js` names are capture aliases; served paths are `/js/<id>.js`. Do not transfer old line numbers to the new sources.

### Response format [LIVE]

- Body is evaluated by the router front-end with `eval("(" + data + ")")` (`dataDeal`). If evaluation fails it returns `false` (this is also what happens when the server returns the login HTML page).
- **JSON is malformed**: trailing commas appear before `}` and `]`, e.g. `{"id":"1","wlanEnabled":"1","wlanMode":"0",},`. A lenient/pre-cleaning parser is required.
- All scalar values are strings (numbers, flags, MACs, Base64 blobs).
- Request timeout in router UI: 5 minutes (`js_publicPlugin_myTrip.js`).

### Write result flow [JS]

`handleResponse(data, success, failure)`:

1. Parse set response as array; check first element:
   - `"SUCCESS"` → done.
   - `"SETTING"` (device is applying asynchronously) → poll `POST /cgi-bin/result.cgi` once per second, max 60 tries.
   - `"LOCK"` → device busy / locked (error).
   - anything else / parse failure → error.
2. `result.cgi` returns the same `["SETTING"]` / `["SUCCESS"]` shape [INFERRED from parser].
3. **HTTP 200 is not success.** App must require `["SUCCESS"]` (after polling) **and** re-read state and compare.

### Authentication [LIVE + JS]

- `login.cgi` form field: `password=<Base64(UTF-8(password))>` (no username field, no `mode_name`; no username field observed in `js_login.js`).
- **Success criterion [JS `js_login.js:22-36`]**: the `login.cgi` response body must parse as an array whose first element is `"SUCCESS"` (`data[0] == "SUCCESS"`), then the router UI navigates to `index.html`. Any other parseable response shows "login failed". HTTP 200 alone or a redirect is **not** the criterion.
- **Failure response [LIVE 2026-12-28]**: `login.cgi` with a wrong or empty `password` returns HTTP 200 with body `["21"]` (no `Set-Cookie`); the app treats any first element other than `"SUCCESS"` as `LoginRejected`.
- If `passwd == "0"` in `app=base`, the login page shows a mandatory set-password dialog [JS `js_login.js:78-111,133-142`]: it posts `skk_set.cgi` with `mode_name=skk_set&app=passwd&passwd_set=passwd_set&password=<b64>&new_pwd_confirm=<b64>&wl_link=0`, handles the response via `handleResponse`, then redirects to `login.html`.
- HAR #1 requests carried **no `Cookie` header**, and Python probes with no cookies received full CGI data while `index.html`/`diagnose.html` returned the 5087-byte `login.html` redirect. Session is likely bound to client IP (and/or CGI auth is weakly enforced). **Do not rely on this**: app must log in, store credentials in Keystore-encrypted storage, handle login HTML / unparseable responses as "session expired" and re-authenticate.
- `app=base` is called by the login page before authentication (`lang.getVendor`) [JS].
- **Logout [JS `header.js` `signOut(true)`, verified live 2026-12-28]**: `POST /cgi-bin/login_exit.cgi` with form `{app:"exit", wl_link:0}` (no `mode_name`). Success = parsed array `data[0]=="SUCCESS"` → UI redirects to `login.html?s=exitcommand`; otherwise shows exit-fail. (Executed live 2026-12-28 from the PC during the Phase 1 exit gate: returned `["SUCCESS"]`; no router configuration changed.)

### Data encoding quirks [LIVE + JS]

- **Base64 is used for many string fields**, not encryption: SSIDs, `wpaPsk`, hostnames (`arp_host_name`, `comment`), PPP credentials, `ntpTimeZone`. It is standard Base64 of UTF-8.
- **`wpaPsk` encoding confirmed [LIVE 2026-12-28]**: in `app=wlan`, enabled slot 0 returns a 20-character Base64 value that decodes to 15 printable bytes (not plaintext, not double-encoded); disabled guest slots return an empty string. Writes send the new PSK Base64-encoded (§3.7).
- `arp_host_name` and mac-filter `comment` values: `"Kg=="` decodes to `*` and is treated by the router UI as **unnamed device** (same for empty).
- Comment fields are sent **already Base64-encoded**; when blocking from the client list the router UI re-uses `arp_host_name` verbatim (do **not** double-encode).
- `mac_filter` list entries carry schedule fields `day` (bitmask 1..127, 127 = every day) and `time` (`"all"` or `HH:MM-HH:MM` style) — rule-level scheduling exists in the firmware [LIVE for values, JS for semantics].
- `broadSSID`: **`0` = SSID visible (broadcast on), `1` = hidden** — confirmed by comparing `wlan[0].broadSSID=0` with a real Wi-Fi scan that sees `Elia110` on BSSID `XX:XX:XX:XX:XX:XX`.
- `conn_speed` is the router homepage's single **"Current network speed"** value (combined WAN throughput, no up/down split) [JS label + LIVE calibration below]. It is displayed with binary units (B/K/M/G → bytes/s assumed).

#### `conn_speed` calibration [LIVE]

| Condition | `conn_speed` (routerState) |
|---|---|
| Idle (before/after) | mostly `0` – `7,000`, occasional spikes up to ~`740,000` (other LAN clients) |
| 10 MB HTTPS download in progress (~513 KB/s measured on PC) | `170,000` – `485,000`, mean ≈ `310,000` |
| `routerInfo.conn_speed` sampled same time | lower values (`0` – `122,000`), different instantaneous sample |

Interpretation: instantaneous WAN byte-rate estimate. Treat unit as **bytes/s (approx.)**, label as estimate, never present as exact. There is no separate upload/download reading and no byte counter.

---

## 2. Verified read endpoints [LIVE]

All requests: `POST /cgi-bin/skk_get.cgi` with `mode_name=skk_get&wl_link=0&app=<app>`.

### 2.1 `app=routerState` (homepage, fast poll)
Keys: identity (`version, model, vender, ax_support, tr069, wl2g_idx, appFlags, opMode, passwd`), `uptime` (seconds), `wlan[6]` (`id, wlanEnabled, wlanMode`), `arpList[]`, `macFilterNum`, `macFilterList[]`, `qosEnabled`, `qosRuleNum`, `conn_speed`, `connected`, WAN status (`st_wanIpAddr, st_wanSubMask, st_wanDefGw, st_wanIpAddr2, st_wanSubMask2, st_wanDefGw2, st_wanMacAddr, st_dns1, st_dns2`, `st_ipv6*`, `connectedv6`).

`arpList[]` entry: `id, arp_ip, arp_mac, arp_host_name (b64), is_qos_idx, qos_up_limit, qos_down_limit` (plus `macFilterNum`/`qosRuleNum` injected by JS).
**No** `up_speed`, `down_speed`, `link_speed` — those identifiers only exist in commented-out template code in `js_host_list.js`.

`macFilterList[]` entry: `id, comment (b64), rule (0=deny, 1=permit), macAddr, day, time`.

### 2.2 `app=routerInfo` (device info / dashboard)
Keys add: `cpu` (`"14%"`), `mem` (`"56%"`), `conn_speed`, `connected`, WAN status, `st_ipv6LanLinkLocalAddr`, `st_ipv6LanIpAddr`, `connectedv6`, `st_ipv6WanList`, `st_lanIpAddr`, `st_lanSubMask`, `st_lanDefGw`, `w24g_showchannellist`, `w5g_showchannellist`, `wireless_rate`, `wire_rate`, `flash`, `dhcpEnabled`, `dhcpClientStart`, `dhcpClientEnd`, `deviceName`, `wan[]`.
Sample values: `wireless_rate` likely `300Mbps`, `flash` `64MB` (JS fallbacks show `data.wireless_rate || "300Mbps"`), `deviceName=Netis-WF2409E`.
**No** temperature, no optical/DSL/VDSL/SNR/line-rate fields exist anywhere in the responses or JS.

### 2.3 `app=wlan` (SSIDs, radios, clients on Wi-Fi)
Top-level: identity + `upnpEnabled`, `wlanNum` (=1), `wlan[6]`, `wlanInfo[1]`.

`wlan[]` entry (full config, secrets masked here):
`id, ssid (b64), channel, wlanMacAddr, lockDown, wepKey…, fragThreshold, rtsThreshold, supportedRates, basicRates, beaconInterval, preambleType, authType, ackTimeout, acl*, scheduleRule*, broadSSID, wlanEnabled, inactivityTime, rateAdaptive*, dtimPeriod, wlanMode, networkType, iapp, protection, mc2u_disable, defaultSSID, blockRelay, macclone, wlanBand, fixedTxRate, rfPower, regDomain, retryLimit, lowestMlcstRate, encrypt, wpaAuth, wpaPskType, wpaPsk (b64 secret), wpaGroupRekeyTime, enable1X, wpaPskFormat, macAuthEnabled, wpa2Cipher, wpa11w, sha256, wds*, mesh*, wmm, uapsd, wscPin (secret), wscEnabled, wscMethod, wscConfigured, wsc*, channelWidth, channelBand, aggregation, shortGI, access, STBCEnabled, LDPCEnabled, CoexistEnabled, phyBand, macPhyMode, TxBeamforming, TxbfMu, tdls_*, CountryStr, tx_restrict, rx_restrict`.

Current live mapping:
- `wlan[0]` (index 0, `wl2g_idx=0`): main 2.4 GHz AP — SSID `Elia110`, enabled, `broadSSID=0` (visible), `encrypt=4` (WPA2-PSK), `wlanBand=11` (802.11b/g/n), `channel=0` (Auto; actual 3), `channelWidth=1` (40M), `rfPower=100`, `wscEnabled=1`.
- `wlan[1..4]`: guest / multi-SSID slots, disabled, default SSID `netis-VIP`.
- `wlan[5]` (`id=6`, `wlanMode=1`): second-radio/repeater slot, disabled. 5 GHz hardware is absent (`single_freq`, `ax_support=0`).
- `wlanInfo[0]`: `st_channel` (actual channel, e.g. `3`), `st_wlconn`, `apLinkList[]`.

`apLinkList[]` entry [LIVE]: `{id, ssid (b64), host (plain hostname), mac, rssi (positive int, 0–100 style), tx_packets, rx_packets}`.
- Only **Wi-Fi associated** clients appear; wired clients appear only in `arpList`.
- Counters are **packets**, not bytes. No per-device byte counter, no speed, no duration, no link rate.

### 2.4 `app=wan_lan` (WAN config + LAN/DHCP)
Keys: identity, `dns1, dns2, wanNum, wan[1], macClone, nic0Addr, nic1Addr, lanIpAddr, lanSubMask, lanDefGw, dhcpEnabled, dhcpClientStart, dhcpClientEnd, dhcpLeaseTime, stpEnabled, deviceName, domainName, ipv6*, lanAutoDns, lanDns1, lanDns2, conn_speed, connected, st_wan*, st_dns*, st_ipv6*`.
`wan[0]` (redacted): `id, ifIndex, ifname=eth1, mac, type, ctype, vlan, vlanId, vlanPri, napt, qos, igmp, route, ver, dhcp, ipAddr, subMask, defGw, hostName, pppUsername (b64), pppPassword (b64, secret), servDomain, acName, servName, connType, idleTime, mppe, map, ipoeMtu, pppMtu, pptpMtu, l2tpMtu, ipv6*`.
Live: `lanIpAddr=192.168.1.1`, `lanSubMask=255.255.255.0`, `dhcpEnabled=2` (router enum, JS `lan_setup` builds it from checkbox bits), pool `192.168.1.100`–`192.168.1.200`, lease `86400`, `stpEnabled=0`, `deviceName=Netis-WF2409E`.
`app=wan` returns an **empty body** for GET — use `wan_lan` [LIVE].

### 2.5 `app=filter` (Access Control lists)
Keys: identity, `ipFilterEnabled/Mode/Num/List`, `ipv6Filter*`, `macFilterEnabled/Mode/Num/List`, `urlFilterEnabled/Mode/Num/List`.
Live: `macFilterEnabled=1`, `macFilterMode=1`, `macFilterNum=2`, two entries rule `0` (deny), `day=127`, `time=all`, comments `Kg==` (`*`) and empty; IP/IPv6/URL filters empty/disabled.

### 2.6 `app=qos`
Keys: identity, `qosEnabled=1`, `qosSpeed_up=0`, `qosSpeed_down=0`, `qosRuleNum=5`, `qosList[5]`:
`{id, comment (b64), macAddr, rate_up, rate_down, ceil_up, ceil_down}`. **Correction 2026-12-29:** `qosSpeed_up/down` are labeled **Mbps** for the connection. The client popup labels `ceil_up/down` **KB/s**, with zero meaning unlimited. It fixes `rate_up/down` at 0; no selectable minimum or independent unit for these was verified. See [client limits](#client-limits) and [global QoS](#global-qos).

### 2.7 `app=time`
`time_now` (`2026/12/27 21:54:50`), `sys_date`, `sys_date2`, `sys_date3`, `sys_time`, `sys_time2`, `sys_time3`, `ntpEnabled=1`, `ntpTimeZone` (b64), `ntpServIp=time.windows.com`.

### 2.8 `app=mode`
Identity + `wlanInfo, wlanNum, wlan, dns1, dns2, wanNum, wan[1], lan*, dhcp*, stpEnabled, deviceName, domainName, ipv6*, lanAutoDns, lanDns1, lanDns2`.

### 2.9 `app=sys_log`
`{"sys_log_list":[{id, time, msg}]}` — live DHCP log lines (contain hostnames/MACs/IPs; treat as sensitive, never log to logcat).

### 2.10 `app=base` (pre-auth capable)
Identity, `wlan[6]` enabled/mode only, `conn_speed`, `connected`, WAN status + DNS. No `uptime`, no `arpList`.

### 2.11 `app=diagnostic` [LIVE 2026-12-28]
GET (poll) returns `{"result":"The Router is ready."}` while idle. While a test runs, the router UI polls this every 1 s and splits `result` by `;` into lines [JS `js_diagnose.js`]. The `type` wire values are confirmed from the logged-in `diagnose.html` [LIVE 2026-12-28]: `diagnose_type` radio `id="ping" value="1"` (checked by default) = Ping, and `id="trace_router" value="2"` = Tracert; form `#diagnose_frm`, target input `#ip` (`maxlength="31"`). Labels are Ping/Tracert only (`language_EN` `radio-txt`, same in AR).

### 2.12 Initial module registry [2026-12-28]; runtime overrides for Mesh and TR-069 in §7

`ROUTE_INFO`: `single_freq=true`, `switch_language=true`, `reboot_time=90`, `model="WF2409E"`, `supportApp=true`. Top menus link to `index.html`, `network.html`, `application.html`, `system.html` (plus `sms.html` and `phone_control_router.html` entries that are `off`/conditional in `header.js`). Each module id maps to `<id>.html` + `js_<id>.js`. `display` is the router UI's own visibility flag on this unit:

| Menu | Modules (`display` on this unit) |
|---|---|
| index | `host_list`(T), `wlan_setup`(T), `lan_setup`(T), `wan_setup`(T) |
| network | `rf_power`(T), `multiple_ssid`(T), `iptv`(T), `wps`(T), `mesh`(T), `bridge`(F), `ip_mac_binding`(T), `wlan_mode`(T), `developer`(T) |
| application | `port_mapping`(T), `ddns`(T), `remote_access`(T), `igmp`(T), `tr069`(F), `qos`(T), `vpn`(T), `openvpn_client`(F), `openvpn_server`(F), `access_control`(T), `network_mode_4g`(F), `sms`(F) |
| system/tools | `password`(T), `watch_dog`(T), `schedule_setting`(T), `time_setting`(T), `reset`(T), `restart`(**F** — page/JS exist, menu hidden), `upgrade`(T), `backup`(T), `dial_up_log`(T), `diagnose`(T), `router_info`(T) |

Additional GET apps probed live 2026-12-28 (all `mode_name=skk_get&wl_link=0&app=<app>`, HTTP 200): `dhcpInfo` (incl. `dhcpRsvdIpList` reservations), `iptv` (VLAN/port mode fields), `pingWatchdog` (`pingWdogEnable=0` currently), `portMapping` (incl. `dmzEnabled/dmzHost`, `portFw*`), `ddns` (**contains `ddnsPassword` — secret, never cache**), `remoteACL` (`remoteFTP/TR069/HTTP/HTTPS/PING/SSH`), `vpn` (passthrough toggles), `igmp` (`igmpProxyEnabled=1`, `igmpSnoopEnabled=1`), `tr069` (hidden module; read contains ACS/connection passwords — **secret, never cache**), `rebootSchedule` (`scheduleRuleNum=0`), `upgrade` (`autoUpdate`, `curr_ver`, `new_ver`).

Apps whose plain GET returned an **empty body** live: `easymesh`, `multiple_ssid`, `advance`, `upnp`, `remote_access`, `ovpn`, `schedule`, `address_reservation`, `wan`, `lan`, `modem`, `status`. These are set-only apps, need extra params, or are read via another app (e.g. mesh page GET sends **no** `app=` at all; `advance`/`upnp` state comes from `app=wlan`; guest state from `app=wlan` slots). Do not build reads on them.

App classification for our product: **core** = host_list/routerState, wlan_setup, lan_setup+wan_setup (read), router_info, access_control (mac filter), qos, time_setting, dial_up_log/sys_log, diagnose; **gated extras** = multiple_ssid (guest), wps, restart/reboot, password change, rf_power/developer, schedule_setting, watch_dog, ip_mac_binding, port_mapping, ddns, remote_access, igmp, vpn, iptv, mesh, wlan_mode — implement only if verified on device (Phase 4 gates), otherwise hidden; **never in app** = reset (factory reset), upgrade (firmware upload), backup/restore config upload (dangerous, router reboot side effects); **hidden on this unit** (`display:false`) = bridge, tr069, openvpn_client/server, network_mode_4g, sms, restart menu entry.

---

### 2.13 Fields consumed by Phase 2 read models [LIVE 2026-12-28]

All confirmed from live responses fetched 2026-12-28 (sanitized copies in `app/src/test/resources/fixtures/`):

- `wlan`: `identity`, `wlanNum`, `wl2g_idx`, `wlan[]` (read keys: `id, ssid (b64), wlanEnabled (0/1), broadSSID (0/1, hidden), encrypt, wlanBand, channel, channelWidth, wlanMacAddr, wscEnabled, wscConfigured, wlanMode, access, rfPower`), `wlanInfo[0].st_channel`, `wlanInfo[0].apLinkList[]` (`id, ssid (b64), host (plain, `*` = unknown), mac, rssi, tx_packets, rx_packets`). Secret keys in `wlan[]` (`wpaPsk`, `wepKey`, `wscPin`, `wds*`, `mesh*`) are never parsed or stored.
- `wan_lan` (top-level status fields): `connected (1/0)`, `st_wanIpAddr, st_wanSubMask, st_wanDefGw, st_wanMacAddr, st_dns1, st_dns2`, `lanIpAddr, lanSubMask, dhcpEnabled (2 live), dhcpClientStart, dhcpClientEnd, dhcpLeaseTime (86400), stpEnabled (0), deviceName, domainName, nic0Addr, nic1Addr, lanAutoDns`. `wan[0].pppUsername/pppPassword` are secrets and never parsed.
- `time`: `time_now` (`2026/12/28 01:40:10`), `sys_date` (`2026`), `ntpEnabled (1/0)`, `ntpTimeZone` (b64, live `MCAx` = `0 1`), `ntpServIp` (`time.windows.com`).
- `filter`: `macFilterEnabled (1/0)`, `macFilterMode (1 live)`, `macFilterList[]` (same shape as routerState: `id, comment (b64), rule, macAddr, day, time`), `ipFilterEnabled (0)`, `urlFilterEnabled (0)`.
- `qos`: `qosEnabled (1/0)`, `qosSpeed_up`, `qosSpeed_down` (Mbps), `qosRuleNum`, `qosList[]` (`id, comment (b64), macAddr, rate_up, rate_down, ceil_up, ceil_down`) — client ceilings labeled KB/s, not Mbps.
- `sys_log`: `sys_log_list[]` (`id, time, msg`), live 32 entries on 2026-12-28 (26 on the first check); never logged or cached.

---

## 3. Write commands (from router JS; NOT yet executed)

Historical write sketches; **not a universal request template**. Do not prepend `mode_name` to §3.1–§3.5 or client actions in §3.6. Use the page-specific envelopes in [§7](#ui-4296). No write tests authorized.

### 3.1 Block a MAC (add deny rule) — `js_host_list.js:152-176`
```
app=mac_filter&macFilterList=add&rule=0&day=127&time=all&id=<macFilterNum>&comment=<arp_host_name or empty>&macAddr=<mac>&wl_link=0
```
- `id` = current `macFilterNum` (router uses it as next id; copy its behavior and verify).
- `comment`: reuse `arp_host_name` value verbatim (already Base64), or Base64(name).
- Applies immediately only if `macFilterEnabled=1` and `macFilterMode=1` (blacklist) — confirm mode semantics before enabling writes (see §5).

### 3.2 Unblock a MAC (delete deny rule) — `js_host_list.js:352-376`
```
app=mac_filter&macFilterList=del&id=<entry id>&macAddr=<mac>&rule=0&day=127&time=all&wl_link=0  (conditional comment: see §7.1.1)
```
Verify the entry is gone from `app=filter.macFilterList`.

### 3.3 Add/modify rule (access-control page) — `js_access_control.js:1937-1965`
`comment=Base64(name)`, `rule` (0=deny, 1=permit), `day` (bitmask), `time`, `macAddr`, `macFilterList=add|mod`, `id` (for `mod`), `app=mac_filter`, `wl_link=0`.

### 3.4 Delete all rules of a list — `js_access_control.js:1859-1875`
`app=mac_filter&macFilterList=del_all&macFilterList_set=del_all` (same pattern for ip/url/ipv6 lists).

### 3.5 MAC filter mode / enable — `js_access_control.js:1081-1097`
```
app=mac_filter&mac_filter_arg_set=save&macFilterEnabled=<0|1>&macFilterMode=<0|1>&wl_link=0
```
Mode mapping evidence [JS+LIVE, deep scan 2026-12-28]: language `radio-txt` order for every filter is `[Enable, Disable, Whitelist…, Blacklist…]`; `js_access_control.js` paints radios with `$("input[name='mac_filter_status']").val([macFilterEnabled])` and `.val([macFilterMode])` and saves the checked radio `val()`; live state is `macFilterEnabled=1`, `macFilterMode=1` with `rule=0` entries shown in the host-list **Blacklist** tab (`formatBlackData` lists `rule*1==0` entries from `macFilterList`); rule select values are confirmed in language selects (`mac_filter_rule`: `0`=Prohibit, `1`=Allow). => **`1`=enable / `0`=disable; `0`=whitelist / `1`=blacklist**. Confirmed from the logged-in `access_control.html` [LIVE 2026-12-28]: `mac_filter_status` radios are `value="1"` (id `mac_filter_enable`) and `value="0"` (id `mac_filter_disable`); `mac_filter_mode` radios are `value="0"` (id `mac_filter_mode_deny` = default-deny = whitelist) and `value="1"` (id `mac_filter_mode_permit` = default-permit = blacklist), matching the `radio-txt` label order `[Enable, Disable, Whitelist…, Blacklist…]`. The same `0`=default-deny/whitelist and `1`=default-permit/blacklist value pair is used by `ip_filter_mode`, `dns_filter_mode`, and `ipv6_filter_mode` (`ip_filter_status` is `1`/`0`). Mapping fully confirmed — no inference left.

### 3.6 Per-device bandwidth limit (QoS) — `js/host_list.js:177–250`, global `js/qos.js:67–120`
Set/modify:
```
app=qos&qosList=add|mod&id=<is_qos_idx == 0 ? qosRuleNum : is_qos_idx>&macAddr=<mac>&comment=<b64>&rate_up=0&rate_down=0&ceil_up=<n>&ceil_down=<n>&wl_link=0
```
Delete: `app=qos&qosList=del&id=<is_qos_idx>&macAddr&comment&rate_up=0&rate_down=0&ceil_up=0&ceil_down=0&wl_link=0`. Client forms omit `mode_name`; ceilings are labeled KB/s.
Global: `mode_name=skk_set&app=qos&qos_arg_set=save&qosEnabled=<0|1>&qosSpeed_up=<n>&qosSpeed_down=<n>&wl_link=0` in Mbps; **disabling can append `qosList=del_all`** after a conditional confirmation (`js/qos.js:101–110`).
Router UI refuses per-device limit when global QoS disabled unless limits are 0 → app must confirm/guide enabling global QoS.

### 3.7 Wi-Fi main settings — `js_wlan_setup.js:106-148`
```
app=base&wl_base_set=save&wscConfigured=1&wl_idx=<wl2g_idx>  (0 on this unit)
&wlanEnabled=<0|1>&broadSSID=<0 visible|1 hidden>&ssid=<b64>&encrypt=<0|2|4|6>&wpaPsk=<b64, only if encrypt!=0>
&wlanBand=<1|2|8|3|10|11>&channelWidth=<0=20M|1=40M>&channel=<0=Auto|1..13>&wl_link=0
```
Value tables (from `language_EN` select definitions, `ax_support=0` removes WPA3 16/20 on this model):
- `encrypt`: 0 Not encrypted, 2 WPA-PSK, 4 WPA2-PSK, 6 WPA/WPA2-PSK.
- `wlanBand` (2.4G): 1 802.11b, 2 802.11g, 8 802.11n, 3 b/g, 10 g/n, 11 b/g/n.
- `channelWidth` (2.4G): 0 20M, 1 40M.
- `channel`: 0 Auto, 1–13.
The form **requires all fields** — always echo current values for untouched fields.

### 3.8 Guest / multi-SSID — `js_multiple_ssid.js` `setData()` [JS, field list verified 2026-12-28]
```
mode_name=skk_set&app=multiple_ssid&multiple_ssid_set=save&wl_link=0&access=0
&wl_idx=<wl2g_idx + 2>&wlanMacAddr=<slot mac from current wlan read>&ssid=<b64>
&wlanEnabled=<0|1>&encrypt=<0|2|4|6>&wpaPsk=<b64, only if encrypt!=0>
&broadSSID=<hidden ssid_broadcast>&multiple_sele=1
```
`access=0` is hard-coded by the router UI. Page state is read from `app=wlan` slots (the page's `app=multiple_ssid` GET returned an **empty body live 2026-12-28** — do not rely on it; verify edits by re-reading `app=wlan`). On `ax_support=0` units the page removes encrypt options `16`/`20` (no WPA3).

### 3.9 WPS — `js_wps.js` [JS, exact active calls verified 2026-12-28; single-freq UI calls pass no `type`]
- Enable/disable (`set()`): `mode_name=skk_set&wps_set=ap&wscEnabled=<0|1>&wl_link=0` — **no `app=` field** (a `wl_idx` is only added in the commented-out dual-band code path).
- PBC pairing (`set_wps()`): `wps_set=ap&wps_mode=pbc&app=wps&wl_link=0` — **no `mode_name`** in the active call.
- New PIN (`getPinCode()`): `mode_name=skk_set&wps_set=mkpin&wl_link=0` — **no `app=`, no `wl_idx`** in the active call.
State is read from `app=wlan` (`wscEnabled`, `wscPin` — PIN is a secret: mask, never store/log). PBC has no readable “paired” state; treat its result as unverified-by-readback.

### 3.10 Reboot — `js_restart.js` [JS verified 2026-12-28]
`mode_name=skk_set&reboot_set=1&app=reboot&wl_link=0`. Router UI then counts down `ROUTE_INFO.reboot_time` = **90 s** [LIVE `module_list.js`]; verify via uptime reset + reachability. Note: the `restart` module is `display:false` in the menu on this unit (page/JS still exist at `restart.html`).

### 3.11 Diagnostics — `js_diagnose.js` [JS verified 2026-12-28]
Start/stop (`set_data()`): POST `skk_set.cgi` with `{IpAddr:<input #ip>, type:<checked diagnose_type radio val>, tools_set:<1 start|0 stop>, app:"diagnostic", wl_link:"0"}` — **no `mode_name`**. Poll `app=diagnostic` GET every 1 s while running; `result` is `;`-separated output (idle result `"The Router is ready."` confirmed live, §2.11). Input validation `diagnose_frm`: `#ip` type `ip_domain`. `type` wire values confirmed from logged-in `diagnose.html` [LIVE 2026-12-28]: `1`=Ping (default), `2`=Tracert; labels are Ping/Tracert only. There is also a hidden AT-command variant (`diagnose_at`, modem) with no menu module on this unit — ignore.

### 3.12 Admin password — `js_password.js:39-77`
`app=passwd&passwd_set=passwd_set&password=<b64>&new_pwd_confirm=<b64>&wl_link=0`; on success router returns to `login.html`.

### 3.13 Time / NTP — `js_time_setting.js` `setData()` [JS, full field list verified 2026-12-28]
```
mode_name=skk_set&time_set=1&app=sys_time&wl_link=0&ntpEnabled=<0|1>
  NTP on : &ntpTimeZone=<Base64(zone select value)>
  NTP off: &date=<YYYY>&date2=<MM>&date3=<DD>&time=<HH>&time2=<MM>&time3=<SS>
```
Zone select values are defined in `language_EN` (`time_zone_sel`): `"12 1"`, `"11 1"`, …, `"0 1"`, `"-1 1"`, …, `"-12 1"` where the number is **negated GMT offset** (e.g. `"-5 1"` = GMT+05:00 Islamabad, `"5 1"` = GMT-05:00 New York). Read-back via `app=time` (`time_now`, `sys_date*`, `sys_time*`, `ntpEnabled`, `ntpTimeZone` b64, `ntpServIp`). Safest write: echo the currently-read zone value unchanged when only toggling NTP.

### 3.14 Advanced Wi-Fi / RF — `js_rf_power.js`, `js_developer.js`
- RF power: `app=advance&multiple_ssid_set=save&rfPower=<n>&wl_idx=<idx>`.
- Advanced: `app=advance&wl_advance_set=save&wl_idx=<idx>&fragThreshold&rtsThreshold&regDomain&preambleType&aggregation&blockRelay&shortGI&wmm&protection`.
- UPnP: `app=upnp&upnp_set=save&upnpEnabled=<0|1>`.
- LAN: IPv4 includes `lanDns1,lanDns2`; `app=lan` unless the LAN address changes, then `app=reboot` with `reboot_set=1`. IPv6 uses `app=ipv6_lan`.
- WAN: `app=wan&wan=mod&id=1&ifIndex=1` plus numeric `type,dhcp` and branch fields. `wanType` is **deleted** before dispatch. See §7 for the separate port-rate request and IPv6.
- Schedules: read `rebootSchedule`, write `schedule`. Only Restart (`type=1`) was found in this menu. `wlan[].scheduleRuleArray` is a response key, not evidence of a Wi-Fi scheduler or automatic unblock action in this UI.
- Backup/restore: `upload_config.cgi`; firmware: `upload_fw.cgi` + `app=update`/`update.cgi` (out of v1 scope; keep hidden or read-only status).

### 3.15 Other apps referenced in JS (out of core scope)
`survey` (`/cgi-bin/skk_survey.cgi`, repeater AP scan), `easymesh`, `dhcpInfo`, `address_reservation`, `portMapping`, `virtual`, `dmz`, `ddns`, `remoteACL`, `remote_access`, `igmp`, `vpn`, `ovpn`, `pingWatchdog`, `watchdog`, `tr069`, `modem`, `bridge`, `iptv`, `ip_mac_binding`.

---

## 4. Live sample snapshot (redacted, 2026-12-27/28)

- Firmware `WF2409E-V4.0.1.4296`, `deviceName=Netis-WF2409E`, `uptime` ≈ 392,000 s (~4.5 days) → router was not rebooted recently.
- WAN: `connected=1`, `st_wanIpAddr=172.20.0.194/32`, GW `172.20.0.1`, DNS `8.8.8.8`, `8.8.4.4`, WAN MAC `XX:XX:XX:XX:XX:XX`, `connectedv6=0`.
- CPU `2–18 %`, RAM `56 %`.
- `arpList` 6 clients (5 phones/laptops + unnamed `*`), SSIDs on Wi-Fi: `Elia110` (visible, WPA2, ch 3, 802.11n).
- `apLinkList` 4 Wi-Fi clients with RSSI 50–75 and packet counters; 2 wired/absent Wi-Fi ones only in `arpList`.
- Blacklist (`mac_filter`): 2 deny rules; QoS: enabled, 5 device rules; UPnP off; IPv6 off; `ntpEnabled=1`.

---

## 5. Prompt requirement → real capability matrix

Legend: **YES** real & readable/writable · **READ** readable only · **NO** not supported by this firmware (app must show "Unavailable"/hide) · **APP** app-side feature built on real router data.

| Prompt requirement | Verdict | Evidence / notes |
|---|---|---|
| Auto-detect gateway, model, HW, FW | YES | `base`/`routerState`/`routerInfo`: `model`, `version`, `vender`; gateway from Android `LinkProperties` |
| Real login & session | YES | `login.cgi` password only (Base64); expiry detection; no username exists → UI asks only password |
| Home Wi-Fi + VPN (Tailscale) access | YES (APP) | target is always a private IP (`192.168.x.x`); app restricts cleartext HTTP to private/link-local/CGNAT hosts only |
| Device name, IP, MAC, online status | YES (READ) | `arpList` + `apLinkList`; unnamed = `*`/empty |
| Device band/type (Wi-Fi vs wired) | READ | Wi-Fi if present in `apLinkList` (SSID known), else wired/ARP-only |
| RSSI | READ (Wi-Fi only) | `apLinkList[].rssi` |
| Link speed, connected duration | NO | no fields exist → show "Unavailable" |
| Per-device live up/down speed | NO | not in `arpList` (commented-out code only) → "Unavailable" |
| Per-device data usage (bytes) | NO | only `tx_packets`/`rx_packets` for Wi-Fi clients; label as packet counts |
| First/last seen, remembered devices, states | APP | Room history from polls: Online / Offline / Stale; never invent data |
| Merge by MAC, hide WAN interfaces | APP | normalize MAC; exclude router's own WAN/`nic0`/`nic1` and gateway entries |
| Custom names, categories, icons | APP | Room; never written to router (router has no field) |
| Randomized MAC detection, unknown devices, new-device notification | APP | locally-administered bit heuristic; notification on new MAC |
| Block / unblock via real mechanism | YES (write, to verify on device) | `mac_filter` add/del (`rule=0` deny) via `skk_set.cgi`; requires `macFilterEnabled=1` |
| Blacklist / whitelist mode detection | READ (mapping confirmed, §3.5) | `macFilterMode` (0=whitelist, 1=blacklist) + `macFilterEnabled` (1/0) confirmed from radio values in logged-in `access_control.html`, JS paint/save, and live state; whitelist-mode blocking disabled with explanation |
| Temp block 15m/30m/1h/2h/custom + auto-restore | APP | WorkManager one-off job → del rule + verify; warning: phone must be online/reachable at restore time; router has no unblock timer |
| Never block managing phone | APP | compare target IP with phone's current Wi-Fi IP (`LinkProperties`) mapped via `arpList`; block own/unknown-identity misuse edge cases guarded |
| Block history + verification | APP | Room op log: requested vs read-back state, result, timestamp |
| Wi-Fi SSID list, enable, security, channel, width, device count | YES (2.4G main SSID) | `app=wlan` + enum tables from language file; `broadSSID` inverted verified; item-level devices only for main SSID via `apLinkList.ssid` |
| Change SSID / password / hidden / enable / channel / width / mode | YES (write, to verify on device) | `app=base&wl_base_set=save` full-form echo |
| 5 GHz band | NO | `ax_support=0`, `single_freq`, one radio, `wlanNum=1` → hide/"Unavailable" |
| Guest Wi-Fi | YES (write, unverified on device) | `multiple_ssid` set field list verified in JS (§3.8); state read from `app=wlan` slots 1–4; enable only after device verification |
| Model/FW/uptime/CPU/RAM | YES (READ) | `routerInfo`, `routerState` |
| Temperature | NO | no field in any response/JS → "Unavailable" |
| Internet status, WAN IP, DNS | YES (READ) | `connected`, `st_wanIpAddr`, `st_dns1/2` |
| Fiber/DSL stats, signal quality, line errors | NO | router is Ethernet WAN; no xDSL fields → "Unavailable" |
| Live up/down speed | READ (combined only) | `conn_speed` single combined value, approx. bytes/s; no direction split |
| Live total traffic / daily-weekly-monthly usage | APP estimate | integrate sampled `conn_speed` over time; store buckets + gaps in Room; label as estimate; ranges 7/30/60/custom; billing cycle config; CSV/PDF export |
| Per-device usage | NO | label "live speed only / unavailable"; show packet counters only where present |
| Reboot | YES (write, to verify on device) | `mode_name=skk_set&reboot_set=1&app=reboot&wl_link=0`; 90 s downtime (`reboot_time`); menu entry hidden (`display:false`) but page/JS exist; verify uptime reset |
| DNS config | READ ok / write gated | LAN DNS fields are readable in `wan_lan` (`lanAutoDns`, `lanDns1`, `lanDns2`); WAN DNS in `wan[]`. Changing either goes through the long WAN/LAN forms (LAN save even triggers reboot) → hide DNS editing in v1, only expose if verified in Phase 4 |
| WPS | YES (write, unverified on device) | §3.9: enable and new-PIN omit `app` but include `mode_name`; PBC uses `app=wps` without `mode_name`; state from `app=wlan` (`wscEnabled`/`wscPin`) |
| MAC filter mode | YES (write, to verify) | `mac_filter_arg_set=save` |
| Per-device bandwidth limits | YES (JS only for writes) | `qosList=add/mod/del`: client KB/s, global Mbps. No measured enforcement, per-IP editor or rate guarantee established. |
| Parental controls (time schedules) | PARTIAL | `mac_filter` rules accept `day`/`time`; UI semantics unverified → keep out of v1 unless verified |
| Channel config | YES (write, to verify) | `channel` 0..13 in Wi-Fi form |
| Diagnostics / ping test | YES (write, unverified on device) | `app=diagnostic` set/poll verified in JS (§3.11), idle poll result confirmed live; `type` wire values confirmed from logged-in `diagnose.html`: `1`=Ping, `2`=Tracert (§2.11) |
| Speed test | NO (router) | firmware has no speed-test feature → hide; do not fake one |
| Paranoid/Learn Mode | APP | OkHttp interceptor limited to router host; method/path/params (masked), status, trimmed response; highlights MAC/blocking POSTs; filter/search; never executes or exports secrets |
| Confirmation flow + verification | APP | select → confirm screen (old vs new, secrets masked) → single-flight execute → `result.cgi` poll → re-read → compare → history |
| Arabic + English, RTL | APP | existing string resources unused by old code → rewire |
| Background monitoring, notifications, WorkManager | APP | periodic worker (≥15 min) + foreground adaptive polling; new-device & restore notifications |

---

## 6. Historical checklist (2026-12-28) — superseded by §7, notably the two distinct QoS units

Deep re-scan 2026-12-28 (live `module_list.js`/`header.js`/`lib.js`/`myTrip.js`/`language_EN`+`language_AR` fetched fresh from `http://192.168.1.1`, page JS from the HAR-captured authenticated session, CGI GET probes for 33 `app=` values) **closed**: logout fields (§1), complete module inventory + display flags (§2.12), QoS units = Mbps (§2.6), `sys_time` full field list + zone value format (§3.13), WPS exact calls (§3.9), guest/multi-SSID field list (§3.8), diagnostic idle poll (§2.11), rule values 0=Prohibit/1=Allow, empty-GET app list (§2.12), `wpaPsk` response encoding = Base64 (§1, live `app=wlan` re-check 2026-12-28). Logged-in browser fetch 2026-12-28 **closed the last read-only items**: protected `diagnose.html` (`diagnose_type` values `1`=Ping/`2`=Tracert, input `#ip` maxlength 31, §2.11/§3.11) and protected `access_control.html` (literal radio values: `mac_filter_status` `1`=Enable/`0`=Disable, `mac_filter_mode` `0`=whitelist/id `mac_filter_mode_deny`/`1`=blacklist/id `mac_filter_mode_permit`; same pairs for IP/DNS/IPv6 filters, §3.5). No read-only scan items remain:

1. Device-side write verification in Phase 3 (block/unblock test on a test MAC, Wi-Fi SSID round-trip, then restore) — including the exact `["SUCCESS"]`/`["SETTING"]`/`result.cgi` payloads of real writes. No write is claimed to work before this.
2. `conn_speed` unit/accuracy verification on device (compare with a download as above).

---

## Full Web UI Live Audit & Missing Settings

### Coverage and evidence — 2026-12-28

**Partial, not 100%.** Observed through UI Automation in the existing signed-in Netis browser panel on the right of the DeepSeek Harness desktop window. This pass did not use Playwright, cross-session cookies, DevTools, network logging, or new JavaScript extraction. It reached **11 authenticated HTML pages: 2 category pages (`index.html`, `network.html`) and 9 settings/client modules**. Direct navigation within the existing panel to `ip_mac_binding.html` redirected to `login.html`; no further protected navigation was attempted. Cause not established. The unlabeled hamburger was not exposed as a usable accessibility control and screenshots were unavailable to the active model, so navigation used identified safe links and the existing panel address bar. UI Automation did not expose the contents of the WAN connection-type popup on expansion; no option was selected. Current values of secrets and client identifiers are not included.

**Evidence labels:** **UI** = controls observed in this signed-in pass; **Prior** = existing §1–§6 discovery, not independently captured during this pass; **Pending** = not visually inspected (or conditional form/options not exposed) in this pass. Reading form controls and tab navigation did not send a deliberate configuration mutation; no Save/Apply/Delete/Restart or one-click setting action was invoked. Command strings below are **Prior** unless explicitly stated otherwise. Control IDs are DOM/accessibility automation IDs, **not** proof of exact wire parameter names. No write was replayed or tested.

### Home — `index.html` · UI

- Home dashboard: Internet indicator/current network speed, uptime, Router/2.4G, connected-client count. Four cards in displayed order: **Connected Clients** (`host_list.html`), **Wireless Settings** (`wlan_setup.html`), **LAN** (`lan_setup.html`), **Internet** (`wan_setup.html`). A directly visible **Restart** button is present on Home and was not touched. This does **not** contradict §2.12: the standalone System `restart` menu module is hidden, but a separate Home shortcut exists. Prior read sources: `routerState`, `routerInfo`, `base`. Prior reboot command: §3.10. No distinct Quick Setup or Status menu page was established by this pass; the dashboard and four cards are observed.

| Home child | UI observation (labels/IDs, no field values) | Prior wire evidence / Android gap |
|---|---|---|
| Connected Clients — `host_list.html` | `Blacklist` tab (`black_tab`); device actions **Speed limit** and **Blacklist** are present. No device action clicked. Blacklist tab is identified but its inner table and controls were not separately inspected before redirect. | `routerState.arpList`, `filter`, `qos`; §3.1–§3.6. Android has the client list and individual block/unblock, not a dedicated blacklist management page or QoS editor. |
| Wireless Settings — `wlan_setup.html` | `Wi-Fi` control; Network Name (SSID) (`wlan_2g_ssid`), **Hidden network name** checkbox (`chk_2g_ssid_broadcast`), **Security** selector (`wlan_2g_mode_sel`), Password input (`wlan_2g_wpa_key`), **Mode** (`wlan_mode_2g_sel`), **Channel Width** (`wlan_2g_band_width_sel`), **Channel** (`wlan_2g_channel_sel`), **Save**. Dropdown alternatives are from prior §3.7, not visually expanded here. | Read `wlan`; save `app=base&wl_base_set=save` with the full form (§3.7). Android editor lacks changes to hidden SSID, Security, Mode and Channel Width. |
| LAN → IPv4 — `lan_setup.html` (`lan_v4_tab`) | **IP Address** (`lan_ip_address`), **Subnet Mask** (`lan_sub_mask`), **DHCP Server**, **Start IP Address** (`dhcp_pool_start`), **End IP Address** (`dhcp_pool_end`), **Address Lease Time** (`dhcp_lease_time`, UI says 60–2592000 s), **DNS** with Auto (`lan_dns_enable`) / Manual connection (`lan_dns_disable`), **Save**. Hint: `netis.cc` on intranet. Did not toggle Manual or DHCP to expose dependent inputs. | Read `wan_lan`; save `app=lan&lan_ip_set=save` (§3.14); LAN apply can reboot. Android view is read-only. No reservation widget was exposed on this inspected LAN panel. |
| LAN → IPv6 — `lan_setup.html` (`lan_v6_tab`) | **IP address assignment method** selector (`lan_ipv6_dhcp_sel`), **Save**. Alternatives and dependent controls not confirmed. | Prior `wan_lan` / `app=ipv6_lan` (§3.14); full form still unknown. No corresponding Android editor. |
| Internet → IPv4 — `wan_setup.html` (`wan_v4_tab`) | **Internet Connection Type** (`ipv4_wan_type`), PPP form **Username** (`ppp_user_name`), **Password** (`ppp_user_pwd`), **Advanced settings>>**, **Save**. Opened only the Advanced disclosure; it exposed **MAC address** (`ppp_mac`), **MAC address clone**, **Router MAC**, **MTU** (`ppp_mtu`, UI says 576–1492), **Primary DNS** (`ppp_dns1`), **Secondary DNS** (`ppp_dns2`), **Server name** (`ppp_server_name`), **AC name** (`ppp_ac_name`). DNS fields are shown optional. No clone/default action was invoked. Other connection-type values and dependent forms were **not** confirmed. | **Correction to previous gap:** MAC Clone is visually confirmed as an action inside the PPP advanced WAN form, not a separate menu page. Prior `wan_lan` / `app=wan&wan=mod&id=1&ifIndex=1&wanType=…` (§2.4, §3.14). The clone button's precise JS behavior or distinct request (if any) remains unverified; Android WAN stays read-only. |
| Internet → IPv6 — `wan_setup.html` (`wan_v6_tab`) | **IPv6**, **Internet Connection Type** (`ipv6_wan_type`), **Prefix Authorization** Auto (`pd_auto`) / Manual connection (`pd_manual`), **DNS** Auto (`dns_auto`) / Manual connection (`dns_manual`), **Save**. No radio/selection changed, so dependent fields and dropdown alternatives are pending. | Prior IPv6 fields in `wan_lan`; dedicated full wire payload unverified. No Android IPv6 editor. |

### Network — `network.html` · UI category + partial children

The authenticated category exposed navigational cards for **Transmit Power**, **Guest network**, **IPTV**, **IP/MAC binding**, **Operation Mode**, and **Additional Settings**. **WPS** appeared as category text and its page was visited by its prior documented route; **EasyMesh** was also visited by the prior documented route. Exact hamburger list/order and the visibility mechanism for WPS/Mesh in that menu were not inspected. §2.12 remains the prior full module registry.

| Network child | UI observation (including unpressed actions) | Prior wire evidence / Android gap |
|---|---|---|
| Transmit Power — `rf_power.html` | Action links **Low** (`text_low`), **Middle** (`text_middle`), **High** (`text_high`). No Save was exposed in the inspected view. Treat these as potentially immediate writes; none clicked. | Read `wlan`; prior save `app=advance&multiple_ssid_set=save&rfPower=…&wl_idx=…` (§3.14). Exact percent for each choice not confirmed in this live pass. Android RF power is read-only. |
| Guest network — `multiple_ssid.html` | **Guest Network**, **Guest network name (SSID)** (`wlan_2g_ssid`), **Security** (`ap_mode_sel`), **Save**. No current password, hidden field, slot picker or selector options were exposed in this state. This is not evidence that such controls never appear. | Prior reads from `wlan`, slots 1–4; §3.8 lists `multiple_ssid_set=save`, including security, PSK and `broadSSID`. Android only shows guest slot name/status. Verify which controls are visible for enabled/secured states before UI parity. |
| IPTV — `iptv.html` | **IPTV state** selector (`iptv_mode`), **Save**. No mode selected; VLAN/port controls and option enumeration pending. | Prior read `app=iptv`, VLAN/port-mode fields; write name cited, exact fields not established (§2.12, §3.15). Android missing. |
| WPS — `wps.html` | **WPS**, **Router's PIN** (`pin_code`), **GET NEW PIN** (`pin_code_button`), **Save**. PIN value deliberately excluded; no WPS action clicked. PBC not exposed in the inspected WPS view; a WPS button was visible on EasyMesh, which does not alone prove its wire action. | Prior read `wlan`; §3.9 has exact WPS enable/PBC/new-PIN commands and their exceptions. Android only shows WPS state. |
| EasyMesh — `mesh.html` | Tabs **EasyMesh Network** (`mesh_set_tab`) and **Topology** (`mesh_topo_tab`); in the inspected Network tab: **EasyMesh**, **View EasyMesh networking method**, **Current Mode** (`mesh_role`, “Main router(Controller)” shown by accessibility), **Wireless Networking Link** (`mesh_prio`), **Save** and **WPS**. Topology internals, help contents and other selector options pending. | Prior evidence: page GET without `app=`; ordinary `app=easymesh` GET empty (§2.12). No confirmed detailed write payload; Android missing. |
| IP/MAC binding — `ip_mac_binding.html` | **Menu card observed; page not inspected.** Direct navigation returned to `login.html`. No claim as to why this happened. | Prior read `dhcpInfo.dhcpRsvdIpList`; references `address_reservation`, `ip_mac_binding` without a full setter (§2.12, §3.15). Android missing. |
| Operation Mode — `wlan_mode.html` | **Menu card observed; internals pending.** | Prior `app=mode`, AP survey `/cgi-bin/skk_survey.cgi`; no full mode setter (§2.8, §3.15). Android missing. |
| Additional Settings — `developer.html` | **Menu card observed; internals pending.** | Prior `app=advance&wl_advance_set=save` plus separate UPnP `app=upnp&upnp_set=save` (§3.14); do not claim the placement of UPnP until observed. Android missing. |
| Bridge — `bridge.html` | Prior `display:false`; no visual visit. | JS reference only, no verified complete request. |

### Application and System — prior inventory only in this pass

| Prior category | Pages still pending visual inspection; not reclassified as live evidence |
|---|---|
| `application.html` | `port_mapping.html` (Virtual Server/DMZ), `ddns.html`, `remote_access.html`, `igmp.html`, `qos.html`, `vpn.html`, `access_control.html` (IP/IPv6/MAC/Domain); prior hidden: `tr069.html`, `openvpn_client.html`, `openvpn_server.html`, `network_mode_4g.html`, `sms.html`. Existing command evidence: §§2.5, 2.6, 2.12, 3.1–3.6, 3.15. |
| `system.html` | `password.html`, `watch_dog.html`, `schedule_setting.html`, `time_setting.html`, `reset.html`, `upgrade.html`, `backup.html`, `dial_up_log.html`, `diagnose.html`, `router_info.html`; prior hidden standalone `restart.html` (Home button **is** visible). Existing command evidence: §§2.7, 2.9, 2.11, 2.12, 3.10–3.14. |
| Conditional / not established | Header language switch and conditional `sms.html` / `phone_control_router.html` not navigated in this pass; no live confirmation of a standalone WDS, Static Routing or Port Triggering page. Do not infer pages from raw field names. |

### Historical next steps from 2026-12-28 — superseded by §7 and the latest handoff

1. Resume from **Network → IP/MAC binding** only after the user manually confirms a live signed-in tab in the same panel. Finish Operation Mode, Additional Settings, EasyMesh Topology and remaining safe display tabs; then Application and System. Record exact labels, options, and page path, marking inaccessible conditional controls separately. Do not change inputs, invoke one-click actions, Apply/Save/Delete/Restart, launch diagnostics, generate WPS PIN, or choose WAN mode merely to reveal fields. Where available, inspect static markup/JS to recover conditional-field schemas without issuing a write; do not upgrade a prior wire reference to a live capture.
2. Implementation order **after approval and needed evidence**: (a) Home/Status and client views; (b) Wi‑Fi and WAN/LAN read detail, then gated main Wi‑Fi and LAN/DHCP/IP reservations; keep WAN/MAC Clone, guest and WPS writes behind dedicated confirmation and hardware verification; (c) Application read views, then validated QoS/MAC filters first and other verified modules later; (d) System read views (time and logs), followed by gated time/diagnostics/reboot/watchdog/schedule and only approved credential-management work. Factory reset, firmware uploads and config restore remain excluded by the current product policy; don't widen scope automatically.
3. App-only independent work after approval: verify and complete optional Android Keystore-backed credential storage and automatic reauthentication for the intended router, distinct logout vs. forget behavior and clear failure states; verify Arabic/English and RTL resources, then add saved language and Light/Dark/System selections. No password values, PINs, access tokens, or personal client data in documentation, diagnostics output, or logs.

---

<a id="ui-4296"></a>

## 7. لوحة WF2409E · جرد 2026-12-29 المعتمد

**هذا القسم يصحّح الأقسام الأقدم عند التعارض.** نطاقه واجهة `WF2409E-V4.0.1.4296` المنزّلة بهذه الجولة، وليس كل نسخ Netis. عبارة انتهاء عناصر القراءة في §6 تخص قائمة قديمة فقط. راجع [Home](#home-4296) · [Network](#network-4296) · [Application](#application-4296) · [System](#system-4296) · [حدود الدليل](#coverage-4296). مقارنة التطبيق في `HANDOFF.md` بتاريخ نفس الجولة.

| دليل | ما تمّ فحصه فعلاً |
|---|---|
| LIVE | Playwright Chromium Headless. تحويل الجذر إلى الدخول، مطابقة الموديل، مصادقة واحدة ناجحة ثم التحقق من محتوى Home لا من HTTP 200 فقط. قراءات متسلسلة من الأصل نفسه، دون اتباع تحويلات الطلبات أو تمرير طلبات الصفحات التلقائية للراوتر. |
| HTML + JS | **36/36** معرّفاً في `js/module_list.js` مع HTML وJS مطابقين، 4 صفحات رئيسية، `login`، ورابطان إضافيان `phone_control_router` و`network_4g`: **43 HTML، 58 JS، 6 CSS**. لكل اسم `x` أدناه: `/x.html` و`/js/x.js` كما في `loadJsQueue`; أرقام السطور للـJS الحالي ما لم يُذكر HTML. المصادر المشتركة تحت `js/publicPlugin/`، و`EN` اختصار `language_EN.js`. |
| DOM | **383** عنصراً من `input/select/textarea` غير أزرار الإرسال/الإلغاء/الأزرار العادية، منها **53** قائمة `select` في القوالب الأصلية. تشمل حقولاً مخفية ومكرّرة وعناصر لعتاد آخر؛ لا تشمل مدخلي السرعة أو قوائم منافذ IPTV المولّدة. ليست 383 إعداداً مستقلاً. |
| REPLAY | بعد إغلاق سياق المصادقة، عرض محلي بنسخة HTML/JS وبيانات قراءة في الذاكرة، مع تعطيل الشبكة وحظر افتراضي للطلبات. التبديل بين التبويبات والخيارات ونوافذ الإضافة جرى هنا فقط. لم تُشغّل معالجات الحفظ أو الحذف أو التشغيل. الصفحة المحمّلة لا تعني أن كل وظائفها مدعومة. |
| READ | **20** استجابة كائن قابلة للتحليل من `skk_get.cgi`: `base`, `routerState`, `wlan`, `wan_lan`, `iptv`, `dhcpInfo`, `mode`, `portMapping`, `ddns`, `remoteACL`, `igmp`, `qos`, `vpn`, `filter`, `pingWatchdog`, `rebootSchedule`, `time`, `upgrade`, `sys_log`, `routerInfo`. القراءة الحيّة هنا بصيغة G أدناه، وقد يختلف طلب الصفحة الأصلي. لا يُستدل من اسم حقل على أنه قابل للتحرير. |

### 7.0 كيف تقرأ عقود النماذج

هذه **أوصاف لبنية البيانات في المصدر، لا تعليمات تشغيل**. لم يُرسل أي طلب `skk_set.cgi`، حتى لو احتوى اسمه الداخلي على `get`. لا نسخ إعدادات أو سجل، لا رفع، لا فحص محيط لاسلكي أو تشخيص نشط، ولا اختبار لنجاح أي كتابة. `POST` بصيغة form، والمسارات الآتية تحت `/cgi-bin/` ما لم يُذكر العكس. `request()` في `myTrip.js:401–409` يمرّر `options.data`، ولا يُكمل الحقول الناقصة تلقائياً.

| الرمز | الغلاف الدقيق قبل إضافة الحقول المذكورة في سطره |
|---|---|
| `G(x)` | `skk_get.cgi`: `mode_name=skk_get, wl_link=0, app=x`. `G(–)` يحذف `app`. |
| `S(x)` | `skk_set.cgi`: `mode_name=skk_set, wl_link=0, app=x`. `S(–)` يحذف `app`. |
| `L(x)` | `skk_set.cgi`: `wl_link=0, app=x` **بلا** `mode_name`. `L(–)` لا يحمل إلا `wl_link=0` قبل الحقول الإضافية. |
| `bare` | الحقول المذكورة حصراً؛ لا تضف أي غلاف. `b64` = Base64 للـUTF-8، لا يؤمّن HTTP. `?` في وصف حقل يعني شرطياً، وليس جزءاً من اسمه. عند ذكر `p_{x,y}` يُقصد المعرّفان `p_x` و`p_y`. `id/name` يبيّن فرق DOM عن `name`، وليس مفتاحين في الطلب. |

**الدخول والرأس.** `login_frm` فيه `login_pwd` (حد HTML 63)، submit، و`forgot_pwd` يعرض tooltip إرشادياً فقط (`login.js:59–76`). `login.cgi` بحقل `password=b64` فقط ويُفحص العنصر الأول `SUCCESS`. `pwdModal` للتعيين الأول: `add_pwd_frm`، `add_pwd` (63)، تأكيد؛ نفس عقد `password` أدناه وليس تسجيل دخول. `myTrip.js:630–636` يقرأ `skk_get.cgi` بـ`app=base` وحده. `header.js:18–45,85–129`: روابط الفئات، SMS شرطي، BeeWiFi، رابط موقع مخفي، اللغة، والخروج `login_exit.cgi` بحقلَي `app=exit, wl_link=0` فقط (لم يُستدعَ).

`lang_list` خيارات `data-value` بالترتيب: `1 CHS, 4 CHT, 2 EN, 5 CS, 6 DE, 7 ES, 3 FR, 8 IT, 10 NL, 11 PL, 12 PT, 13 RU, 14 TR, 15 UK, 9 KO, 17 VI, 18 AR`. اختيار الرأس `languageSwith` يكتب `sessionStorage.language` ويعيد تحميل الصفحة، لا تخلطه مع دالّة `lang.setLang` الأخرى `S(status): language` في `myTrip.js:573–585` أو `getLang` بطلب قراءة فارغ. تم جلب قاموسي EN وAR، وليس ملفات كل اللغات الـ17.

**الشجرة قبل وبعد شروط العرض.** السجل الأولي 29 ظاهرة و7 مخفية. ليست كل البطاقات التالية متاحة بكل وضع. الرأس يرسم فقط العناصر التي بقي `display` لها صحيحاً بعد التعديلات (`header.js:140–188`).

| الفئة | روابط البطاقات في إعادة العرض المحلية ببيانات `base` | موجودة في السجل، لا بطاقة في هذا العرض |
|---|---|---|
| `index` | `host_list`, `wlan_setup`, `lan_setup`, `wan_setup` | زر Restart يحيل لصفحة أخرى |
| `network` | `rf_power`, `multiple_ssid`, `iptv`, `wps`, `ip_mac_binding`, `wlan_mode`, `developer` | `mesh`, `bridge` |
| `application` | `port_mapping`, `ddns`, `remote_access`, `igmp`, `tr069`, `qos`, `vpn`, `access_control` | `openvpn_client`, `openvpn_server`, `network_mode_4g`, `sms` |
| `system` | `password`, `watch_dog`, `schedule_setting`, `time_setting`, `reset`, `upgrade`, `backup`, `dial_up_log`, `diagnose`, `router_info` | `restart` |

`network.js:13–49`: غياب `easy_mesh` يخفي Mesh، مع شروط أخرى للـVLAN والإدارة البعيدة. `application.js:18–47` يفحص **truthiness** لـ`data.tr069` وليس مقارنة رقمية مع 1، ويقيّد بطاقات LTE بالموديل. `system.js:12–47` يقيّد بعض الصفحات في التطبيق أو الإدارة البعيدة. ظهور رابط TR-069 لا يثبت تشغيل الخدمة. تحميل `mesh.html` مباشرةً لا يثبت ظهور بطاقته.

<a id="home-4296"></a>

### 7.1 Home / Status — `index`

`G(routerState)`؛ `index.js:23–29,318–327,398–406,450–451` يعرض مؤشّر الإنترنت و`conn_speed` بعد `convert_unit`، مدة العمل، الشبكة وعدد العملاء؛ مؤقت افتراضي 5000 ms. الروابط `conn_link, lan_link, host_link` والبطاقات الأربع أعلاه، و`.btn-i-restart` **انتقال إلى** `restart.html` وليس طلب reboot من الصفحة الرئيسية. `router_info` تحت System يكمل Status. لا صفحة مستقلة لإحصائيات البايتات أو اختبار السرعة ضمن السجل.

#### 7.1.1 Connected Clients → Online / Blacklist — `host_list`

- `online_tab → online_list_tab` و`black_tab → black_list_tab`. `G(routerState)` كل 3 ثوانٍ بحسب الصفحة. `arpList[]`: `id,arp_ip,arp_mac,arp_host_name,is_qos_idx,qos_up_limit,qos_down_limit`. تُضاف `macFilterNum,qosRuleNum` محلياً إلى الصفوف. `arp_host_name` مشفّر ترميزاً، الفارغ أو `Kg==` غير مسمّى. `macFilterList[]`: `id,comment,rule,macAddr,day,time`. تبويب Blacklist يرشّح `rule=0` فقط. تم عرض الجدول محلياً؛ زر إلغاء الحظر موثّق من القالب لا من صف حي.
- `pull-black-button` يكوّن `L(mac_filter): macFilterList=add, id=macFilterNum, comment=arp_host_name أو فارغ, macAddr, rule=0, day=127, time=all`. `relieve-black-button`: `L(mac_filter): macFilterList=del, id` من الصف، `macAddr, rule=0, day=127, time=all`؛ تعيين `comment` **شرطي** داخل حلقة `me.onlineData` تستعمل فهرسها في `me.blackData`، فلا تفترض وجوده دائماً. لا تكرّر ترميز الاسم. المصدر `host_list.js:152–175,328–385`.
- العملاء اللاسلكيون: `G(wlan).wlanInfo[].apLinkList[]` يضيف `id,ssid,host,mac,rssi,tx_packets,rx_packets`. هذه حزم وليست بايتات. `qos_*_limit` حدود ضبط وليست سرعة لحظية؛ `conn_speed` قراءة واحدة تقريبية لا تفصل الرفع عن التنزيل.

<a id="client-limits"></a>

**Speed limit — الخاص بكل جهاز.** `host_list.js:82–138,177–250,275–296`، `EN:380–390`. فُتحت لوحة `.limit-speed-button` محلياً؛ تأكدت الوحدتان من النص بجانب كل حقل:

| التحكم | مصدر التعبئة | مفتاح النموذج | الوحدة والحدود |
|---|---|---|---|
| `uplink` · Upload Speed Limit | `qos_up_limit` | `ceil_up` | `KB/s`، 0–65535، صفر بلا حد لذلك الاتجاه |
| `downlink` · Download Speed Limit | `qos_down_limit` | `ceil_down` | `KB/s`، 0–65535، صفر بلا حد لذلك الاتجاه |

كلاهما `maxlength=5`، مع تنقية رقمية و`parseInt` عند keyup؛ لا تحويل إلى Mbps في الطلب. `.submit-button` يكوّن `L(qos): qosList, id, macAddr, comment, rate_up=0, rate_down=0, ceil_up, ceil_down`. عندما `is_qos_idx==0` فالعملية `add` و`id=qosRuleNum`، وإلا `mod` و`id=is_qos_idx`. `comment` الاسم المرمّز كما هو أو فارغ. `macAddr` هو المفتاح، **لا `ipAddr` ولا نطاق IP ولا حد أدنى قابل للتحرير** في هذه اللوحة. لا ضمان أن الخادم يفسّر KB كـ1000 أو 1024 بايت.

شارة Limit إذا أحد الاتجاهين موجب. ظهور `.cancel-button` في القالب مشروط بفهرس موجب و**كلا** الحدّين غير صفريين؛ `L(qos)` بنفس المفاتيح مع `qosList=del, id=is_qos_idx` والأرقام الأربعة صفر. إرسال صفرين عبر نموذج التعديل لا يعني بالضرورة حذف القاعدة. إذا كان QoS معطلاً وأحد الحدّين غير صفري يظهر `host-list-dialog` للانتقال إلى `qos.html`، وليس تفعيل الخدمة ضمن نفس الطلب. انظر [إجمالي الخط](#global-qos).

#### 7.1.2 Wireless Settings → Wi-Fi الرئيسي — `wlan_setup`

`G(wlan)`. `wlan_2g_frm`، تبويب `wifi_2g_tab` ونسخة `wifi_5g_tab` غير معروضين كمبدّل على العتاد الأحادي. `wlan_setup.js:52–73,106–134,151–216,247–319,373–421`، `EN:408–500`. زر Save يبني `S(base): wl_base_set=save, wscConfigured=1, wl_idx=wl2g_idx` مع:

| DOM | الحقل والمعنى |
|---|---|
| `wlan_2g_enable`, `wlan_2g_ssid/ssid` (31) | `wlanEnabled=1/0`, `ssid=b64` |
| `chk_2g_ssid_broadcast/ssid_broadcast` | `broadSSID=0` عند checked أي بث، و`1` عند unchecked أي إخفاء؛ لا تعكسه اعتماداً على نص الترجمة |
| `wlan_2g_mode_sel/ap_mode`, `wlan_2g_wpa_key/wpa_key` (63) | `encrypt=0` مفتوح، `2` WPA-PSK، `4` WPA2-PSK، `6` WPA/WPA2-PSK؛ `wpaPsk=b64` فقط إذا غير صفر. `16/20` WPA3/Mixed تزال مع `ax_support=0`. |
| `wlan_mode_2g_sel/wlan_band`, `wlan_2g_band_width_sel/channel_width` | `wlanBand`: `1 b` بخيار CSS `off`، `2 g, 8 n, 3 b/g, 10 g/n, 11 b/g/n`. `channelWidth=0` ‏20M يملأ الستة، `1` ‏40M يحصرها بـ`8,10,11`؛ اختيار `1,2,3` من أوضاع البث يحصر العرض بـ20M. تأكد تبدّل القائمتين محلياً. |
| `wlan_2g_channel_sel/channel_num` | `channel=0` Auto ثم `1…11` للمنطقتين `1,11` أو `1…13` لـ`3,12,13`؛ القناة المستخدمة فعلاً `wlanInfo[0].st_channel`. |

نسخة `wlan_5g_frm` تستبدل `2g` بـ`5g` بنفس أسماء DOM. قاموس فقط: `4 a,8 n,12 a/n,64 ac,72 n/ac,76 a/n/ac,204 a/n/ac/ax`، عرض `0/1/2` = 20/40/80M، مجموعات قنوات `0,36,40,44,48; 52,56,60,64; 149,153,157,161; 165` بحسب المنطقة والعرض. **ليست راديو ثانياً مثبتاً.**

#### 7.1.3 LAN → IPv4 / DHCP Server / IPv6 — `lan_setup`

`G(wan_lan)`، `lan_v4_tab / lan_setup_v4_frm` و`lan_v6_tab / lan_setup_v6_frm` وزر حفظ لكل فرع. `lan_setup.js:144–251,351–395`، `lib.js:1626`.

- IPv4: `lan_ip_address/lan_ip → lanIpAddr`, `lan_sub_mask/lan_mask → lanSubMask`, `dhcpEnabled` يغيّر الموضع `[2]` من تمثيل ثنائي مبطّن لأربع خانات من اليسار ثم `parseInt(...,2)`، لا يكتب 1/0 مكان القناع كله. `dhcp_pool_start/dhcp_start → dhcpClientStart`, `dhcp_pool_end/dhcp_end → dhcpClientEnd`, `dhcp_lease_time → dhcpLeaseTime` بالثواني 60–2592000. مجموعة `lan_dns_mode`: `lan_dns_enable=0` Auto و`lan_dns_disable=1` Manual → `lanAutoDns`، مع `lan_dns1,lan_dns2 → lanDns1,lanDns2` في الكائن حتى لو أُخفي قسم DNS.
- العقد: `S(lan): lan_ip_set=save` مع كل حقول IPv4 السابقة عند ثبات IP. **عند تغير عنوان LAN** يستبدل `app` بـ`reboot` ويضيف `reboot_set=1` وتبقى `lan_ip_set` والحقول، ثم مسار عدّ وانتقال. لا دليل أن كل تعديل DHCP يطلب reboot.
- IPv6: `S(ipv6_lan): lan6_set=save, ipv6LanDhcp=lan_ipv6_dhcp_sel`؛ `0 SLAAC+RDNSS`, `1 SLAAC`, `2 Stateful DHCP` فقط يُظهر ويضيف `ipv6LanDhcpMin, ipv6LanDhcpMax` (أربع خانات، تحويل من hex إلى عدد). لا تخلطه مع إعداد Prefix في WAN. الحجوزات تحت Network؛ لا توجد هنا شاشة عقود DHCP مستقلة.

#### 7.1.4 Internet → WAN IPv4 / IPv6 — `wan_setup`

`G(wan_lan)`، التبويبان `wan_v4_tab,wan_v6_tab` والنموذجان `wan_setup_v4_frm,wan_setup_v6_frm`. `wan_setup.js:10–40,62–80,303–395,399–688,819–941,968–999,1155–1168`. جُرّبت في إعادة العرض خيارات IPv4 الستة مع `.advance_toggle`، وخيارات IPv6 الثلاثة. **قيمة `ipv4_wan_type` ليست قيمة `type` المرسلة**. `wanType` اسم محلي لاختيار نموذج سرعة المنفذ؛ يُحذف بالسطر 386 قبل الإرسال.

**مشترك IPv4:** `S(wan): wan=mod, id=1, ifIndex=1, type, dhcp, mac, dnsMode, dns1, dns2` + إضافات الجدول. كل بادئة `p` لها `p_mac/mac`, `p_mtu/mtu`, `p_dns1/dns1`, `p_dns2/dns2`. إذا كان DNSان فارغين `dnsMode=0` وكلا الحقلين فارغ، وإلا `dnsMode=1` ويمرّران كما هما. `mac-clone` يملأ `macClone`، وRouter MAC يملأ `nic1Addr` في input المحلي؛ **لا طلب Clone مستقل**. `PPP` في الجدول = `connType=0, pppUsername=b64, pppPassword=b64` من حقلي `user_name,user_pwd` مع البادئة المحددة. `link_type` لخيارات Dual Access: راديو `p_dhcp_link_type=0` أو `p_static_link_type=1` باسم `p_link_type`. طول اسم المستخدم وكلمة المرور في HTML حتى 127، و`domain` حتى 64. قيود MTU من `lib.js:1434–1447`.

| `ipv4_wan_type` | البادئة / النوع | `type,dhcp` | الحقول الإضافية والشرط |
|---|---|---|---|
| 2 | `ppp` PPPoE | `2,2` | `ppp_user_name,ppp_user_pwd → PPP`, `ppp_mtu → pppMtu` ‏576–1492، `ppp_server_name → servName`, `ppp_ac_name → acName` (31 لكل منهما) |
| 20 | `dhcp` Dynamic IP | `1,0` | `dhcp_mtu → ipoeMtu` ‏576–1500، الباقي داخل Advanced؛ لا `hostName` في الباني |
| 21 | `static` Static IP | `1,1` | `static_ip,static_mask,static_gw → ipAddr,subMask,defGw`، DNS، `static_mtu → ipoeMtu` ‏576–1500 |
| 22 | `ru_pppoe` Dual Access PPPoE | `2,0/1` | الاعتماد من `ru_ppp_user_name,ru_ppp_user_pwd → PPP`، `ru_pppoe_{mtu,server_name,ac_name} → pppMtu,servName,acName`، وعند Static `ru_pppoe_{ip,mask} → ipAddr,subMask` **بلا** `defGw` |
| 3 | `ru_l2tp` L2TP / Dual Access | `3,0/1` | `ru_l2tp_{user_name,user_pwd} → PPP`، `ru_l2tp_domain → servDomain`، `l2tpMtu` ‏576–1460. عند Static `ru_l2tp_{ip,mask,gw} → ipAddr,subMask,defGw` |
| 4 | `ru_pptp` PPTP / Dual Access | `4,0/1` | `ru_pptp_{user_name,user_pwd} → PPP`, `ru_pptp_domain → servDomain`, `pptpMtu` ‏576–1400، `pptp_mppe → mppe` ‏1 Enable / 0 Disable. عند Static `ru_pptp_{ip,mask,gw} → ipAddr,subMask,defGw` |

**حقول غير ظاهرة في العرض المتقدم الحالي:** `p_wan_port_link_rate` لكل بادئة: `0 Auto,1 10M full,2 10M half,3 100M full,4 100M half,5 1000M full,6 1000M half`، آخر قيمتين تزالان إذا `wire_rate != 1000M` والبديل البرمجي `1000M`. إن اختلفت القيمة عن `wanPortMode` يسبق الطلب الأساسي `L(interface_mode): wanPortMode_set=save,wanPortMode`. ليس قياساً لسرعة المنفذ. `p_txTTL,p_rxTTL` باسم `ttl` (0–255) شرطيان لـMW5360 روسيا/CIS فقط. مجموعة `work_mode=1 NAT / 0 Route` بعناصر `pppoe,dhcp,static` مع اللاحقتين `_work_mode_nat,_work_mode_route` لا تظهر كحقل `napt` أو `route` في هذا الباني. `5 Ds-lite` في قاموس منفصل؛ استدعاء `addDsLite` معلّق في السطر 79. فرع غير ظاهر `dslite_mode0/1`, `aftr_addr`، يبني `opMode=0,type=5,wlanEnabled=0,wispWanId=0,ipv6DsliteMode` و`ipv6AftrAddr` عند اليدوي، ثم يُدمج `setDns`. ليس خياراً سابعاً مؤكداً. **WISP ضمن Operation Mode وليس هنا**.

**IPv6:** `L(ipv6_configure): wan=mod, ipv6_set=save, id=1, ifIndex=1, ver=3` عند `ipv6_enable` وإلا `1`؛ `mode_name` معلّق في السطر 836. `ipv6_wan_type`:

- `23 Auto`: `ipv6Type=1,ipv6Dhcp=0,ipv6DnsAuto,ipv6PdEnable` من مجموعتي الراديو.
- `24 Static IP`: `ipv6Type=1,ipv6Dhcp=1,ipv6PdEnable=1,ipv6WanIpAddr=wan_ipv6_ip/wan_ipv6_prefix,ipv6WanDefGw=wan_ipv6_gw/0`؛ يفرض DNS اليدوي داخلياً دون تعيين مستقل لـ`ipv6DnsAuto` بهذا الفرع.
- `25 PPPoEv6`: `ipv6Type=2,ipv6Dhcp=0,ipv6DnsAuto,ipv6PdEnable,ipv6ConnType`. عند إتاحة المشاركة مع IPv4 ‏(`type` يساوي 1 أو 2، و`dhcp=2` مع تفعيل IPv6) يحدد `ppp_in_one → ipv6PppSession=1/0`. دون مشاركة: `ipv6_ppp_{user_name,user_pwd,server_name,ac_name,mtu} → ipv6Username` و`ipv6Password` بترميز b64 ثم `ipv6ServName,ipv6AcName,ipv6MtuSize`. `ipv6_conn_type=0` تلقائي، `1` حسب الطلب مع `ipv6_ppp_idleTime → ipv6IdleTime` ‏1–30 عند التفعيل، `2` يدوي.
- `pd_auto/pd_manual` باسم `ipv6PdEnable=0/1`؛ عند 1 يضاف `ipv6LanIpAddr` بصيغة `ipv6LanIpAddr/ipv6LanIpAddrprefix`. `dns_auto/dns_manual` باسم `ipv6_dns=0/1`؛ اليدوي `ipv6_dns1,ipv6_dns2 → ipv6Dns1,ipv6Dns2` بلاحقة `/0` والثاني الفارغ `::/0`. حدود prefix لـWAN ‏1–128 وLAN ‏1–64. قاموس `ipv6_dns_select` النصي ليس مصدر هذه الأرقام.
- `6 Tunnel 6RD` معلّق في EN، وليس خياراً حالياً؛ بقايا `rdOption_auto/rdOption_manual` باسم `ipv6rdOption=0/1`، `ipv6rdBrAddr,ipv6rdMask,ipv6rdMaskLen,ipv6rdPrefix,ipv6rdPrefix_p`. يذكر الفرع `ipv6Type=6,ipv6DnsAuto,ipv6rdOption` و`ipv6rdBrAddr,ipv6rdMaskLen,ipv6rdPrefix=prefix/length`؛ لا تعاملها كميزة مفعلة.

<a id="network-4296"></a>

### 7.2 Network — `network`

#### 7.2.1 Transmit Power — `rf_power`

`G(wlan)`؛ `rf_power.html:131–135`: `text_low=2`, `text_middle=50`, `text_high=100` هي **data-power**، وليست عرض مؤشر CSS ‏3/52/100%. الرابط غير المحدد ينفذ مباشرة دون زر حفظ منفصل (`rf_power.js:55–68,82–103`): `S(advance): multiple_ssid_set=save,rfPower,wl_idx`. اسم `multiple_ssid_set` هنا مقصود في المصدر، ولا يثبت القدرة الفعلية بالديسيبل.

#### 7.2.2 Guest network / Multiple SSID — `multiple_ssid`

`G(wlan)`؛ `multiple_ssid_setup` يحتوي `wlanEnabled,wlan_2g_ssid` (31)، `ap_mode_sel/encrypt` بنفس `0,2,4,6`، `wpaPsk` (63، شرطي)، `wlan_2g_mac,ssid_broadcast/broadSSID` مخفيان، و`wlan_5g_ssid,wlan_5g_mac` لعتاد آخر. `multiple_ssid.js:26–32,101–121` يختار **`wl_idx=wl2g_idx+2`** لا الراديو الرئيسي ولا قائمة اختيار أربع فتحات. `S(multiple_ssid): multiple_ssid_set=save,access=0,wl_idx,wlanMacAddr,ssid=b64,wlanEnabled,encrypt,wpaPsk=b64` إذا مؤمّن، `broadSSID` من الحقل المخفي (قيمة القالب 1)، `multiple_sele=1`. وجود عناصر أخرى في `wlan[]` ليس دليلاً على إمكانية تحريرها هنا.

#### 7.2.3 IPTV — `iptv`

`G(iptv)`؛ `iptv_frm`، `iptv.js:19–35,41–68,129–150,181–232`. `S(iptv): iptv_set=save,iptvMode` من `iptv_mode` مع هذه الفروع:

| الوضع | مدخلات إضافية → مفاتيح |
|---|---|
| `0 Auto` | لا حقول إضافية في الباني |
| `1 Bridge` | `iptv_port → iptvPort` ‏0 LAN1، 1 LAN1+LAN2 |
| `2 VLAN` | `iptvTagEnabled=1`، `internet_vid,iptv_vid,voip_vid → vlanNetVid,vlanIptvVid,vlanVoipVid` ‏0–4094 للأول و1–4094 للباقيين؛ `internet_prio,iptv_prio,voip_prio → vlanNetPri,vlanIptvPri,vlanVoipPri` كل منها 0–7؛ `iptv_lanN_mode → iptvLanNMode` ‏0 Internet، 1 IPTV، 2 IP phone. `N=1…4` بحسب `iptvLanNumber` وDOM. |

`snooping_radio,proxy_radio` في HTML وليسا ضمن هذا الباني؛ انظر IGMP. قاموس `iptv_vlan` للمنطقة الأخرى ليس بديل قيم هذه الصفحة.

#### 7.2.4 WPS — `wps`

`G(wlan)`؛ `wps_form`, `wps_enable`, `pin_code` معطّل للعرض فقط، `pin_code_button` لتوليد PIN، Save. `wps.js:55–62,85–93,110–118,137–227`: `S(–): wps_set=ap,wscEnabled=1/0`؛ PIN جديد `S(–): wps_set=mkpin`؛ لا `wl_idx` في الاستدعاء الأحادي. دالة PBC `L(wps): wps_set=ap,wps_mode=pbc` لكن `.btn-wps` ليس زرّاً في HTML هذه الصفحة؛ لا تخلطها بزر Mesh.

#### 7.2.5 EasyMesh — `mesh` (شرطي)

`G(–)` بلا `app` في المصدر؛ لم تُقرأ طوبولوجيا حية. `mesh_set_tab` و`mesh_topo_tab`، `mesh_frm`: `mesh_enable`, `mesh_role=1 Controller/2 Agent`, `mesh_prio=1 2.4G` فقط في إعادة العرض، `0 5G` بالقاموس، `wps_mesh_select=0 WPS/1 Wired`. رابط التعليمات، Next، وصل سلكي/لاسلكي، إنهاء، و`device-list-modal` مع `device_tab` يعرض MAC وطريقة الاتصال والإشارة عند وجود بيانات. المصدر `mesh.js:21–75,113–182,426–478`.

`L(easymesh): easymesh_set=save,mapController` يساوي 0 عند التعطيل وإلا قيمة الدور. للدور 1 يضاف `Ctl_backhaul_link` من الأولوية؛ للدور 2 `repeaterEnabled1,repeaterEnabled2` يساويان `0,1` عند أولوية 1 و`1,0` عند 0. مسار الإضافة `L(easymesh): easymesh_set=add`. القراءة تتوقع `easymesh,mapController` وعقداً مثل `mac_address,ip_addr,device_name,child_rssi,child_band`، لا دليل اقتران.

#### 7.2.6 Bridge — `bridge` (مخفي)

`G(wan_lan)`. `bridge_frm`: `bridge_enable,dhcpEnabled=1 DHCP/0 Static` و`static_{ip,mask,gw,dns1,dns2}`. `bridge.js:96–137` يبني `S(reboot): opmode_set=save,reboot_set=1,id=1,ifIndex=1,wan=mod,opMode,dhcpEnabled,type`. تشغيل: `opMode=1,type=0` مع تغيير البت `[1]`، وإذا كان القناع الناتج صفراً تضاف `lanIpAddr,lanSubMask,lanDefGw,dns1,dns2`. إيقاف: `opMode=0,type=1,ctype=0,st_lanIpAddr,st_lanSubMask` مع قناع DHCP القديم. ليس هو نموذج Access Point أدناه.

#### 7.2.7 IP/MAC binding — `ip_mac_binding`

`G(dhcpInfo)` يحتوي `lanIpAddr,lanSubMask,dhcpClientStart,dhcpClientEnd,dhcpRsvdIpEnabled,dhcpRsvdIpNum,dhcpRsvdIpList`. `ip_mac_binding_tab` يعرض الاسم والعنوانين والعملية، Add/Edit يفتحان `addModal → ip_mac_binding_frm` بخمسة حقول: `name` (31)، `ip` (15)، `mac` (17)، `action,index` مخفيان. تحقّق نطاق DHCP والتكرار، إلغاء/حفظ، `single-del-dialog` و`del-all-dialog`. `ip_mac_binding.js:105–149,201–260`.

`L(address_reservation): dhcpRsvdIpList=add/mod/del, comment=b64,ipAddr,macAddr` و`id` من `index` في mod/del فقط (حتى في مسار الحذف، يلزم التحقق من ربطه بالصف). للمسح `L(address_reservation): dhcpRsvdIpList=del_all,dhcpRsvdIpList_set=del_all`. اسم الصفحة ليس `app` الطلب. هذه حجوزات، لا جدول كل عقود DHCP النشطة.

#### 7.2.8 Operation Mode / Repeater — `wlan_mode`

`G(mode)`، و`G(–)` لمتابعة حالة الارتباط. `wlan_mode_frm` يحوي `wlan_mode`، `dhcpEnabled=1 DHCP/0 Static` و`static_{ip,mask,gw,dns1,dns2}`. المسح `skk_survey.cgi` بحقلَي `wlan_idx_num,wl_link=0`، غير منفّذ. قائمة `wifi-scan-tab`، Refresh / End / Retry، `wifi-extend-modal → wifi_extend_frm` حقول `wifi-name` (32)، `wifi-pwd` (63)، `type,encrypt,wpaPskType`، ربط أو إلغاء. `wlan_mode.js:23–29,253–259,286–385,511–518,573–666,728–793`.

**هذا الباني `skk_set.cgi` بلا `mode_name` وبلا `app`**؛ مشترك `opmode_set=save, dnsMode=0, opMode, dhcpEnabled` (قناع بأربع خانات، الموضع `[1]` من اليسار). يضيف `wl_link` في فروع محدّدة فقط:

| `wlan_mode` | الفرع الفعلي |
|---|---|
| `0 Router Mode` | `opMode=0`, البت `[1]=0`، لا `wl_link` في الفرع |
| `888 Access Point` | `opMode=1`، البت من `dhcpEnabled`، لا `wl_link`؛ عند Static يضاف `lanIpAddr,lanSubMask,lanDefGw,dns1,dns2` و`dnsMode=1` |
| `999 WISP` | `opMode=2, wl_link=0,wispWanId=0` والبت صفر؛ حقول الارتباط أدناه، `wpaPskType=2,wpaPskFormat=0` فقط عند التأمين |
| `20 Range Extender` | `opMode=1, wl_link=0,wlanAlias=0` والبت 1؛ حقول الارتباط و`wpaPskType` من الحقل و`wpaPskFormat=0` |

حقول الارتباط: `ssid=b64,wpaPsk=b64,encrypt` مع تحويل `6→4`، `wl_idx=radioIndex+5,wlanEnabled=1`. إضافات `repeaterSSID1/2,repeaterEnabled1/2` مشروطة بـ`ax_support`، والفرع البرمجي `1` ليس خياراً في القائمة. لا اختيار مستقل باسم WDS رغم مفاتيح القراءة. **بعض تغييرات الوضع تصل إلى `setData` مباشرة**؛ لا تستعمل selector حياً كوسيلة معاينة.

#### 7.2.9 Additional Settings / UPnP — `developer`

`G(wlan)`، `developer_frm`، زر واحد. `developer.js:69–91,124–133,149–190`: يبدأ بـ`S(upnp): upnp_set=save,upnpEnabled` من `upnp_enable`، وبعد نتيجة مقبولة ينتقل إلى `S(advance): wl_advance_set=save,wl_idx,fragThreshold,rtsThreshold,regDomain,preambleType,aggregation,blockRelay,shortGI,wmm,protection`. **عمليتان منفصلتان**، فلا تفترض نجاحهما معاً. لا وحدة مستقلة لـUPnP في السجل.

`fragThreshold` ‏256–2346، `rtsThreshold` ‏256–2347 (`lib.js:1578–1583`). `preambleType_sel/preamble` ‏0 Long frame، 1 Short frame. `regDomain_sel/regDomain` ‏13 China، 1 USA، 3 Europe، 11 NCC، 12 CIS. مفاتيح 0/1: تجميع الإطارات `aggregation`، عزل العملاء `blockRelay`، `shortGI`، `wmm`، `protection`، وUPnP.

<a id="application-4296"></a>

### 7.3 Application — `application`

#### 7.3.1 Port Mapping → Virtual Server / DMZ — `port_mapping`

`G(portMapping)` يضيف `portFwEnabled,portFwNum,portFwList,dmzEnabled,dmzHost` إلى بيانات LAN. `port_mapping.js:56–91,119–190,310–325,370–381,393–449,504–527`.

- `virtual_service_tab → port_list_tab`؛ Add/Edit → `addModal → virtual_service_frm`، Cancel/Save، تأكيد حذف مفرد أو جماعي. `virtual_name/name` (31)، `virtual_in_ip/in_ip` (15)، `proto`, `external_port_template`, `ext_port_a,ext_port_b,in_port_a,in_port_b` (5)، `action,index` مخفيان. `proto`: `tcp→1`, `udp→2`, `tcp+udp→3`, `-1` اختيار القالب. المنفذ المفرد `a-a`، المجال `a-b`، ترتيب تصاعدي وطولان متطابقان للنطاقين. تحقق المنفذ 1–65535، والنهاية اختيارية.
- `external_port_template`: `-1` اختيار، UDP للثلاثة `DNS 53, IPSEC 500, Soribada 22321`، TCP للبقية `HTTP 80, HTTPS 443, FTP 21, POP3 110, SMTP 25, TELNET 23, PPTP 1723, Windows Terminal Client 3389, H323 VoIP Phone 1720, GuruGuru 9292`. يملأ الطرفين؛ اسم القالب ليس حقلاً مرسلاً.
- `S(virtual): portFwList=add/mod,comment=b64,ipAddr,proto,extPort,intPort` و`id` فقط للتعديل. حذف مفرد `S(virtual): portFwList=del,id,comment,ipAddr,proto,extPort,intPort`؛ يستخدم المصدر `Base64.decode` للتعليق هنا خلاف الإضافة. مسح `S(virtual): portFwList=del_all,portFwList_set=del_all`.
- `dmz_tab → dmz_frm`: `dmz_enable → dmzEnabled=1/0`، `dmz_ip` (15) عند التشغيل فقط. `S(dmz): dmz_set=save,dmzEnabled` و`dmzHost` شرطياً. لا دليل Port Triggering ضمن التبويبين.

#### 7.3.2 DDNS — `ddns`

`G(ddns)`: `ddnsInfo` لحالة الاتصال وباقي حقول الضبط أدناه. `ddns_frm`: `ddns_enable`, `ddns_name=0 www.dyndns.com / 5 www.noip.com`، `ddns_link` للتسجيل الخارجي لم يُفتح، `user_id` (32)، `user_password/password` (32)، `domain_name` (64)، `ddns_status`، حفظ. `ddns.js:13–25,51–108,131–158`؛ `S(ddns): ddns_set=add,ddnsEnabled,ddnsType,ddnsUsername=b64,ddnsPassword=b64,ddnsDomainName=b64`. الحالة تفرّق بين الاتصال والنجاح وفشل المصادقة والنطاق والمدخلات؛ لا تخزّن الرد الخام.

#### 7.3.3 Remote Access — `remote_access`

`G(remoteACL)` فيه `remoteFTP,remoteTR069,remoteHTTP,remoteHTTPS,remotePING,remoteSSH`؛ **FTP وHTTPS مفاتيح قراءة فقط في هذا الجرد**، لا حقول تحرير لهما في `remote_access_frm`. لكل `p=http,tr069,ssh,ping` حقلا `p_lan,p_wan`، و`p_port` (5) عدا ping. `remote_access.js:37–60,113–174` يخفي الخدمة غير المتاحة (`lan=-1`). `L(remote_access): remote_set=1` مع المتاح فقط من `remoteHTTP,remoteSSH,remotePING,remoteTR069` بصيغة نص `port,mask`: ‏0 لا جهة، 1 LAN، 2 WAN، 3 كلاهما؛ منفذ Ping صفر في الباني. وجود بطاقة لا يثبت إمكانية الوصول من الإنترنت.

#### 7.3.4 IGMP — `igmp`

`G(igmp)`، `igmp_frm`: `igmp_proxy_enable` و`igmp_snooping_enable` ثم Save. `igmp.js:44–53`: `L(igmp): igmp_set=save,igmpProxyEnabled,igmpSnoopEnabled` بالقيم النصية 1/0. لا تعتمد على حقل `wan[].igmp` بديلاً عنهما.

#### 7.3.5 TR-069 — `tr069` (بطاقة مشروطة)

`G(tr069)` من `tr069.js:12–17` **مصدر فقط بهذه الجولة**، لم تُطلب بيانات اعتماد الخدمة. `cwmp_frm`: `cwmp_enable`, `data_mode=TR098`, `acs_url,acs_username,acs_password`, `access_path,access_username,access_password,access_port`, `inform_enable,inform_interval`, Advanced: `stun_enable,stun_url,stun_port,stun_username,stun_password`. أطوال URL/Path ‏63، حقول الاعتماد 31، المنفذ والفاصل 5. `tr069.js:104–135`: `S(tr069_config): tr069_set=save,cwmpEnabled,cwmpAcsUrl,cwmpAcsUsername,cwmpAcsPassword,cwmpInformEnabled,cwmpInformInterval,cwmpConnReqUsername,cwmpConnReqPassword,cwmpConnReqPath,cwmpConnReqPort,cwmpStunEnabled,cwmpStunServAddr,cwmpStunServPort,cwmpStunUsername,cwmpStunPassword`. أسماء المستخدمين وكلمات المرور b64؛ `data_mode` غير موجود في هذا الباني. لم يكتمل ملء الواجهة محلياً؛ ظهورها لا يعني أن الخدمة نشطة.

<a id="global-qos"></a>

#### 7.3.6 QoS / Bandwidth Control — `qos`

`G(qos)` أعاد `qosEnabled,qosSpeed_up,qosSpeed_down,qosRuleNum,qosList[]`. مفاتيح الصف `id,comment,macAddr,rate_up,rate_down,ceil_up,ceil_down`. **لا يوجد في `qos_frm` جدول تحرير لكل IP**. واجهة ضبط كل جهاز في [Home → Connected Clients](#client-limits)، وربط MAC بـIP ضمن `ip_mac_binding` لا يحوّل قاعدة QoS إلى قاعدة IP.

| DOM | عقد `S(qos): qos_arg_set=save` | المعنى |
|---|---|---|
| `qos_enable` | `qosEnabled=1/0` | يفعّل/يعطّل قسم `qos-sec` |
| `speed_up` | `qosSpeed_up` | إجمالي Upload Bandwidth، **Mbps** |
| `speed_down` | `qosSpeed_down` | إجمالي Download Bandwidth، **Mbps** |

`qos.html:63–73` أربعة محارف، `EN:847–848` وDOM يؤكدان Mbps، `lib.js:1618–1622` يقبل عدداً صحيحاً من 0 إلى `parseInt(ROUTE_INFO.wire_rate)`. `qos.js:27–37` يختار `data.wire_rate || "1000M"`؛ غاب المفتاح عن رد QoS هنا، فكان سقف التحقق المحلي **1000**، وليس قياساً للخط أو تأكيداً لسعة العتاد. قبول 0 في الإجماليات لا يثبت معناه في الخادم.

**خطر فقد القواعد:** `qos.js:31–35,67–120` يحسب `isLimit` من `data.arpList[].qos_{up,down}_limit` لا من عدد صفوف `qosList`. عند التعطيل ووجود `isLimit` يظهر `qos-dialog`؛ تأكيده يضيف `qosList=del_all` إلى نفس الطلب. لم يظهر `arpList` في رد `G(qos)` بهذه الجولة؛ فلا تفترض ظهور التحذير أو حذف القواعد دائماً. لا تساوِ بين تعطيل الخدمة وإزالة كل القواعد.

#### 7.3.7 VPN Passthrough — `vpn`

`G(vpn)`؛ `vpn_frm`: `vpn_pptp_enable,vpn_l2tp_enable,vpn_ipsec_enable,vpn_sip_enable`. `vpn.js:51–70`: `L(vpn): vpn_set=save,vpnPassthruPPTPEnabled,vpnPassthruL2TPEnabled,vpnPassthruIPsecEnabled,vpnPassthruSIPEnabled`، كلها 1/0. هذه مفاتيح تمرير لا إنشاء نفق ولا اتصال التطبيق عن بُعد.

#### 7.3.8 OpenVPN Client / Server — `openvpn_client`, `openvpn_server` (مخفيان)

مصدر فقط لعمليات الربط، `G(ovpn)` بلا رد صالح مثبت لهذه الوحدة. لا استيراد أو إنشاء أو تصدير.

- `openvpn_client_frm`: `openvpn_client_enable,openvpn_client_ip,openvpn_client_port,openvpn_file_name,put_file/rsa`، Browse/Save. `openvpn_client.js:105–126,161` يشير إلى `upload_ovpn.cgi` و`L(ovpn): import_client_config=1,ovpnClientEnable`، ومع التفعيل `ovpnClientConnAddr,ovpnClientConnPort`؛ `ovpnClient_set` معلّق.
- `openvpn_settings_tab` و`openvpn_connections_tab`، جدول `open_connections_tab`، نماذج `openvpn_server_frm,generate_frm,export_frm`. `openvpn_server_{enable,type,port,ip,mask,internet}`: `type=0 UDP/1 TCP`, `internet=1 Internet + Home/0 Home only`. `openvpn_server.js:67–135`: `L(ovpn): ovpn_set=1,ovpnEnable` ومع التفعيل `ovpnProto,ovpnPort,ovpnNet,ovpnMask,ovpnInternet`. زرا Generate وExport لهما `S(–): ovpn_genrsa=1` و`S(–): export_client_config=1`؛ لا `app` في هذين الكائنين.

#### 7.3.9 Access Control / Parental Control — `access_control`

`G(filter)`؛ لكل بادئة رد `ip,mac,url,ipv6` أربعة مفاتيح باللواحق `FilterEnabled,FilterMode,FilterNum,FilterList`. التبويبات `ip_filter_tab,mac_filter_tab,dns_filter_tab,ipv6_filter_tab`، وفُتحت نماذج الإضافة الأربعة محلياً بعد تفعيل تبويب كل منها. لا بطاقة Parental مستقلة؛ تقييد الأيام والساعات جزء من القاعدة. `access_control.js:12–37,53–65,193–208,242–262,299–308,379–383,543–547,596–600,649–653,771–1239`.

**البنية المشتركة.** لكل `p=ip,mac,dns,ipv6` يوجد `p_filter_frm`, `p_filter_table`, `p_filter_set_frm` و`p_filter_addModal`. `p_filter_enable/disable` باسم `p_filter_status` = ‏1 تشغيل / 0 إيقاف. `p_filter_mode_deny/permit` باسم `p_filter_mode` = ‏0 Whitelist (منع افتراضي) / 1 Blacklist (سماح افتراضي). هذه **غير** `p_filter_rule/rule` ‏0 Prohibit / 1 Allow لصف منفرد. Save العام غير حفظ الصف. توجد أزرار Add/Edit، Cancel/Save، تأكيد حذف مفرد ومسح الكل.

| التبويب | حفظ التفعيل والوضع | `app` للإضافة والتعديل / `app` للحذف والمسح | حقل العملية |
|---|---|---|---|
| IPv4 | `L(ip_filter): ip_filter_arg_set=save,ipFilterEnabled,ipFilterMode` | `ip_filter / ip_filter` | `ipFilterList` |
| MAC | `L(mac_filter): mac_filter_arg_set=save,macFilterEnabled,macFilterMode` | `mac_filter / mac_filter` | `macFilterList` |
| DNS / Domain | `L(dns_filter): url_filter_arg_set=save,urlFilterEnabled,urlFilterMode` | **`dns_filter / url_filter`** | `urlFilterList` |
| IPv6 | `L(ipv6_filter): ipv6_filter_arg_set=save,ipv6FilterEnabled,ipv6FilterMode` | `ipv6_filter / ipv6_filter` | `ipv6FilterList` |

- كل صف يستخدم `L(app)`، دون `mode_name`. `p_action` يحدّد `ListKey=add/mod` (استبدل `ListKey` باسم العمود الأخير)، ويضاف `id` من `p_id` في mod فقط. المشترك `comment=b64(p_filter_name)` (31)، `rule,day,time`، والحقول الخاصة أدناه. الحذف المفرد من هذه الصفحة `ListKey=del,id` فقط فوق الغلاف، خلاف زر Blacklist في Home. المسح `ListKey=del_all,ListKey_set=del_all`؛ مثال DOM للدومينات `urlFilterList` و`urlFilterList_set`.
- `.day` من الاثنين إلى الأحد، مطلوب يوم واحد على الأقل؛ يحرك `setDay` آخر خانة إلى البداية ثم يحوّل من الثنائي: الأحد 64، الاثنين 32، الثلاثاء 16، الأربعاء 8، الخميس 4، الجمعة 2، السبت 1، المجموع اليومي 127. `p_start_hour,p_start_minute,p_end_hour,p_end_minute`؛ إذا كانت الأربعة فارغة أو 00:00–23:59 تصبح `time=all` وإلا `HH:MM-HH:MM`. لا استنتاج هنا عن عبور منتصف الليل أو استمرار القاعدة بعد حذفها.
- IPv4: `src_host,dest_host` كل منهما ‏0 All، 1 Specific، 2 Subnet، 3 Range. `src_ip_1,src_ip_2,dest_ip_1,dest_ip_2`. يكوّن `srcHost,destHost` نصاً `kind,first,second`؛ للكل `0,0.0.0.0,0.0.0.0`، ولغيره يحتفظ بالخانتين. `ip_proto → proto` ‏3 ALL، 1 TCP، 2 UDP، 4 ICMP. `ip_start_port,ip_end_port → port` فقط لـ1/2 بصيغة `a-b` أو `a-a`.
- MAC: `mac_filter_mac/mac → macAddr` (17). DNS: `dns_filter_key/key → url=b64` (31) وليس تغيير DNS الشبكة.
- IPv6: `ipv6_host` ‏0 All، 1 Specific، 2 Subnet. `ipv6_addr,ipv6_prefix`؛ `host=kind,address/prefix`، وللكل حرفياً `0 ::/128` **بمسافة**. `ipv6_proto → proto` ‏3 ALL، 1 TCP، 2 UDP، 5 ICMPv6. `ipv6_start_port,ipv6_end_port → port` بنفس شرط TCP/UDP.

#### 7.3.10 وحدات LTE والروابط الشرطية — خارج الواجهة العادية لهذا الطراز

هذه معرّفات قوالب وليست إثبات دعم أو استجابة؛ لم يُرسل أي طلب خدمة خلوية أو SMS أو QR. `G(–)` هو الشكل الموجود في صفحات LTE التالية، لا يعني `app=modem`.

- `network_mode_4g`: `network_mode_4g_frm` و`network_mode_4g_tab`، `mode3g4gonly=0 AUTO/2 3G/3 4G`، `usb3gOperManual=0 AUTO/1 Manual`، Save/Cancel و`network_mode-dialog`. `network_mode_4g.js:73–74,121–155,200–206`: `Lte_scanMode.cgi` بالحقلين، `cancelRoaming.cgi` بكائن فارغ، `Lte_operBind.cgi` يضيف `usb3gplmn,oper_mode`.
- `sms`: `Inbox_tab,Outbox_tab,drafts_tab`، `outbox_pane_frm,Inbox_frm`، `Inbox_modal`, `inbox_name/name` (32)، `sms_add_content` (765)، `sms_status_off,Inbox_action,index`؛ Add/Refresh/Delete All/Send/Close. مراجع `sms.js:277–312,408–417,539–607,706,870` تحت `NETIS_PUBLIC_WEB/NETIS_PUBLIC/`: `lte_sendDraftMsg.cgi,lte_sendmsg.cgi,lte_delmsg.cgi,lte_delsendmsg.cgi,lte_SetMsgState.cgi,lte_delallmsg.cgi`؛ كائنات تشير إلى `portFwList=send/del/del_all`, `id,uid,total_uid,phone,lte_msg,lte_msg_type,lte_phone,data,time`، وبديل `skk_set.cgi`. ليست عقوداً حية مؤكدة؛ القالب لم يكتمل محلياً.
- `network_4g` من `index.js:243` وليس وحدة سجل إضافية. `usb_set_tab,usb_status_tab`, `usb_form,usb_status`، `usb_enable,usb3gPinCode,usb3gApn,pdp_type=IP/IPV6/IPV4V6`، `3g_band{1,8}`, `4g_band{1,3,7,8,20,38,40,41}`. `network_4g.js:166–203` يصف `S(modem): modem_set=save,usb3gEnabled,usb3gApn,usb3gAuthType,usb3gConnType,usb3gDialNum,usb3gIdleTime,usb3gMtuSize,usb3gPassword,usb3gPinCode,usb3gUsername,usb3gPDPType,usb3gBand`؛ بعض القيم من الحالة لا من حقول ظاهرة.
- `phone_control_router` رابط BeeWiFi من الرأس، `bindModal`، `phone_control_router.js:77–80` يصف `skk_get.cgi` بـ`app=QRcode` فقط. لا قراءة لرمز الربط، ولا اقتران. لم تكتمل النافذة في إعادة العرض.

<a id="system-4296"></a>

### 7.4 System / Tools — `system`

#### 7.4.1 Password — `password`

`user_pwd_frm` فيه `pwd,new-pwd` (63 لكل حقل)، إدخال وتأكيد، لا حقل مستقل للكلمة القديمة في هذا النموذج. `password.js:7–36` و`login.js:78–92`: `S(passwd): passwd_set=passwd_set,password=b64,new_pwd_confirm=b64`؛ تُنسخ قيمة الإدخال إلى الحقلين في الكائن، وتُستبدل القيمة المؤقتة `save` قبل الطلب. مختلف عن تذكّر كلمة الدخول في Android أو تعديل PSK.

#### 7.4.2 Watchdog — `watch_dog`

`G(pingWatchdog)`؛ `watch_dog_frm`، `S(watchdog): watchdog_set=save` مع `wd_enable → pingWdogEnable=1/0`, `wdog_ip → pingWdogIp` عنوان أو اسم نطاق (64)، `wd_pkcycle → pingWdogInterval` ‏10–300 ثانية، `wd_delay → pingWdogDelay` ‏60–600 ثانية، `wd_lost → pingWdogLost` ‏1–255. `watch_dog.js:64–84`, `lib.js:1604–1613`. ليس فحص Ping لمرة واحدة.

#### 7.4.3 Schedule — `schedule_setting`

`G(rebootSchedule)` يعيد `scheduleRuleNum,scheduleList`؛ `sch_list_tab` و`addModal → sch_set_frm`: `sch_name/comment` (31)، `type`، أيام `.day`، `hour,minute,id,action`، إضافة/تعديل وإلغاء وحذف فردي أو الكل. **قائمة `type` فيها قيمة وحيدة `1 Restart`** (`EN:1379–1390` وREPLAY). لا مشاهدة لتوقيت Wi-Fi أو المكرر أو رفع حظر تلقائي. `scheduleRuleArray` في بنية `wlan` لا يكفي لإثبات خيار أو أمر؛ لا باني بهذه التسمية في JS الصفحات المفحوصة.

`schedule_setting.js:94–109,216–220,241–250,294–302,324–336`: `S(schedule): scheduleList=add/mod,comment=b64,day,time,type=1` مع `id` للتعديل فقط. نفس أوزان الأيام كما في Access Control، والوقت **نفس الدقيقة مكررة** `HH:MM-HH:MM`، ليس نافذة تشغيل. حذف: `S(schedule): schedule_set=del,scheduleList=del` ثم دمج سجل الصف. مسح: `S(schedule): scheduleList=del_all,scheduleList_set=del_all`.

#### 7.4.4 Time Settings — `time_setting`

`G(time)`: `time_now,sys_date,sys_date2,sys_date3,sys_time,sys_time2,sys_time3,ntpEnabled,ntpTimeZone,ntpServIp`. `time_setting_frm`, `current_time`, `time_mode` اختيار `ntp_enable=1` أو `ntp_disable=0`. `time_setting.js:34–61,76–89,120–135`: `S(sys_time): time_set=1,ntpEnabled`؛ إذا 1 أضف `ntpTimeZone=b64(time_zone_sel)`؛ الحقل `server` (64) تعبئه `ntpServIp` ولا يضيفه الباني. إذا 0: `system_{year,month,day,hour,minute,second} → date,date2,date3,time,time2,time3`. سنة 1970–2037، شهر 1–12، ساعة 0–23، دقيقة وثانية 0–59.

كل قيم `time_zone_sel` نصوص من عدد ثم **مسافة و1**؛ العدد معكوس إشارة GMT. بالترتيب من `EN:1244–1269` كما يسميها الجهاز، وليست مرجعاً جغرافياً أو معرّفات IANA:

| القيمة | العرض | القيمة | العرض | القيمة | العرض |
|---|---|---|---|---|---|
| `12 1` | −12 Majuro | `3 1` | −03 Bavaria | `-6 1` | +06 Dacca |
| `11 1` | −11 Midway Islands | `2 1` | −02 Washington | `-7 1` | +07 Bangkok |
| `10 1` | −10 Honolulu | `1 1` | −01 Ponta Delgada | `-8 1` | +08 Beijing |
| `9 1` | −09 Juneau | `0 1` | GMT London | `-9 1` | +09 Tokyo |
| `8 1` | −08 Los Angeles | `-1 1` | +01 Berlin | `-10 1` | +10 Canberra |
| `7 1` | −07 Salt Lake City | `-2 1` | +02 Athens | `-11 1` | +11 Honiara |
| `6 1` | −06 Mexico City | `-3 1` | +03 Moscow | `-12 1` | +12 Wellington |
| `5 1` | −05 New York | `-4 1` | +04 Abu Dhabi | — | — |
| `4 1` | −04 Caracas | `-5 1` | +05 Islamabad | — | — |

#### 7.4.5 Factory Reset / Restart — `reset`, `restart`

صفحتان فيهما `reset_frm`، مع `reset-dialog` أو `restart-dialog` وإلغاء/تأكيد. **إجراءات وليست فحوص قراءة.** `reset.js:10–55` يستخدم `S(default): default_get=1` ثم عند نتيجة مناسبة `S(default): default_set=1`؛ حتى الأول يذهب لمسار الكتابة. `restart.js:9–14`: `S(reboot): reboot_set=1`؛ العدّ الافتراضي 90 ثانية، ليس برهان إقلاع. صفحة Restart مخفية في System لكن اختصارها على Home. لم يُضغط الزر أو التأكيد.

#### 7.4.6 Firmware Upgrade — `upgrade`

`G(upgrade)`: `curr_ver,new_ver,autoUpdate,autoUrgentUpdate`. `manu_update_tab → update_form`: `update_file_name,put_file/update` وBrowse/Upgrade و`update-dialog`؛ مرجع ملف `.bin` إلى `upload_fw.cgi`. `auto_update_tab → auto_update_frm`: `autoUpdate,autoUrgentUpdate`؛ Current/Latest Version، Check وOnline Update الشرطي. `upgrade.js:111–123,147–201,227,279–310` يربط **change مباشرة** بـ`S(update): update_set=update_set,autoUpdate` ‏2 تلقائي، 1 طارئ فقط، 0 مطفأ، لا حقل `autoUrgentUpdate` ثانٍ في هذا الباني. `update.cgi` مع `wl_link=0,update_act=0` لفحص النسخة أو `1` للتنزيل/التحديث. لم يتم الفحص الخارجي أو رفع ملف أو تفعيل خيار.

#### 7.4.7 Backup & Restore — `backup`

`backup_tab → backup_frm`: حتى زر التنزيل يبدأ بـ`S(backup): backup_get=1` ثم فقط عند `SUCCESS` يفتح `./config.dat`؛ **ليس رابط قراءة آمن للتجربة**. `recover_tab → recover_form`: `recover_file_name,put_file/recover`, Browse/Recover و`recover-dialog`، ملف `.dat` إلى `upload_config.cgi`. `backup.js:6–25,36–60,73–92`. لم تُحمّل نسخة أو تُستعد. الاستعادة والرفع وإعادة المصنع خارج نطاق التطبيق الحالي.

#### 7.4.8 System Log — `dial_up_log`

`log_frm`: عرض `sys_log_list[].id,time,msg`، `refresh_btn`, `log_delete_btn`, `del-log-dialog`. `dial_up_log.js:9–17,40–47`: الصفحة تستعمل `G(sys_log)` **وتضيف `time` بطابع ميلي ثانية**. قراءة هذه الجولة نجحت بـG العادي. الحذف الجماعي `S(sys_log): sys_log_list=del_all,syslog_set=del_all`. لا دليل تصدير مستقل في هذا النموذج. لا تخزّن أو تعرض نصوص السجل في سجلات التطبيق.

#### 7.4.9 Diagnostics — `diagnose`

`diagnose_frm`، `diagnose_type`: `ping=1` أو `trace_router=2` (Tracert)، `ip` (31، عنوان أو نطاق)، زر بدء/إيقاف وعرض نتيجة. `diagnose.js:11–16,55–64`: `L(diagnostic): IpAddr,type,tools_set=1/0`؛ الاستعلام الأصلي `skk_get.cgi` **بـ`app=diagnostic,wl_link=0` فقط** كل ثانية أثناء التنفيذ، و`result` يفصل الأسطر بـ`;`. لم يبدأ اختبار، ولم يُطلب إيقافه. لا تفسّر polling على أنه إذن بالتشغيل.

#### 7.4.10 Router Information — `router_info`

`G(routerInfo)`؛ `router_info.js:29–31,112–132,174–199,205–221`. `router_name,wireless_rate,flash`؛ البدائل البرمجية `300Mbps` و`64MB` ليست قياسات. عناصر `routerInfo_` باللواحق: `wan_type_ipv4,wan_type_ipv6,wan_ipv4,wan_maskv4,wan_gwv4,wan_mac_ipv4,wan_mac_ipv6,wan_ipv6,wan_ipv6_gw,dns_a,dns_b,ipv6_dns_a,ipv6_dns_b,ip,mask,gw,lan_ipv4,lan_ipv6,lan_mask,dhcp_state,dhcp_range`؛ `second_link` للاتصال الإضافي. بعض حقول IPv6 في القالب غير حاضرة كقيم عليا في الرد الملتقط. افصل المفتاح المفقود عن القيمة صفر.

### 7.5 ملحق مفاتيح القراءة المتداخلة — أسماء فقط

هذه تتمم §2 بلا نشر قيم. لا تُنسخ الحقول كلها إلى نموذج حفظ؛ لا تستخدم `eval` لقراءة ردود الراوتر. `base` يحمل `version,model,vender,ax_support,tr069,wl2g_idx,appFlags,opMode,passwd,wlan,conn_speed,connected,st_wanIpAddr,st_wanSubMask,st_wanDefGw,st_wanIpAddr2,st_wanSubMask2,st_wanDefGw2,st_wanMacAddr,st_dns1,st_dns2`. رد `routerState` يضيف `uptime,arpList,macFilterNum,macFilterList,qosEnabled,qosRuleNum`. في هذه القراءة لم يرد في `routerState` تفصيل IPv6 المشار إليه في جرد أقدم. `routerInfo` يشمل `cpu,mem,wire_rate,wireless_rate,flash,deviceName,wan,st_lanIpAddr,st_lanSubMask,st_lanDefGw,st_ipv6LanLinkLocalAddr,st_ipv6LanIpAddr,connectedv6,st_ipv6WanList,w24g_showchannellist,w5g_showchannellist,dhcpEnabled,dhcpClientStart,dhcpClientEnd` إضافةً للهوية وحالة WAN.

`wan_lan` يضيف `dns1,dns2,wanNum,wan,macClone,nic0Addr,nic1Addr,lanIpAddr,lanSubMask,lanDefGw,dhcpEnabled,dhcpClientStart,dhcpClientEnd,dhcpLeaseTime,stpEnabled,deviceName,domainName,ipv6LanIpAddr,ipv6PdEnable,ipv6LanDhcp,ipv6LanDhcpMin,ipv6LanDhcpMax,ipv6DnsAuto,ipv6Dns1,ipv6Dns2,lanAutoDns,lanDns1,lanDns2,st_ipv6LanLinkLocalAddr,st_ipv6LanIpAddr,connectedv6,st_ipv6WanList`. مفاتيح `wan[]` المرصودة:

```text
id ifIndex ifname ifidx mac type ctype vlan vlanId vlanPri napt qos igmp route ver dhcp
ipAddr subMask defGw hostName pppUsername pppPassword servDomain acName servName connType
idleTime mppe map ipoeMtu pppMtu pptpMtu l2tpMtu ipv6Type ipv6Dhcp ipv6WanIpAddr ipv6WanDefGw
ipv6RapidCommitEnable ipv6Username ipv6Password ipv6ServName ipv6AcName ipv6ConnType
ipv6IdleTime ipv6MtuSize ipv6AftrAddr ipv6DsliteMode ipv6rdPrefix ipv6rdMaskLen ipv6rdBrAddr ipv6rdOption
```

`wlan`: `wlanNum,wlan,wlanInfo,upnpEnabled` مع الهوية؛ `wlanInfo[]`: `st_channel,st_wlconn,apLinkList`. مفاتيح عنصر الراديو الرئيسي `wlan[0]` المرصودة، بما فيها مفاتيح حساسة لا تُسجّل قيمها:

```text
id ssid channel wlanMacAddr lockDown wepKeySize wepKeyFormat wepKey fragThreshold rtsThreshold
supportedRates basicRates beaconInterval preambleType authType ackTimeout aclEnabled aclMode aclNum acl
scheduleRuleEnabled scheduleRuleNum scheduleRuleArray broadSSID wlanEnabled inactivityTime rateAdaptiveEnabled
dtimPeriod wlanMode networkType iapp protection mc2u_disable defaultSSID blockRelay macclone wlanBand
fixedTxRate rfPower regDomain retryLimit lowestMlcstRate encrypt wpaAuth wpaPskType wpaPsk wpaGroupRekeyTime
enable1X wpaPskFormat macAuthEnabled wpa2Cipher wpa11w sha256 wdsEnabled wdsNum wds wdsEncrypt wdsWepKeyFormat
wdsWepKey wdsPsk meshEnabled meshID meshEncrypt meshWpaPSKFormat meshWpaPSK meshWpaAuth meshAclEnabled
meshAclNum meshAcl wmm uapsd wscPin wscEnabled wscMethod wscConfigured wscAuth wscEnc wscManualEnabled
wscUpnpEnabled wscRegistrarEnabled wscConfigByExtReg channelWidth channelBand aggregation shortGI access
STBCEnabled LDPCEnabled CoexistEnabled phyBand macPhyMode TxBeamforming TxbfMu tdls_prohibited
tdls_cs_prohibited CountryStr tx_restrict rx_restrict
```

<a id="coverage-4296"></a>

### 7.6 ما لم يثبت بهذه الجولة

1. اكتمل تنزيل مصادر الوحدات المسجّلة **36/36** لا كل حالة تفاعلية ممكنة. أعيد فحص Wi-Fi منفرداً بعد تعذّر تمرير التبويب المخفي؛ تأكدت خيارات 2.4G. بقي `TypeError` عند ملء `tr069,sms,phone_control_router` في إعادة العرض دون استجاباتها الخاصة. هذه قيود النسخة المعزولة وليست تشخيص أعطال في الجهاز.
2. استُخدم بديل من `base` في العرض المحلي عند غياب رد خاص بـ`tr069,ovpn,QRcode` أو الطلب بلا `app`. لا مصادقة على حالة هذه الخدمات أو صفوفها، ولا على بيانات Mesh الفعلية. لا إثبات حي لنوافذ تعديل كل صف أو حالات الشبكة الأخرى أو رسائل ما بعد إجراءات الكتابة. القوالب تحدّد أسماء الحقول، ولا تضمن تنفيذها.
3. صفر طلبات كتابة للراوتر، ولا تجربة لفرض حدود السرعة أو آثار الضبط، ولا نقل لمحتوى الردود أو بيانات الاعتماد إلى ملفات. تعليمات هذه الجولة تمنع تعديل الراوتر حتى لو بدا الإجراء قراءة (Backup، Reset، فحص Firmware)، وتمنع تجربة أوامر JS. لا تُفتح بوابات الإنتاج بناء على هذا الجرد.
