package com.qusay.netiscontroller.data.operations

import com.qusay.netiscontroller.data.router.Base64Codec
import com.qusay.netiscontroller.data.router.AuthState
import java.net.Inet6Address
import java.net.InetAddress

internal typealias Fields = Map<String, String>

internal data class NetworkSnapshot(
    val host: String, val config: Fields, val book: Reservations?, val mode: Fields,
    val session: AuthState.LoggedIn? = null,
) {
    val canShare get() = config["type"] in listOf("1", "2") && config["dhcp"] == "2"
    override fun toString() = "NetworkSnapshot(redacted)"
}

/** Never make the command a saved-state value, history record or log message. */
internal class NetworkPlan(fields: Fields, val matches: (NetworkSnapshot) -> Boolean) {
    val fields = fields.toMap()
    val reboot get() = fields["app"] == "reboot"
    override fun toString() = "NetworkPlan(redacted)"
}

private fun form(app: String, standard: Boolean = true) = linkedMapOf("app" to app, "wl_link" to "0").apply {
    if (standard) put("mode_name", "skk_set")
}

private fun String.number(range: IntRange): String {
    require(isNotEmpty() && all { it in '0'..'9' } && toIntOrNull()?.let { it in range } == true)
    return toInt().toString()
}

private fun Boolean.flag() = if (this) "1" else "0"
private fun Fields.withBit(bit: Int, on: Boolean): String {
    val bits = this["dhcpEnabled"].orEmpty().number(0..15).toInt()
    return (if (on) bits or bit else bits and bit.inv()).toString()
}

internal fun String.ip4(): Long {
    val octets = split('.')
    require(octets.size == 4)
    return octets.fold(0L) { n, octet ->
        require(octet.length in 1..3 && octet.number(0..255) == octet)
        n * 256 + octet.toInt()
    }
}

internal fun String.ip6(): String {
    // Accept literals only. No DNS lookup, scope identifiers or hostnames.
    require(length in 2..39 && ':' in this && all { it == ':' || it in "0123456789abcdefABCDEF" })
    require(runCatching { InetAddress.getByName(this) }.getOrNull() is Inet6Address)
    return this
}

internal fun normalizedMac(value: String): String {
    val mac = value.replace('-', ':').uppercase()
    require(Regex("[0-9A-F]{2}(:[0-9A-F]{2}){5}").matches(mac))
    require(mac != "00:00:00:00:00:00" && mac.take(2).toInt(16) % 2 == 0)
    return mac
}

private fun subnet(ip: String, mask: String): LongRange {
    val host = ip.ip4()
    val m = mask.ip4()
    val inverse = 0xffffffffL xor m
    require(m != 0L && inverse >= 3 && (inverse and (inverse + 1)) == 0L)
    val hosts = ((host and m) + 1) until (host or inverse)
    require(host in hosts)
    return hosts
}

private fun pool(ip: String, mask: String, start: String, end: String): LongRange {
    val hosts = subnet(ip, mask)
    val addresses = start.ip4()..end.ip4()
    require(!addresses.isEmpty() && addresses.first in hosts && addresses.last in hosts && ip.ip4() !in addresses)
    return addresses
}

private fun dns(first: String, second: String, required: Boolean = false) {
    if (required || first.isNotEmpty()) first.ip4()
    if (second.isNotEmpty()) second.ip4()
}

private fun credentials(user: String, password: String) {
    require(user.isNotBlank() && user.length <= 127 && password.length in 1..127)
}

private fun Fields.configPlan(): NetworkPlan {
    val expected = this - setOf("app", "mode_name", "wl_link", "wan", "lan_ip_set", "reboot_set", "lan6_set", "ipv6_set",
        "pppUsername", "pppPassword", "ipv6Username", "ipv6Password")
    return NetworkPlan(this) { after -> expected.all { (k, v) -> after.config[k] == v } }
}

