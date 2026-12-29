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
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.data.operations.*
import com.qusay.netiscontroller.data.operations.Feature.*
import com.qusay.netiscontroller.data.repository.RouterRepository
import com.qusay.netiscontroller.data.router.*
import com.qusay.netiscontroller.domain.model.ConnectionStatus
import com.qusay.netiscontroller.ui.navigation.AppRoutes
import com.qusay.netiscontroller.ui.screens.*
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.launch

/** No transport or write executor in the UI. A reload is always an explicit, authenticated read. */
@HiltViewModel
internal class PulseReader @Inject constructor(
    private val session: SessionManager,
    private val api: NetisRouterApi,
    private val repository: RouterRepository,
) : ViewModel() {
    suspend fun load(page: Feature): PulseSnapshot? {
        val active = session.authState.value as? AuthState.LoggedIn ?: return null
        if (page.readApp == null || repository.state.value.connection != ConnectionStatus.CONNECTED) return null
        val result = session.authorized { api.readPreview(page) }
        return (result as? ApiResult.Success)?.value?.takeIf {
            active == session.authState.value && repository.state.value.connection == ConnectionStatus.CONNECTED &&
                (it.values.isNotEmpty() || it.rows.isNotEmpty() || page == LOG)
        }
    }
}

internal val LocalPulseReader = staticCompositionLocalOf<PulseReader?> { null }

private class Entry(val page: Feature, val mark: Mark, val label: Int, val detail: String? = null)
private val advanced = Entry(ADVANCED, Mark.Gear, R.string.pe_advanced)
private val guest = Entry(GUEST, Mark.Guest, R.string.pe_guest)
private val wireless = listOf(Entry(POWER, Mark.Speed, R.string.pe_power), guest, Entry(WPS, Mark.Wifi, R.string.wifi_wps),
    Entry(EXTENDER, Mark.Router, R.string.pe_extender), advanced, Entry(WIFI_SCHEDULE, Mark.Clock, R.string.pe_wifi_schedule))
private val applications = listOf(Entry(PORT, Mark.Lan, R.string.pe_port), Entry(DMZ, Mark.Router, R.string.pe_dmz),
    Entry(DDNS, Mark.Globe, R.string.pe_ddns), Entry(REMOTE, Mark.Network, R.string.pe_remote), Entry(IGMP, Mark.Apps, R.string.pe_igmp),
    Entry(VPN, Mark.Gear, R.string.pe_vpn), Entry(IP, Mark.Ban, R.string.pe_control, "IPv4 · MAC · DNS · IPv6"),
    Entry(IPTV, Mark.Lan, R.string.pe_iptv), advanced)
private val system = listOf(Entry(PASSWORD, Mark.Gear, R.string.pe_password), Entry(WATCHDOG, Mark.Network, R.string.pe_watch),
    Entry(SCHEDULE, Mark.Clock, R.string.pe_schedule), Entry(TIME, Mark.Clock, R.string.pe_time), Entry(RESET, Mark.Ban, R.string.pe_reset),
    Entry(REBOOT, Mark.Restart, R.string.tools_reboot), Entry(FIRMWARE, Mark.Router, R.string.pe_upgrade),
    Entry(BACKUP, Mark.System, R.string.pe_backup_restore), Entry(LOG, Mark.Apps, R.string.pe_log),
    Entry(DIAGNOSTIC, Mark.Speed, R.string.tools_diagnostics, "Ping · Traceroute"))

@Composable internal fun ApplicationCards(open: (String) -> Unit) {
    Hint(R.string.net_locked)
    applications.forEachIndexed { i, entry ->
        if (entry.page == VPN) Glass(i) {
            PulseLine(Mark.Speed, stringResource(R.string.pulse_limits), "QoS") { open(PulseRoutes.QOS) }
        }
        EditorCard(entry, i)
    }
    Glass(7) {
        PulseLine(Mark.Ban, stringResource(R.string.pulse_blacklist)) { open(PulseRoutes.BLOCKED) }
        HorizontalDivider(Modifier.padding(start = 48.dp))
        PulseLine(Mark.Clock, stringResource(R.string.usage)) { open(AppRoutes.USAGE) }
    }
}

@Composable internal fun SystemCards(openTools: (() -> Unit)?) {
    Hint(R.string.net_locked)
    system.forEachIndexed { i, entry -> EditorCard(entry, i, openTools = openTools) }
}

@Composable internal fun WirelessCards(wlan: WlanData?, guestOnly: Boolean = false) {
    Hint(R.string.net_locked)
    (if (guestOnly) listOf(guest) else wireless).forEachIndexed { i, entry ->
        EditorCard(entry, i, wlan, guestOnly)
    }
}

