# Netis WF2409E — Real Router API Reference (Phase 0 Discovery)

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

**Exceptions [JS]**: a few commands do **not** follow the uniform shape — WPS enable/new-PIN omit `app=` entirely, WPS PBC omits `mode_name`, and the diagnostic start/stop omits `mode_name`. Copy each command's exact field set from §3; never assume uniformity.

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
- `broadSSID`: **`0` = SSID visible (broadcast on), `1` = hidden** — confirmed by comparing `wlan[0].broadSSID=0` with a real Wi-Fi scan that sees `Elia110` on BSSID `30:07:5c:49:1b:c8`.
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
`{id, comment (b64), macAddr, rate_up, rate_down, ceil_up, ceil_down}` — live rows use `rate_*=0`, `ceil_up` 50 or `ceil_down` 100/50. **Units verified [LIVE 2026-12-28]**: the QoS page language file labels the bandwidth inputs `"one-line":"(Mbps)"` (`language_EN.js` QoS section); inputs are sent raw with no JS conversion (`js_qos.js` global save, `js_host_list.js` `#uplink/#downlink` per-device); live rule magnitudes (50 up / 100 down) are Mbps-scale. Treat `ceil_*`, `rate_*`, `qosSpeed_up/down` as **Mbps numbers** (0 = no limit). Current global totals are `qosSpeed_up=0`, `qosSpeed_down=0` despite `qosEnabled=1` and 5 rules [LIVE].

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

### 2.12 Complete module inventory [LIVE `js/module_list.js` fetched 2026-12-28]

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
- `qos`: `qosEnabled (1/0)`, `qosSpeed_up`, `qosSpeed_down`, `qosRuleNum`, `qosList[]` (`id, comment (b64), macAddr, rate_up, rate_down, ceil_up, ceil_down`) — all Mbps numbers.
- `sys_log`: `sys_log_list[]` (`id, time, msg`), live 32 entries on 2026-12-28 (26 on the first check); never logged or cached.

---

## 3. Write commands (from router JS; NOT yet executed)

All via `POST /cgi-bin/skk_set.cgi`, plus `mode_name=skk_set` (and `wl_link=0` where shown). After each call run the `handleResponse` flow and then **re-read** state to verify.

### 3.1 Block a MAC (add deny rule) — `js_host_list.js:152-176`
```
app=mac_filter&macFilterList=add&rule=0&day=127&time=all&id=<macFilterNum>&comment=<b64(hostname)>|&macAddr=<mac>&wl_link=0
```
- `id` = current `macFilterNum` (router uses it as next id; copy its behavior and verify).
- `comment`: reuse `arp_host_name` value verbatim (already Base64), or Base64(name).
- Applies immediately only if `macFilterEnabled=1` and `macFilterMode=1` (blacklist) — confirm mode semantics before enabling writes (see §5).

