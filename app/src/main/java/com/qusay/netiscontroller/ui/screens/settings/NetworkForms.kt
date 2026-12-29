package com.qusay.netiscontroller.ui.screens.settings

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.data.operations.*
import com.qusay.netiscontroller.data.router.FilterData
import com.qusay.netiscontroller.domain.blocking.MacFilterInspector
import com.qusay.netiscontroller.domain.blocking.MacFilterMode

@Composable private fun Protocol(v6: Boolean, select: (Boolean) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        listOf("IPv4", "IPv6").forEachIndexed { index, label ->
            FilterChip(selected = v6 == (index == 1), onClick = { select(index == 1) }, label = { Text(label) })
        }
    }
}

@Composable private fun Dns(first: String, second: String, update: (String, String) -> Unit) {
    Field(R.string.net_dns1, first) { update(it, second) }
    Field(R.string.net_dns2, second) { update(first, it) }
}

@Composable private fun Account(user: String, secret: String, update: (String, String) -> Unit) {
    Hint(R.string.net_credentials)
    Field(R.string.net_user, user) { update(it, secret) }
    Field(R.string.net_password, secret, secret = true) { update(user, it) }
}

private fun Fields.wan(kind: WanKind): Wan4 {
    val active = WanKind.from(this) == kind
    fun field(name: String) = if (active) get(name).orEmpty() else ""
    return Wan4(kind, get("mac").orEmpty().ifBlank { get("st_wanMacAddr").orEmpty() },
        field(kind.mtuKey).ifBlank { kind.maxMtu.toString() }, staticLink = field("dhcp") == "1",
        ip = field("ipAddr"), mask = field("subMask"), gateway = field("defGw"),
        server = field(if (kind.type == "2") "servName" else "servDomain"), ac = field("acName"),
        mppe = field("mppe") == "1", dns1 = if (field("dnsMode") == "1") field("dns1") else "",
        dns2 = if (field("dnsMode") == "1") field("dns2") else "")
}

@Composable internal fun WanEditor(actions: EditorActions) {
    val f = actions.before.config
    var v6 by remember { mutableStateOf(false) }
    Protocol(v6) { v6 = it }
    if (v6) { WanV6Editor(actions); return }
    val names = stringArrayResource(R.array.net_wan_types).toList()
    var kind by remember { mutableStateOf(WanKind.from(f)) }
    Choice(R.string.net_type, names, kind?.ordinal ?: -1) { kind = WanKind.values()[it] }
    val k = kind ?: return
    var input by remember(k) { mutableStateOf(f.wan(k)) }
    if (k.type != "1") Account(input.user, input.password) { u, p -> input = input.copy(user = u, password = p) }
    if (k.dual) {
        Choice(R.string.net_link, listOf("DHCP", "Static IP"), if (input.staticLink) 1 else 0) { input = input.copy(staticLink = it == 1) }
        if (k != WanKind.DUAL) Field(R.string.net_server, input.server, max = 64) { input = input.copy(server = it) }
        if (k == WanKind.PPTP) Toggle(R.string.net_mppe, input.mppe) { input = input.copy(mppe = it) }
    }
    if (input.hasIp) {
        Field(R.string.ip_address, input.ip) { input = input.copy(ip = it) }
        Field(R.string.label_subnet_mask, input.mask) { input = input.copy(mask = it) }
        if (k != WanKind.DUAL) Field(R.string.dashboard_gateway, input.gateway) { input = input.copy(gateway = it) }
    }
    HorizontalDivider()
    Text(stringResource(R.string.net_advanced), fontWeight = FontWeight.SemiBold)
    Field(R.string.mac_address, input.mac, max = 17) { input = input.copy(mac = it) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for ((key, label) in listOf("macClone" to R.string.net_clone, "nic1Addr" to R.string.net_restore)) {
            val address = f[key]?.let { runCatching { normalizedMac(it) }.getOrNull() }
            OutlinedButton(onClick = { if (address != null) input = input.copy(mac = address) },
                enabled = address != null, modifier = Modifier.weight(1f)) { Text(stringResource(label)) }
        }
    }
    Field(R.string.net_mtu, input.mtu, number = true, max = 4) { input = input.copy(mtu = it) }
    Text("576–${k.maxMtu}", style = MaterialTheme.typography.bodySmall)
    Hint(R.string.net_blank_dns)
    Dns(input.dns1, input.dns2) { a, b -> input = input.copy(dns1 = a, dns2 = b) }
    if (k.type == "2") {
        Field(R.string.net_service, input.server, max = 31) { input = input.copy(server = it) }
        Field(R.string.net_ac, input.ac, max = 31) { input = input.copy(ac = it) }
    }
    val summary = buildList {
        add(names[k.ordinal]); add("MAC  ${input.mac}"); add("MTU  ${input.mtu}")
        if (input.hasIp) add("${input.ip} / ${input.mask}  ${if (k == WanKind.DUAL) "" else input.gateway}")
        add("DNS  " + listOf(input.dns1, input.dns2).filter(String::isNotEmpty).joinToString().ifBlank { "Auto" })
        if (k.type != "1") add("${input.server}  ${input.ac}  ••••••")
        if (k == WanKind.PPTP) add("MPPE  " + if (input.mppe) "ON" else "OFF")
    }.joinToString("\n")
    actions.Review(summary) { input.plan() }
}

