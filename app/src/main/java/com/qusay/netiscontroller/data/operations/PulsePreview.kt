package com.qusay.netiscontroller.data.operations

import com.qusay.netiscontroller.data.operations.Feature.*
import com.qusay.netiscontroller.data.router.Base64Codec
import com.qusay.netiscontroller.data.router.webGuestIndex

/** Only explicitly listed Netis modules can be requested by the editors. */
internal enum class Feature(val readApp: String? = null) {
    POWER("wlan"), GUEST("wlan"), WPS("wlan"), EXTENDER("mode"), ADVANCED("wlan"), WIFI_SCHEDULE,
    PORT("portMapping"), DMZ("portMapping"), DDNS("ddns"), REMOTE("remoteACL"), IGMP("igmp"), VPN("vpn"),
    IP("filter"), MAC("filter"), DNS("filter"), IPV6("filter"), IPTV("iptv"),
    PASSWORD, WATCHDOG("pingWatchdog"), SCHEDULE("rebootSchedule"), TIME("time"), RESET, REBOOT,
    FIRMWARE("upgrade"), BACKUP, LOG("sys_log"), DIAGNOSTIC,
}

internal val dayBits = listOf(32, 16, 8, 4, 2, 1, 64)
internal const val MASKED = "••••"
internal class Preview(val steps: List<Fields>) {
    override fun toString() = "Preview(redacted)"
}

internal fun review(page: Feature, values: Fields, action: String = "save"): Preview {
    return Preview(pulseSteps(page, DraftInput(values, action)))
}

internal fun Feature.canApply(action: String): Boolean = when (this) {
    WIFI_SCHEDULE, RESET, FIRMWARE, BACKUP, REBOOT, DIAGNOSTIC -> false
    WPS -> action == "save"
    PORT, SCHEDULE -> action in setOf("add", "mod", "del", "del_all")
    IP, MAC, DNS, IPV6 -> action in setOf("save", "add", "mod", "del", "del_all")
    LOG -> action == "del_all"
    else -> action == "save"
}

internal fun liveSteps(page: Feature, values: Fields, action: String): List<Fields> {
    require(page.canApply(action))
    return pulseSteps(page, DraftInput(values, action, live = true))
}

private fun pulseSteps(page: Feature, input: DraftInput): List<Fields> {
    val steps = when (page) {
        POWER, GUEST, WPS, EXTENDER, ADVANCED, WIFI_SCHEDULE -> input.wireless(page)
        PASSWORD, WATCHDOG, SCHEDULE, TIME, RESET, REBOOT, FIRMWARE, BACKUP, LOG, DIAGNOSTIC -> input.system(page)
        else -> listOf(input.application(page))
    }
    return steps
}

internal fun previewForm(app: String?, short: Boolean = false, fill: MutableMap<String,String>.() -> Unit): Fields =
    linkedMapOf<String,String>().apply {
        if (!short) put("mode_name", "skk_set")
        put("wl_link", "0")
        if (app != null) put("app", app)
        fill()
    }

