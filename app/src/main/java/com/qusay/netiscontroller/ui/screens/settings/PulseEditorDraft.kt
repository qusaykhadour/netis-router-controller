package com.qusay.netiscontroller.ui.screens.settings

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.data.operations.Feature
import com.qusay.netiscontroller.data.operations.Feature.*
import com.qusay.netiscontroller.data.operations.Fields
import com.qusay.netiscontroller.data.operations.Preview as PulsePreview
import com.qusay.netiscontroller.data.operations.advancedFlags
import com.qusay.netiscontroller.data.operations.canApply
import com.qusay.netiscontroller.data.operations.dayBits
import com.qusay.netiscontroller.data.operations.liveSteps
import com.qusay.netiscontroller.data.operations.review
import com.qusay.netiscontroller.data.operations.vpnKeys
import com.qusay.netiscontroller.data.router.Base64Codec
import com.qusay.netiscontroller.ui.components.PulseGlassDialog
import com.qusay.netiscontroller.ui.theme.NetisRouterTheme

internal class EditorDraft(val page: Feature, seed: Fields) {
    val values = seed.toMutableStateMapCopy()
    private var revision by mutableIntStateOf(0)
    fun set(key: String, value: String) { values[key] = value; revision++ }
    fun on(key: String) = values[key] == "1"
    operator fun get(key: String) = values[key].orEmpty()

    @Composable
    fun Input(key: String, label: Int, max: Int = 64, numeric: Boolean = false, secret: Boolean = false) {
        Field(label, get(key), secret, numeric, max) { set(key, it) }
    }

    @Composable
    fun SwitchFor(key: String, label: Int) = SwitchFor(key, stringResource(label))

    @Composable
    fun SwitchFor(key: String, label: String) {
        if (page.readApp != null && get(key) !in listOf("0", "1")) {
            Choice(label, listOf(stringResource(R.string.value_disabled), stringResource(R.string.value_enabled)), -1) {
                set(key, it.toString())
            }
        } else {
            Toggle(label, on(key)) { set(key, if (it) "1" else "0") }
        }
    }

    @Composable
    fun Select(key: String, label: Int, options: List<String>, codes: List<String> = options.indices.map { it.toString() }) {
        Choice(label, options, codes.indexOf(get(key))) { set(key, codes[it]) }
    }

    @Composable
    fun SelectArray(key: String, label: Int, array: Int) = Select(key, label, stringArrayResource(array).toList())

    @Composable
    fun ApplyButton(label: Int = R.string.net_apply, action: String = "save") {
        if (!page.canApply(action)) return
        val submission = LocalPulseSubmission.current
        var preview by remember { mutableStateOf<PulsePreview?>(null) }
        var confirmedDraft by remember { mutableStateOf<Fields?>(null) }
        var invalid by remember(revision) { mutableStateOf(false) }
        val title = stringResource(label)
        OutlinedButton(
            onClick = {
                val draft = values.toMap()
                preview = try { liveSteps(page, draft, action); review(page, draft, action) } catch (_: IllegalArgumentException) { null }
                confirmedDraft = draft.takeIf { preview != null }
                invalid = preview == null
            },
            enabled = submission?.available == true,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) { Text(title) }
        if (invalid) Hint(
            when (page) {
                PASSWORD -> R.string.pe_mismatch
                DIAGNOSTIC -> R.string.tools_invalid_target
                else -> R.string.pe_invalid
            },
            true,
        )
        preview?.let { model ->
            val close = { preview = null; confirmedDraft = null }
            PulseApplyConfirmDialog(
                page = page,
                action = action,
                actionTitle = title,
                headingLabel = pulseEntryHeading(page),
                model = model,
                gmtOffset = get("gmt"),
                canSubmit = submission?.available == true,
                onConfirm = {
                    val draft = confirmedDraft
                    close()
                    if (draft != null) submission?.submit?.invoke(page, action, draft)
                },
                onDismiss = close,
            )
        }
    }
}

private fun Fields.toMutableStateMapCopy() = mutableStateMapOf<String, String>().also { it.putAll(this) }

