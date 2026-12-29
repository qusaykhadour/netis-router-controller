package com.qusay.netiscontroller.data.operations

import com.google.gson.JsonObject
import com.qusay.netiscontroller.data.operations.Feature.*
import com.qusay.netiscontroller.data.router.Base64Codec

internal class PulseSnapshot(val values: Fields, val rows: List<Fields> = emptyList()) {
    override fun toString() = "PulseSnapshot(redacted)"
}

private fun JsonObject.value(key: String) = get(key)?.takeIf { it.isJsonPrimitive }?.asString
private fun JsonObject.objects(key: String) = get(key)?.takeIf { it.isJsonArray }?.asJsonArray?.toList().orEmpty()
    .mapNotNull { it.takeIf { obj -> obj.isJsonObject }?.asJsonObject }
private fun JsonObject.pick(keys: String) = keys.split(' ').mapNotNull { k -> value(k)?.let { k to it } }.toMap().toMutableMap()
private fun MutableMap<String, String>.decode(key: String) {
    remove(key)?.let { encoded -> Base64Codec.decodeUtf8(encoded)?.let { put(key, it) } }
}
private fun MutableMap<String, String>.splitField(key: String, delimiter: String, vararg names: String) {
    remove(key)?.split(delimiter)?.forEachIndexed { i, s -> if (i < names.size) put(names[i], s) }
}

private fun rowValues(page: Feature, item: JsonObject): Fields {
    if (page == LOG) return item.pick("id time msg")
    val values = item.pick("id comment day time rule proto ipAddr extPort intPort macAddr url srcHost destHost host port")
    with(values) {
        decode("comment"); decode("url")
        if (get("time") == "all") remove("time") else splitField("time", "-", "from", "until")
        splitField("extPort", "-", "extA", "extB"); splitField("intPort", "-", "intA", "intB")
        splitField("port", "-", "start", "end")
        for (side in listOf("src", "dest")) splitField("${side}Host", ",", "${side}Kind", "${side}1", "${side}2")
        remove("host")?.let { host ->
            if (host == "0 ::/128") put("kind", "0")
            else {
                put("kind", host.substringBefore(',')); put("address", host.substringAfter(',').substringBefore('/'))
                put("prefix", host.substringAfter('/', "128"))
            }
        }
    }
    return values
}

/** Do not carry raw responses, PSKs, PINs, or management credentials into the UI. */
internal fun snapshot(page: Feature, json: JsonObject): PulseSnapshot {
    val prefix = filterPrefixes[page]
    val list = when (page) {
        PORT -> "portFwList"; SCHEDULE -> "scheduleList"; LOG -> "sys_log_list"
        else -> prefix?.let { "${it}FilterList" }
    }
    val rows = list?.let { json.objects(it).map { item -> rowValues(page, item) } }.orEmpty()
    val fields = when (page) {
        POWER, WPS, ADVANCED, GUEST -> {
            val index = json.value("wl2g_idx")?.toIntOrNull()?.takeIf { it in 0..1 } ?: return PulseSnapshot(emptyMap())
            val radio = json.objects("wlan").getOrNull(index + if (page == GUEST) 2 else 0)
                ?: return PulseSnapshot(emptyMap())
            val fields = when (page) {
                GUEST -> "ssid wlanEnabled wlanMacAddr broadSSID encrypt"
                WPS -> "wscEnabled"
                POWER -> "rfPower"
                else -> "fragThreshold rtsThreshold regDomain preambleType aggregation blockRelay shortGI wmm protection"
            }
            radio.pick(fields).apply {
                decode("ssid"); put("radio", index.toString())
                if (page == ADVANCED) putAll(json.pick("upnpEnabled"))
                if (page == POWER) get("rfPower")?.let { put("rfPower", it.removeSuffix("%")) }
            }
        }
        EXTENDER -> json.pick("dhcpEnabled ssid encrypt wpaPskType").apply {
            decode("ssid"); json.value("wl2g_idx")?.let { put("radio", it) }
        }
        PORT -> json.pick("portFwEnabled portFwNum")
        DMZ -> json.pick("dmzEnabled dmzHost")
        DDNS -> json.pick("ddnsInfo ddnsEnabled ddnsType ddnsDomainName").apply { decode("ddnsDomainName") }
        REMOTE -> buildMap {
            for (s in services) {
                val parts = json.value("remote$s")?.split(',')
                val mask = parts?.getOrNull(1)?.toIntOrNull()
                if (mask == null || mask !in 0..3) { put("${s}Absent", "1"); continue }
                put("${s}Port", parts.first()); put("${s}Lan", (mask and 1).toString()); put("${s}Wan", (mask shr 1).toString())
            }
            putAll(json.pick("remoteFTP remoteHTTPS"))
        }
        IGMP -> json.pick("igmpProxyEnabled igmpSnoopEnabled")
        VPN -> json.pick(vpnKeys.joinToString(" "))
        IPTV -> json.pick("iptvMode iptvPort iptvLanNumber vlanNetVid vlanIptvVid vlanVoipVid vlanNetPri vlanIptvPri vlanVoipPri iptvLan1Mode iptvLan2Mode iptvLan3Mode iptvLan4Mode")
        IP, MAC, DNS, IPV6 -> buildMap {
            json.value("${prefix}FilterEnabled")?.let { put("enabled", it) }
            json.value("${prefix}FilterMode")?.let { put("mode", it) }
        }
        WATCHDOG -> json.pick("pingWdogEnable pingWdogIp pingWdogInterval pingWdogDelay pingWdogLost")
        SCHEDULE -> json.pick("scheduleRuleNum")
        TIME -> json.pick("time_now ntpEnabled ntpServIp").apply {
            Base64Codec.decodeUtf8(json.value("ntpTimeZone"))?.substringBefore(' ')?.toIntOrNull()?.takeIf { it in -12..12 }?.let { put("gmt", (-it).toString()) }
            for (k in listOf("date", "date2", "date3", "time", "time2", "time3")) json.value("sys_$k")?.let { put(k, it) }
        }
        FIRMWARE -> json.pick("curr_ver new_ver autoUpdate autoUrgentUpdate")
        else -> emptyMap()
    }
    return PulseSnapshot(fields, rows)
}
