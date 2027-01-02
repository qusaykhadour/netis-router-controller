package com.qusay.netiscontroller.ui

import android.content.Context
import android.content.res.Configuration
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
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
import java.util.Locale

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
    fun shortScreenScrollsFromDashboardToSearchAndLastDeviceAndBack() {
        composeRule.setContent {
            NetisRouterTheme {
                DevicesTabContent(
                    devices = listOf(phone, desktop, unnamed),
                    routerState = routerState(),
                    onOpenDevice = {},
                    onRefresh = {},
                    modifier = Modifier.height(320.dp),
                )
            }
        }

        val list = composeRule.onNode(hasScrollToIndexAction())
        val heading = context.getString(R.string.dashboard)
        composeRule.onNodeWithText(heading).assertIsDisplayed()
        list.performScrollToNode(hasSetTextAction())
        composeRule.onNode(hasSetTextAction()).assertIsDisplayed()
        composeRule.onNodeWithText(heading).assertIsNotDisplayed()
        list.performScrollToNode(hasText(unnamed.mac))
        composeRule.onNodeWithText(unnamed.mac).assertIsDisplayed()
        list.performScrollToNode(hasText(heading))
        composeRule.onNodeWithText(heading).assertIsDisplayed()
    }

    @Test
    fun emptyTabShowsShortTemperatureLabelAndReachableEmptyState() {
        for ((locale, expected) in listOf(Locale.ENGLISH to "Not supported", Locale("ar") to "غير مدعوم")) {
            val config = Configuration(context.resources.configuration).apply { setLocale(locale) }
            val localized = context.createConfigurationContext(config)
            assertEquals(expected, localized.getString(R.string.dashboard_temperature_unsupported))
        }
        composeRule.setContent {
            NetisRouterTheme {
                DevicesTabContent(emptyList(), routerState(), onOpenDevice = {}, onRefresh = {})
            }
        }
        composeRule.onNodeWithText(context.getString(R.string.dashboard_expand)).performScrollTo().performClick()
        composeRule.onNodeWithText(context.getString(R.string.dashboard_temperature_unsupported))
            .performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.dashboard_collapse)).performScrollTo().performClick()
        val empty = context.getString(R.string.devices_empty)
        composeRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(empty))
        composeRule.onNodeWithText(empty).assertIsDisplayed()
    }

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

        // The list is prominent without having to scroll through the expanded diagnostics.
        composeRule.onNode(hasSetTextAction()).assertIsDisplayed()
        composeRule.onNodeWithText("My Phone").assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.dashboard_expand)).performClick()
        composeRule.onNodeWithText(context.getString(R.string.deny_rules)).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("2").assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.dashboard_collapse)).performScrollTo().performClick()

        val list = composeRule.onNode(hasScrollToIndexAction())
        fun checkRow(device: KnownDeviceView, name: String, status: Int) {
            list.performScrollToNode(hasText(device.mac))
            val row = composeRule.onNodeWithText(device.mac).assertIsDisplayed()
            row.assert(hasText(name) and hasText(context.getString(status)))
            val badge = hasText(context.getString(R.string.random_mac_badge))
            row.assert(if (device.isRandomMac) badge else !badge)
        }
        val unnamedLabel = context.getString(R.string.device_unnamed)
        checkRow(phone, "My Phone", R.string.online)
        checkRow(desktop, "DESKTOP-U3V7ALO", R.string.offline)
        checkRow(unnamed, unnamedLabel, R.string.stale_device)

        fun search(query: String, result: String) {
            list.performScrollToNode(hasSetTextAction())
            composeRule.onNode(hasSetTextAction()).performTextReplacement(query)
            list.performScrollToNode(hasText(result))
            composeRule.onNodeWithText(result).assertIsDisplayed()
        }
        search("no-match", context.getString(R.string.devices_no_matches))
        search("desktop", "DESKTOP-U3V7ALO")
        composeRule.onNodeWithText("My Phone").assertDoesNotExist()
        search("192.168.1.100", unnamedLabel)
        composeRule.onNodeWithText("DESKTOP-U3V7ALO").assertDoesNotExist()
        search("a2:db", "My Phone")
        composeRule.onNodeWithText("DESKTOP-U3V7ALO").assertDoesNotExist()

        composeRule.onNodeWithText("My Phone").performClick()
        composeRule.runOnIdle { assertEquals("a2:db:84:84:0b:93", openedMac) }
    }

    @Test
    fun quickMacFilterButtonShowsConfirmationAndInvokesCallback() {
        var toggledMac: String? = null
        composeRule.setContent {
            NetisRouterTheme {
                DevicesTabContent(
                    devices = listOf(phone),
                    routerState = routerState(),
                    onOpenDevice = {},
                    onRefresh = {},
                    onToggleMacFilter = { toggledMac = it.mac },
                )
            }
        }

        composeRule.onNodeWithContentDescription(context.getString(R.string.block_device)).performClick()
        composeRule.onNodeWithText(context.getString(R.string.block_device_confirm_title)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.block_device)).performClick()
        composeRule.runOnIdle { assertEquals(phone.mac, toggledMac) }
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
        assertTrue(texts(context.resources.getQuantityString(R.plurals.value_packets, 2759955, 2759955L)).isNotEmpty())
        assertTrue(texts(context.resources.getQuantityString(R.plurals.value_packets, 2647661, 2647661L)).isNotEmpty())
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
