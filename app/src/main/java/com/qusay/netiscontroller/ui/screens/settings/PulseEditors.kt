package com.qusay.netiscontroller.ui.screens.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.data.operations.*
import com.qusay.netiscontroller.data.operations.Feature.*
import com.qusay.netiscontroller.data.router.*
import com.qusay.netiscontroller.ui.components.PulseGlassDialog
import com.qusay.netiscontroller.ui.navigation.AppRoutes
import com.qusay.netiscontroller.ui.screens.*
import com.qusay.netiscontroller.ui.screens.wifi.WifiGuestNetworks
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

@HiltViewModel
internal class PulseReader @Inject constructor(private val store: PulseLiveStore) : ViewModel() {
    private val messages = MutableSharedFlow<Int>(extraBufferCapacity = 8)
    val results = messages.asSharedFlow()
    val canApply get() = store.canApply
    suspend fun load(page: Feature) = store.load(page)
    fun apply(page: Feature, action: String, draft: Fields, baseline: PulseBaseline) = viewModelScope.async {
        val result = try { store.apply(page, action, draft, baseline) }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { PulseResult.UNVERIFIED }
        messages.emit(when (result) {
            PulseResult.VERIFIED -> R.string.net_verified
            PulseResult.STALE -> R.string.net_stale
            PulseResult.BUSY -> R.string.net_busy
            PulseResult.UNVERIFIED -> R.string.net_unverified
            PulseResult.PARTIAL -> R.string.pe_partial
            PulseResult.PASSWORD_VERIFIED -> R.string.pe_password_verified
            PulseResult.PROTECTED -> R.string.pe_protected
        })
        result
    }
}

internal val LocalPulseReader = staticCompositionLocalOf<PulseReader?> { null }
private class PulseSubmission(val available: Boolean, val submit: (Feature, String, Fields) -> Unit)
private val LocalPulseSubmission = staticCompositionLocalOf<PulseSubmission?> { null }

private class Entry(val page: Feature, val mark: Mark, val label: Int, val detail: Int? = null)
private val advanced = Entry(ADVANCED, Mark.Gear, R.string.pe_advanced)
private val guest = Entry(GUEST, Mark.Guest, R.string.pe_guest)
private val wireless = listOf(Entry(POWER, Mark.Speed, R.string.pe_power), Entry(WPS, Mark.Wifi, R.string.wifi_wps),
    Entry(EXTENDER, Mark.Router, R.string.pe_extender), advanced)
private val applications = listOf(Entry(PORT, Mark.Port, R.string.pe_port), Entry(DMZ, Mark.Router, R.string.pe_dmz),
    Entry(DDNS, Mark.Globe, R.string.pe_ddns), Entry(REMOTE, Mark.Network, R.string.pe_remote), Entry(IGMP, Mark.Multicast, R.string.pe_igmp),
    Entry(VPN, Mark.Shield, R.string.pe_vpn), Entry(IP, Mark.Ban, R.string.pe_control, R.string.tech_address_filters),
    Entry(IPTV, Mark.Tv, R.string.pe_iptv))
private val system = listOf(Entry(PASSWORD, Mark.Gear, R.string.pe_password), Entry(WATCHDOG, Mark.Network, R.string.pe_watch),
    Entry(SCHEDULE, Mark.Clock, R.string.pe_schedule), Entry(TIME, Mark.Clock, R.string.pe_time), Entry(RESET, Mark.Ban, R.string.pe_reset),
    Entry(REBOOT, Mark.Restart, R.string.tools_reboot), Entry(FIRMWARE, Mark.Router, R.string.pe_upgrade),
    Entry(BACKUP, Mark.System, R.string.pe_backup_restore), Entry(LOG, Mark.Apps, R.string.pe_log),
    Entry(DIAGNOSTIC, Mark.Speed, R.string.tools_diagnostics, R.string.tools_diagnostic_methods))