@Composable
internal fun PulseApplyConfirmDialog(
    page: Feature,
    action: String,
    actionTitle: String,
    headingLabel: Int?,
    model: PulsePreview,
    gmtOffset: String,
    canSubmit: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    PulseGlassDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                if (headingLabel != null) Caption(stringResource(headingLabel))
                Text(stringResource(R.string.pe_confirm_action, actionTitle))
            }
        },
        text = {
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
                            key == "day" -> stringArrayResource(R.array.pe_week)
                                .filterIndexed { n, _ -> ((value.toIntOrNull() ?: 0) and dayBits[n]) != 0 }
                                .joinToString()
                            key in listOf("ssid", "url", "ddnsDomainName") || (key == "comment" && !(page == PORT && action == "del")) ->
                                Base64Codec.decodeUtf8(value) ?: "—"
                            else -> value
                        }
                        PulseSummaryValue(page, key, display, gmtOffset)
                    }
                }
            }
        },
        confirmButton = {
            Button(enabled = canSubmit, onClick = onConfirm) { Text(stringResource(R.string.net_apply)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.net_cancel)) } },
    )
}

@Composable
internal fun PulseSummaryValue(page: Feature, key: String, value: String, gmtOffset: String = "") {
    if (key in listOf("mode_name", "wl_link", "app", "wl_idx", "multiple_sele", "access", "new_pwd_confirm", "type") ||
        key.endsWith("_set") || key.endsWith("List") || key.endsWith("List_set")
    ) {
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
        key == "proto" -> stringResource(
            when (value) {
                "1" -> R.string.tech_tcp; "2" -> R.string.tech_udp
                "3" -> if (page == PORT) R.string.tech_tcp_udp else R.string.pe_all_protocols
                "4" -> R.string.tech_icmp; else -> R.string.tech_icmpv6
            },
        )
        key == "encrypt" -> stringResource(
            when (value) {
                "0" -> R.string.net_open; "2" -> R.string.security_wpa_psk; "4" -> R.string.security_wpa2_psk
                else -> R.string.security_wpa_wpa2_psk
            },
        )
        key == "ddnsType" -> if (value == "5") "www.noip.com" else "www.dyndns.com"
        key == "rfPower" -> value.toIntOrNull()?.let { stringResource(R.string.value_percent_integer, it) } ?: value
        key == "ntpTimeZone" -> stringResource(R.string.tech_gmt_offset, "${if (gmtOffset.startsWith('-')) "" else "+"}$gmtOffset")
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

@Composable
internal fun Caption(text: String) {
    Text(text, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
}

@Composable
internal fun EditorDraft.Days(single: Boolean = false) {
    Hint(R.string.pe_days)
    val days = stringArrayResource(R.array.pe_week)
    val mask = get("day").toIntOrNull() ?: 0
    dayBits.indices.chunked(3).forEach { line ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (i in line) FilterChip(
                selected = (mask and dayBits[i]) != 0,
                onClick = { set("day", (mask xor dayBits[i]).toString()) },
                label = { Text(days[i]) },
            )
        }
    }
    Input("from", if (single) R.string.pe_when else R.string.pe_from, 5)
    if (!single) { Input("until", R.string.pe_until, 5); Hint(R.string.pe_all_day) }
}

@Preview(name = "Pulse Summary EN Light", locale = "en", showBackground = true)
@Composable
private fun PulseSummaryPreviewEn() {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        NetisRouterTheme(darkTheme = false, isRtl = false) {
            Surface(color = MaterialTheme.colorScheme.background) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PulseSummaryValue(POWER, "rfPower", "100")
                    PulseSummaryValue(DMZ, "dmzEnabled", "1")
                    PulseSummaryValue(DMZ, "dmzHost", "192.168.1.50")
                }
            }
        }
    }
}

@Preview(name = "Pulse Summary AR Dark", locale = "ar", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true)
@Composable
private fun PulseSummaryPreviewAr() {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        NetisRouterTheme(darkTheme = true, isRtl = true) {
            Surface(color = MaterialTheme.colorScheme.background) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PulseSummaryValue(POWER, "rfPower", "100")
                    PulseSummaryValue(DMZ, "dmzEnabled", "1")
                    PulseSummaryValue(DMZ, "dmzHost", "192.168.1.50")
                }
            }
        }
    }
}