@Composable private fun WanV6Editor(actions: EditorActions) {
    val f = actions.before.config
    val names = listOf(stringResource(R.string.net_auto), "Static IP", "PPPoEv6")
    var input by remember {
        val kind = when { f["ipv6Type"] == "2" -> 2; f["ipv6Dhcp"] == "1" -> 1; else -> 0 }
        fun addr(key: String) = f[key].orEmpty().substringBefore('/').takeUnless { it == "::" }.orEmpty()
        fun prefix(key: String) = f[key]?.substringAfter('/', "64") ?: "64"
        mutableStateOf(Wan6(f["ver"] == "3", kind, addr("ipv6WanIpAddr"), prefix("ipv6WanIpAddr"), addr("ipv6WanDefGw"),
            f["ipv6PdEnable"] == "1", addr("ipv6LanIpAddr"), prefix("ipv6LanIpAddr"), f["ipv6DnsAuto"] == "1",
            addr("ipv6Dns1"), addr("ipv6Dns2"), actions.before.canShare && f["ipv6PppSession"] == "1",
            server = f["ipv6ServName"].orEmpty(), ac = f["ipv6AcName"].orEmpty(), mtu = f["ipv6MtuSize"] ?: "1492",
            connection = f["ipv6ConnType"]?.toIntOrNull() ?: 0, idle = f["ipv6IdleTime"] ?: "5"))
    }
    Toggle(R.string.net_ipv6, input.enabled) { input = input.copy(enabled = it, user = "", password = "") }
    if (input.enabled) {
        Choice(R.string.net_type, names, input.kind) { input = input.copy(kind = it, user = "", password = "") }
        if (input.kind == 1) {
            Field(R.string.ip_address, input.ip) { input = input.copy(ip = it) }
            Field(R.string.net_wan_prefix, input.prefix, number = true) { input = input.copy(prefix = it) }
            Field(R.string.dashboard_gateway, input.gateway) { input = input.copy(gateway = it) }
        }
        if (input.kind == 2) {
            if (actions.before.canShare) Toggle(R.string.net_share, input.share) { input = input.copy(share = it, user = "", password = "") }
            if (!input.share) {
                Account(input.user, input.password) { u, p -> input = input.copy(user = u, password = p) }
                Field(R.string.net_service, input.server, max = 31) { input = input.copy(server = it) }
                Field(R.string.net_ac, input.ac, max = 31) { input = input.copy(ac = it) }
                Field(R.string.net_mtu, input.mtu, number = true) { input = input.copy(mtu = it) }
            }
            Choice(R.string.net_connection, stringArrayResource(R.array.net_connections).toList(), input.connection) { input = input.copy(connection = it) }
            if (input.connection == 1) Field(R.string.net_idle, input.idle, number = true) { input = input.copy(idle = it) }
        }
        if (input.kind != 1) Toggle(R.string.net_manual_prefix, input.manualPrefix) { input = input.copy(manualPrefix = it) }
        if (input.manualPrefix || input.kind == 1) {
            Field(R.string.net_lan_ip6, input.lan) { input = input.copy(lan = it) }
            Field(R.string.net_lan_prefix, input.lanPrefix, number = true) { input = input.copy(lanPrefix = it) }
        }
        if (input.kind != 1) Toggle(R.string.net_manual_dns, input.manualDns) { input = input.copy(manualDns = it) }
        if (input.manualDns || input.kind == 1) Dns(input.dns1, input.dns2) { a, b -> input = input.copy(dns1 = a, dns2 = b) }
    }
    val summary = if (!input.enabled) "IPv6 · ${stringResource(R.string.value_disabled)}" else buildString {
        append("IPv6 · ${names[input.kind]}")
        if (input.kind == 1) append("\n${input.ip}/${input.prefix}  ${input.gateway}")
        if (input.kind == 2) append(if (input.share) "\nIPv4 + IPv6" else "\nMTU  ${input.mtu} · ••••••")
        if (input.manualPrefix || input.kind == 1) append("\nLAN  ${input.lan}/${input.lanPrefix}")
        if (input.manualDns || input.kind == 1) append("\nDNS  ${input.dns1}  ${input.dns2}")
    }
    actions.Review(summary) { input.plan(actions.before) }
}