private fun wirelessSeed(page: Feature, wlan: WlanData?): Fields = buildMap {
    val index = wlan?.wl2gIdx ?: return@buildMap
    put("radio", index.toString())
    val slot = wlan.slots.singleOrNull { it.index == index + if (page == GUEST) 2 else 0 } ?: return@buildMap
    when (page) {
        GUEST -> {
            slot.ssid?.let { put("ssid", it) }; slot.wlanMacAddr?.let { put("wlanMacAddr", it) }
            slot.encrypt?.let { put("encrypt", it.toString()) }
            put("wlanEnabled", if (slot.enabled) "1" else "0"); put("broadSSID", if (slot.hidden) "1" else "0")
        }
        POWER -> slot.rfPower?.let { put("rfPower", it.toString()) }
        WPS -> slot.wscEnabled?.let { put("wscEnabled", if (it) "1" else "0") }
        else -> Unit
    }
}

@Composable private fun EditorCard(entry: Entry, order: Int, wlan: WlanData? = null, initial: Boolean = false,
                                   openTools: (() -> Unit)? = null) {
    var expanded by remember { mutableStateOf(initial) }
    PulseCard(order, entry.mark, entry.label, entry.detail, expanded, { expanded = !expanded }) {
        var page by remember { mutableStateOf(entry.page) }
        if (entry.page == IP) {
            val types = listOf(IP, MAC, DNS, IPV6)
            Choice(R.string.pe_filter, listOf("IPv4", "MAC", "DNS / Domain", "IPv6"), types.indexOf(page)) { page = types[it] }
        }
        key(page) {
            val seed = remember { wirelessSeed(page, wlan) }
            EditorBody(page, seed)
            if (openTools != null && (page == DIAGNOSTIC || page == REBOOT)) {
                PulseLine(Mark.System, stringResource(R.string.tools_title), click = openTools)
            }
        }
    }
}

@Composable private fun EditorBody(page: Feature, seed: Fields) {
    val reader = LocalPulseReader.current
    val scope = rememberCoroutineScope()
    var loaded by remember { mutableStateOf<PulseSnapshot?>(null) }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    if (page.readApp != null) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(if (loaded == null) R.string.pe_local else R.string.pe_loaded), Modifier.weight(1f),
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            if (loading) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
            else TextButton(enabled = reader != null, onClick = {
                loading = true
                scope.launch {
                    try {
                        val result = reader?.load(page)
                        failed = result == null
                        if (result != null) loaded = result
                    } finally { loading = false }
                }
            }) { Text(stringResource(if (page == LOG) R.string.dashboard_refresh else R.string.pe_read)) }
        }
        if (failed) Hint(R.string.net_missing, true)
        else if (page != LOG) Hint(R.string.pe_read_hint)
    }
    key(loaded) {
        val form = remember { EditorDraft(page, defaults(page) + seed + loaded?.values.orEmpty()) }
        val rows = loaded?.rows.orEmpty()
        when (page) {
            POWER, GUEST, WPS, EXTENDER, ADVANCED, WIFI_SCHEDULE -> form.WirelessForm()
            PORT, IP, DNS, MAC, IPV6, SCHEDULE -> form.RuleTable(rows)
            DMZ, DDNS, REMOTE, IGMP, IPTV, VPN -> form.ApplicationForm()
            else -> form.SystemForm(rows, loaded != null)
        }
    }
}