@Composable internal fun ApplicationCards(open: (String) -> Unit) {
    EditorAccordion(applications) { i, page ->
        if (page == VPN) Glass(i, horizontalPadding = 0.dp) {
            PulseLine(Mark.Speed, stringResource(R.string.pulse_limits), stringResource(R.string.qos_label)) { open(PulseRoutes.QOS) }
        }
    }
    Glass(7, horizontalPadding = 0.dp) {
        PulseLine(Mark.Clock, stringResource(R.string.usage)) { open(AppRoutes.USAGE) }
    }
}

@Composable internal fun SystemCards(openTools: (() -> Unit)? = null, openReboot: (() -> Unit)? = null) {
    EditorAccordion(system, openTools = openTools, openReboot = openReboot)
}

@Composable private fun EditorAccordion(entries: List<Entry>, openTools: (() -> Unit)? = null, openReboot: (() -> Unit)? = null,
    beforeCard: @Composable (Int, Feature) -> Unit = { _, _ -> }) {
    var selected by remember { mutableStateOf<Feature?>(null) }
    entries.forEachIndexed { i, entry ->
        beforeCard(i, entry.page)
        EditorCard(entry, i, expanded = selected == entry.page,
            toggle = { selected = if (selected == entry.page) null else entry.page }, openTools = openTools, openReboot = openReboot)
    }
}

@Composable internal fun WirelessCards(wlan: WlanData?, guestOnly: Boolean = false) {
    if (guestOnly) WifiGuestNetworks(wlan)
    (if (guestOnly) listOf(guest) else wireless).forEachIndexed { i, entry ->
        key(entry.page) {
            var expanded by remember { mutableStateOf(guestOnly) }
            EditorCard(entry, i, expanded, { expanded = !expanded }, wlan)
        }
    }
}

@Composable private fun EditorCard(entry: Entry, order: Int, expanded: Boolean, toggle: () -> Unit, wlan: WlanData? = null,
    openTools: (() -> Unit)? = null, openReboot: (() -> Unit)? = null) {
    PulseCard(order, entry.mark, entry.label, entry.detail?.let { stringResource(it) }, expanded, toggle) {
        var page by remember { mutableStateOf(entry.page) }
        if (entry.page == IP) {
            val types = listOf(IP, MAC, DNS, IPV6)
            Choice(R.string.pe_filter, stringArrayResource(R.array.pe_filter_types).toList(), types.indexOf(page)) { page = types[it] }
        }
        key(page) {
            val seed = wirelessFields(page, wlan)
            if (page == REBOOT || page == DIAGNOSTIC) {
                if (page == REBOOT) Hint(R.string.tools_reboot_warning, true)
                val open = if (page == REBOOT) openReboot else openTools
                if (open != null) Button(onClick = open, modifier = Modifier.fillMaxWidth()) { Text(stringResource(entry.label)) }
            } else EditorBody(page, seed)
        }
    }
}

@Composable private fun EditorBody(page: Feature, seed: Fields) {
    val reader = LocalPulseReader.current
    val scope = rememberCoroutineScope()
    var loaded by remember { mutableStateOf<PulseBaseline?>(null) }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    if (page.readApp != null || page == PASSWORD) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(if (loaded != null) R.string.pe_loaded else R.string.pe_unloaded), Modifier.weight(1f),
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            if (loading) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
            else TextButton(enabled = reader != null, onClick = {
                loading = true
                scope.launch {
                    try {
                        val result = reader?.load(page)
                        failed = result == null
                        loaded = result
                    } finally { loading = false }
                }
            }) { Text(stringResource(if (page == LOG) R.string.dashboard_refresh else R.string.pe_read)) }
        }
        if (failed) Hint(R.string.net_missing, true)
        else if (page != LOG) Hint(R.string.pe_read_hint)
    }
    LaunchedEffect(reader, page) {
        if (reader != null && (page.readApp != null || page == PASSWORD) && loaded == null && !loading) {
            loading = true
            try { loaded = reader.load(page); failed = loaded == null } finally { loading = false }
        }
    }
    val submission = PulseSubmission(loaded != null && !loading && reader?.canApply == true) { feature, action, fields ->
        val baseline = loaded
        if (baseline != null && reader != null && !loading) {
            loading = true
            val request = reader.apply(feature, action, fields, baseline)
            scope.launch {
                try {
                    when (request.await()) {
                        PulseResult.VERIFIED, PulseResult.STALE, PulseResult.UNVERIFIED, PulseResult.PARTIAL -> loaded = reader.load(page)
                        else -> Unit
                    }
                    failed = loaded == null
                } finally { loading = false }
            }
        }
    }
    CompositionLocalProvider(LocalPulseSubmission provides submission) {
    key(loaded, if (loaded == null) seed else null) {
        val form = remember {
            val initial = loaded?.state?.values ?: seed
            EditorDraft(page, initial)
        }
        val rows = loaded?.state?.rows.orEmpty()
        when (page) {
            POWER, GUEST, WPS, EXTENDER, ADVANCED, WIFI_SCHEDULE -> form.WirelessForm()
            PORT, IP, DNS, MAC, IPV6, SCHEDULE -> form.RuleTable(rows, loaded?.state?.hasRows == true)
            DMZ, DDNS, REMOTE, IGMP, IPTV, VPN -> form.ApplicationForm()
            else -> form.SystemForm(rows, loaded?.state?.hasRows == true)
        }
    }
    }
}

