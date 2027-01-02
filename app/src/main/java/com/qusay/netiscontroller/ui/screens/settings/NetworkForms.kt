package com.qusay.netiscontroller.ui.screens.settings

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.data.operations.Fields
import com.qusay.netiscontroller.data.operations.Lan4
import com.qusay.netiscontroller.data.operations.Lan6
import com.qusay.netiscontroller.data.operations.Mode
import com.qusay.netiscontroller.data.operations.ModeInput
import com.qusay.netiscontroller.ui.theme.NetisRouterTheme

@Composable
internal fun Protocol(v6: Boolean, select: (Boolean) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        listOf(R.string.tech_ipv4, R.string.tech_ipv6).forEachIndexed { index, label ->
            FilterChip(selected = v6 == (index == 1), onClick = { select(index == 1) }, label = { Text(stringResource(label)) })
        }
    }
}

@Composable
internal fun Dns(first: String, second: String, update: (String, String) -> Unit) {
    Field(R.string.net_dns1, first) { update(it, second) }
    Field(R.string.net_dns2, second) { update(first, it) }
}

@Composable
internal fun Account(user: String, secret: String, update: (String, String) -> Unit) {
    Hint(R.string.net_credentials)
    Field(R.string.net_user, user) { update(it, secret) }
    Field(R.string.net_password, secret, secret = true) { update(user, it) }
}

internal fun Fields.flag(key: String): Boolean? = when (get(key)) { "0" -> false; "1" -> true; else -> null }

@Composable
internal fun FlagChoice(label: Int, value: Boolean?, change: (Boolean) -> Unit) {
    Choice(
        label,
        listOf(stringResource(R.string.value_disabled), stringResource(R.string.value_enabled)),
        when (value) { false -> 0; true -> 1; null -> -1 },
    ) { change(it == 1) }
}

@Composable
internal fun LanEditor(actions: EditorActions, bindings: () -> Unit) {
    val f = actions.before.config
    var v6 by remember { mutableStateOf(false) }
    Protocol(v6) { v6 = it }
    if (v6) {
        val methods = listOf(R.string.tech_slaac_rdnss, R.string.tech_slaac, R.string.net_stateful_dhcp).map { stringResource(it) }
        var input by remember {
            mutableStateOf(
                Lan6(
                    f["ipv6LanDhcp"]?.toIntOrNull() ?: -1,
                    f["ipv6LanDhcpMin"]?.toIntOrNull()?.toString(16).orEmpty(),
                    f["ipv6LanDhcpMax"]?.toIntOrNull()?.toString(16).orEmpty(),
                ),
            )
        }
        Choice(R.string.net_assignment, methods, input.method) { input = input.copy(method = it) }
        if (input.method == 2) {
            Hint(R.string.net_hex)
            Field(R.string.net_start, input.min, max = 4) { input = input.copy(min = it) }
            Field(R.string.net_end, input.max, max = 4) { input = input.copy(max = it) }
        }
        actions.Apply(methods.getOrNull(input.method).orEmpty() + if (input.method == 2) "\n${input.min} – ${input.max}" else "") { input.plan() }
        return
    }
    val dhcpMask = f["dhcpEnabled"]?.toIntOrNull()?.takeIf { it in 0..15 }
    if (dhcpMask == null) { Hint(R.string.net_missing, true); return }
    var manualDns by remember { mutableStateOf(f.flag("lanAutoDns")) }
    var input by remember {
        mutableStateOf(
            Lan4(
                f["lanIpAddr"].orEmpty(),
                f["lanSubMask"].orEmpty(),
                (dhcpMask and 2) != 0,
                f["dhcpClientStart"].orEmpty(),
                f["dhcpClientEnd"].orEmpty(),
                f["dhcpLeaseTime"].orEmpty(),
                manualDns == true,
                f["lanDns1"].orEmpty(),
                f["lanDns2"].orEmpty(),
            ),
        )
    }
    Field(R.string.ip_address, input.ip) { input = input.copy(ip = it) }
    Field(R.string.label_subnet_mask, input.mask) { input = input.copy(mask = it) }
    if (input.ip != f["lanIpAddr"]) Hint(R.string.net_reboot, true)
    Toggle(R.string.net_dhcp, input.enabled) { input = input.copy(enabled = it) }
    Field(R.string.net_start, input.start) { input = input.copy(start = it) }
    Field(R.string.net_end, input.end) { input = input.copy(end = it) }
    Field(R.string.net_lease, input.lease, number = true, max = 7) { input = input.copy(lease = it) }
    Hint(R.string.net_range)
    FlagChoice(R.string.net_manual_dns, manualDns) { manualDns = it; input = input.copy(manualDns = it) }
    if (manualDns != false) Dns(input.dns1, input.dns2) { a, b -> input = input.copy(dns1 = a, dns2 = b) }
    val flag = stringResource(if (input.enabled) R.string.value_enabled else R.string.value_disabled)
    val dns = if (input.manualDns) "${input.dns1}  ${input.dns2}" else stringResource(R.string.net_auto)
    val lease = input.lease.toLongOrNull()?.let { stringResource(R.string.value_seconds, it) }.orEmpty()
    val dhcpStatus = stringResource(R.string.label_detail_value, stringResource(R.string.label_dhcp), flag)
    val dnsStatus = stringResource(R.string.label_detail_value, stringResource(R.string.dashboard_dns), dns)
    actions.Apply(
        "${input.ip} / ${input.mask}\n$dhcpStatus\n${input.start} – ${input.end}\n$lease\n$dnsStatus",
        invalid = R.string.net_pool_error,
    ) {
        requireNotNull(manualDns)
        require(manualDns == true || ("lanDns1" in f && "lanDns2" in f))
        input.plan(actions.before)
    }
    TextButton(onClick = bindings) { Text(stringResource(R.string.net_bindings)) }
}