// Defaults are local examples, not claims about the router. Unknown read-only fields stay absent.
internal fun defaults(page: Feature): Fields = when (page) {
    POWER -> mapOf("radio" to "0", "rfPower" to "100")
    GUEST -> mapOf("radio" to "0", "broadSSID" to "1", "encrypt" to "4")
    EXTENDER -> mapOf("radio" to "0", "dhcpEnabled" to "0", "encrypt" to "4", "wpaPskType" to "2")
    ADVANCED -> mapOf("radio" to "0", "regDomain" to "3", "fragThreshold" to "2346", "rtsThreshold" to "2347", "preambleType" to "0")
    PORT -> mapOf("proto" to "1")
    DDNS -> mapOf("ddnsType" to "0")
    REMOTE -> mapOf("HTTPPort" to "80", "SSHPort" to "22", "TR069Port" to "7547")
    IPTV -> mapOf("iptvMode" to "0", "iptvPort" to "0", "iptvLanNumber" to "4", "vlanNetVid" to "0",
        "vlanNetPri" to "0", "vlanIptvPri" to "0", "vlanVoipPri" to "0") + (1..4).associate { "iptvLan${it}Mode" to "0" }
    IP, MAC, DNS, IPV6 -> mapOf("rule" to "0", "mode" to "1", "proto" to "3", "srcKind" to "0", "destKind" to "0", "kind" to "0", "prefix" to "128", "day" to "127")
    WATCHDOG -> mapOf("pingWdogInterval" to "60", "pingWdogDelay" to "120", "pingWdogLost" to "3")
    TIME -> mapOf("ntpEnabled" to "1", "gmt" to "3")
    SCHEDULE, WIFI_SCHEDULE -> mapOf("day" to "127")
    FIRMWARE -> mapOf("autoUpdate" to "0")
    DIAGNOSTIC -> mapOf("type" to "1")
    else -> emptyMap()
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
        Toggle(label, on(key)) { set(key, if (it) "1" else "0") }
    }
    @Composable fun Select(key: String, label: Int, options: List<String>, codes: List<String> = options.indices.map { it.toString() }) {
        Choice(label, options, codes.indexOf(get(key))) { set(key, codes[it]) }
    }
    @Composable fun SelectArray(key: String, label: Int, array: Int) = Select(key, label, stringArrayResource(array).toList())

    @Composable fun PreviewButton(label: Int = R.string.pe_preview, action: String = "save", keep: (() -> Unit)? = null) {
        var preview by remember { mutableStateOf<Preview?>(null) }
        var invalid by remember(revision) { mutableStateOf(false) }
        val title = if (label == R.string.pe_preview) stringResource(label) else stringResource(R.string.pe_preview_action, stringResource(label))
        OutlinedButton(onClick = {
            preview = try { review(page, values, action) } catch (_: IllegalArgumentException) { null }
            invalid = preview == null
        }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(title) }
        if (invalid) Hint(when (page) {
            PASSWORD -> R.string.pe_mismatch
            DIAGNOSTIC -> R.string.tools_invalid_target
            else -> R.string.pe_invalid
        }, true)
        preview?.let { model ->
            val heading = (applications + system + wireless).firstOrNull { it.page == page || (it.page == IP && page in filterPrefixes) }
            AlertDialog(onDismissRequest = { preview = null }, title = {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    if (heading != null) Caption(stringResource(heading.label))
                    Text(title)
                }
            }, text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Hint(if (page == WIFI_SCHEDULE) R.string.pe_local_only else R.string.net_locked)
                    if (page == RESET) Hint(R.string.pe_erase, true)
                    if (page == REBOOT) Hint(R.string.tools_reboot_warning, true)
                    var detailed by remember { mutableStateOf(false) }
                    if (page != WIFI_SCHEDULE) Toggle(R.string.pe_details, detailed) { detailed = it }
                    model.steps.forEachIndexed { i, step ->
                        if (model.steps.size > 1) Text(stringResource(R.string.pe_step, i + 1), color = MaterialTheme.colorScheme.primary)
                        step.forEach { (key, value) ->
                            val display = when {
                                key == "day" -> stringArrayResource(R.array.pe_week).filterIndexed { n, _ -> ((value.toIntOrNull() ?: 0) and dayBits[n]) != 0 }.joinToString()
                                key in listOf("ssid", "url", "ntpTimeZone", "ddnsDomainName") || (key == "comment" && !(page == PORT && action == "del")) -> Base64Codec.decodeUtf8(value) ?: "—"
                                else -> value
                            }
                            if (detailed) Text("$key  ·  ${display.ifEmpty { "—" }}", style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr))
                            else SummaryValue(key, display)
                        }
                    }
                }
            }, confirmButton = {
                if (keep != null) Button(onClick = { preview = null; keep() }) { Text(stringResource(R.string.pe_keep)) }
                else if (page != WIFI_SCHEDULE) Button(enabled = previewGate.enabled, onClick = {}) { Text(stringResource(R.string.net_apply)) }
            }, dismissButton = { TextButton(onClick = { preview = null }) { Text(stringResource(R.string.net_cancel)) } })
        }
    }
}

private fun Fields.toMutableStateMapCopy() = mutableStateMapOf<String, String>().also { it.putAll(this) }

@Composable private fun EditorDraft.SummaryValue(key: String, value: String) {
    if (key in listOf("mode_name", "wl_link", "app", "wl_idx", "multiple_sele", "access", "new_pwd_confirm", "type") ||
        key.endsWith("_set") || key.endsWith("List") || key.endsWith("List_set")) {
        if (page == DIAGNOSTIC && key == "type") Caption(if (value == "1") "Ping" else "Traceroute")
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
        "autoUpdate" -> R.string.pe_auto; "default_get" -> R.string.pe_erase; "backup_get" -> R.string.pe_backup
        else -> null
    }
    val formatted = when {
        key == "proto" -> when (value) { "1" -> "TCP"; "2" -> "UDP"; "3" -> if (page == PORT) "TCP + UDP" else "ALL"; "4" -> "ICMP"; else -> "ICMPv6" }
        key == "encrypt" -> when (value) { "0" -> stringResource(R.string.net_open); "2" -> "WPA-PSK"; "4" -> "WPA2-PSK"; else -> "WPA/WPA2-PSK" }
        key == "ddnsType" -> if (value == "5") "www.noip.com" else "www.dyndns.com"
        key == "rfPower" -> "$value%"
        key == "ntpTimeZone" -> "GMT${if (get("gmt").startsWith('-')) "" else "+"}${get("gmt")}"
        key == "autoUpdate" -> stringArrayResource(R.array.pe_updates)[value.toInt()]
        key == "rule" -> stringArrayResource(R.array.pe_actions)[value.toInt()]
        key.endsWith("FilterMode") -> stringArrayResource(R.array.pe_modes)[value.toInt()]
        key == "iptvMode" -> listOf(stringResource(R.string.value_auto), "Bridge", "VLAN")[value.toInt()]
        key.endsWith("Enabled") || key in advancedFlags || key in listOf("wifi", "broadSSID", "pingWdogEnable") ->
            stringResource(if (value == "1") R.string.value_enabled else R.string.value_disabled)
        else -> value.ifEmpty { "—" }
    }
    Text(if (label != null) stringResource(label) else key, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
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
