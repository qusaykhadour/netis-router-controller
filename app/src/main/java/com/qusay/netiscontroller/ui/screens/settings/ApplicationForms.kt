package com.qusay.netiscontroller.ui.screens.settings

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.data.operations.*
import com.qusay.netiscontroller.data.operations.Feature.*

@Composable internal fun EditorDraft.WirelessForm() {
    when (page) {
        POWER -> Select("rfPower", R.string.wifi_tx_power, stringArrayResource(R.array.pe_levels).toList(), listOf("2", "50", "100"))
        GUEST, EXTENDER -> {
            if (page == GUEST) {
                Hint(R.string.pe_guest_slot)
                SwitchFor("wlanEnabled", R.string.wifi_network_enabled)
            } else Hint(R.string.pe_wds)
            Input("ssid", R.string.net_ssid, if (page == GUEST) 31 else 32)
            Select("encrypt", R.string.net_security, listOf(R.string.net_open, R.string.security_wpa_psk,
                R.string.security_wpa2_psk, R.string.security_wpa_wpa2_psk).map { stringResource(it) }, listOf("0", "2", "4", "6"))
            if (get("encrypt") != "0") {
                Input("wpaPsk", R.string.net_key, 63, secret = true)
                Hint(R.string.pe_secret)
            }
            if (page == EXTENDER) Select("wpaPskType", R.string.pe_keytype, listOf("1", "2"), listOf("1", "2"))
            Hint(R.string.wifi_disconnect_warning)
        }
        WPS -> {
            SwitchFor("wscEnabled", R.string.wifi_wps)
        }
        ADVANCED -> {
            SwitchFor("upnpEnabled", R.string.pe_upnp)
            Hint(R.string.pe_two_steps)
            Input("fragThreshold", R.string.pe_frag, 4, true); Input("rtsThreshold", R.string.pe_rts, 4, true)
            Select("regDomain", R.string.pe_region, stringArrayResource(R.array.pe_regions).toList(), listOf("13", "1", "3", "11", "12"))
            SelectArray("preambleType", R.string.pe_preamble, R.array.pe_frames)
            SwitchFor("aggregation", R.string.pe_aggregate); SwitchFor("blockRelay", R.string.pe_isolate)
            SwitchFor("shortGI", R.string.pe_short_gi); SwitchFor("wmm", R.string.pe_wmm); SwitchFor("protection", R.string.pe_protect)
        }
        WIFI_SCHEDULE -> { Hint(R.string.pe_local_only); SwitchFor("wifi", R.string.wifi_network_enabled); Days() }
        else -> return
    }
    ApplyButton()
}

