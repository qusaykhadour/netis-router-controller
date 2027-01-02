package com.qusay.netiscontroller.ui

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.widget.EditText
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.unit.dp
import androidx.core.view.descendants
import android.view.ViewGroup
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.data.router.AuthState
import com.qusay.netiscontroller.data.router.RouterIdentity
import com.qusay.netiscontroller.domain.model.ConnectionStatus
import com.qusay.netiscontroller.domain.model.DashboardSnapshot
import com.qusay.netiscontroller.domain.model.RefreshResult
import com.qusay.netiscontroller.domain.model.RouterRepositoryState
import com.qusay.netiscontroller.ui.screens.RouterAppContent
import com.qusay.netiscontroller.ui.screens.settings.SettingsScreen
import com.qusay.netiscontroller.ui.theme.NetisRouterTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RouterAppContentTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val context: Context get() = composeRule.activity
    private fun tab(id: Int) = hasText(context.getString(id)) and
        SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    // The password input is a native AndroidView, not a Compose text field.
    private fun fields() = (composeRule.activity.window.decorView as ViewGroup)
        .descendants.filterIsInstance<EditText>().toList()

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
                    onConnectHost = { error("Unexpected host change") },
                    onRetry = onRetry,
                    onLogout = onLogout,
                    onPoll = { RefreshResult.Busy },
                    onTryDemo = { error("Unexpected preview entry") },
                    settingsExport = {},
                )
            }
        }
        // Cover the initial splash and either the form reveal or signed-in transition.
        composeRule.mainClock.advanceTimeBy(2_600)
        composeRule.waitForIdle()
    }

    @Test
    fun loggedOutShowsOnlyPasswordFieldAndDisabledLogin() {
        setContent(AppUiState(auth = AuthState.LoggedOut))

        composeRule.runOnIdle {
            val field = fields().single()
            assertEquals(context.getString(R.string.pulse_password), field.hint.toString())
            assertTrue(field.text.isNullOrEmpty())
        }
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

        val model = context.getString(R.string.router_brand_model, "WF2409E")
        composeRule.onNodeWithText("$model  ·  192.168.1.1").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("WF2409E  /  WF2409E-V4.0.1.4296").performScrollTo().assertIsDisplayed()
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
        ).performScrollTo().assertIsDisplayed()
        composeRule.runOnIdle { assertTrue(fields().isEmpty()) }
        composeRule.onNodeWithText(context.getString(R.string.login_try_demo)).assertIsEnabled()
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
        login.performScrollTo().assertIsNotEnabled()
        login.performTouchInput { click() }
        composeRule.onRoot().performTouchInput { click(percentOffset(0.02f, 0.5f)) }
        composeRule.runOnIdle { fields().single().setText("   ") }
        login.assertIsNotEnabled()
        composeRule.runOnIdle { fields().single().setText("synthetic") }
        login.assertIsEnabled()

        composeRule.onNodeWithText(context.getString(R.string.pulse_welcome))
            .performScrollTo().performTouchInput { click() }
        composeRule.onNodeWithContentDescription(context.getString(R.string.login_show_password))
            .performScrollTo().performClick()
        composeRule.onNodeWithContentDescription(context.getString(R.string.login_hide_password)).performClick()
        composeRule.onRoot().performTouchInput { click(percentOffset(0.02f, 0.5f)) }
        composeRule.runOnIdle { assertTrue(calls.isEmpty()) }

        login.performScrollTo().performTouchInput { click() }
        composeRule.runOnIdle { assertEquals(listOf("synthetic" to false), calls) }
    }

    @Test
    fun loggedInShowsFourTabsAndNormalLogoutDoesNotRequestDeletion() {
        val logoutRequests = mutableListOf<Boolean>()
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
            onLogout = { logoutRequests += it },
        )

        composeRule.onNode(tab(R.string.pulse_home) and isSelected()).assertIsDisplayed()
        composeRule.onNode(tab(R.string.pulse_network)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.router_brand_model, "WF2409E")).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.pulse_wifi)).performScrollTo().assertIsDisplayed()
        composeRule.onNode(tab(R.string.pulse_apps)).performClick()
        composeRule.onNodeWithText(context.getString(R.string.usage)).performScrollTo().performClick()
        composeRule.onNode(tab(R.string.pulse_apps) and isSelected()).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.usage_title)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.usage_estimate_banner)).performScrollTo().assertIsDisplayed()

        composeRule.onNode(tab(R.string.pulse_system)).performClick()
        composeRule.onNode(tab(R.string.pulse_system) and isSelected()).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.demo_banner)).assertDoesNotExist()
        composeRule.onNodeWithText(context.getString(R.string.settings_privacy_policy))
            .performScrollTo().assertIsDisplayed().assertIsEnabled()
        composeRule.onNodeWithText(context.getString(R.string.settings_logout_forget)).assertDoesNotExist()
        composeRule.onNodeWithText(context.getString(R.string.logout)).performScrollTo().performClick()
        composeRule.runOnIdle { assertEquals(listOf(false), logoutRequests) }
    }

    @Test
    fun aboutPrivacyButtonOpensOnlyThePublicPolicyOnTap() {
        val launches = mutableListOf<Intent>()
        val capture = object : ContextWrapper(context) {
            override fun startActivity(intent: Intent) { launches += intent }
        }
        composeRule.setContent {
            CompositionLocalProvider(LocalContext provides capture) {
                NetisRouterTheme {
                    SettingsScreen(onOpenRouterInfo = {}, onLogout = {}, exportSection = {})
                }
            }
        }
        val button = hasText(context.getString(R.string.settings_privacy_policy)) and
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)
        val row = composeRule.onNode(button).performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeRule.runOnIdle { assertTrue(launches.isEmpty()) }
        row.performClick()
        composeRule.runOnIdle {
            val intent = launches.single()
            assertEquals(Intent.ACTION_VIEW, intent.action)
            assertEquals("https://qusaykhadour.github.io/netis-router-controller/privacy.html", intent.dataString)
            assertTrue(intent.hasCategory(Intent.CATEGORY_BROWSABLE))
            assertEquals("https", intent.selector?.scheme)
            assertTrue(intent.extras == null)
        }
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

        composeRule.onNodeWithText(context.getString(R.string.offline_banner)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.pulse_clients)).performScrollTo().performClick()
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
