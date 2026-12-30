package com.qusay.netiscontroller.ui

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.qusay.netiscontroller.data.operations.OperationRequest
import com.qusay.netiscontroller.data.operations.WifiSettings
import com.qusay.netiscontroller.ui.screens.wifi.WifiSettingsEditor
import com.qusay.netiscontroller.ui.theme.NetisRouterTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WifiSettingsEditorTest {
    @get:Rule val compose = createComposeRule()
    private val calls = mutableListOf<OperationRequest>()
    private val settings = WifiSettings(0, 0, "Original", true, false, 4, 11, 1, 0, "02:00:00:00:00:01", regDomain = 3)

    @Test fun editingIsValidatedAndPasswordVisibilityIsExplicit() {
        open()
        node("wifi-review").assertIsNotEnabled()
        node("wifi-password").performTextReplacement("Example-pass9")
        node("wifi-show-password").performClick()
        node("wifi-hide-password").assertIsDisplayed().performClick()
        node("wifi-channel").performScrollTo().performClick()
        node("wifi-channel-13").performScrollTo().performClick()
        node("wifi-review").assertIsEnabled().performClick()
        node("wifi-disconnect-warning").assertIsDisplayed()
        compose.onNodeWithText("Example-pass9", substring = true).assertDoesNotExist()
        compose.runOnIdle { assertTrue(calls.isEmpty()) }
    }

    @Test fun confirmationCancelThenApplyDispatchesOnlyOnce() {
        open()
        node("wifi-ssid").performTextReplacement("New network")
        node("wifi-password").performTextReplacement("Example-pass9")
        node("wifi-enabled").performClick()
        node("wifi-review").performClick()
        compose.onNodeWithText("Original", substring = true).assertIsDisplayed()
        compose.onNodeWithText("New network", substring = true).assertIsDisplayed()
        node("wifi-confirm-cancel").performClick()
        compose.runOnIdle { assertTrue(calls.isEmpty()) }
        node("wifi-review").performClick()
        node("wifi-confirm-apply").performClick()
        compose.runOnIdle { assertEquals("0", calls.single().fields["wlanEnabled"]) }
    }

    @Test fun closedGateAllowsReviewButNotApply() {
        open(canApply = false)
        node("wifi-password").performTextReplacement("Example-pass9")
        node("wifi-review").performClick()
        node("wifi-write-unavailable").assertIsDisplayed()
        node("wifi-confirm-apply").assertIsNotEnabled()
        compose.runOnIdle { assertTrue(calls.isEmpty()) }
    }

    @Test fun wifiInputStartsWithoutFocusAndReviewStaysVisibleWhileEditing() {
        open()
        val password = node("wifi-password")
        password.assertIsNotFocused().performScrollTo().performTouchInput { click() }
        password.assertIsFocused().assertIsDisplayed()
        node("wifi-review").assertIsDisplayed()
    }

    @Test fun currentPasswordIsFetchedOnlyOnOpenAndKeepsItsValueWhenOtherSettingsChange() {
        val secret = "Sample-Wifi9"
        val reads = mutableListOf<WifiSettings>()
        compose.setContent {
            NetisRouterTheme {
                WifiSettingsEditor(settings, true, loadPassword = { reads += it; secret }) { calls.add(it) }
            }
        }
        compose.runOnIdle { assertTrue(reads.isEmpty()) }
        node("wifi-edit").performClick()
        node("wifi-review").assertIsNotEnabled()
        node("wifi-ssid").performTextReplacement("New network")
        node("wifi-review").assertIsEnabled().performClick()
        compose.onNodeWithText(secret, substring = true).assertDoesNotExist()
        node("wifi-confirm-apply").performClick()
        compose.runOnIdle {
            assertEquals(listOf(settings), reads)
            assertEquals(secret, com.qusay.netiscontroller.data.router.Base64Codec.decodeUtf8(calls.single().fields["wpaPsk"]))
        }
    }

    private fun open(canApply: Boolean = true) {
        compose.setContent { NetisRouterTheme { WifiSettingsEditor(settings, canApply) { calls.add(it) } } }
        node("wifi-edit").performClick()
    }

    private fun node(tag: String) = compose.onNodeWithTag(tag)
}