internal enum class WanKind(val type: String, val mtuKey: String, val maxMtu: Int) {
    PPPOE("2", "pppMtu", 1492), DYNAMIC("1", "ipoeMtu", 1500), STATIC("1", "ipoeMtu", 1500),
    DUAL("2", "pppMtu", 1492), L2TP("3", "l2tpMtu", 1460), PPTP("4", "pptpMtu", 1400);

    val dual get() = this == DUAL || this == L2TP || this == PPTP
    companion object {
        fun from(f: Fields) = when (f["type"] to f["dhcp"]) {
            "2" to "2" -> PPPOE
            "1" to "0" -> DYNAMIC
            "1" to "1" -> STATIC
            "2" to "0", "2" to "1" -> DUAL
            "3" to "0", "3" to "1" -> L2TP
            "4" to "0", "4" to "1" -> PPTP
            else -> null
        }
    }
}

internal data class Wan4(
    val kind: WanKind, val mac: String, val mtu: String,
    val user: String = "", val password: String = "", val staticLink: Boolean = false,
    val ip: String = "", val mask: String = "", val gateway: String = "",
    val server: String = "", val ac: String = "", val mppe: Boolean = false,
    val dns1: String = "", val dns2: String = "",
) {
    override fun toString() = "Wan4(redacted)"
    val hasIp get() = kind == WanKind.STATIC || (kind.dual && staticLink)
    fun plan(): NetworkPlan {
        dns(dns1, dns2)
        val f = form("wan")
        f["wan"] = "mod"; f["id"] = "1"; f["ifIndex"] = "1"; f["type"] = kind.type
        f["dhcp"] = if (kind == WanKind.PPPOE) "2" else hasIp.flag()
        f["mac"] = normalizedMac(mac); f[kind.mtuKey] = mtu.number(576..kind.maxMtu)
        f["dnsMode"] = (dns1.isNotEmpty() || dns2.isNotEmpty()).flag()
        f["dns1"] = dns1; f["dns2"] = dns2
        if (hasIp) {
            val hosts = subnet(ip, mask)
            f["ipAddr"] = ip; f["subMask"] = mask
            if (kind != WanKind.DUAL) {
                require(gateway.ip4() in hosts && gateway != ip)
                f["defGw"] = gateway
            }
        }
        if (kind.type != "1") {
            credentials(user, password)
            f["connType"] = "0"; f["pppUsername"] = Base64Codec.encodeUtf8(user)
            f["pppPassword"] = Base64Codec.encodeUtf8(password)
            if (kind.type == "2") {
                require(server.length <= 31 && ac.length <= 31)
                f["servName"] = server; f["acName"] = ac
            } else {
                require(server.isNotBlank() && server.length <= 64 && server.none { it.isWhitespace() })
                f["servDomain"] = server
                if (kind == WanKind.PPTP) f["mppe"] = mppe.flag()
            }
        }
        return f.configPlan()
    }
}

internal data class Lan4(
    val ip: String, val mask: String, val enabled: Boolean, val start: String, val end: String, val lease: String,
    val manualDns: Boolean = false, val dns1: String = "", val dns2: String = "",
) {
    fun plan(before: NetworkSnapshot): NetworkPlan {
        val original = requireNotNull(before.config["lanIpAddr"]); original.ip4()
        pool(ip, mask, start, end); dns(dns1, dns2, manualDns)
        val f = form(if (original == ip) "lan" else "reboot")
        if (original != ip) f["reboot_set"] = "1"
        f["lan_ip_set"] = "save"; f["lanIpAddr"] = ip; f["lanSubMask"] = mask
        f["dhcpEnabled"] = before.config.withBit(2, enabled)
        f["dhcpClientStart"] = start; f["dhcpClientEnd"] = end; f["dhcpLeaseTime"] = lease.number(60..2592000)
        f["lanAutoDns"] = manualDns.flag(); f["lanDns1"] = dns1; f["lanDns2"] = dns2
        return f.configPlan()
    }
}

