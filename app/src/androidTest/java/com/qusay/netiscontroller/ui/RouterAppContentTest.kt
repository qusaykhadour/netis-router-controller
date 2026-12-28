package com.qusay.netiscontroller.ui

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.data.router.AuthState
import com.qusay.netiscontroller.data.router.RouterIdentity
import com.qusay.netiscontroller.domain.model.ConnectionStatus
import com.qusay.netiscontroller.domain.model.DashboardSnapshot
import com.qusay.netiscontroller.domain.model.RefreshResult
import com.qusay.netiscontroller.domain.model.RouterRepositoryState
import com.qusay.netiscontroller.ui.screens.RouterAppContent
import com.qusay.netiscontroller.ui.theme.NetisRouterTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RouterAppContentTest {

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

    private fun setContent(
        uiState: AppUiState,
        onLogin: (String, Boolean) -> Unit = { _, _ -> },
        onLogout: (Boolean) -> Unit = {},
        onRetry: () -> Unit = {},
    ) {
        composeRule.setContent {
            NetisRouterTheme {
                RouterAppContent(
                    uiState = uiState,
                    onLogin = onLogin,
                    onConnectHost = {},
                    onRetry = onRetry,
                    onLogout = onLogout,
                    onPoll = { RefreshResult.Busy },
                )
            }
        }
    }

    @Test
    fun loggedOutShowsOnlyPasswordFieldAndDisabledLogin() {
        setContent(AppUiState(auth = AuthState.LoggedOut))

        composeRule.onAllNodes(hasSetTextAction()).assertCountEquals(1)
        composeRule.onAllNodesWithText("Username").assertCountEquals(0)
        composeRule.onAllNodesWithText("اسم المستخدم").assertCountEquals(0)
        composeRule.onAllNodesWithText("192.168.1.1").assertCountEquals(0)
        composeRule.onNodeWithText(context.getString(R.string.login)).assertIsNotEnabled()
    }

    @Test
    fun loginShowsDetectedRouterIdentity() {
        setContent(
            AppUiState(
                auth = AuthState.LoggedOut,
                detectedHost = "192.168.1.1",
                detectedModel = "WF2409E",
                detectedVersion = "WF2409E-V4.0.1.4296",
            ),
        )

        composeRule.onNodeWithText(context.getString(R.string.login_detected_host, "192.168.1.1"))
            .assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.login_detected_model, "WF2409E"))
            .assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.login_detected_version, "WF2409E-V4.0.1.4296"))
            .assertIsDisplayed()
    }

    @Test
    fun needsInitialPasswordShowsGuidanceAndSendsNoRequest() {
        var loginCalls = 0
        var retries = 0
        setContent(
            AppUiState(
                auth = AuthState.NeedsInitialPassword("192.168.1.1", identity),
            ),
            onLogin = { _, _ -> loginCalls++ },
            onRetry = { retries++ },
        )

        composeRule.onNodeWithText(
            context.getString(R.string.initial_password_message, "192.168.1.1"),
        ).assertIsDisplayed()
        composeRule.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        composeRule.runOnIdle { assertEquals(0, retries) }
        composeRule.onNodeWithText(context.getString(R.string.retry)).performClick()
        composeRule.runOnIdle {
            assertEquals(1, retries)
            assertEquals(0, loginCalls)
        }
    }

    @Test
    fun tapsOutsideLoginDoNotSubmitAndOnlyExplicitButtonInvokesLogin() {
        val calls = mutableListOf<Pair<String, Boolean>>()
        setContent(
            AppUiState(auth = AuthState.LoggedOut, detectedHost = "192.168.1.1"),
            onLogin = { password, remember -> calls += password to remember },
        )

        val login = composeRule.onNodeWithText(context.getString(R.string.login))
        login.assertIsNotEnabled()
        login.performTouchInput { click() }
        composeRule.onRoot().performTouchInput { click(percentOffset(0.02f, 0.5f)) }
        composeRule.onNode(hasSetTextAction()).performTextReplacement("   ")
        login.assertIsNotEnabled()
        composeRule.onNode(hasSetTextAction()).performTextReplacement("test-pass")
        login.assertIsEnabled()

        composeRule.onNodeWithText(context.getString(R.string.app_name)).performTouchInput { click() }
        composeRule.onNodeWithText(context.getString(R.string.login_detected_host, "192.168.1.1"))
            .performTouchInput { click() }
        composeRule.onNode(isToggleable()).performTouchInput { click() }
        composeRule.onRoot().performTouchInput { click(percentOffset(0.02f, 0.5f)) }
        composeRule.runOnIdle { assertTrue(calls.isEmpty()) }

        login.performTouchInput { click() }
        composeRule.runOnIdle { assertEquals(listOf("test-pass" to false), calls) }
    }

    @Test
    fun loggedInShowsThreeTabsDashboardAndSwitchesScreens() {
        val snapshot = DashboardSnapshot(
            model = "WF2409E",
            version = "WF2409E-V4.0.1.4296",
            cpuPercent = 14,
            memPercent = 56,
        )
        setContent(
            AppUiState(
                auth = AuthState.LoggedIn(identity, "192.168.1.1"),
                repository = RouterRepositoryState(
                    connection = ConnectionStatus.CONNECTED,
                    dashboard = snapshot,
                    dashboardUpdatedAt = 1_000L,
                ),
            ),
        )

        // The dashboard can also have a Devices heading. Check the selected tab.
        composeRule.onNode(hasText(context.getString(R.string.devices)) and isSelected()).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.usage)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.settings)).assertIsDisplayed()
        composeRule.onNodeWithText("WF2409E").assertIsDisplayed()

        composeRule.onNodeWithText(context.getString(R.string.wifi_settings)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.usage_title)).performClick()
        composeRule.onNodeWithText(context.getString(R.string.usage_title)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.usage_estimate_banner)).assertIsDisplayed()

        composeRule.onNodeWithText(context.getString(R.string.settings)).performClick()
        composeRule.onNodeWithText(context.getString(R.string.settings_logout_forget)).assertIsDisplayed()
    }

    @Test
    fun partialSnapshotShowsUnavailableAndOfflineKeepsDataWithWarning() {
        val partial = DashboardSnapshot(model = "WF2409E")
        setContent(
            AppUiState(
                auth = AuthState.LoggedIn(identity, "192.168.1.1"),
                repository = RouterRepositoryState(
                    connection = ConnectionStatus.OFFLINE,
                    dashboard = partial,
                    dashboardUpdatedAt = 1_000L,
                ),
            ),
        )

        val unavailable = composeRule.onAllNodesWithText(context.getString(R.string.unavailable))
            .fetchSemanticsNodes()
        assertTrue(unavailable.isNotEmpty())
        composeRule.onAllNodesWithText("0%").assertCountEquals(0)
        composeRule.onAllNodesWithText("0 B/s").assertCountEquals(0)
        val warnings = composeRule.onAllNodesWithText(context.getString(R.string.stale_warning))
            .fetchSemanticsNodes()
        assertTrue(warnings.isNotEmpty())
        composeRule.onNodeWithText("WF2409E").assertIsDisplayed()
    }
}
