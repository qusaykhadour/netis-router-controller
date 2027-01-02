package com.qusay.netiscontroller.data.repository

import com.qusay.netiscontroller.data.local.RouterSnapshotEntity
import com.qusay.netiscontroller.data.router.DefaultRouterCapabilityRegistry
import com.qusay.netiscontroller.data.router.FilterData
import com.qusay.netiscontroller.data.router.MacFilterEntry
import com.qusay.netiscontroller.data.router.QosData
import com.qusay.netiscontroller.data.router.QosRule
import com.qusay.netiscontroller.data.router.RouterCapabilityProfile
import com.qusay.netiscontroller.data.router.RouterCapabilityRegistry
import com.qusay.netiscontroller.data.router.RouterIdentity
import com.qusay.netiscontroller.data.router.RouterInfo
import com.qusay.netiscontroller.data.router.TimeData
import com.qusay.netiscontroller.data.router.WanConnectionType
import com.qusay.netiscontroller.data.router.WanLanData
import com.qusay.netiscontroller.data.router.WlanData
import com.qusay.netiscontroller.data.router.WlanRadioInfo
import com.qusay.netiscontroller.data.router.WlanSlot
import com.qusay.netiscontroller.domain.devices.DevicesSyncSnapshot
import com.qusay.netiscontroller.domain.devices.WifiClient
import com.qusay.netiscontroller.domain.model.DashboardSnapshot
import com.qusay.netiscontroller.domain.model.SnapshotKey
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class RouterSnapshotStoreSerializationTest {

    private val identity = RouterIdentity(
        vender = "NETIS",
        model = "WF2409E",
        version = "WF2409E-V4.0.1.4296",
        deviceName = "Netis-WF2409E",
        axSupport = 0,
        wl2gIdx = 0,
        passwdRaw = "1",
    )

    @Test
    fun `round trips every persisted snapshot model without reflection`() = runBlocking {
        val dao = FakeRouterSnapshotDao()
        val store = RouterSnapshotStore(dao)

        val dashboard = DashboardSnapshot(
            model = "WF2409E",
            version = "WF2409E-V4.0.1.4296",
            vendor = "NETIS",
            deviceName = "Netis-WF2409E",
            uptimeSeconds = 392_114L,
            connected = true,
            wanIp = "172.20.0.194",
            wanGateway = "172.20.0.1",
            wanMac = "30:07:5c:49:1b:c8",
            dns1 = "8.8.8.8",
            dns2 = "8.8.4.4",
            connSpeedBytesPerSec = 310_000L,
            cpuPercent = 14,
            memPercent = 56,
            lanIp = "192.168.1.1",
            lanSubnetMask = "255.255.255.0",
        )
        val info = RouterInfo(
            identity = identity,
            uptimeSeconds = null,
            cpuPercent = 14,
            memPercent = 56,
            connSpeedBytesPerSec = 3496L,
            connected = true,
            wanIp = "172.20.0.194",
            wanGateway = "172.20.0.1",
            dns1 = "8.8.8.8",
            dns2 = "8.8.4.4",
            lanIp = "192.168.1.1",
            lanSubnetMask = "255.255.255.0",
            dhcpEnabledRaw = 2,
            dhcpClientStart = "192.168.1.100",
            dhcpClientEnd = "192.168.1.200",
            deviceName = "Netis-WF2409E",
            wirelessRate = "300Mbps",
            flash = "64MB",
        )
        val wlan = WlanData(
            identity = identity,
            wlanNum = 1,
            wl2gIdx = 0,
            slots = listOf(
                WlanSlot(
                    index = 0,
                    id = 1,
                    ssid = "Elia110",
                    enabled = true,
                    hidden = false,
                    encrypt = 4,
                    wlanBand = 11,
                    channel = 0,
                    channelWidth = 1,
                    wlanMacAddr = "30:07:5c:49:1b:c8",
                    wscEnabled = true,
                    wscConfigured = 1,
                    wlanMode = 0,
                    access = 0,
                    rfPower = 100,
                    writeFlagsKnown = true,
                    regDomain = 3,
                    advanced = mapOf("fragThreshold" to "2346", "wmm" to "1"),
                ),
            ),
            radio = WlanRadioInfo(
                actualChannel = 3,
                clients = listOf(WifiClient("a2:db:84:84:0b:93", "Galaxy-A10", "Elia110", 44, 100L, 200L)),
                clientsReported = true,
            ),
            upnpEnabled = true,
        )
        val wanLan = WanLanData(
            identity = identity,
            connected = true,
            wanIp = "172.20.0.194",
            wanSubnetMask = "255.255.255.255",
            wanDefGw = "172.20.0.1",
            wanMac = "30:07:5c:49:1b:c8",
            dns1 = "8.8.8.8",
            dns2 = "8.8.4.4",
            lanIpAddr = "192.168.1.1",
            lanSubMask = "255.255.255.0",
            dhcpEnabledRaw = 2,
            dhcpClientStart = "192.168.1.100",
            dhcpClientEnd = "192.168.1.200",
            dhcpLeaseTime = 86_400L,
            stpEnabled = false,
            deviceName = "Netis-WF2409E",
            domainName = "netis.cc",
            nic0Addr = "30:07:5c:49:1b:c6",
            nic1Addr = "30:07:5c:49:1b:c7",
            lanAutoDns = 0,
            connectionType = WanConnectionType.PPPOE,
        )
        val time = TimeData("2026/12/28 01:40:10", "2026", true, "0 1", "time.windows.com")
        val filter = FilterData(
            enabled = true,
            mode = 1,
            list = listOf(MacFilterEntry(1, "0a:51:e4:3d:28:88", 0, "Kg==", "*", 127, "all")),
            ipFilterEnabled = false,
            urlFilterEnabled = false,
            macFilterNum = 1,
        )
        val qos = QosData(
            enabled = true,
            speedUp = 0L,
            speedDown = 0L,
            ruleCount = 1,
            rules = listOf(QosRule(1, "Galaxy-A10", "36:b9:3c:ec:f5:2b", 0L, 0L, 50L, 100L)),
            wireRateMbps = 1000,
        )
        val devices = DevicesSyncSnapshot(activeCount = 4)

        store.put(SnapshotKey.DASHBOARD, dashboard, 1L)
        store.put(SnapshotKey.INFO, info, 2L)
        store.put(SnapshotKey.WLAN, wlan, 3L)
        store.put(SnapshotKey.WAN_LAN, wanLan, 4L)
        store.put(SnapshotKey.TIME, time, 5L)
        store.put(SnapshotKey.FILTER, filter, 6L)
        store.put(SnapshotKey.QOS, qos, 7L)
        store.put(SnapshotKey.DEVICES, devices, 8L)

        assertEquals(CachedValue(dashboard, 1L), store.get<DashboardSnapshot>(SnapshotKey.DASHBOARD))
        assertEquals(CachedValue(info, 2L), store.get<RouterInfo>(SnapshotKey.INFO))
        assertEquals(CachedValue(wlan, 3L), store.get<WlanData>(SnapshotKey.WLAN))
        assertEquals(CachedValue(wanLan, 4L), store.get<WanLanData>(SnapshotKey.WAN_LAN))
        assertEquals(CachedValue(time, 5L), store.get<TimeData>(SnapshotKey.TIME))
        assertEquals(CachedValue(filter, 6L), store.get<FilterData>(SnapshotKey.FILTER))
        assertEquals(CachedValue(qos, 7L), store.get<QosData>(SnapshotKey.QOS))
        assertEquals(CachedValue(devices, 8L), store.observe<DevicesSyncSnapshot>(SnapshotKey.DEVICES).first())

        val rawWlan = dao.get(SnapshotKey.WLAN.key)!!.payload
        assertFalse(rawWlan.contains("wpaPsk"))
        assertFalse(rawWlan.contains("wepKey"))
    }

    @Test
    fun `decodes legacy Gson snapshots with omitted nulls and ignores unknown keys`() = runBlocking {
        val dao = FakeRouterSnapshotDao()
        val store = RouterSnapshotStore(dao)

        // Legacy Gson omitted null fields; newer versions may add unknown fields.
        dao.seed(
            RouterSnapshotEntity(
                key = SnapshotKey.DASHBOARD.key,
                payload = """{"model":"WF2409E","cpuPercent":22,"futureField":"ignored"}""",
                updatedAt = 99L,
            ),
        )
        val loadedDashboard = store.get<DashboardSnapshot>(SnapshotKey.DASHBOARD)
        assertNotNull(loadedDashboard)
        assertEquals("WF2409E", loadedDashboard!!.value.model)
        assertEquals(22, loadedDashboard.value.cpuPercent)
        assertNull(loadedDashboard.value.wanIp)
        assertEquals(99L, loadedDashboard.updatedAt)

        dao.seed(
            RouterSnapshotEntity(
                key = SnapshotKey.WLAN.key,
                payload = """{"identity":{"model":"WF2409E"},"slots":[{"index":0,"ssid":"Home","enabled":true,"hidden":false}],"legacyExtra":123}""",
                updatedAt = 100L,
            ),
        )
        val loadedWlan = store.get<WlanData>(SnapshotKey.WLAN)
        assertNotNull(loadedWlan)
        assertEquals("WF2409E", loadedWlan!!.value.identity.model)
        assertNull(loadedWlan.value.identity.vender)
        assertEquals("Home", loadedWlan.value.slots.single().ssid)
        assertNull(loadedWlan.value.slots.single().enabledState)
        assertEquals(emptyMap<String, String>(), loadedWlan.value.slots.single().advanced)
    }

    @Test
    fun `decoded WLAN model metadata keeps the profile boundary across a typed round trip`() = runBlocking {
        val registry = DefaultRouterCapabilityRegistry()
        val key = SnapshotKey.WLAN
        for ((field, model) in listOf(
            "" to null,
            "\"model\":null," to null,
            "\"model\":\"\"," to "",
            "\"model\":\"WF2409D\"," to "WF2409D",
            "\"model\":\"WF2409E\"," to "WF2409E",
        )) {
            val payload = """{"identity":{${field}"vender":"NETIS","version":"WF2409E-V4.0.1.4296","extra":1},"slots":[],"future":true}"""
            val row = RouterSnapshotEntity(key.key, payload, 101L)
            val dao = FakeRouterSnapshotDao().apply { seed(row) }
            val store = RouterSnapshotStore(dao)
            val cached = requireNotNull(store.get<WlanData>(key))
            assertEquals(101L, cached.updatedAt)
            assertEquals(model, cached.value.identity.model)
            assertNull(cached.value.upnpEnabled)
            assertEquals(cached, store.observe<WlanData>(key).first())
            assertEquals(row, dao.get(key.key))

            val copy = RouterSnapshotStore(FakeRouterSnapshotDao())
            copy.put(key, cached.value, 102L)
            val reread = requireNotNull(copy.get<WlanData>(key))
            assertEquals(CachedValue(cached.value, 102L), reread)
            val profile = registry.resolve(reread.value.identity)
            if (model == "WF2409E") {
                assertEquals(RouterCapabilityRegistry.Wf2409eV4014296, profile)
            } else {
                assertEquals(RouterCapabilityProfile.ReadOnly, profile)
                assertFalse(profile.allowsAnyWrite)
            }
        }
    }

    @Test
    fun `missing required WLAN fields give cache misses without rewriting the row`() = runBlocking {
        val key = SnapshotKey.WLAN
        for (payload in listOf("""{"slots":[]}""", """{"identity":{}}""")) {
            val row = RouterSnapshotEntity(key.key, payload, 103L)
            val dao = FakeRouterSnapshotDao().apply { seed(row) }
            val store = RouterSnapshotStore(dao)
            assertNull(store.get<WlanData>(key))
            assertNull(store.observe<WlanData>(key).first())
            assertEquals(row, dao.get(key.key))
        }
    }

    @Test
    fun `returns null safely on corrupt payload`() = runBlocking {
        val dao = FakeRouterSnapshotDao()
        val store = RouterSnapshotStore(dao)
        dao.seed(RouterSnapshotEntity(SnapshotKey.TIME.key, "{broken", 1L))
        assertNull(store.get<TimeData>(SnapshotKey.TIME))
    }
}
