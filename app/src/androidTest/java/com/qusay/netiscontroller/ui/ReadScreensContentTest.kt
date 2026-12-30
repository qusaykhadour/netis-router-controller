package com.qusay.netiscontroller.ui

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsDisplayed
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.data.router.RouterIdentity
import com.qusay.netiscontroller.data.router.RouterInfo
import com.qusay.netiscontroller.data.router.TimeData
import com.qusay.netiscontroller.data.router.WanLanData
import com.qusay.netiscontroller.data.router.WlanData
import com.qusay.netiscontroller.data.router.WlanRadioInfo
import com.qusay.netiscontroller.data.router.WlanSlot
import com.qusay.netiscontroller.domain.devices.WifiClient
import com.qusay.netiscontroller.domain.model.ConnectionStatus
import com.qusay.netiscontroller.domain.model.RouterRepositoryState
import com.qusay.netiscontroller.ui.screens.settings.NetworkContent
import com.qusay.netiscontroller.ui.screens.settings.RouterInfoContent
import com.qusay.netiscontroller.ui.screens.wifi.WifiContent
import com.qusay.netiscontroller.ui.theme.NetisRouterTheme
import com.qusay.netiscontroller.util.Formatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReadScreensContentTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()

    private val identity = RouterIdentity(
        vender = "NETIS",
        model = "WF2409E",
        version = "WF2409E-V4.0.1.4296",
        deviceName = "Netis-WF2409E",
        axSupport = 0,
        wl2gIdx = 0,
        passwdRaw = "1",
    )

    private fun texts(text: String) =
        composeRule.onAllNodesWithText(text).fetchSemanticsNodes()

    private fun sampleWlan(): WlanData {
        val main = WlanSlot(
            index = 0, id = 1, ssid = "Elia110", enabled = true, hidden = false, encrypt = 4,
            wlanBand = 11, channel = 0, channelWidth = 1, wlanMacAddr = "30:07:5c:49:1b:c8",
            wscEnabled = true, wscConfigured = 1, wlanMode = 0, access = 0, rfPower = 100,
            writeFlagsKnown = true,
        )
        val guests = (1..4).map { i ->
            WlanSlot(
                index = i, id = i + 1, ssid = if (i == 2) "netis-VIP" else "Firmware slot $i", enabled = false, hidden = true, encrypt = 0,
                wlanBand = 11, channel = 0, channelWidth = 0, wlanMacAddr = "30:07:5c:49:1b:c9",
                wscEnabled = false, wscConfigured = 0, wlanMode = 0, access = 0, rfPower = 0,
                writeFlagsKnown = true,
            )
        }
        val secondRadio = WlanSlot(
            index = 5, id = 6, ssid = null, enabled = false, hidden = true, encrypt = 0,
            wlanBand = null, channel = 0, channelWidth = 0, wlanMacAddr = null,
            wscEnabled = false, wscConfigured = 0, wlanMode = 1, access = 0, rfPower = 0,
        )
        val clients = listOf(
            WifiClient("a2:db:84:84:0b:93", "Galaxy-A10", "Elia110", 44, 2759955, 2647661),
            WifiClient("3c:6a:a7:1d:d1:20", "DESKTOP-U3V7ALO", "Elia110", 46, 929897, 676138),
            WifiClient("5a:bf:e5:bc:51:f0", "*", "Elia110", 77, 434921, 282916),
            WifiClient("f6:99:c9:5b:93:12", "Redmi-Note-13-Pro", "Elia110", 61, 1728, 3927),
        )
        return WlanData(
            identity = identity,
            wlanNum = 1,
            wl2gIdx = 0,
            slots = listOf(main) + guests + secondRadio,
            radio = WlanRadioInfo(actualChannel = 3, clients = clients),
        )
    }

    @Test
    fun routerInfoShowsRealValuesAndUnavailableForUnsupported() {
        val info = RouterInfo(
            identity = identity,
            uptimeSeconds = 403759L,
            cpuPercent = 14,
            memPercent = 56,
            connSpeedBytesPerSec = 310000L,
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
        val wanLan = WanLanData(
            identity = identity, connected = true, wanIp = "172.20.0.194", wanSubnetMask = "255.255.255.255",
            wanDefGw = "172.20.0.1", wanMac = "30:07:5c:49:1b:c8", dns1 = "8.8.8.8", dns2 = "8.8.4.4",
            lanIpAddr = "192.168.1.1", lanSubMask = "255.255.255.0", dhcpEnabledRaw = 2,
            dhcpClientStart = "192.168.1.100", dhcpClientEnd = "192.168.1.200", dhcpLeaseTime = 86400L,
            stpEnabled = false, deviceName = "Netis-WF2409E", domainName = "netis.cc",
            nic0Addr = "30:07:5c:49:1b:c6", nic1Addr = "30:07:5c:49:1b:c7", lanAutoDns = 0,
        )
        val state = RouterRepositoryState(
            connection = ConnectionStatus.CONNECTED,
            info = info,
            wanLan = wanLan,
            time = TimeData("2026/12/28 01:40:10", "2026", true, "0 1", "time.windows.com"),
        )
        composeRule.setContent {
            NetisRouterTheme { RouterInfoContent(state = state) }
        }

        composeRule.onNodeWithText("Netis-WF2409E").assertIsDisplayed()
        composeRule.onNodeWithText("WF2409E-V4.0.1.4296").assertIsDisplayed()
        composeRule.onNodeWithText("14%").assertIsDisplayed()
        composeRule.onNodeWithText("56%").assertIsDisplayed()
        assertTrue(texts("300Mbps").isNotEmpty())
        assertTrue(texts("64MB").isNotEmpty())
        assertTrue(texts(Formatters.uptime(403759L)!!).isNotEmpty())
        assertTrue(texts("172.20.0.194").isNotEmpty())
        assertTrue(texts("8.8.8.8, 8.8.4.4").isNotEmpty())

        val unavailable = context.getString(R.string.unavailable)
        val rows = texts(unavailable)
        assertTrue("expected temperature, fiber and DSL to show Unavailable, got ${rows.size}", rows.size >= 3)
        assertTrue(texts(context.getString(R.string.temperature)).isNotEmpty())
        assertTrue(texts(context.getString(R.string.label_fiber)).isNotEmpty())
        assertTrue(texts(context.getString(R.string.label_dsl)).isNotEmpty())
        assertEquals(0, texts("0%").size)
    }

    @Test
    fun wifiContentShowsMainNetworkWebGuestAndClientCount() {
        val state = RouterRepositoryState(connection = ConnectionStatus.CONNECTED, wlan = sampleWlan())
        composeRule.setContent {
            NetisRouterTheme { WifiContent(state = state, onRefresh = {}) }
        }

        composeRule.onNodeWithText("Elia110").assertIsDisplayed()
        assertTrue(texts("WPA2-PSK").isNotEmpty())
        assertTrue(texts("802.11b/g/n").isNotEmpty())
        assertTrue(texts("40 MHz").isNotEmpty())
        assertTrue(texts("3").isNotEmpty())
        assertTrue(texts(context.getString(R.string.wifi_clients_count, 4)).isNotEmpty())
        assertTrue(texts(context.getString(R.string.value_auto)).isNotEmpty())

        assertEquals(1, texts("netis-VIP").size)
        assertEquals(0, texts("Firmware slot 1").size)
        val disabled = context.getString(R.string.value_disabled)
        assertEquals(1, texts(disabled).size)
        assertEquals(0, texts("5 GHz").size)
        assertEquals(0, texts(context.getString(R.string.wifi_slot, 6)).size)
        assertTrue(texts(context.getString(R.string.wifi_read_only_note)).isNotEmpty())
    }

    @Test
    fun networkContentShowsWanLanDhcpAndTimeValues() {
        val wanLan = WanLanData(
            identity = identity, connected = true, wanIp = "172.20.0.194", wanSubnetMask = "255.255.255.255",
            wanDefGw = "172.20.0.1", wanMac = "30:07:5c:49:1b:c8", dns1 = "8.8.8.8", dns2 = "8.8.4.4",
            lanIpAddr = "192.168.1.1", lanSubMask = "255.255.255.0", dhcpEnabledRaw = 2,
            dhcpClientStart = "192.168.1.100", dhcpClientEnd = "192.168.1.200", dhcpLeaseTime = 86400L,
            stpEnabled = false, deviceName = "Netis-WF2409E", domainName = "netis.cc",
            nic0Addr = "30:07:5c:49:1b:c6", nic1Addr = "30:07:5c:49:1b:c7", lanAutoDns = 0,
        )
        val state = RouterRepositoryState(
            connection = ConnectionStatus.CONNECTED,
            wanLan = wanLan,
            time = TimeData("2026/12/28 01:40:10", "2026", true, "0 1", "time.windows.com"),
        )
        composeRule.setContent {
            NetisRouterTheme { NetworkContent(state = state) }
        }

        composeRule.onNodeWithText("192.168.1.1").assertIsDisplayed()
        assertTrue(texts("255.255.255.0").isNotEmpty())
        assertTrue(texts("192.168.1.100 – 192.168.1.200").isNotEmpty())
        assertTrue(texts(context.getString(R.string.value_seconds, 86400L)).isNotEmpty())
        assertTrue(texts("8.8.8.8, 8.8.4.4").isNotEmpty())
        assertTrue(texts("netis.cc").isNotEmpty())
        assertTrue(texts("time.windows.com").isNotEmpty())
        assertTrue(texts("0 1").isNotEmpty())
        assertTrue(texts("2026/12/28 01:40:10").isNotEmpty())
        assertTrue(texts(context.getString(R.string.connected)).isNotEmpty())
        assertTrue(texts(context.getString(R.string.value_disabled)).isNotEmpty())
    }

    @Test
    fun networkContentWithMissingDataShowsUnavailableAndNoInventedValues() {
        val state = RouterRepositoryState(
            connection = ConnectionStatus.CONNECTED,
            wanLan = WanLanData(
                identity = identity, connected = null, wanIp = null, wanSubnetMask = null, wanDefGw = null,
                wanMac = null, dns1 = null, dns2 = null, lanIpAddr = null, lanSubMask = null,
                dhcpEnabledRaw = null, dhcpClientStart = null, dhcpClientEnd = null, dhcpLeaseTime = null,
                stpEnabled = null, deviceName = null, domainName = null, nic0Addr = null, nic1Addr = null,
                lanAutoDns = null,
            ),
            time = null,
        )
        composeRule.setContent {
            NetisRouterTheme { NetworkContent(state = state) }
        }

        val unavailable = context.getString(R.string.unavailable)
        val rows = texts(unavailable)
        assertTrue("expected many Unavailable rows, got ${rows.size}", rows.size >= 8)
        assertEquals(0, texts("0 s").size)
        assertEquals(0, texts("0.0.0.0").size)
        assertEquals(0, texts(context.getString(R.string.connected)).size)
    }
}
