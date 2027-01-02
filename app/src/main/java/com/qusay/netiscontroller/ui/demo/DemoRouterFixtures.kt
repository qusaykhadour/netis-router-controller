package com.qusay.netiscontroller.ui.demo

import com.qusay.netiscontroller.data.local.UsageBucketEntity
import com.qusay.netiscontroller.data.router.FilterData
import com.qusay.netiscontroller.data.router.MacFilterEntry
import com.qusay.netiscontroller.data.router.QosData
import com.qusay.netiscontroller.data.router.QosRule
import com.qusay.netiscontroller.data.router.RouterIdentity
import com.qusay.netiscontroller.data.router.RouterInfo
import com.qusay.netiscontroller.data.router.TimeData
import com.qusay.netiscontroller.data.router.WanConnectionType
import com.qusay.netiscontroller.data.router.WanLanData
import com.qusay.netiscontroller.data.router.WlanData
import com.qusay.netiscontroller.data.router.WlanRadioInfo
import com.qusay.netiscontroller.data.router.WlanSlot
import com.qusay.netiscontroller.domain.devices.DeviceCategory
import com.qusay.netiscontroller.domain.devices.DeviceConnection
import com.qusay.netiscontroller.domain.devices.DeviceIcon
import com.qusay.netiscontroller.domain.devices.DeviceMerger
import com.qusay.netiscontroller.domain.devices.DeviceStatus
import com.qusay.netiscontroller.domain.devices.DeviceStatusCalculator
import com.qusay.netiscontroller.domain.devices.KnownDeviceView
import com.qusay.netiscontroller.domain.devices.WifiClient
import com.qusay.netiscontroller.domain.model.ConnectionStatus
import com.qusay.netiscontroller.domain.model.DashboardSnapshot
import com.qusay.netiscontroller.domain.model.RouterRepositoryState
import com.qusay.netiscontroller.domain.usage.UsageSummary
import java.time.LocalDate

/** One synthetic snapshot. The sample day and all of its buckets use UTC, regardless of device zone. */
object DemoRouterFixtures {
    const val HOST = "192.168.1.1"
    private const val SSID = "Cedar-Home"
    private const val DAY_MS = 86_400_000L
    private val dayStart = LocalDate.of(2026, 12, 31).toEpochDay() * DAY_MS
    val sampleTime: Long = dayStart + 18 * 3_600_000L

    val identity = RouterIdentity(
        vender = "NETIS", model = "WF2409E", version = "WF2409E-V4.0.1.4296",
        deviceName = "Cedar-Router", axSupport = 0, wl2gIdx = 0, passwdRaw = null,
    )

    // Documentation addresses for fixed interfaces; locally administered addresses for private Wi-Fi.
    private val desktop = device("00:00:5e:00:53:12", 112, "Studio-PC", DeviceCategory.COMPUTER, DeviceIcon.LAPTOP)
    private val blocked = device(
        "02:00:5e:00:53:14", 114, "Guest-Tablet", DeviceCategory.PHONE, DeviceIcon.PHONE,
        ageMs = 2 * 3_600_000L, wireless = true,
    )
    val devices: List<KnownDeviceView> = listOf(
        device("02:00:5e:00:53:11", 111, "Pixel-8", DeviceCategory.PHONE, DeviceIcon.PHONE,
            rssi = -43, tx = 94_205, rx = 38_174),
        desktop,
        device("00:00:5e:00:53:13", 113, "Living-Room-TV", DeviceCategory.TV, DeviceIcon.TV,
            rssi = -58, tx = 483_607, rx = 62_990),
        blocked,
        device("00:00:5e:00:53:15", 115, "Game-Console", DeviceCategory.CONSOLE, DeviceIcon.GAME,
            ageMs = 3 * DAY_MS),
    )

    private fun device(
        mac: String,
        address: Int,
        name: String,
        category: DeviceCategory,
        icon: DeviceIcon,
        ageMs: Long = 0,
        rssi: Int? = null,
        tx: Long? = null,
        rx: Long? = null,
        wireless: Boolean = rssi != null,
    ): KnownDeviceView {
        val lastSeen = sampleTime - ageMs
        return KnownDeviceView(
            mac = mac, displayName = name, routerHostname = name, customName = null,
            category = category.name, icon = icon.name, ip = "192.168.1.$address",
            connection = if (wireless) DeviceConnection.WIFI else DeviceConnection.ETHERNET_OR_OTHER,
            ssid = SSID.takeIf { wireless }, rssi = rssi, txPackets = tx, rxPackets = rx,
            isRandomMac = DeviceMerger.isRandomizedMac(mac),
            status = DeviceStatusCalculator.status(lastSeen, sampleTime, sampleTime),
            firstSeen = dayStart - 14 * DAY_MS, lastSeen = lastSeen, lastSeenOnline = lastSeen,
        )
    }

