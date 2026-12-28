package com.qusay.netiscontroller.ui.screens.devices

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.data.router.FilterData
import com.qusay.netiscontroller.data.router.MacFilterEntry
import com.qusay.netiscontroller.domain.devices.DeviceConnection
import com.qusay.netiscontroller.domain.devices.DeviceStatus
import com.qusay.netiscontroller.domain.devices.KnownDeviceView
import com.qusay.netiscontroller.domain.model.ConnectionStatus
import com.qusay.netiscontroller.domain.model.RouterRepositoryState
import com.qusay.netiscontroller.ui.theme.NetisRouterTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import android.content.Context

@RunWith(AndroidJUnit4::class)
class MacFilterContentTest {
    @get:Rule val composeRule = createComposeRule()
    private val context: Context = ApplicationProvider.getApplicationContext()

    private val device = KnownDeviceView(
        mac = "02:00:00:00:00:02", displayName = "Living Room Phone", routerHostname = "phone",
        customName = null, category = null, icon = null, ip = "192.168.1.102",
        connection = DeviceConnection.WIFI, ssid = "Elia110", rssi = 50,
        txPackets = 1, rxPackets = 2, isRandomMac = false, status = DeviceStatus.ONLINE,
        firstSeen = 1, lastSeen = 2, lastSeenOnline = 2,
    )

    @Test
    fun connectedDeviceShowsBlockActionAndExplicitConfirmation() {
        composeRule.setContent {
            NetisRouterTheme {
                DeviceDetailContent(
                    device = device,
                    routerState = RouterRepositoryState(
                        connection = ConnectionStatus.CONNECTED,
                        filter = FilterData(true, 1, emptyList(), false, false),
                    ),
                    onBack = {}, onSaveMetadata = { _, _, _ -> },
                )
            }
        }

        composeRule.onNodeWithText(context.getString(R.string.block_device)).assertIsDisplayed().performClick()
        composeRule.onNodeWithText(context.getString(R.string.block_device_confirm_title)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.block_device_confirm_message)).assertIsDisplayed()
    }

    @Test
    fun blockedDeviceShowsUnblockActionWithoutBlockAction() {
        composeRule.setContent {
            NetisRouterTheme {
                DeviceDetailContent(
                    device = device,
                    routerState = RouterRepositoryState(
                        connection = ConnectionStatus.CONNECTED,
                        filter = FilterData(true, 1, listOf(MacFilterEntry(4, device.mac, 0, null, null, 127, "all")), false, false),
                    ),
                    onBack = {}, onSaveMetadata = { _, _, _ -> },
                )
            }
        }

        composeRule.onNodeWithText(context.getString(R.string.unblock_device)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.block_device)).assertDoesNotExist()
    }
}