internal class EditorDraft(val page: Feature, seed: Fields) {
    val values = seed.toMutableStateMapCopy()
    private var revision by mutableIntStateOf(0)
    fun set(key: String, value: String) { values[key] = value; revision++ }
    fun on(key: String) = values[key] == "1"
    operator fun get(key: String) = values[key].orEmpty()

    @Composable fun Input(key: String, label: Int, max: Int = 64, numeric: Boolean = false, secret: Boolean = false) {
        Field(label, get(key), secret, numeric, max) { set(key, it) }
    }
    @Composable fun SwitchFor(key: String, label: Int) = SwitchFor(key, stringResource(label))
    @Composable fun SwitchFor(key: String, label: String) {
        if (page.readApp != null && get(key) !in listOf("0", "1")) {
            Choice(label, listOf(stringResource(R.string.value_disabled), stringResource(R.string.value_enabled)), -1) {
                set(key, it.toString())
            }
        } else Toggle(label, on(key)) { set(key, if (it) "1" else "0") }
    }
    @Composable fun Select(key: String, label: Int, options: List<String>, codes: List<String> = options.indices.map { it.toString() }) {
        Choice(label, options, codes.indexOf(get(key))) { set(key, codes[it]) }
    }
    @Composable fun SelectArray(key: String, label: Int, array: Int) = Select(key, label, stringArrayResource(array).toList())

    @Composable fun ApplyButton(label: Int = R.string.net_apply, action: String = "save") {
        if (!page.canApply(action)) return
        val submission = LocalPulseSubmission.current
        var preview by remember { mutableStateOf<Preview?>(null) }
        var confirmedDraft by remember { mutableStateOf<Fields?>(null) }
        var invalid by remember(revision) { mutableStateOf(false) }
        val title = stringResource(label)
        OutlinedButton(onClick = {
            val draft = values.toMap()
            preview = try { liveSteps(page, draft, action); review(page, draft, action) } catch (_: IllegalArgumentException) { null }
            confirmedDraft = draft.takeIf { preview != null }
            invalid = preview == null
        }, enabled = submission?.available == true, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(title) }
        if (invalid) Hint(when (page) {
            PASSWORD -> R.string.pe_mismatch
            DIAGNOSTIC -> R.string.tools_invalid_target
            else -> R.string.pe_invalid
        }, true)
        preview?.let { model ->
            val close = { preview = null; confirmedDraft = null }
            val heading = (applications + system + wireless).firstOrNull { it.page == page || (it.page == IP && page in filterPrefixes) }
            PulseGlassDialog(onDismissRequest = close, title = {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    if (heading != null) Caption(stringResource(heading.label))
                    Text(stringResource(R.string.pe_confirm_action, title))
                }
            }, text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Hint(R.string.pe_live_warning)
                    if (page in setOf(POWER, GUEST, EXTENDER, ADVANCED, IPTV)) Hint(R.string.wifi_disconnect_warning, true)
                    if (page in setOf(DMZ, PORT, REMOTE)) Hint(R.string.pe_exposure, true)
                    if (page == PASSWORD) Hint(R.string.pe_password_relogin, true)
                    if (action == "del_all") Hint(R.string.pe_clear_warning, true)
                    model.steps.forEachIndexed { i, step ->
                        if (model.steps.size > 1) Text(stringResource(R.string.pe_step, i + 1), color = MaterialTheme.colorScheme.primary)
                        step.forEach { (key, value) ->
                            val display = when {
                                key == "day" -> stringArrayResource(R.array.pe_week).filterIndexed { n, _ -> ((value.toIntOrNull() ?: 0) and dayBits[n]) != 0 }.joinToString()
                                key in listOf("ssid", "url", "ddnsDomainName") || (key == "comment" && !(page == PORT && action == "del")) -> Base64Codec.decodeUtf8(value) ?: "—"
                                else -> value
                            }
                            SummaryValue(key, display)
                        }
                    }
                }
            }, confirmButton = {
                Button(enabled = submission?.available == true, onClick = {
                    val draft = confirmedDraft
                    close()
                    if (draft != null) submission?.submit?.invoke(page, action, draft)
                }) { Text(stringResource(R.string.net_apply)) }
            }, dismissButton = { TextButton(onClick = close) { Text(stringResource(R.string.net_cancel)) } })
        }
    }
}