    private val mainSlot = WlanSlot(
        index = 0, id = 0, ssid = SSID, enabled = true, hidden = false,
        enabledState = true, hiddenState = false, encrypt = 4, wlanBand = 11,
        channel = 6, channelWidth = 0, wlanMacAddr = "00:00:5e:00:53:03",
        wscEnabled = false, wscConfigured = 1, wlanMode = 0, access = 1, rfPower = 100,
    )
    private val wlan = WlanData(
        identity = identity, wlanNum = 1, wl2gIdx = identity.wl2gIdx, upnpEnabled = false,
        slots = listOf(mainSlot, mainSlot.copy(
            index = 2, id = 2, ssid = "Cedar-Guest", wlanMacAddr = "00:00:5e:00:53:04", access = 0,
        )),
        radio = WlanRadioInfo(
            actualChannel = mainSlot.channel,
            clients = devices.filter { it.status == DeviceStatus.ONLINE && it.connection == DeviceConnection.WIFI }
                .map { WifiClient(it.mac, it.routerHostname, it.ssid, it.rssi, it.txPackets, it.rxPackets) },
        ),
    )
    private val network = WanLanData(
        identity = identity, connected = true, connectionType = WanConnectionType.DHCP,
        wanIp = "203.0.113.42", wanSubnetMask = "255.255.255.0", wanDefGw = "203.0.113.1",
        wanMac = "00:00:5e:00:53:02", dns1 = "192.0.2.53", dns2 = "198.51.100.53",
        lanIpAddr = HOST, lanSubMask = "255.255.255.0", dhcpEnabledRaw = 1,
        dhcpClientStart = "192.168.1.100", dhcpClientEnd = "192.168.1.199", dhcpLeaseTime = 86_400,
        stpEnabled = false, deviceName = identity.deviceName, domainName = "home.example",
        nic0Addr = "00:00:5e:00:53:01", nic1Addr = "00:00:5e:00:53:02", lanAutoDns = 1,
    )
    private val info = RouterInfo(
        identity = identity, uptimeSeconds = 384_720, cpuPercent = 23, memPercent = 54,
        connSpeedBytesPerSec = 3_670_016, connected = network.connected,
        wanIp = network.wanIp, wanGateway = network.wanDefGw, dns1 = network.dns1, dns2 = network.dns2,
        lanIp = network.lanIpAddr, lanSubnetMask = network.lanSubMask, dhcpEnabledRaw = network.dhcpEnabledRaw,
        dhcpClientStart = network.dhcpClientStart, dhcpClientEnd = network.dhcpClientEnd,
        deviceName = identity.deviceName, wirelessRate = "300 Mbps", flash = "8 MB",
    )
    val repository = RouterRepositoryState(
        connection = ConnectionStatus.CONNECTED,
        dashboard = DashboardSnapshot(
            model = identity.model, version = identity.version, vendor = identity.vender,
            deviceName = info.deviceName, uptimeSeconds = info.uptimeSeconds, connected = info.connected,
            wanIp = info.wanIp, wanGateway = info.wanGateway, wanMac = network.wanMac,
            dns1 = info.dns1, dns2 = info.dns2, connSpeedBytesPerSec = info.connSpeedBytesPerSec,
            cpuPercent = info.cpuPercent, memPercent = info.memPercent,
            lanIp = info.lanIp, lanSubnetMask = info.lanSubnetMask,
        ),
        dashboardUpdatedAt = sampleTime,
        info = info, infoUpdatedAt = sampleTime,
        wanLan = network, wanLanUpdatedAt = sampleTime,
        wlan = wlan, wlanUpdatedAt = sampleTime,
        filter = FilterData(
            enabled = true, mode = 1, macFilterNum = 1, ipFilterEnabled = false, urlFilterEnabled = false,
            list = listOf(MacFilterEntry(
                id = 0, mac = blocked.mac, rule = 0, commentRawB64 = null,
                comment = blocked.displayName, day = 127, time = "all",
            )),
        ),
        filterUpdatedAt = sampleTime,
        time = TimeData("18:00:00", "2026-12-31", true, "UTC", "time.example"), timeUpdatedAt = sampleTime,
        qos = QosData(
            enabled = true, speedUp = 20, speedDown = 80, wireRateMbps = 100, ruleCount = 1,
            rules = listOf(QosRule(
                id = 0, comment = desktop.displayName, macAddr = desktop.mac,
                rateUp = 0, rateDown = 0, ceilUp = 1_024, ceilDown = 4_096,
            )),
        ),
        qosUpdatedAt = sampleTime,
    )

    // UsageSummary uses this value type for its buckets. No DAO or database is involved.
    private val days = listOf(3_150, 6_480, 4_020, 2_370, 7_250, 5_120, 3_840).mapIndexed { index, mib ->
        val start = dayStart - (6 - index) * DAY_MS
        val seconds = minOf(DAY_MS, sampleTime - start) / 1_000L
        UsageBucketEntity(
            bucketStart = start, secondsSampled = seconds,
            estimatedBytes = mib * 1_048_576L, sampleCount = (seconds / 30).toInt(),
        )
    }
    val todayUsage: UsageSummary = summary(days.takeLast(1))
    val weekUsage: UsageSummary = summary(days)

    private fun summary(buckets: List<UsageBucketEntity>): UsageSummary {
        val seconds = buckets.sumOf { it.secondsSampled }
        return UsageSummary(
            startInclusive = buckets.first().bucketStart,
            endExclusive = buckets.last().bucketStart + DAY_MS,
            estimatedBytes = buckets.sumOf { it.estimatedBytes },
            secondsCovered = seconds,
            coverageRatio = seconds / (buckets.size * 86_400.0),
            buckets = buckets,
        )
    }
}
