package com.qusay.netiscontroller.domain.devices

import com.qusay.netiscontroller.data.router.ArpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceMergerTest {

    private fun arp(
        id: Int,
        ip: String,
        mac: String,
        hostRawB64: String? = null,
        host: String? = null,
        isQos: Boolean = false,
        qosIndex: Int? = null,
    ) = ArpClient(
        id = id,
        ip = ip,
        mac = mac,
        hostNameRawB64 = hostRawB64,
        hostName = host,
        isQos = isQos,
        qosIndex = qosIndex,
        qosUpLimit = null,
        qosDownLimit = null,
    )

    private fun wifi(
        mac: String,
        host: String? = null,
        ssid: String? = "Elia110",
        rssi: Int? = null,
        tx: Long? = null,
        rx: Long? = null,
    ) = WifiClient(mac = mac, host = host, ssid = ssid, rssi = rssi, txPackets = tx, rxPackets = rx)

    @Test
    fun `normalizeMac accepts common formats and lowercases`() {
        assertEquals("aa:bb:cc:dd:ee:ff", DeviceMerger.normalizeMac("AA-BB-CC-DD-EE-FF"))
        assertEquals("aa:bb:cc:dd:ee:ff", DeviceMerger.normalizeMac("AA:BB:CC:DD:EE:FF"))
        assertEquals("aa:bb:cc:dd:ee:ff", DeviceMerger.normalizeMac("aabbccddeeff"))
        assertEquals("de:ad:be:ef:00:01", DeviceMerger.normalizeMac(" de:ad:be:ef:00:01 "))
    }

    @Test
    fun `normalizeMac rejects broadcast multicast and invalid input`() {
        assertNull(DeviceMerger.normalizeMac("ff:ff:ff:ff:ff:ff"))
        assertNull(DeviceMerger.normalizeMac("01:00:5e:00:00:01"))
        assertNull(DeviceMerger.normalizeMac("ff-ff-ff-ff-ff-ff"))
        assertNull(DeviceMerger.normalizeMac("gg:bb:cc:dd:ee:ff"))
        assertNull(DeviceMerger.normalizeMac(""))
        assertNull(DeviceMerger.normalizeMac("aa:bb:cc"))
        assertNull(DeviceMerger.normalizeMac("aa:bb:cc:dd:ee:ff:00"))
        assertNull(DeviceMerger.normalizeMac("00:00:00:00:00:00"))
    }

    @Test
    fun `isRandomizedMac checks the locally administered bit`() {
        assertTrue(DeviceMerger.isRandomizedMac("0a:51:e4:11:22:33"))
        assertTrue(DeviceMerger.isRandomizedMac("de:ad:be:ef:00:01"))
        assertFalse(DeviceMerger.isRandomizedMac("30:07:5c:49:1b:c8"))
        assertFalse(DeviceMerger.isRandomizedMac("aa:bb:cc:dd:ee:ff".replace("aa", "a8")))
        assertFalse(DeviceMerger.isRandomizedMac("not-a-mac"))
    }

    @Test
    fun `merge combines arp and wifi clients without duplicates and excludes router owned`() {
        val arp = listOf(
            // kept ARP clients (6)
            arp(1, "192.168.1.105", "00:11:22:33:44:55", "UEMtUXVzYXk=", "PC-Qusay"),
            arp(2, "192.168.1.102", "A4:BB:CC:DD:EE:FF", "Kg==", "*"),
            arp(3, "192.168.1.103", "0a:51:e4:11:22:33", "UmVkbWktTm90ZS0xMFM=", "Redmi-Note-10S", isQos = true, qosIndex = 2),
            arp(4, "192.168.1.106", "12:34:56:78:9a:bc", "R2FsYXh5LUExMA==", "Galaxy-A10"),
            arp(5, "192.168.1.107", "de:ad:be:ef:00:01", "", null),
            arp(6, "192.168.1.108", "24:0a:64:00:00:06", "Um91dGVyLUNsaWVudA==", "Wired-PC"),
            // excluded: router LAN IP and WAN MAC
            arp(7, "192.168.1.1", "30:07:5c:49:1b:c8", "Kg==", "*"),
            arp(8, "172.20.0.194", "30:07:5c:49:1b:c8", "Kg==", "*"),
        )
        val wifi = listOf(
            wifi("00:11:22:33:44:55", "PC-Qusay-Wifi", "Elia110", 60, 1000, 2000),
            wifi("a4-bb-cc-dd-ee-ff", null, "Elia110", 45, 10, 20),
            wifi("0A:51:E4:11:22:33", "Redmi-Wifi", "Elia110", 70, 500, 600),
            wifi("12:34:56:78:9a:bc", "Galaxy-Wifi", "Elia110", 55, 30, 40),
            wifi("24:0a:64:00:00:99", "Wifi-Only", "Elia110", 80, 7, 8),
            // excluded: router radio MAC
            wifi("30:07:5c:49:1b:c8", "Router", "Elia110", 50, 1, 1),
        )
        val owned = RouterOwned(
            macs = setOf("30:07:5c:49:1b:c8"),
            ips = setOf("192.168.1.1", "172.20.0.194", "172.20.0.1"),
        )

        val merged = DeviceMerger.merge(arp, wifi, owned)

        assertEquals(7, merged.size)
        assertEquals(7, merged.map { it.mac }.toSet().size)

        // ARP + Wi-Fi client wins ARP hostname and keeps Wi-Fi fields
        val pc = merged.first { it.mac == "00:11:22:33:44:55" }
        assertEquals("192.168.1.105", pc.ip)
        assertEquals("PC-Qusay", pc.hostname)
        assertEquals("UEMtUXVzYXk=", pc.commentRawB64)
        assertEquals(DeviceConnection.WIFI, pc.connection)
        assertEquals("Elia110", pc.ssid)
        assertEquals(60, pc.rssi)
        assertEquals(1000L, pc.txPackets)
        assertEquals(2000L, pc.rxPackets)
        assertFalse(pc.isRandomMac)

        // "*" hostname becomes null; uppercase Wi-Fi MAC merges with ARP MAC
        val unnamed = merged.first { it.mac == "a4:bb:cc:dd:ee:ff" }
        assertNull(unnamed.hostname)
        assertEquals("Kg==", unnamed.commentRawB64)
        assertEquals(DeviceConnection.WIFI, unnamed.connection)
        assertEquals("192.168.1.102", unnamed.ip)
        assertEquals(45, unnamed.rssi)
        assertFalse(unnamed.isRandomMac)

        // Random MAC flag + QoS carry over from ARP
        val redmi = merged.first { it.mac == "0a:51:e4:11:22:33" }
        assertTrue(redmi.isRandomMac)
        assertTrue(redmi.isQos)
        assertEquals(2, redmi.qosIndex)
        assertEquals("Redmi-Note-10S", redmi.hostname)

        // ARP-only client: no invented Wi-Fi fields
        val wired = merged.first { it.mac == "24:0a:64:00:00:06" }
        assertEquals(DeviceConnection.ETHERNET_OR_OTHER, wired.connection)
        assertNull(wired.ssid)
        assertNull(wired.rssi)
        assertNull(wired.txPackets)
        assertNull(wired.rxPackets)
        assertEquals("192.168.1.108", wired.ip)

        // Wi-Fi-only client: no invented IP or comment
        val wifiOnly = merged.first { it.mac == "24:0a:64:00:00:99" }
        assertNull(wifiOnly.ip)
        assertNull(wifiOnly.commentRawB64)
        assertEquals("Wifi-Only", wifiOnly.hostname)
        assertEquals(DeviceConnection.WIFI, wifiOnly.connection)
        assertEquals(80, wifiOnly.rssi)

        // Excluded router entries
        assertFalse(merged.any { it.mac == "30:07:5c:49:1b:c8" })
        assertFalse(merged.any { it.ip == "192.168.1.1" || it.ip == "172.20.0.194" || it.ip == "172.20.0.1" })
    }

    @Test
    fun `merge output order is deterministic by hostname then ip then mac`() {
        val arp = listOf(
            arp(1, "192.168.1.20", "00:11:22:33:44:10", null, "beta"),
            arp(2, "192.168.1.10", "00:11:22:33:44:11", null, "alpha"),
            arp(3, "192.168.1.10", "00:11:22:33:44:12", null, "alpha"),
            arp(4, "192.168.1.30", "00:11:22:33:44:13", null, null),
            arp(5, "192.168.1.15", "00:11:22:33:44:14", "Kg==", "*"),
        )
        val wifi = listOf(wifi("00:11:22:33:44:13", null, "Elia110", 10, 1, 2))

        val merged = DeviceMerger.merge(arp, wifi, RouterOwned(emptySet(), emptySet()))

        assertEquals(
            listOf(
                "00:11:22:33:44:11", // alpha + ip .10
                "00:11:22:33:44:12", // alpha + ip .10 + mac
                "00:11:22:33:44:10", // beta
                "00:11:22:33:44:14", // unnamed ip .15
                "00:11:22:33:44:13", // unnamed ip .30
            ),
            merged.map { it.mac },
        )

        // Same input in different order gives the same output order.
        val reversed = DeviceMerger.merge(arp.reversed(), wifi.reversed(), RouterOwned(emptySet(), emptySet()))
        assertEquals(merged.map { it.mac }, reversed.map { it.mac })
    }

    @Test
    fun `merge skips invalid mac entries and normalizes wifi hostnames`() {
        val arp = listOf(
            arp(1, "192.168.1.50", "01:00:5e:00:00:01", null, "multicast"),
            arp(2, "192.168.1.51", "00:11:22:33:44:55", null, "*"),
        )
        val wifi = listOf(
            wifi("00:11:22:33:44:55", "   ", "Elia110", 10, 1, 2),
            wifi("ff:ff:ff:ff:ff:ff", "Broadcast", "Elia110", 10, 1, 2),
        )

        val merged = DeviceMerger.merge(arp, wifi, RouterOwned(emptySet(), emptySet()))

        assertEquals(1, merged.size)
        val client = merged.single()
        assertEquals("00:11:22:33:44:55", client.mac)
        assertNull(client.hostname)
        assertEquals(DeviceConnection.WIFI, client.connection)
    }
}
