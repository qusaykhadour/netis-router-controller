package com.qusay.netiscontroller.data.operations

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import com.qusay.netiscontroller.data.operations.Feature.*
import com.qusay.netiscontroller.data.router.Base64Codec
import com.qusay.netiscontroller.data.router.WlanData
import com.qusay.netiscontroller.data.router.bool01
import com.qusay.netiscontroller.data.router.toWlanData
import com.qusay.netiscontroller.data.router.wlanObjectAt
import com.qusay.netiscontroller.data.router.webGuestIndex

internal class PulseSnapshot(val values: Fields, val rows: List<Fields> = emptyList(), val hasRows: Boolean = false) {
    fun sameSettings(other: PulseSnapshot, page: Feature): Boolean {
        val volatile = when (page) {
            TIME -> setOf("date", "date2", "date3", "time", "time2", "time3", "time_now")
            DDNS -> setOf("ddnsInfo")
            else -> emptySet()
        }
        return values - volatile == other.values - volatile && (page == LOG || rows == other.rows) && hasRows == other.hasRows
    }
    override fun toString() = "PulseSnapshot(redacted)"
}

internal fun JsonObject.value(key: String) = (get(key) as? JsonPrimitive)?.takeUnless { it is JsonNull }?.content
internal fun JsonObject.objects(key: String) = (get(key) as? JsonArray).orEmpty()
    .mapNotNull { it as? JsonObject }
private fun JsonObject.pick(keys: String) = keys.split(' ').mapNotNull { k -> value(k)?.let { k to it } }.toMap().toMutableMap()
private fun MutableMap<String, String>.decode(key: String) {
    remove(key)?.let { encoded -> Base64Codec.decodeUtf8(encoded)?.let { put(key, it) } }
}
private fun MutableMap<String, String>.splitField(key: String, delimiter: String, vararg names: String) {
    remove(key)?.split(delimiter)?.forEachIndexed { i, s -> if (i < names.size) put(names[i], s) }
}

/** The automatic and explicit Wi-Fi reads project the same slot and flag semantics. */
internal fun wirelessFields(page: Feature, wlan: WlanData?): Fields = buildMap {
    if (wlan == null) return@buildMap
    val index = wlan.wl2gIdx?.takeIf { it in 0..1 } ?: return@buildMap
    fun addFlag(key: String, value: Boolean?) { value?.let { put(key, if (it) "1" else "0") } }
    when (page) {
        GUEST -> wlan.webGuestSlot?.let { slot ->
            slot.ssid?.let { put("ssid", it) }
            slot.wlanMacAddr?.let { put("wlanMacAddr", it) }
            slot.encrypt?.let { put("encrypt", it.toString()) }
            addFlag("wlanEnabled", slot.enabledState)
            addFlag("broadSSID", slot.hiddenState)
        }
        WPS -> addFlag("wscEnabled", wlan.mainSlot?.wscEnabled)
        POWER -> wlan.mainSlot?.rfPower?.let { put("rfPower", it.toString()) }
        ADVANCED -> {
            putAll(wlan.mainSlot?.advanced.orEmpty())
            addFlag("upnpEnabled", wlan.upnpEnabled)
        }
        else -> Unit
    }
    if (isNotEmpty()) put("radio", index.toString())
}

private fun rowValues(page: Feature, item: JsonObject): Fields {
    if (page == LOG) return item.pick("id time msg")
    val values = item.pick("id type comment day time rule proto ipAddr extPort intPort macAddr url srcHost destHost host port")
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
                if ('/' in host) put("prefix", host.substringAfter('/'))
            }
            Unit
        }
    }
    return values
}

/** Do not carry raw responses, PSKs, PINs, or management credentials into the UI. */
internal fun snapshot(page: Feature, json: JsonObject, editorSecrets: Boolean = false): PulseSnapshot {
    val prefix = filterPrefixes[page]
    val list = when (page) {
        PORT -> "portFwList"; SCHEDULE -> "scheduleList"; LOG -> "sys_log_list"
        else -> prefix?.let { "${it}FilterList" }
    }
    val rows = list?.let { json.objects(it).map { item -> rowValues(page, item) } }.orEmpty()
    val fields = when (page) {
        POWER, WPS, ADVANCED, GUEST -> wirelessFields(page, json.toWlanData()).toMutableMap().apply {
            if (page == GUEST && editorSecrets) {
                val index = get("radio")?.toIntOrNull()?.let(::webGuestIndex)
                index?.let { json.wlanObjectAt(it)?.value("wpaPsk") }?.let { Base64Codec.decodeUtf8(it) }?.let { put("wpaPsk", it) }
            }
        }
        EXTENDER -> json.pick("dhcpEnabled").apply {
            val index = json.value("wl2g_idx")?.toIntOrNull()?.takeIf { it in 0..1 }
            if (index != null) {
                put("radio", index.toString())
                json.wlanObjectAt(index + 5)?.let { putAll(it.pick("ssid encrypt wpaPskType")) }
                decode("ssid")
            }
        }
        PORT -> json.pick("portFwEnabled portFwNum")
        DMZ -> json.pick("dmzEnabled dmzHost")
        DDNS -> json.pick("ddnsInfo ddnsEnabled ddnsType ddnsDomainName").apply {
            decode("ddnsDomainName")
            if (editorSecrets) for (key in listOf("ddnsUsername", "ddnsPassword")) {
                json.value(key)?.let { Base64Codec.decodeUtf8(it) }?.let { put(key, it) }
            }
        }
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
            json.bool01("${prefix}FilterEnabled")?.let { put("enabled", if (it) "1" else "0") }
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
    // Canonicalize documented binary fields; the DHCP mask and other enums are not flags.
    val binaryKeys = when (page) {
        PORT -> listOf("portFwEnabled")
        DMZ -> listOf("dmzEnabled")
        DDNS -> listOf("ddnsEnabled")
        IGMP -> listOf("igmpProxyEnabled", "igmpSnoopEnabled")
        VPN -> vpnKeys
        WATCHDOG -> listOf("pingWdogEnable")
        TIME -> listOf("ntpEnabled")
        else -> emptyList()
    }
    val normalized = if (binaryKeys.isEmpty()) fields else fields.toMutableMap().apply {
        for (flag in binaryKeys) {
            remove(flag)
            json.bool01(flag)?.let { put(flag, if (it) "1" else "0") }
        }
    }
    val listSize = list?.let { (json[it] as? JsonArray)?.size }
    val totalKey = when (page) {
        PORT -> "portFwNum"; SCHEDULE -> "scheduleRuleNum"
        else -> prefix?.let { "${it}FilterNum" }
    }
    val hasRows = listSize != null && listSize == rows.size &&
        (totalKey == null || json.value(totalKey)?.toIntOrNull() == listSize) &&
        (page == LOG || rows.all { it["id"]?.toIntOrNull()?.let { id -> id >= 0 } == true } &&
            rows.map { it["id"] }.toSet().size == rows.size)
    return PulseSnapshot(normalized, rows, hasRows)
}