@Composable internal fun EditorDraft.ApplicationForm() {
    when (page) {
        DMZ -> {
            SwitchFor("dmzEnabled", R.string.pe_dmz)
            if (on("dmzEnabled")) { Input("dmzHost", R.string.pe_ip, 15); Hint(R.string.pe_exposure, true) }
        }
        DDNS -> {
            SwitchFor("ddnsEnabled", R.string.pe_enabled)
            Select("ddnsType", R.string.pe_provider, listOf("www.dyndns.com", "www.noip.com"), listOf("0", "5"))
            Input("ddnsUsername", R.string.net_user, 32); Input("ddnsPassword", R.string.net_password, 32, secret = true)
            Input("ddnsDomainName", R.string.pe_domain); Hint(R.string.pe_secret)
            val status = values["ddnsInfo"]
            val statusLabel = when (status?.trim()?.lowercase()) {
                "connected" -> stringResource(R.string.connected)
                "disconnected" -> stringResource(R.string.disconnected)
                "enabled" -> stringResource(R.string.value_enabled)
                "disabled" -> stringResource(R.string.value_disabled)
                else -> status?.takeIf { it.isNotBlank() } ?: "—"
            }
            Text(stringResource(R.string.label_detail_value, stringResource(R.string.label_status), statusLabel))
        }
        REMOTE -> {
            for (s in services) if ("${s}Lan" in values && !on("${s}Absent")) {
                val serviceLabel = stringResource(remoteServiceLabel(s))
                Caption(serviceLabel)
                if (s != "PING") Input("${s}Port", R.string.pe_service_port, 5, true)
                SwitchFor("${s}Lan", stringResource(R.string.label_detail_value, serviceLabel, stringResource(R.string.dashboard_lan)))
                SwitchFor("${s}Wan", stringResource(R.string.label_detail_value, serviceLabel, stringResource(R.string.dashboard_wan)))
            }
            for ((key, label) in listOf("remoteFTP" to R.string.service_ftp, "remoteHTTPS" to R.string.service_https)) {
                values[key]?.let { Text(stringResource(R.string.label_detail_value, stringResource(label), it)) }
            }
            if (services.any { !on("${it}Absent") && on("${it}Wan") }) Hint(R.string.pe_exposure, true)
        }
        IGMP -> { SwitchFor("igmpProxyEnabled", R.string.pe_igmp_proxy); SwitchFor("igmpSnoopEnabled", R.string.pe_igmp_snoop) }
        VPN -> vpnKeys.forEach { SwitchFor(it, vpnServiceLabel(it)) }
        IPTV -> {
            SelectArray("iptvMode", R.string.wifi_mode_label, R.array.pe_iptv_modes)
            when (get("iptvMode")) {
                "1" -> Select("iptvPort", R.string.pe_lan, listOf(stringResource(R.string.tech_lan_port, 1),
                    stringResource(R.string.tech_lan_ports_one_two)))
                "2" -> {
                    val portModes = stringArrayResource(R.array.pe_iptv_port_modes).toList()
                    for ((field, label) in listOf("Net", "Iptv", "Voip").zip(portModes)) {
                        Caption(label)
                        Input("vlan${field}Vid", if (field == "Net") R.string.pe_netvid else R.string.pe_video, 4, true)
                        Input("vlan${field}Pri", R.string.pe_priority, 1, true)
                    }
                    val ports = get("iptvLanNumber").toIntOrNull()?.takeIf { it in 1..4 } ?: 0
                    for (i in 1..ports) {
                        val key = "iptvLan${i}Mode"
                        Choice(stringResource(R.string.tech_lan_port, i), portModes, get(key).toIntOrNull() ?: -1) { set(key, it.toString()) }
                    }
                }
            }
        }
        else -> return
    }
    ApplyButton()
}

internal fun remoteServiceLabel(service: String): Int = when (service) {
    "HTTP" -> R.string.service_http
    "SSH" -> R.string.service_ssh
    "TR069" -> R.string.service_tr069
    "PING" -> R.string.tools_ping
    else -> R.string.pe_remote
}

internal fun vpnServiceLabel(key: String): Int = when (key) {
    "vpnPassthruPPTPEnabled" -> R.string.tech_pptp
    "vpnPassthruL2TPEnabled" -> R.string.tech_l2tp
    "vpnPassthruIPsecEnabled" -> R.string.service_ipsec
    "vpnPassthruSIPEnabled" -> R.string.service_sip
    else -> R.string.pe_vpn
}

/** Draft rows never enter the displayed list until checked against a new router read. */
@Composable internal fun EditorDraft.RuleTable(source: List<Fields>, complete: Boolean) {
    if (!complete) { Hint(R.string.net_missing); return }
    if (page in filterPrefixes) {
        SwitchFor("enabled", R.string.pe_enabled)
        SelectArray("mode", R.string.pe_policy, R.array.pe_modes)
        ApplyButton()
        HorizontalDivider()
    }
    if (page == PORT) {
        values["portFwEnabled"]?.let { Text(stringResource(if (it == "1") R.string.value_enabled else R.string.value_disabled)) }
    }
    val rows = source
    var editing by remember { mutableStateOf<Int?>(null) }
    Caption(stringResource(R.string.pe_rows, rows.size))
    if (editing == null) {
        rows.forEachIndexed { index, row -> key(row, index) {
            val identifiable = row["id"]?.toIntOrNull()?.let { id -> id >= 0 && rows.count { it["id"]?.toIntOrNull() == id } == 1 } == true
            val label = listOf("comment", "ipAddr", "macAddr", "url", "address", "src1", "dest1", "from").mapNotNull { row[it]?.takeIf(String::isNotBlank) }.joinToString(" · ")
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(label.ifBlank { row["id"]?.let { "#$it" } ?: "—" }, Modifier.weight(1f))
                if (identifiable) TextButton(onClick = { editing = index }) { Text(stringResource(R.string.net_edit)) }
            }
            when {
                identifiable -> {
                    val original = remember { EditorDraft(page, row) }
                    original.ApplyButton(R.string.net_delete, "del")
                }
                else -> Hint(R.string.net_no_id, true)
            }
            HorizontalDivider()
        } }
        Button(onClick = { editing = -1 }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.pe_add)) }
        if (rows.isNotEmpty()) ApplyButton(R.string.pe_clear, "del_all")
    } else {
        val index = editing ?: return
        val current = rows.getOrNull(index).orEmpty()
        val draft = remember(index) { EditorDraft(page, current) }
        draft.Input("comment", R.string.pe_name, 31)
        when (page) {
            PORT -> draft.PortFields()
            SCHEDULE -> draft.Days(single = true)
            else -> draft.FilterFields()
        }
        draft.ApplyButton(action = if ("id" in current) "mod" else "add")
        TextButton(onClick = { editing = null }) { Text(stringResource(R.string.cancel)) }
    }
}