internal data class Lan6(val method: Int, val min: String = "", val max: String = "") {
    fun plan(): NetworkPlan {
        require(method in 0..2)
        val f = form("ipv6_lan")
        f["lan6_set"] = "save"; f["ipv6LanDhcp"] = method.toString()
        if (method == 2) {
            require(listOf(min, max).all { it.matches(Regex("[0-9a-fA-F]{1,4}")) })
            require(min.toInt(16) <= max.toInt(16))
            f["ipv6LanDhcpMin"] = min.toInt(16).toString(); f["ipv6LanDhcpMax"] = max.toInt(16).toString()
        }
        return f.configPlan()
    }
}

internal data class Wan6(
    val enabled: Boolean, val kind: Int, val ip: String = "", val prefix: String = "64", val gateway: String = "",
    val manualPrefix: Boolean = false, val lan: String = "", val lanPrefix: String = "64",
    val manualDns: Boolean = false, val dns1: String = "", val dns2: String = "",
    val share: Boolean = false, val user: String = "", val password: String = "", val server: String = "",
    val ac: String = "", val mtu: String = "1492", val connection: Int = 0, val idle: String = "5",
) {
    override fun toString() = "Wan6(redacted)"
    fun plan(before: NetworkSnapshot): NetworkPlan {
        val f = form("ipv6_configure", false)
        f["wan"] = "mod"; f["ipv6_set"] = "save"; f["id"] = "1"; f["ifIndex"] = "1"
        f["ver"] = if (enabled) "3" else "1"
        if (!enabled) return f.configPlan()
        require(kind in 0..2)
        f["ipv6Type"] = if (kind == 2) "2" else "1"; f["ipv6Dhcp"] = (kind == 1).flag()
        if (kind == 1) {
            f["ipv6WanIpAddr"] = "${ip.ip6()}/${prefix.number(1..128)}"; f["ipv6WanDefGw"] = "${gateway.ip6()}/0"
        } else f["ipv6DnsAuto"] = manualDns.flag()
        if (kind == 2) {
            require(connection in 0..2 && (!share || before.canShare))
            f["ipv6ConnType"] = connection.toString()
            if (before.canShare) f["ipv6PppSession"] = share.flag()
            if (!share) {
                credentials(user, password); require(server.length <= 31 && ac.length <= 31)
                f["ipv6Username"] = Base64Codec.encodeUtf8(user); f["ipv6Password"] = Base64Codec.encodeUtf8(password)
                f["ipv6ServName"] = server; f["ipv6AcName"] = ac; f["ipv6MtuSize"] = mtu.number(1280..1492)
            }
            if (connection == 1) f["ipv6IdleTime"] = idle.number(1..30)
        }
        f["ipv6PdEnable"] = (manualPrefix || kind == 1).flag()
        if (manualPrefix || kind == 1) f["ipv6LanIpAddr"] = "${lan.ip6()}/${lanPrefix.number(1..64)}"
        if (manualDns || kind == 1) {
            f["ipv6Dns1"] = "${dns1.ip6()}/0"; f["ipv6Dns2"] = if (dns2.isEmpty()) "::/0" else "${dns2.ip6()}/0"
        }
        return f.configPlan()
    }
}

internal enum class Mode { ROUTER, AP, WISP, EXTENDER }

