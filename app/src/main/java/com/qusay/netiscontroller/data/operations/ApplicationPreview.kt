package com.qusay.netiscontroller.data.operations

import androidx.annotation.StringRes
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.data.operations.Feature.*

internal data class PortTemplate(@StringRes val label: Int, val port: Int, val proto: String = "1")
internal val portTemplates = listOf(
    PortTemplate(R.string.service_http, 80), PortTemplate(R.string.service_https, 443),
    PortTemplate(R.string.service_ftp, 21), PortTemplate(R.string.service_pop3, 110),
    PortTemplate(R.string.service_smtp, 25), PortTemplate(R.string.dashboard_dns, 53, "2"),
    PortTemplate(R.string.service_telnet, 23), PortTemplate(R.string.service_ipsec, 500, "2"),
    PortTemplate(R.string.tech_pptp, 1723), PortTemplate(R.string.service_windows_terminal, 3389),
    PortTemplate(R.string.service_h323_phone, 1720), PortTemplate(R.string.service_guruguru, 9292),
    PortTemplate(R.string.service_soribada, 22321, "2"),
)
internal val services = listOf("HTTP", "TR069", "SSH", "PING")
internal val vpnKeys = listOf("PPTP", "L2TP", "IPsec", "SIP").map { "vpnPassthru${it}Enabled" }
internal val filterPrefixes = mapOf(IP to "ip", MAC to "mac", DNS to "url", IPV6 to "ipv6")
private fun IntRange.wire() = "$first-$last"

internal fun DraftInput.application(page: Feature): Fields = when (page) {
    PORT -> previewForm("virtual") {
        if (row("portFwList", this)) {
            val external = ports("extA", "extB"); val internal = ports("intA", "intB")
            require(external.last - external.first == internal.last - internal.first)
            put("comment", if (action == "del") text("comment", 31, true) else b64("comment", 31, true))
            put("ipAddr", address("ipAddr")); put("proto", choice("proto", "1", "2", "3"))
            put("extPort", external.wire()); put("intPort", internal.wire())
        }
    }
    DMZ -> previewForm("dmz") {
        put("dmz_set", "save"); put("dmzEnabled", flag("dmzEnabled"))
        if (flag("dmzEnabled") == "1") put("dmzHost", address("dmzHost"))
    }
    DDNS -> previewForm("ddns") {
        val off = flag("ddnsEnabled") == "0"
        put("ddns_set", "add"); put("ddnsEnabled", flag("ddnsEnabled")); put("ddnsType", choice("ddnsType", "0", "5"))
        for (key in listOf("ddnsUsername", "ddnsPassword")) put(key, secret(key, 32, off))
        if (!off) host("ddnsDomainName")
        put("ddnsDomainName", b64("ddnsDomainName", 64, off))
    }
    REMOTE -> previewForm("remote_access", true) {
        put("remote_set", "1")
        for (s in services) if (!(present("${s}Absent") && flag("${s}Absent") == "1")) {
            val port = if (s == "PING") 0 else number("${s}Port", 1..65535)
            val mask = (if (s == "PING" && !present("${s}Lan")) 0 else flag("${s}Lan").toInt()) + 2 * flag("${s}Wan").toInt()
            put("remote$s", "$port,$mask")
        }
        require(services.any { containsKey("remote$it") })
    }
    IGMP -> previewForm("igmp", true) {
        put("igmp_set", "save"); put("igmpProxyEnabled", flag("igmpProxyEnabled")); put("igmpSnoopEnabled", flag("igmpSnoopEnabled"))
    }
    VPN -> previewForm("vpn", true) { put("vpn_set", "save"); vpnKeys.forEach { put(it, flag(it)) } }
    IPTV -> previewForm("iptv") {
        put("iptv_set", "save"); put("iptvMode", choice("iptvMode", "0", "1", "2"))
        when (get("iptvMode")) {
            "1" -> put("iptvPort", flag("iptvPort"))
            "2" -> {
                put("iptvTagEnabled", "1")
                for (name in listOf("Net", "Iptv", "Voip")) {
                    val vid = "vlan${name}Vid"; val pri = "vlan${name}Pri"
                    put(vid, number(vid, (if (name == "Net") 0 else 1)..4094).toString())
                    put(pri, number(pri, 0..7).toString())
                }
                for (i in 1..number("iptvLanNumber", 1..4)) {
                    val key = "iptvLan${i}Mode"; put(key, number(key, 0..2).toString())
                }
            }
        }
    }
    else -> filter(page)
}

private fun DraftInput.ipHost(side: String): String {
    val kind = number("${side}Kind", 0..3)
    if (kind == 0) return "0,0.0.0.0,0.0.0.0"
    val first = address("${side}1")
    val second = if (kind == 1) text("${side}2", 15, true).ifEmpty { "0.0.0.0" } else address("${side}2")
    val end = second.ip4()
    if (kind == 2) { val inverse = 0xffffffffL xor end; require((inverse and (inverse + 1)) == 0L) }
    if (kind == 3) require(first.ip4() <= end)
    return "$kind,$first,$second"
}

private fun DraftInput.filter(page: Feature): Fields {
    val prefix = filterPrefixes.getValue(page)
    val app = if (page == DNS && action !in listOf("del", "del_all")) "dns_filter" else "${prefix}_filter"
    return previewForm(app, true) {
        if (action == "save") {
            put("${prefix}_filter_arg_set", "save"); put("${prefix}FilterEnabled", flag("enabled")); put("${prefix}FilterMode", flag("mode"))
            return@previewForm
        }
        if (!row("${prefix}FilterList", this) || action == "del") return@previewForm
        put("comment", b64("comment", 31, true)); put("rule", flag("rule"))
        put("day", number("day", 1..127).toString()); put("time", span())
        when (page) {
            MAC -> put("macAddr", normalizedMac(text("macAddr", 17)))
            DNS -> put("url", b64("url", 31))
            IP, IPV6 -> {
                if (page == IP) { put("srcHost", ipHost("src")); put("destHost", ipHost("dest")) }
                else {
                    val kind = number("kind", 0..2)
                    put("host", if (kind == 0) "0 ::/128" else "$kind,${text("address").ip6()}/${number("prefix", 0..128)}")
                }
                val proto = choice("proto", "1", "2", "3", if (page == IP) "4" else "5")
                put("proto", proto)
                if (proto == "1" || proto == "2") put("port", ports("start", "end").wire())
            }
            else -> error("Not a filter")
        }
    }
}