@Composable private fun EditorDraft.PortFields() {
    Input("ipAddr", R.string.pe_ip, 15)
    val templates = listOf(stringResource(R.string.pe_custom)) + portTemplates.map {
        stringResource(R.string.port_template_number, stringResource(it.label), it.port)
    }
    val selected = portTemplates.indexOfFirst { t -> get("proto") == t.proto && listOf("extA", "extB", "intA", "intB").all { get(it) == t.port.toString() } }
    Choice(R.string.pe_template, templates, selected + 1) { n ->
        val item = portTemplates.getOrNull(n - 1)
        if (item != null) set("proto", item.proto)
        for (key in listOf("extA", "extB", "intA", "intB")) set(key, item?.port?.toString().orEmpty())
    }
    Select("proto", R.string.pe_proto, listOf(R.string.tech_tcp, R.string.tech_udp, R.string.tech_tcp_udp).map { stringResource(it) }, listOf("1", "2", "3"))
    Hint(R.string.pe_ports)
    for ((key, label) in listOf("ext" to R.string.pe_ext, "int" to R.string.pe_int)) {
        Caption(stringResource(label)); Input("${key}A", R.string.pe_port_start, 5, true); Input("${key}B", R.string.pe_port_end, 5, true)
    }
}

@Composable private fun EditorDraft.FilterFields() {
    SelectArray("rule", R.string.pe_rule, R.array.pe_actions)
    when (page) {
        MAC -> Field(R.string.mac_address, get("macAddr"), max = 17) { set("macAddr", it) }
        DNS -> Input("url", R.string.pe_keyword, 31)
        IP -> for ((p, label) in listOf("src" to R.string.pe_src, "dest" to R.string.pe_dest)) {
            Choice(label, stringArrayResource(R.array.pe_hosts).toList(), get("${p}Kind").toIntOrNull() ?: -1) {
                set("${p}Kind", it.toString()); set("${p}2", "")
            }
            val kind = get("${p}Kind")
            if (kind != "0") Field(R.string.tech_ipv4, get("${p}1"), max = 15) { set("${p}1", it) }
            when (kind) {
                "2" -> Input("${p}2", R.string.pe_mask, 15)
                "3" -> Input("${p}2", R.string.net_end, 15)
            }
        }
        IPV6 -> {
            Select("kind", R.string.pe_src, stringArrayResource(R.array.pe_hosts).take(3))
            if (get("kind") != "0") {
                Field(R.string.tech_ipv6, get("address"), max = 39) { set("address", it) }; Input("prefix", R.string.pe_prefix, 3, true)
            }
        }
        else -> return
    }
    if (page == IP || page == IPV6) {
        Select("proto", R.string.pe_proto, listOf(R.string.pe_all_protocols, R.string.tech_tcp, R.string.tech_udp,
            if (page == IP) R.string.tech_icmp else R.string.tech_icmpv6).map { stringResource(it) },
            listOf("3", "1", "2", if (page == IP) "4" else "5"))
        if (get("proto") in listOf("1", "2")) {
            Input("start", R.string.pe_port_start, 5, true); Input("end", R.string.pe_port_end, 5, true)
        }
    }
    Days()
}
