package com.qusay.netiscontroller.domain.devices

import com.qusay.netiscontroller.data.router.ArpClient

/**
 * Pure device merge logic: normalizes MAC addresses, removes router-owned entries,
 * combines ARP and Wi-Fi client lists by MAC, and never invents missing values.
 */
object DeviceMerger {

    private val plainHex = Regex("^[0-9a-fA-F]{12}$")
    private val separatedHex = Regex("^([0-9a-fA-F]{2})([:-])([0-9a-fA-F]{2})\\2([0-9a-fA-F]{2})\\2([0-9a-fA-F]{2})\\2([0-9a-fA-F]{2})\\2([0-9a-fA-F]{2})$")

    /** Returns "aa:bb:cc:dd:ee:ff" (lowercase) or null for invalid, multicast, broadcast or all-zero input. */
    fun normalizeMac(raw: String): String? {
        val trimmed = raw.trim()
        val hex = when {
            plainHex.matches(trimmed) -> trimmed.lowercase()
            separatedHex.matches(trimmed) -> trimmed.replace(":", "").replace("-", "").lowercase()
            else -> return null
        }
        val firstOctet = hex.substring(0, 2).toInt(16)
        // I/G bit set => multicast or broadcast.
        if (firstOctet and 0x01 != 0) return null
        if (hex == "000000000000") return null
        return hex.chunked(2).joinToString(":")
    }

    /** Locally administered bit (0x02 of the first octet). */
    fun isRandomizedMac(mac: String): Boolean {
        val normalized = normalizeMac(mac) ?: return false
        val firstOctet = normalized.substring(0, 2).toInt(16)
        return firstOctet and 0x02 != 0
    }

    fun merge(arp: List<ArpClient>, wifi: List<WifiClient>, owned: RouterOwned): List<MergedClient> {
        val ownedMacs = owned.macs.mapNotNull { normalizeMac(it) }.toSet()
        val ownedIps = owned.ips.map { it.trim() }.filter { it.isNotEmpty() }.toSet()

        val entries = LinkedHashMap<String, Entry>()

        for (client in arp) {
            val mac = normalizeMac(client.mac) ?: continue
            if (mac in ownedMacs) continue
            val ip = client.ip.trim().takeIf { it.isNotEmpty() } ?: continue
            if (ip in ownedIps) continue
            val entry = entries.getOrPut(mac) { Entry(mac) }
            entry.ip = ip
            entry.commentRawB64 = client.hostNameRawB64?.takeIf { it.isNotBlank() }
            entry.arpHostname = cleanHostname(client.hostName)
            entry.isQos = client.isQos
            entry.qosIndex = client.qosIndex
        }

        for (client in wifi) {
            val mac = normalizeMac(client.mac) ?: continue
            if (mac in ownedMacs) continue
            val entry = entries.getOrPut(mac) { Entry(mac) }
            entry.hasWifi = true
            entry.wifiHostname = cleanHostname(client.host)
            entry.ssid = client.ssid?.takeIf { it.isNotBlank() }
            entry.rssi = client.rssi
            entry.txPackets = client.txPackets
            entry.rxPackets = client.rxPackets
        }

        return entries.values
            .map { it.toMergedClient() }
            .sortedWith(
                compareBy<MergedClient>(
                    { it.hostname?.lowercase() ?: SORT_LAST },
                    { it.ip ?: SORT_LAST },
                    { it.mac },
                ),
            )
    }

    private fun cleanHostname(raw: String?): String? =
        raw?.trim()?.takeIf { it.isNotEmpty() && it != "*" }

    private class Entry(val mac: String) {
        var ip: String? = null
        var commentRawB64: String? = null
        var arpHostname: String? = null
        var wifiHostname: String? = null
        var hasWifi: Boolean = false
        var ssid: String? = null
        var rssi: Int? = null
        var txPackets: Long? = null
        var rxPackets: Long? = null
        var isQos: Boolean = false
        var qosIndex: Int? = null

        fun toMergedClient(): MergedClient = MergedClient(
            mac = mac,
            ip = ip,
            hostname = arpHostname ?: wifiHostname,
            commentRawB64 = commentRawB64,
            connection = if (hasWifi) DeviceConnection.WIFI else DeviceConnection.ETHERNET_OR_OTHER,
            ssid = if (hasWifi) ssid else null,
            rssi = if (hasWifi) rssi else null,
            txPackets = if (hasWifi) txPackets else null,
            rxPackets = if (hasWifi) rxPackets else null,
            isQos = isQos,
            qosIndex = qosIndex,
            isRandomMac = isRandomizedMac(mac),
        )
    }

    private const val SORT_LAST = "\uFFFF"
}