@Composable internal fun LanEditor(actions: EditorActions, bindings: () -> Unit) {
    val f = actions.before.config
    var v6 by remember { mutableStateOf(false) }
    Protocol(v6) { v6 = it }
    if (v6) {
        val methods = listOf("SLAAC + RDNSS", "SLAAC", "Stateful DHCP")
        var input by remember { mutableStateOf(Lan6(f["ipv6LanDhcp"]?.toIntOrNull() ?: -1,
            f["ipv6LanDhcpMin"]?.toIntOrNull()?.toString(16).orEmpty(), f["ipv6LanDhcpMax"]?.toIntOrNull()?.toString(16).orEmpty())) }
        Choice(R.string.net_assignment, methods, input.method) { input = input.copy(method = it) }
        if (input.method == 2) {
            Hint(R.string.net_hex)
            Field(R.string.net_start, input.min, max = 4) { input = input.copy(min = it) }
            Field(R.string.net_end, input.max, max = 4) { input = input.copy(max = it) }
        }
        actions.Review(methods.getOrNull(input.method).orEmpty() + if (input.method == 2) "\n${input.min} – ${input.max}" else "") { input.plan() }
        return
    }
    var input by remember { mutableStateOf(Lan4(f["lanIpAddr"].orEmpty(), f["lanSubMask"].orEmpty(),
        ((f["dhcpEnabled"]?.toIntOrNull() ?: 0) and 2) != 0, f["dhcpClientStart"].orEmpty(), f["dhcpClientEnd"].orEmpty(),
        f["dhcpLeaseTime"].orEmpty(), f["lanAutoDns"] == "1", f["lanDns1"].orEmpty(), f["lanDns2"].orEmpty())) }
    Field(R.string.ip_address, input.ip) { input = input.copy(ip = it) }
    Field(R.string.label_subnet_mask, input.mask) { input = input.copy(mask = it) }
    if (input.ip != f["lanIpAddr"]) Hint(R.string.net_reboot, true)
    Toggle(R.string.net_dhcp, input.enabled) { input = input.copy(enabled = it) }
    Field(R.string.net_start, input.start) { input = input.copy(start = it) }
    Field(R.string.net_end, input.end) { input = input.copy(end = it) }
    Field(R.string.net_lease, input.lease, number = true, max = 7) { input = input.copy(lease = it) }
    Hint(R.string.net_range)
    Toggle(R.string.net_manual_dns, input.manualDns) { input = input.copy(manualDns = it) }
    if (input.manualDns) Dns(input.dns1, input.dns2) { a, b -> input = input.copy(dns1 = a, dns2 = b) }
    val flag = stringResource(if (input.enabled) R.string.value_enabled else R.string.value_disabled)
    val dns = if (input.manualDns) "${input.dns1}  ${input.dns2}" else stringResource(R.string.net_auto)
    actions.Review("${input.ip} / ${input.mask}\nDHCP · $flag\n${input.start} – ${input.end}\n${input.lease} s\nDNS · $dns", invalid = R.string.net_pool_error) { input.plan(actions.before) }
    TextButton(onClick = bindings) { Text(stringResource(R.string.net_bindings)) }
}

