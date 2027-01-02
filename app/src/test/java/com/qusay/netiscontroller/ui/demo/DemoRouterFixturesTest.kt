package com.qusay.netiscontroller.ui.demo

import com.qusay.netiscontroller.domain.blocking.MacFilterInspector
import com.qusay.netiscontroller.domain.blocking.MacFilterMode
import com.qusay.netiscontroller.domain.devices.DeviceConnection
import com.qusay.netiscontroller.domain.devices.DeviceStatus
import com.qusay.netiscontroller.domain.devices.DeviceStatusCalculator
import com.qusay.netiscontroller.domain.model.ConnectionStatus
import com.qusay.netiscontroller.domain.usage.DateRange
import com.qusay.netiscontroller.domain.usage.UsageAggregator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

class DemoRouterFixturesTest {
    private val demo = DemoRouterFixtures

    @Test
    fun `a connected router has one consistent identity and no password`() {
        val state = demo.repository
        val dashboard = requireNotNull(state.dashboard)
        assertEquals(ConnectionStatus.CONNECTED, state.connection)
        assertEquals("NETIS", demo.identity.vender)
        assertEquals("WF2409E", demo.identity.model)
        assertEquals("WF2409E-V4.0.1.4296", demo.identity.version)
        assertNull(demo.identity.passwdRaw)
        assertEquals("192.168.1.1", demo.HOST)
        assertEquals(demo.HOST, dashboard.lanIp)
        assertEquals(demo.HOST, state.wanLan?.lanIpAddr)
        assertEquals(demo.identity, state.info?.identity)
        assertEquals(demo.identity, state.wanLan?.identity)
        assertEquals(demo.identity, state.wlan?.identity)
        assertEquals(demo.identity.version, dashboard.version)
        assertEquals(true, dashboard.connected)
        assertTrue(requireNotNull(dashboard.connSpeedBytesPerSec) > 0)
        assertEquals(demo.sampleTime, state.dashboardUpdatedAt)
    }

    @Test
    fun `only online wireless clients appear on the radio and the wired client has a limit`() {
        val devices = demo.devices
        assertTrue(devices.size in 4..5)
        assertEquals(devices.size, devices.distinctBy { it.mac }.size)
        val online = devices.filter { it.status == DeviceStatus.ONLINE }
        val wifi = online.filter { it.connection == DeviceConnection.WIFI }
        val wired = online.filter { it.connection == DeviceConnection.ETHERNET_OR_OTHER }
        val wlan = requireNotNull(demo.repository.wlan)
        assertTrue(wifi.isNotEmpty() && wired.isNotEmpty())
        assertTrue(wifi.all { it.ssid != null && it.ssid == wlan.mainSlot?.ssid && it.rssi != null })
        assertEquals(wifi.map { it.mac }.toSet(), requireNotNull(wlan.radio).clients.map { it.mac }.toSet())
        assertTrue(!wlan.webGuestSlot?.ssid.isNullOrBlank())
        val qos = requireNotNull(demo.repository.qos)
        assertEquals(true, qos.enabled)
        assertTrue(wired.any { device -> qos.rules.any { it.macAddr == device.mac } })
    }

    @Test
    fun `one blocked device is offline and a different device is stale at sample time`() {
        val filter = demo.repository.filter
        assertEquals(MacFilterMode.BLACKLIST, MacFilterInspector.mode(filter))
        val blocked = demo.devices.single { MacFilterInspector.isBlocked(it.mac, filter) }
        assertEquals(DeviceStatus.OFFLINE, blocked.status)
        assertTrue(demo.devices.any { it.status == DeviceStatus.STALE })
        demo.devices.forEach { device ->
            assertTrue(device.lastSeen in device.firstSeen..demo.sampleTime)
            assertEquals(device.status, DeviceStatusCalculator.status(device.lastSeenOnline, demo.sampleTime, demo.sampleTime))
        }
    }

    @Test
    fun `today is the final daily bucket and both chart ranges agree with their totals`() {
        val today = demo.todayUsage
        val week = demo.weekUsage
        assertEquals(7, week.buckets.size)
        assertEquals(week.buckets.last(), today.buckets.single())
        assertTrue(week.buckets.map { it.estimatedBytes }.distinct().size > 1)
        assertTrue(demo.sampleTime in today.startInclusive until today.endExclusive)
        for (summary in listOf(today, week)) {
            val range = DateRange(summary.startInclusive, summary.endExclusive)
            val daily = UsageAggregator.daily(summary.buckets, range, ZoneOffset.UTC)
            assertEquals(summary.buckets.map { it.estimatedBytes }, daily.map { it.estimatedBytes })
            assertEquals(summary.estimatedBytes, summary.buckets.sumOf { it.estimatedBytes })
            assertEquals(summary.secondsCovered, summary.buckets.sumOf { it.secondsSampled })
            val seconds = (summary.endExclusive - summary.startInclusive) / 1_000L
            assertEquals(summary.secondsCovered.toDouble() / seconds, summary.coverageRatio, 1e-9)
            assertTrue(summary.coverageRatio > 0.0 && summary.coverageRatio <= 1.0)
        }
    }
}
