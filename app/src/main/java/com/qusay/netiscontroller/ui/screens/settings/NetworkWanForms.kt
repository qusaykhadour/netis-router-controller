package com.qusay.netiscontroller.ui.screens.settings

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.data.operations.Fields
import com.qusay.netiscontroller.data.operations.Wan4
import com.qusay.netiscontroller.data.operations.Wan6
import com.qusay.netiscontroller.data.operations.WanKind
import com.qusay.netiscontroller.data.operations.normalizedMac
import com.qusay.netiscontroller.ui.theme.NetisRouterTheme

private fun Fields.wan(kind: WanKind): Wan4 {
    val active = WanKind.from(this) == kind
    fun field(name: String) = if (active) get(name).orEmpty() else ""
    return Wan4(
        kind,
        get("mac").orEmpty(),
        field(kind.mtuKey),
        staticLink = field("dhcp") == "1",
        ip = field("ipAddr"),
        mask = field("subMask"),
        gateway = field("defGw"),
        server = field(if (kind.type == "2") "servName" else "servDomain"),
        ac = field("acName"),
        mppe = field("mppe") == "1",
        dns1 = field("dns1"),
        dns2 = field("dns2"),
    )
}

@Composable
internal fun WanEditor(actions: EditorActions) {
    val f = actions.before.config
    var v6 by remember { mutableStateOf(false) }
    Protocol(v6) { v6 = it }
    if (v6) { WanV6Editor(actions); return }
    val names = stringArrayResource(R.array.net_wan_types).toList()
    var kind by remember { mutableStateOf(WanKind.from(f)) }
    Choice(R.string.net_type, names, kind?.ordinal ?: -1) { kind = WanKind.values()[it] }
    val k = kind ?: return
    var input by remember(k) { mutableStateOf(f.wan(k)) }
    val active = WanKind.from(f) == k
    var staticLink by remember(k) { mutableStateOf(if (active) f.flag("dhcp") else null) }
    var mppe by remember(k) { mutableStateOf(if (active) f.flag("mppe") else null) }
    var manualDns by remember(k) { mutableStateOf(if (active) f.flag("dnsMode") else null) }
    if (k.type != "1") Account(input.user, input.password) { u, p -> input = input.copy(user = u, password = p) }
    if (k.dual) {
        Choice(
            R.string.net_link,
            listOf(stringResource(R.string.label_dhcp), stringResource(R.string.net_static_ip)),
            when (staticLink) { false -> 0; true -> 1; null -> -1 },
        ) {
            staticLink = it == 1; input = input.copy(staticLink = it == 1)
        }
        if (k != WanKind.DUAL) Field(R.string.net_server, input.server, max = 64) { input = input.copy(server = it) }
        if (k == WanKind.PPTP) FlagChoice(R.string.net_mppe, mppe) { mppe = it; input = input.copy(mppe = it) }
    }
    if (input.hasIp) {
        Field(R.string.ip_address, input.ip) { input = input.copy(ip = it) }
        Field(R.string.label_subnet_mask, input.mask) { input = input.copy(mask = it) }
        if (k != WanKind.DUAL) Field(R.string.dashboard_gateway, input.gateway) { input = input.copy(gateway = it) }
    }
    WanV4AdvancedFields(
        kind = k,
        input = input,
        manualDns = manualDns,
        cloneMac = f["macClone"]?.let { runCatching { normalizedMac(it) }.getOrNull() },
        restoreMac = f["nic1Addr"]?.let { runCatching { normalizedMac(it) }.getOrNull() },
        onInputChange = { input = it },
        onManualDnsChange = { manualDns = it },
    )
    val dnsSummary = if (manualDns == true) listOf(input.dns1, input.dns2).filter(String::isNotEmpty).joinToString()
    else stringResource(R.string.net_auto)
    val mppeSummary = stringResource(if (input.mppe) R.string.value_enabled else R.string.value_disabled)
    val mac = stringResource(R.string.label_detail_value, stringResource(R.string.mac_address), input.mac)
    val mtu = stringResource(R.string.label_detail_value, stringResource(R.string.net_mtu), input.mtu)
    val dns = stringResource(R.string.label_detail_value, stringResource(R.string.dashboard_dns), dnsSummary)
    val mppeStatus = stringResource(R.string.label_detail_value, stringResource(R.string.net_mppe), mppeSummary)
    val summary = buildList {
        add(names[k.ordinal]); add(mac); add(mtu)
        if (input.hasIp) add("${input.ip} / ${input.mask}  ${if (k == WanKind.DUAL) "" else input.gateway}")
        add(dns)
        if (k.type != "1") add("${input.server}  ${input.ac}  ••••••")
        if (k == WanKind.PPTP) add(mppeStatus)
    }.joinToString("\n")
    actions.Apply(summary) {
        val manual = requireNotNull(manualDns)
        require(!k.dual || staticLink != null)
        require(k != WanKind.PPTP || mppe != null)
        require(!manual || input.dns1.isNotBlank() || input.dns2.isNotBlank())
        (if (manual) input else input.copy(dns1 = "", dns2 = "")).plan()
    }
}