@Composable internal fun ModeEditor(actions: EditorActions) {
    val mode = actions.before.mode
    if (mode["dhcpEnabled"] == null) { Hint(R.string.net_missing, true); return }
    val names = stringArrayResource(R.array.net_modes).toList()
    var selected by remember { mutableStateOf(when (mode["opMode"]) { "0" -> 0; "2" -> 2; else -> -1 }) }
    Choice(R.string.net_mode, names, selected) { selected = it }
    val kind = Mode.values().getOrNull(selected) ?: return
    var input by remember(kind) { mutableStateOf(ModeInput(kind, ((mode["dhcpEnabled"]?.toIntOrNull() ?: 0) and 4) != 0,
        mode["lanIpAddr"].orEmpty(), mode["lanSubMask"].orEmpty(), mode["lanDefGw"].orEmpty(), mode["dns1"].orEmpty(), mode["dns2"].orEmpty())) }
    if (kind == Mode.AP) {
        Toggle(R.string.net_auto_ip, input.dhcp) { input = input.copy(dhcp = it) }
        if (!input.dhcp) {
            Field(R.string.ip_address, input.ip) { input = input.copy(ip = it) }
            Field(R.string.label_subnet_mask, input.mask) { input = input.copy(mask = it) }
            Field(R.string.dashboard_gateway, input.gateway) { input = input.copy(gateway = it) }
            Dns(input.dns1, input.dns2) { a, b -> input = input.copy(dns1 = a, dns2 = b) }
        }
    }
    if (kind == Mode.WISP || kind == Mode.EXTENDER) {
        Hint(R.string.net_manual_ssid)
        Field(R.string.net_ssid, input.ssid, max = 32) { input = input.copy(ssid = it) }
        val codes = listOf(0, 2, 4, 6)
        Choice(R.string.net_security, listOf(stringResource(R.string.net_open), "WPA", "WPA2", "WPA/WPA2"), codes.indexOf(input.encryption)) {
            input = input.copy(encryption = codes[it], password = "")
        }
        if (input.encryption != 0) Field(R.string.net_key, input.password, secret = true, max = 63) { input = input.copy(password = it) }
    }
    val detail = when (kind) {
        Mode.AP -> if (input.dhcp) "DHCP" else "${input.ip} / ${input.mask} · ${input.gateway}"
        Mode.ROUTER -> ""
        else -> input.ssid + if (input.encryption != 0) " · ••••••" else ""
    }
    actions.Review("${names[selected]}\n$detail") { input.plan(actions.before) }
}