@Composable
internal fun ModeEditor(actions: EditorActions) {
    val mode = actions.before.mode
    val dhcpMask = mode["dhcpEnabled"]?.toIntOrNull()?.takeIf { it in 0..15 }
    if (dhcpMask == null) { Hint(R.string.net_missing, true); return }
    val names = stringArrayResource(R.array.net_modes).toList()
    var selected by remember { mutableIntStateOf(when (mode["opMode"]) { "0" -> 0; "2" -> 2; else -> -1 }) }
    Choice(R.string.net_mode, names, selected) { selected = it }
    val kind = Mode.values().getOrNull(selected) ?: return
    var input by remember(kind) {
        mutableStateOf(
            ModeInput(
                kind,
                (dhcpMask and 4) != 0,
                mode["lanIpAddr"].orEmpty(),
                mode["lanSubMask"].orEmpty(),
                mode["lanDefGw"].orEmpty(),
                mode["dns1"].orEmpty(),
                mode["dns2"].orEmpty(),
                encryption = -1,
                keyType = -1,
            ),
        )
    }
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
        Choice(
            R.string.net_security,
            listOf(R.string.net_open, R.string.tech_wpa, R.string.tech_wpa2, R.string.tech_wpa_mixed).map { stringResource(it) },
            codes.indexOf(input.encryption),
        ) {
            input = input.copy(encryption = codes[it], password = "")
        }
        if (input.encryption > 0) Field(R.string.net_key, input.password, secret = true, max = 63) { input = input.copy(password = it) }
        if (kind == Mode.EXTENDER && input.encryption >= 0) {
            Choice(R.string.pe_keytype, listOf("1", "2"), input.keyType - 1) { input = input.copy(keyType = it + 1) }
        }
    }
    val detail = when (kind) {
        Mode.AP -> if (input.dhcp) stringResource(R.string.label_dhcp) else "${input.ip} / ${input.mask} · ${input.gateway}"
        Mode.ROUTER -> ""
        else -> input.ssid + if (input.encryption != 0) " · ••••••" else ""
    }
    actions.Apply("${names[selected]}\n$detail") { input.plan(actions.before) }
}

@Preview(name = "Network Controls EN Light", locale = "en", showBackground = true)
@Composable
private fun NetworkControlsPreviewEn() {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        NetisRouterTheme(darkTheme = false, isRtl = false) {
            Surface(color = MaterialTheme.colorScheme.background) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Protocol(v6 = false, select = {})
                    Dns("1.1.1.1", "8.8.8.8") { _, _ -> }
                }
            }
        }
    }
}

@Preview(name = "Network Controls AR Dark", locale = "ar", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true)
@Composable
private fun NetworkControlsPreviewAr() {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        NetisRouterTheme(darkTheme = true, isRtl = true) {
            Surface(color = MaterialTheme.colorScheme.background) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Protocol(v6 = true, select = {})
                    Dns("1.1.1.1", "8.8.8.8") { _, _ -> }
                }
            }
        }
    }
}