@Composable
internal fun WanV4AdvancedFields(
    kind: WanKind,
    input: Wan4,
    manualDns: Boolean?,
    cloneMac: String?,
    restoreMac: String?,
    onInputChange: (Wan4) -> Unit,
    onManualDnsChange: (Boolean) -> Unit,
) {
    HorizontalDivider()
    Text(stringResource(R.string.net_advanced), fontWeight = FontWeight.SemiBold)
    Field(R.string.mac_address, input.mac, max = 17) { onInputChange(input.copy(mac = it)) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for ((address, label) in listOf(cloneMac to R.string.net_clone, restoreMac to R.string.net_restore)) {
            OutlinedButton(
                onClick = { if (address != null) onInputChange(input.copy(mac = address)) },
                enabled = address != null,
                modifier = Modifier.weight(1f),
            ) { Text(stringResource(label)) }
        }
    }
    Field(R.string.net_mtu, input.mtu, number = true, max = 4) { onInputChange(input.copy(mtu = it)) }
    Text("576–${kind.maxMtu}", style = MaterialTheme.typography.bodySmall)
    Choice(
        R.string.dashboard_dns,
        listOf(stringResource(R.string.net_auto), stringResource(R.string.net_manual_dns)),
        when (manualDns) { false -> 0; true -> 1; null -> -1 },
    ) { onManualDnsChange(it == 1) }
    if (manualDns != false) Dns(input.dns1, input.dns2) { a, b -> onInputChange(input.copy(dns1 = a, dns2 = b)) }
    if (kind.type == "2") {
        Field(R.string.net_service, input.server, max = 31) { onInputChange(input.copy(server = it)) }
        Field(R.string.net_ac, input.ac, max = 31) { onInputChange(input.copy(ac = it)) }
    }
}