### 3.2 Unblock a MAC (delete deny rule) — `js_host_list.js:352-376`
```
app=mac_filter&macFilterList=del&id=<entry id>&macAddr=<mac>&rule=0&day=127&time=all&comment=<b64|"">&wl_link=0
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

### 3.6 Per-device bandwidth limit (QoS) — `js_host_list.js:177-229`, `js_qos.js:137-155`
Set/modify:
```
app=qos&qosList=add|mod&id=<is_qos_idx == 0 ? qosRuleNum : is_qos_idx>&macAddr=<mac>&comment=<b64>&rate_up=0&rate_down=0&ceil_up=<n>&ceil_down=<n>&wl_link=0
```
Delete: `qosList=del&id=<is_qos_idx>&macAddr&comment&rate_up=0&rate_down=0&ceil_up=0&ceil_down=0&wl_link=0`.
Global: `app=qos&qos_arg_set=save&qosEnabled=<0|1>&qosSpeed_up=<n>&qosSpeed_down=<n>&wl_link=0`; `qosList=del_all` exists (`js_qos.js:215`).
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
&wl_idx=<2g idx>&wlanMacAddr=<slot mac from current wlan read>&ssid=<b64>
&wlanEnabled=<0|1>&encrypt=<0|2|4|6>&wpaPsk=<b64, only if encrypt!=0>
&broadSSID=<select val>&multiple_sele=1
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
- LAN: `app=lan&lan_ip_set=save&lanIpAddr&lanSubMask&dhcpEnabled(bits)&dhcpClientStart&dhcpClientEnd&dhcpLeaseTime&lanAutoDns` (+ router triggers reboot per `js_lan_setup.js`); app=`ipv6_lan` for IPv6.
- WAN: `app=wan&wan=mod&id=1&ifIndex=1&wanType=...` (long form in `js_wan_setup.js:400-470`; do not touch without dedicated confirmation design).
- Schedules: `app=schedule` (list add/mod/del: `comment(b64), day, time, type, scheduleList`), `app=rebootSchedule`, `app=wifi` schedule via `scheduleRuleArray` — these are Wi-Fi/repeater schedules, **not** an auto-unblock timer.
- Backup/restore: `upload_config.cgi`; firmware: `upload_fw.cgi` + `app=update`/`update.cgi` (out of v1 scope; keep hidden or read-only status).

### 3.15 Other apps referenced in JS (out of core scope)
`survey` (`/cgi-bin/skk_survey.cgi`, repeater AP scan), `easymesh`, `dhcpInfo`, `address_reservation`, `portMapping`, `virtual`, `dmz`, `ddns`, `remoteACL`, `remote_access`, `igmp`, `vpn`, `ovpn`, `pingWatchdog`, `watchdog`, `tr069`, `modem`, `bridge`, `iptv`, `ip_mac_binding`.

---

## 4. Live sample snapshot (redacted, 2026-12-27/28)

- Firmware `WF2409E-V4.0.1.4296`, `deviceName=Netis-WF2409E`, `uptime` ≈ 392,000 s (~4.5 days) → router was not rebooted recently.
- WAN: `connected=1`, `st_wanIpAddr=172.20.0.194/32`, GW `172.20.0.1`, DNS `8.8.8.8`, `8.8.4.4`, WAN MAC `30:07:5c:49:1b:c8`, `connectedv6=0`.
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
| WPS | YES (write, unverified on device) | exact calls verified in `js_wps.js` (§3.9): enable omits `app=`, PBC uses `app=wps` without `mode_name`, new-PIN omits both; state from `app=wlan` (`wscEnabled`/`wscPin`) |
| MAC filter mode | YES (write, to verify) | `mac_filter_arg_set=save` |
| Per-device bandwidth limits | YES (write, to verify) | QoS `qosList=add/mod/del` + global QoS toggle; **units = Mbps [verified LIVE §2.6]** |
| Parental controls (time schedules) | PARTIAL | `mac_filter` rules accept `day`/`time`; UI semantics unverified → keep out of v1 unless verified |
| Channel config | YES (write, to verify) | `channel` 0..13 in Wi-Fi form |
| Diagnostics / ping test | YES (write, unverified on device) | `app=diagnostic` set/poll verified in JS (§3.11), idle poll result confirmed live; `type` wire values confirmed from logged-in `diagnose.html`: `1`=Ping, `2`=Tracert (§2.11) |
| Speed test | NO (router) | firmware has no speed-test feature → hide; do not fake one |
| Paranoid/Learn Mode | APP | OkHttp interceptor limited to router host; method/path/params (masked), status, trimmed response; highlights MAC/blocking POSTs; filter/search; never executes or exports secrets |
| Confirmation flow + verification | APP | select → confirm screen (old vs new, secrets masked) → single-flight execute → `result.cgi` poll → re-read → compare → history |
| Arabic + English, RTL | APP | existing string resources unused by old code → rewire |
| Background monitoring, notifications, WorkManager | APP | periodic worker (≥15 min) + foreground adaptive polling; new-device & restore notifications |

---

## 6. Open items — needed before/while writing code

Deep re-scan 2026-12-28 (live `module_list.js`/`header.js`/`lib.js`/`myTrip.js`/`language_EN`+`language_AR` fetched fresh from `http://192.168.1.1`, page JS from the HAR-captured authenticated session, CGI GET probes for 33 `app=` values) **closed**: logout fields (§1), complete module inventory + display flags (§2.12), QoS units = Mbps (§2.6), `sys_time` full field list + zone value format (§3.13), WPS exact calls (§3.9), guest/multi-SSID field list (§3.8), diagnostic idle poll (§2.11), rule values 0=Prohibit/1=Allow, empty-GET app list (§2.12), `wpaPsk` response encoding = Base64 (§1, live `app=wlan` re-check 2026-12-28). Logged-in browser fetch 2026-12-28 **closed the last read-only items**: protected `diagnose.html` (`diagnose_type` values `1`=Ping/`2`=Tracert, input `#ip` maxlength 31, §2.11/§3.11) and protected `access_control.html` (literal radio values: `mac_filter_status` `1`=Enable/`0`=Disable, `mac_filter_mode` `0`=whitelist/id `mac_filter_mode_deny`/`1`=blacklist/id `mac_filter_mode_permit`; same pairs for IP/DNS/IPv6 filters, §3.5). No read-only scan items remain:

1. Device-side write verification in Phase 3 (block/unblock test on a test MAC, Wi-Fi SSID round-trip, then restore) — including the exact `["SUCCESS"]`/`["SETTING"]`/`result.cgi` payloads of real writes. No write is claimed to work before this.
2. `conn_speed` unit/accuracy verification on device (compare with a download as above).
