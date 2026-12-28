package com.qusay.netiscontroller.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.data.router.FilterData
import com.qusay.netiscontroller.data.router.MacFilterEntry
import com.qusay.netiscontroller.domain.devices.DeviceConnection
import com.qusay.netiscontroller.domain.devices.DeviceStatus
import com.qusay.netiscontroller.domain.devices.KnownDeviceView
import com.qusay.netiscontroller.domain.model.ConnectionStatus
import com.qusay.netiscontroller.domain.model.DashboardSnapshot
import com.qusay.netiscontroller.domain.model.RouterRepositoryState
import com.qusay.netiscontroller.ui.screens.devices.DeviceDetailContent
import com.qusay.netiscontroller.ui.screens.devices.DevicesTabContent
import com.qusay.netiscontroller.ui.theme.NetisRouterTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DevicesScreensContentTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()

    private val phone = KnownDeviceView(
        mac = "a2:db:84:84:0b:93",
        displayName = "My Phone",
        routerHostname = "Galaxy-A10",
        customName = "My Phone",
        category = "PHONE",
        icon = "PHONE",
        ip = "192.168.1.102",
        connection = DeviceConnection.WIFI,
        ssid = "Elia110",
        rssi = 44,
        txPackets = 2759955,
        rxPackets = 2647661,
        isRandomMac = true,
        status = DeviceStatus.ONLINE,
        firstSeen = 1_700_000_000_000,
        lastSeen = 1_700_000_100_000,
        lastSeenOnline = 1_700_000_100_000,
    )

    private val desktop = KnownDeviceView(
        mac = "3c:6a:a7:1d:d1:20",
        displayName = "DESKTOP-U3V7ALO",
        routerHostname = "DESKTOP-U3V7ALO",
        customName = null,
        category = null,
        icon = null,
        ip = "192.168.1.105",
        connection = DeviceConnection.ETHERNET_OR_OTHER,
        ssid = null,
        rssi = null,
        txPackets = null,
        rxPackets = null,
        isRandomMac = false,
        status = DeviceStatus.OFFLINE,
        firstSeen = 1_700_000_000_000,
        lastSeen = 1_700_000_000_000,
        lastSeenOnline = 1_700_000_000_000,
    )

    private val unnamed = KnownDeviceView(
        mac = "fe:fc:76:0c:a4:c7",
        displayName = null,
        routerHostname = null,
        customName = null,
        category = null,
        icon = null,
        ip = "192.168.1.100",
        connection = DeviceConnection.ETHERNET_OR_OTHER,
        ssid = null,
        rssi = null,
        txPackets = null,
        rxPackets = null,
        isRandomMac = true,
        status = DeviceStatus.STALE,
        firstSeen = 1_700_000_000_000,
        lastSeen = 1_699_000_000_000,
        lastSeenOnline = 1_699_000_000_000,
    )

    private fun routerState(): RouterRepositoryState = RouterRepositoryState(
        connection = ConnectionStatus.CONNECTED,
        dashboard = DashboardSnapshot(model = "WF2409E", version = "WF2409E-V4.0.1.4296"),
        filter = FilterData(
            enabled = true,
            mode = 1,
            list = listOf(
                MacFilterEntry(1, "0a:51:e4:3d:28:88", 0, "Kg==", "*", 127, "all"),
                MacFilterEntry(2, "7e:ac:b4:5e:ac:f8", 0, null, null, 127, "all"),
            ),
            ipFilterEnabled = false,
            urlFilterEnabled = false,
        ),
    )

    private fun texts(text: String) =
        composeRule.onAllNodesWithText(text).fetchSemanticsNodes()

    @Test
    fun devicesTabShowsNamesStatusesRandomBadgeDenyRulesAndFiltersBySearch() {
        var openedMac: String? = null
        composeRule.setContent {
            NetisRouterTheme {
                DevicesTabContent(
                    devices = listOf(phone, desktop, unnamed),
                    routerState = routerState(),
                    onOpenDevice = { openedMac = it },
                    onRefresh = {},
                )
            }
        }

        composeRule.onNodeWithText("My Phone").assertIsDisplayed()
        assertTrue(texts("DESKTOP-U3V7ALO").isNotEmpty())
        assertTrue(texts(context.getString(R.string.device_unnamed)).isNotEmpty())
        assertTrue(texts(context.getString(R.string.online)).isNotEmpty())
        assertTrue(texts(context.getString(R.string.offline)).isNotEmpty())
        assertTrue(texts(context.getString(R.string.stale_device)).isNotEmpty())
        assertEquals(2, texts(context.getString(R.string.random_mac_badge)).size)
        // Deny rules count comes from filter.list rule == 0 (two rules), not a per-device block claim.
        assertTrue(texts(context.getString(R.string.deny_rules)).isNotEmpty())
        composeRule.onNodeWithText("2").assertExists()

        val search = composeRule.onNode(hasSetTextAction())
        search.performTextInput("desktop")
        assertTrue(texts("My Phone").isEmpty())
        assertTrue(texts("DESKTOP-U3V7ALO").isNotEmpty())

        search.performTextClearance()
        search.performTextInput("192.168.1.100")
        assertTrue(texts("DESKTOP-U3V7ALO").isEmpty())
        assertTrue(texts("Unnamed device").isNotEmpty())

        search.performTextClearance()
        search.performTextInput("a2:db")
        assertTrue(texts("My Phone").isNotEmpty())
        assertTrue(texts("DESKTOP-U3V7ALO").isEmpty())

        composeRule.onNodeWithText("My Phone").performClick()
        composeRule.runOnIdle { assertEquals("a2:db:84:84:0b:93", openedMac) }
    }

    @Test
    fun deviceDetailShowsRealFieldsUnavailableRowsAndNoBlockButton() {
        composeRule.setContent {
            NetisRouterTheme {
                DeviceDetailContent(
                    device = phone,
                    routerState = routerState(),
                    onBack = {},
                    onSaveMetadata = { _, _, _ -> },
                )
            }
        }

        assertTrue(texts("My Phone").isNotEmpty())
        assertTrue(texts("Galaxy-A10").isNotEmpty())
        assertTrue(texts("192.168.1.102").isNotEmpty())
        assertTrue(texts("a2:db:84:84:0b:93").isNotEmpty())
        assertTrue(texts(context.getString(R.string.connection_wifi)).isNotEmpty())
        assertTrue(texts("Elia110").isNotEmpty())
        assertTrue(texts("44").isNotEmpty())
        assertTrue(texts(context.getString(R.string.value_packets, 2759955L)).isNotEmpty())
        assertTrue(texts(context.getString(R.string.value_packets, 2647661L)).isNotEmpty())
        assertTrue(texts(context.getString(R.string.label_tx_packets)).isNotEmpty())
        assertTrue(texts(context.getString(R.string.label_rx_packets)).isNotEmpty())

        val unavailable = texts(context.getString(R.string.unavailable))
        assertTrue("expected link speed, duration, instant speed and usage unavailable, got ${unavailable.size}", unavailable.size >= 4)
        assertTrue(texts(context.getString(R.string.label_link_speed)).isNotEmpty())
        assertTrue(texts(context.getString(R.string.label_connection_duration)).isNotEmpty())
        assertTrue(texts(context.getString(R.string.label_instant_speed)).isNotEmpty())
        assertTrue(texts(context.getString(R.string.label_device_usage)).isNotEmpty())

        assertEquals(0, texts(context.getString(R.string.block_device)).size)
        assertEquals(0, texts(context.getString(R.string.unblock_device)).size)
    }

    @Test
    fun editDialogSavesCustomNameCategoryAndIcon() {
        var saved: Triple<String?, String?, String?>? = null
        composeRule.setContent {
            NetisRouterTheme {
                DeviceDetailContent(
                    device = phone,
                    routerState = routerState(),
                    onBack = {},
                    onSaveMetadata = { name, category, icon -> saved = Triple(name, category, icon) },
                )
            }
        }

        composeRule.onNodeWithText(context.getString(R.string.edit_device)).performClick()
        composeRule.onNode(hasSetTextAction()).performTextReplacement("Living Room TV")
        composeRule.onNodeWithText(context.getString(R.string.category_tv)).performClick()
        composeRule.onNodeWithText(context.getString(R.string.icon_tv)).performScrollTo().performClick()
        composeRule.onNodeWithText(context.getString(R.string.save)).performClick()
        composeRule.waitForIdle()

        assertEquals(Triple("Living Room TV", "TV", "TV"), saved)
    }
}