private fun Fields.toMutableStateMapCopy() = mutableStateMapOf<String, String>().also { it.putAll(this) }

@Composable private fun EditorDraft.SummaryValue(key: String, value: String) {
    if (key in listOf("mode_name", "wl_link", "app", "wl_idx", "multiple_sele", "access", "new_pwd_confirm", "type") ||
        key.endsWith("_set") || key.endsWith("List") || key.endsWith("List_set")) {
        if (page == DIAGNOSTIC && key == "type") Caption(stringResource(if (value == "1") R.string.tools_ping else R.string.tools_traceroute))
        if (key == "default_set") Text(stringResource(R.string.pe_reset))
        if (key == "reboot_set") Text(stringResource(R.string.tools_reboot_summary))
        if (key == "wps_set" && value == "mkpin") Text(stringResource(R.string.pe_pin))
        return
    }
    val label = when (key) {
        "password" -> R.string.pe_new; "wpaPsk" -> R.string.wifi_password; "ddnsPassword" -> R.string.net_password
        "ssid" -> R.string.net_ssid; "wlanEnabled", "wifi" -> R.string.wifi_network_enabled; "encrypt" -> R.string.net_security
        "rfPower" -> R.string.pe_power; "broadSSID" -> R.string.wifi_hidden_network; "wscEnabled" -> R.string.wifi_wps
        "fragThreshold" -> R.string.pe_frag; "rtsThreshold" -> R.string.pe_rts; "regDomain" -> R.string.pe_region
        "aggregation" -> R.string.pe_aggregate; "blockRelay" -> R.string.pe_isolate; "protection" -> R.string.pe_protect
        "extPort" -> R.string.pe_ext; "intPort" -> R.string.pe_int; "ipAddr", "dmzHost" -> R.string.pe_ip
        "comment" -> R.string.pe_name; "proto" -> R.string.pe_proto; "srcHost" -> R.string.pe_src; "destHost" -> R.string.pe_dest
        "rule" -> R.string.pe_rule; "day" -> R.string.pe_days; "url", "ddnsDomainName" -> R.string.pe_domain
        "ddnsType" -> R.string.pe_provider; "ddnsUsername" -> R.string.net_user; "iptvMode" -> R.string.pe_iptv
        "pingWdogInterval" -> R.string.pe_period; "pingWdogDelay" -> R.string.pe_delay; "pingWdogLost" -> R.string.pe_loss
        "IpAddr", "pingWdogIp" -> R.string.tools_target; "ntpEnabled" -> R.string.pe_ntp; "ntpTimeZone" -> R.string.pe_zone
        "upnpEnabled" -> R.string.pe_upnp; "preambleType" -> R.string.pe_preamble; "shortGI" -> R.string.pe_short_gi
        "wmm" -> R.string.pe_wmm; "dmzEnabled" -> R.string.pe_dmz; "ddnsEnabled", "pingWdogEnable" -> R.string.pe_enabled
        "remoteHTTP", "remoteSSH", "remotePING", "remoteTR069" -> remoteServiceLabel(key.removePrefix("remote"))
        "igmpProxyEnabled" -> R.string.pe_igmp_proxy; "igmpSnoopEnabled" -> R.string.pe_igmp_snoop
        "iptvPort" -> R.string.pe_lan; "time" -> R.string.pe_when
        "macAddr" -> R.string.mac_address; "id" -> R.string.pe_row_id
        "date", "date2", "date3", "time2", "time3" -> R.string.pe_clock_part
        "host" -> R.string.pe_src; "port" -> R.string.pe_service_port
        in vpnKeys -> vpnServiceLabel(key)
        in (1..4).map { "iptvLan${it}Mode" } -> R.string.pe_lan
        "vlanNetVid", "vlanIptvVid", "vlanVoipVid" -> R.string.pe_netvid
        "vlanNetPri", "vlanIptvPri", "vlanVoipPri" -> R.string.pe_priority
        "ipFilterEnabled", "ipv6FilterEnabled", "macFilterEnabled", "urlFilterEnabled" -> R.string.pe_enabled
        "ipFilterMode", "ipv6FilterMode", "macFilterMode", "urlFilterMode" -> R.string.pe_policy
        else -> null
    }
    val formatted = when {
        key == "proto" -> stringResource(when (value) {
            "1" -> R.string.tech_tcp; "2" -> R.string.tech_udp
            "3" -> if (page == PORT) R.string.tech_tcp_udp else R.string.pe_all_protocols
            "4" -> R.string.tech_icmp; else -> R.string.tech_icmpv6
        })
        key == "encrypt" -> stringResource(when (value) {
            "0" -> R.string.net_open; "2" -> R.string.security_wpa_psk; "4" -> R.string.security_wpa2_psk
            else -> R.string.security_wpa_wpa2_psk
        })
        key == "ddnsType" -> if (value == "5") "www.noip.com" else "www.dyndns.com"
        key == "rfPower" -> value.toIntOrNull()?.let { stringResource(R.string.value_percent_integer, it) } ?: value
        key == "ntpTimeZone" -> stringResource(R.string.tech_gmt_offset, "${if (get("gmt").startsWith('-')) "" else "+"}${get("gmt")}")
        key == "autoUpdate" -> stringArrayResource(R.array.pe_updates)[value.toInt()]
        key == "rule" -> stringArrayResource(R.array.pe_actions)[value.toInt()]
        key.endsWith("FilterMode") -> stringArrayResource(R.array.pe_modes)[value.toInt()]
        key == "iptvMode" -> stringArrayResource(R.array.pe_iptv_modes)[value.toInt()]
        key == "time" && value == "all" -> stringResource(R.string.pe_full_day)
        key == "broadSSID" -> stringResource(if (value == "1") R.string.wifi_name_hidden else R.string.wifi_name_visible)
        key.endsWith("Enabled") || key in advancedFlags || key in listOf("wifi", "pingWdogEnable") ->
            stringResource(if (value == "1") R.string.value_enabled else R.string.value_disabled)
        else -> value.ifEmpty { "—" }
    }
    if (label == null) return
    Text(stringResource(label), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
    Text(formatted, style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.ContentOrLtr))
}

@Composable internal fun Caption(text: String) {
    Text(text, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
}

@Composable internal fun EditorDraft.Days(single: Boolean = false) {
    Hint(R.string.pe_days)
    val days = stringArrayResource(R.array.pe_week)
    val mask = get("day").toIntOrNull() ?: 0
    dayBits.indices.chunked(3).forEach { line ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (i in line) FilterChip(selected = (mask and dayBits[i]) != 0,
                onClick = { set("day", (mask xor dayBits[i]).toString()) }, label = { Text(days[i]) })
        }
    }
    Input("from", if (single) R.string.pe_when else R.string.pe_from, 5)
    if (!single) { Input("until", R.string.pe_until, 5); Hint(R.string.pe_all_day) }
}