@Composable
private fun WanV6Editor(actions: EditorActions) {
    val f = actions.before.config
    val names = listOf(stringResource(R.string.net_auto), stringResource(R.string.net_static_ip), stringResource(R.string.tech_pppoev6))
    var enabled by remember { mutableStateOf(when (f["ver"]) { "1" -> false; "3" -> true; else -> null }) }
    var share by remember { mutableStateOf(f.flag("ipv6PppSession")) }
    var manualPrefix by remember { mutableStateOf(f.flag("ipv6PdEnable")) }
    var manualDns by remember { mutableStateOf(f.flag("ipv6DnsAuto")) }
    var input by remember {
        val kind = when {
            f["ipv6Type"] == "2" -> 2
            f["ipv6Type"] == "1" && f["ipv6Dhcp"] == "1" -> 1
            f["ipv6Type"] == "1" && f["ipv6Dhcp"] == "0" -> 0
            else -> -1
        }
        fun addr(key: String) = f[key].orEmpty().substringBefore('/').takeUnless { it == "::" }.orEmpty()
        fun prefix(key: String) = f[key]?.substringAfter('/', "").orEmpty()
        mutableStateOf(
            Wan6(
                f["ver"] == "3",
                kind,
                addr("ipv6WanIpAddr"),
                prefix("ipv6WanIpAddr"),
                addr("ipv6WanDefGw"),
                f["ipv6PdEnable"] == "1",
                addr("ipv6LanIpAddr"),
                prefix("ipv6LanIpAddr"),
                f["ipv6DnsAuto"] == "1",
                addr("ipv6Dns1"),
                addr("ipv6Dns2"),
                actions.before.canShare && f["ipv6PppSession"] == "1",
                server = f["ipv6ServName"].orEmpty(),
                ac = f["ipv6AcName"].orEmpty(),
                mtu = f["ipv6MtuSize"].orEmpty(),
                connection = f["ipv6ConnType"]?.toIntOrNull() ?: -1,
                idle = f["ipv6IdleTime"].orEmpty(),
            ),
        )
    }
    FlagChoice(R.string.net_ipv6, enabled) { enabled = it; input = input.copy(enabled = it, user = "", password = "") }
    if (input.enabled) {
        Choice(R.string.net_type, names, input.kind) { input = input.copy(kind = it, user = "", password = "") }
        if (input.kind == 1) {
            Field(R.string.ip_address, input.ip) { input = input.copy(ip = it) }
            Field(R.string.net_wan_prefix, input.prefix, number = true) { input = input.copy(prefix = it) }
            Field(R.string.dashboard_gateway, input.gateway) { input = input.copy(gateway = it) }
        }
        if (input.kind == 2) {
            if (actions.before.canShare) FlagChoice(R.string.net_share, share) { share = it; input = input.copy(share = it, user = "", password = "") }
            if (!input.share) {
                Account(input.user, input.password) { u, p -> input = input.copy(user = u, password = p) }
                Field(R.string.net_service, input.server, max = 31) { input = input.copy(server = it) }
                Field(R.string.net_ac, input.ac, max = 31) { input = input.copy(ac = it) }
                Field(R.string.net_mtu, input.mtu, number = true) { input = input.copy(mtu = it) }
            }
            Choice(R.string.net_connection, stringArrayResource(R.array.net_connections).toList(), input.connection) { input = input.copy(connection = it) }
            if (input.connection == 1) Field(R.string.net_idle, input.idle, number = true) { input = input.copy(idle = it) }
        }
        if (input.kind == 0 || input.kind == 2) FlagChoice(R.string.net_manual_prefix, manualPrefix) { manualPrefix = it; input = input.copy(manualPrefix = it) }
        if (input.manualPrefix || input.kind == 1) {
            Field(R.string.net_lan_ip6, input.lan) { input = input.copy(lan = it) }
            Field(R.string.net_lan_prefix, input.lanPrefix, number = true) { input = input.copy(lanPrefix = it) }
        }
        if (input.kind == 0 || input.kind == 2) FlagChoice(R.string.net_manual_dns, manualDns) { manualDns = it; input = input.copy(manualDns = it) }
        if (input.manualDns || input.kind == 1) Dns(input.dns1, input.dns2) { a, b -> input = input.copy(dns1 = a, dns2 = b) }
    }
    val ipv6 = stringResource(R.string.tech_ipv6)
    val summary = mutableListOf(
        stringResource(
            R.string.label_detail_value,
            ipv6,
            if (input.enabled) names.getOrNull(input.kind).orEmpty() else stringResource(R.string.value_disabled),
        ),
    )
    if (input.enabled) {
        if (input.kind == 1) summary += "${input.ip}/${input.prefix}  ${input.gateway}"
        if (input.kind == 2) summary += if (input.share) stringResource(R.string.net_share)
        else stringResource(R.string.label_detail_value, stringResource(R.string.net_mtu), "${input.mtu} · ••••••")
        if (input.manualPrefix || input.kind == 1) summary += stringResource(
            R.string.label_detail_value,
            stringResource(R.string.dashboard_lan),
            "${input.lan}/${input.lanPrefix}",
        )
        if (input.manualDns || input.kind == 1) summary += stringResource(
            R.string.label_detail_value,
            stringResource(R.string.dashboard_dns),
            "${input.dns1}  ${input.dns2}",
        )
    }
    actions.Apply(summary.joinToString("\n")) {
        requireNotNull(enabled)
        require(!input.enabled || input.kind == 1 || (manualPrefix != null && manualDns != null))
        require(!input.enabled || input.kind != 2 || !actions.before.canShare || share != null)
        input.plan(actions.before)
    }
}

@Preview(name = "WAN Advanced EN Light", locale = "en", showBackground = true)
@Composable
private fun WanAdvancedPreviewEn() {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        NetisRouterTheme(darkTheme = false, isRtl = false) {
            Surface(color = MaterialTheme.colorScheme.background) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    WanV4AdvancedFields(
                        kind = WanKind.DYNAMIC,
                        input = Wan4(WanKind.DYNAMIC, "00:11:22:33:44:55", "1500", dns1 = "1.1.1.1", dns2 = "8.8.8.8"),
                        manualDns = true,
                        cloneMac = "AA:BB:CC:DD:EE:FF",
                        restoreMac = "00:11:22:33:44:55",
                        onInputChange = {},
                        onManualDnsChange = {},
                    )
                }
            }
        }
    }
}

@Preview(name = "WAN Advanced AR Dark", locale = "ar", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true)
@Composable
private fun WanAdvancedPreviewAr() {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        NetisRouterTheme(darkTheme = true, isRtl = true) {
            Surface(color = MaterialTheme.colorScheme.background) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    WanV4AdvancedFields(
                        kind = WanKind.DYNAMIC,
                        input = Wan4(WanKind.DYNAMIC, "00:11:22:33:44:55", "1500", dns1 = "1.1.1.1", dns2 = "8.8.8.8"),
                        manualDns = true,
                        cloneMac = "AA:BB:CC:DD:EE:FF",
                        restoreMac = "00:11:22:33:44:55",
                        onInputChange = {},
                        onManualDnsChange = {},
                    )
                }
            }
        }
    }
}