/** Input lives only for validation. The output has no raw or reversibly encoded passwords. */
internal class DraftInput(private val values: Fields, val action: String, private val live: Boolean = false) {
    fun text(key: String, max: Int = 64, optional: Boolean = false): String = values[key].orEmpty().also { s ->
        require(s.length <= max && (optional || s.isNotBlank()) && s.none { it.isISOControl() })
    }
    fun flag(key: String) = (values[key] ?: if (live) throw IllegalArgumentException() else "0")
        .also { require(it == "0" || it == "1") }
    fun number(key: String, range: IntRange): Int {
        val s = text(key, 10)
        require(s.all { it in '0'..'9' })
        return requireNotNull(s.toIntOrNull()).also { require(it in range) }
    }
    fun choice(key: String, vararg options: String) = text(key).also { require(it in options) }
    fun address(key: String) = text(key, 15).also { it.ip4() }
    fun clock(key: String) = text(key, 5).also { require(Regex("(?:[01][0-9]|2[0-3]):[0-5][0-9]").matches(it)) }
    fun span(): String {
        if (values["from"].isNullOrBlank() && values["until"].isNullOrBlank()) return "all"
        return "${clock("from")}-${clock("until")}".let { if (it == "00:00-23:59") "all" else it }
    }
    fun ports(a: String, b: String): IntRange {
        val first = number(a, 1..65535)
        val last = if (values[b].isNullOrEmpty()) first else number(b, first..65535)
        return first..last
    }
    fun row(list: String, target: MutableMap<String,String>): Boolean {
        require(action in listOf("add", "mod", "del", "del_all"))
        target[list] = action
        if (action == "del_all") { target["${list}_set"] = action; return false }
        if (action != "add") target["id"] = number("id", 0..Int.MAX_VALUE).toString()
        return true
    }
    fun host(key: String): String {
        val s = text(key)
        if (s.all { it in '0'..'9' || it == '.' }) s.ip4()
        else require(s.split('.').all { Regex("[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?").matches(it) })
        return s
    }
    fun b64(key: String, max: Int, optional: Boolean = false) = Base64Codec.encodeUtf8(text(key, max, optional))
    fun secret(key: String, max: Int, optional: Boolean = false): String = text(key, max, optional).let {
        when { it.isEmpty() -> ""; live -> Base64Codec.encodeUtf8(it); else -> MASKED }
    }
    fun present(key: String) = values.containsKey(key)
    override fun toString() = "DraftInput(redacted)"
}

internal val advancedFlags = listOf("aggregation", "blockRelay", "shortGI", "wmm", "protection")

internal fun DraftInput.wireless(page: Feature): List<Fields> {
    fun radio() = number("radio", 0..1)
    return when (page) {
        POWER -> listOf(previewForm("advance") {
            put("multiple_ssid_set", "save"); put("rfPower", choice("rfPower", "2", "50", "100")); put("wl_idx", radio().toString())
        })
        GUEST -> listOf(previewForm("multiple_ssid") {
            put("multiple_ssid_set", "save"); put("access", "0"); put("multiple_sele", "1")
            put("wl_idx", requireNotNull(webGuestIndex(radio())).toString()); put("wlanMacAddr", text("wlanMacAddr", 17))
            put("ssid", b64("ssid", 31)); put("wlanEnabled", choice("wlanEnabled", "0", "1")); put("broadSSID", choice("broadSSID", "0", "1"))
            val code = choice("encrypt", "0", "2", "4", "6")
            put("encrypt", code)
            if (code != "0") { require(text("wpaPsk", 63).isValidPassphrase()); put("wpaPsk", secret("wpaPsk", 63)) }
        })
        WPS -> listOf(previewForm(null) {
            require(action == "pin" || action == "save")
            put("wps_set", if (action == "pin") "mkpin" else "ap")
            if (action == "save") put("wscEnabled", choice("wscEnabled", "0", "1"))
        })
        EXTENDER -> {
            val mode = mapOf("dhcpEnabled" to number("dhcpEnabled", 0..15).toString(), "wl2g_idx" to radio().toString())
            val input = ModeInput(Mode.EXTENDER, ssid = text("ssid", 32), password = text("wpaPsk", 63, true),
                encryption = choice("encrypt", "0", "2", "4", "6").toInt(), keyType = number("wpaPskType", 1..2))
            val plan = input.plan(NetworkSnapshot("", emptyMap(), null, mode))
            listOf(plan.fields + ("wpaPsk" to if (input.encryption == 0) "" else secret("wpaPsk", 63)))
        }
        ADVANCED -> listOf(previewForm("upnp") {
            put("upnp_set", "save"); put("upnpEnabled", flag("upnpEnabled"))
        }, previewForm("advance") {
            put("wl_advance_set", "save"); put("wl_idx", radio().toString())
            put("fragThreshold", number("fragThreshold", 256..2346).toString()); put("rtsThreshold", number("rtsThreshold", 256..2347).toString())
            put("regDomain", choice("regDomain", "13", "1", "3", "11", "12")); put("preambleType", flag("preambleType"))
            advancedFlags.forEach { put(it, flag(it)) }
        })
        // No documented wireless scheduler. Never repurpose the restart command.
        WIFI_SCHEDULE -> listOf(mapOf("day" to number("day", 1..127).toString(), "time" to span(), "wifi" to flag("wifi")))
        else -> error("Not wireless")
    }
}