@Composable internal fun BindingEditor(actions: EditorActions, filter: FilterData?) {
    val book = actions.before.book
    if (book == null || book.count != book.rows.size) { Hint(R.string.net_missing, true); return }
    val enabled = when (book.enabled) {
        true -> stringResource(R.string.value_enabled); false -> stringResource(R.string.value_disabled); null -> "—"
    }
    Text("$enabled · ${book.rows.size}\n${book.start} – ${book.end}")
    Hint(R.string.net_binding_hint)
    var editing by remember { mutableStateOf<Binding?>(null) }
    var deleting by remember { mutableStateOf<Binding?>(null) }
    var clear by remember { mutableStateOf(false) }
    var blocking by remember { mutableStateOf<Pair<Binding, Boolean>?>(null) }
    val active = editing
    if (active != null) {
        Field(R.string.net_name, active.name, max = 31) { editing = active.copy(name = it) }
        Field(R.string.ip_address, active.ip, max = 15) { editing = active.copy(ip = it) }
        Field(R.string.mac_address, active.mac, max = 17) { editing = active.copy(mac = it) }
        actions.Review("${active.name}\n${active.ip}\n${active.mac}", if (active.id == null) R.string.net_add else R.string.net_edit,
            R.string.net_binding_error) { book.plan(if (active.id == null) BindingAction.ADD else BindingAction.EDIT, active) }
        TextButton(onClick = { editing = null }) { Text(stringResource(R.string.net_cancel)) }
        return
    }
    OutlinedButton(onClick = { editing = Binding(null, "", "", "") }, enabled = !actions.busy) { Text(stringResource(R.string.net_add)) }
    if (book.rows.isEmpty()) Hint(R.string.net_empty)
    val blacklist = MacFilterInspector.mode(filter) == MacFilterMode.BLACKLIST
    if (!blacklist && book.rows.isNotEmpty()) Hint(R.string.net_blacklist_only)
    val idCounts = remember(book) { book.rows.groupingBy { it.id }.eachCount() }
    book.rows.forEach { row ->
        HorizontalDivider()
        Text(row.name.ifBlank { row.ip }, fontWeight = FontWeight.SemiBold)
        Text("${row.ip}\n${row.mac}", style = MaterialTheme.typography.bodyMedium)
        val identified = row.id != null && row.id >= 0 && idCounts[row.id] == 1
        if (!identified) Hint(R.string.net_no_id, true)
        Row {
            TextButton(onClick = { editing = row }, enabled = identified && !actions.busy) { Text(stringResource(R.string.net_edit)) }
            TextButton(onClick = { deleting = row }, enabled = identified && !actions.busy) { Text(stringResource(R.string.net_delete)) }
        }
        val blocked = MacFilterInspector.isBlocked(row.mac, filter)
        OutlinedButton(onClick = { blocking = row to !blocked }, enabled = blacklist && !actions.busy) {
            Text(stringResource(if (blocked) R.string.net_unblock else R.string.net_block))
        }
    }
    if (book.rows.isNotEmpty()) TextButton(onClick = { clear = true }, enabled = !actions.busy) {
        Text(stringResource(R.string.net_clear), color = MaterialTheme.colorScheme.error)
    }
    deleting?.let { row ->
        val plan = runCatching { book.plan(BindingAction.DELETE, row) }.getOrNull()
        ReviewDialog(R.string.net_delete, "${row.ip}\n${row.mac}", R.string.net_delete_warning,
            actions.writable && plan != null && !actions.busy, { deleting = null }) { deleting = null; plan?.let(actions.apply) }
    }
    if (clear) ReviewDialog(R.string.net_clear, stringResource(R.string.net_total, book.rows.size), R.string.net_delete_warning,
        actions.writable && !actions.busy, { clear = false }) { clear = false; actions.apply(book.plan(BindingAction.CLEAR, confirmed = true)) }
    blocking?.let { (row, deny) ->
        ReviewDialog(if (deny) R.string.net_block else R.string.net_unblock, "${row.ip}\n${row.mac}", R.string.net_binding_hint,
            actions.blockable && blacklist && !actions.busy, { blocking = null }) { blocking = null; actions.block(row, deny) }
    }
}