internal data class ModeInput(
    val mode: Mode, val dhcp: Boolean = true, val ip: String = "", val mask: String = "", val gateway: String = "",
    val dns1: String = "", val dns2: String = "", val ssid: String = "", val password: String = "",
    val encryption: Int = 4, val keyType: Int = 2,
) {
    override fun toString() = "ModeInput(redacted)"
    fun plan(before: NetworkSnapshot): NetworkPlan {
        val f = linkedMapOf("opmode_set" to "save", "dnsMode" to "0")
        f["opMode"] = when (mode) { Mode.ROUTER -> "0"; Mode.WISP -> "2"; else -> "1" }
        f["dhcpEnabled"] = before.mode.withBit(4, mode == Mode.EXTENDER || (mode == Mode.AP && dhcp))
        if (mode == Mode.AP && !dhcp) {
            require(gateway.ip4() in subnet(ip, mask) && ip != gateway); dns(dns1, dns2, true)
            f["lanIpAddr"] = ip; f["lanSubMask"] = mask; f["lanDefGw"] = gateway
            f["dnsMode"] = "1"; f["dns1"] = dns1; f["dns2"] = dns2
        }
        if (mode == Mode.WISP || mode == Mode.EXTENDER) {
            require(ssid.isNotBlank() && ssid.toByteArray().size <= 32 && encryption in listOf(0, 2, 4, 6))
            if (encryption != 0) require(password.length in 8..63)
            val radio = requireNotNull(before.mode["wl2g_idx"]?.toIntOrNull()); require(radio in 0..1)
            f["wl_link"] = "0"; f["wl_idx"] = (radio + 5).toString(); f["wlanEnabled"] = "1"
            f["ssid"] = Base64Codec.encodeUtf8(ssid); f["encrypt"] = if (encryption == 6) "4" else encryption.toString()
            f["wpaPsk"] = Base64Codec.encodeUtf8(if (encryption == 0) "" else password)
            if (mode == Mode.WISP) f["wispWanId"] = "0" else f["wlanAlias"] = "0"
            if (mode == Mode.EXTENDER || encryption != 0) {
                if (mode == Mode.EXTENDER) require(keyType in 1..2)
                f["wpaPskType"] = if (mode == Mode.WISP) "2" else keyType.toString(); f["wpaPskFormat"] = "0"
            }
        }
        // Slot selection and branch markers are not root response settings.
        val expected = f - setOf("opmode_set", "wl_link", "wpaPsk", "wispWanId", "wlanAlias", "dnsMode")
        return NetworkPlan(f) { after -> expected.all { (k, v) -> after.mode[k] == v } }
    }
}

internal data class Binding(val id: Int?, val name: String, val ip: String, val mac: String)
internal enum class BindingAction(val code: String) { ADD("add"), EDIT("mod"), DELETE("del"), CLEAR("del_all") }

internal data class Reservations(
    val router: String, val mask: String, val start: String, val end: String,
    val enabled: Boolean?, val count: Int?, val rows: List<Binding>,
) {
    fun plan(action: BindingAction, row: Binding? = null, confirmed: Boolean = false): NetworkPlan {
        require(count == rows.size)
        val f = form("address_reservation", false)
        f["dhcpRsvdIpList"] = action.code
        if (action == BindingAction.CLEAR) {
            require(confirmed && rows.isNotEmpty() && row == null)
            f["dhcpRsvdIpList_set"] = "del_all"
            return NetworkPlan(f) { it.book?.let { b -> b.count == 0 && b.rows.isEmpty() } == true }
        }
        requireNotNull(row)
        val mac = normalizedMac(row.mac)
        val others = if (action == BindingAction.ADD) {
            require(row.id == null); rows
        } else {
            val id = requireNotNull(row.id); require(id >= 0)
            val original = requireNotNull(rows.singleOrNull { it.id == id })
            if (action == BindingAction.DELETE) require(original == row)
            f["id"] = id.toString()
            rows - original
        }
        if (action != BindingAction.DELETE) {
            require(row.name.length <= 31 && row.ip.ip4() in pool(router, mask, start, end))
            require(others.none { it.ip == row.ip || normalizedMac(it.mac) == mac })
        }
        f["comment"] = Base64Codec.encodeUtf8(row.name); f["ipAddr"] = row.ip; f["macAddr"] = mac
        val expected = if (action == BindingAction.DELETE) others else others + row.copy(mac = mac)
        fun List<Binding>.values() = map { it.copy(id = null, mac = it.mac.uppercase().replace('-', ':')) }.sortedBy { it.mac }
        return NetworkPlan(f) { after -> after.book?.let { it.count == expected.size && it.rows.values() == expected.values() } == true }
    }
}
