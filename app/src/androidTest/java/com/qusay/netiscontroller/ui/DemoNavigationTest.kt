package com.qusay.netiscontroller.ui

import android.content.Context
import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.data.prefs.AppAppearance
import com.qusay.netiscontroller.data.prefs.AppLanguage
import com.qusay.netiscontroller.data.prefs.AppTheme
import com.qusay.netiscontroller.ui.demo.DemoStage
import com.qusay.netiscontroller.ui.screens.LanguageSyncOnStart
import com.qusay.netiscontroller.ui.screens.RouterAppContent
import com.qusay.netiscontroller.ui.theme.RouterPresentation
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DemoNavigationTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private lateinit var context: Context
    private fun text(id: Int) = rule.onNodeWithText(context.getString(id))
    private fun tab(id: Int) = rule.onNode(hasText(context.getString(id)) and
        SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
    private fun loginEntry() = text(R.string.login_try_demo).performScrollTo().assertIsDisplayed()
        .assertIsEnabled().assertHeightIsAtLeast(48.dp)
    private fun banner() {
        text(R.string.demo_banner).assertIsDisplayed()
        text(R.string.offline_banner).assertDoesNotExist()
        text(R.string.login_try_demo).assertDoesNotExist()
        rule.onNodeWithContentDescription(context.getString(R.string.dashboard_refresh)).assertDoesNotExist()
        text(R.string.demo_exit).assertIsDisplayed().assertIsEnabled()
            .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
    }
    private fun selected(id: Int) = rule.onNode(hasText(context.getString(id)) and isSelected()).assertIsDisplayed()
    private fun back() {
        rule.runOnIdle { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
    }
    private fun forbidden(): Nothing = error("Live dependency invoked in preview")

    private fun render(
        busy: Boolean = false,
        initial: DemoStage = DemoStage.LIVE,
        arabic: Boolean = false,
    ): StateRestorationTester {
        val appearance = if (arabic) AppAppearance(language = AppLanguage.ARABIC, theme = AppTheme.DARK)
            else AppAppearance(language = AppLanguage.ENGLISH, theme = AppTheme.LIGHT)
        context = rule.activity.createConfigurationContext(Configuration(rule.activity.resources.configuration).apply {
            setLocale(Locale.forLanguageTag(if (arabic) "ar" else "en"))
        })
        // Mode is owned outside the saveable tree, as it is by the activity ViewModel.
        var stage by mutableStateOf(initial)
        val restoration = StateRestorationTester(rule)
        restoration.setContent {
            RouterPresentation(appearance) {
                RouterAppContent(
                    uiState = AppUiState(isLoggingIn = busy),
                    appearance = appearance,
                    onLogin = { _, _ -> forbidden() }, onConnectHost = { forbidden() },
                    onManagedPasswordLogin = { _, _, _ -> forbidden() }, onPoll = { forbidden() },
                    onRetry = { forbidden() }, onLogout = { forbidden() },
                    speedTest = { forbidden() }, appUpdates = { forbidden() },
                    usageScreen = { forbidden() }, monitoringSettings = { forbidden() },
                    settingsExport = { forbidden() }, onExport = { _, _, _ -> forbidden() },
                    onToggleMacFilter = { forbidden() }, onThemeChange = { forbidden() },
                    onLanguageChange = { forbidden() }, demoStage = stage,
                    onTryDemo = { stage = DemoStage.ACTIVE }, onExitDemo = { stage = DemoStage.LIVE },
                )
            }
        }
        rule.mainClock.advanceTimeBy(2600)
        return restoration
    }

    @Test fun arabicDarkEntryGuestBlockedAndRestartStayReadOnly() {
        render(arabic = true)
        loginEntry().performClick()
        banner()
        selected(R.string.pulse_home)
        text(R.string.pulse_guest).performScrollTo().performClick()
        rule.onNodeWithText("Cedar-Guest").performScrollTo().assertIsDisplayed()
        rule.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        banner()
        back()
        text(R.string.pulse_block).performScrollTo().performClick()
        rule.onNodeWithText("02:00:5e:00:53:14").performScrollTo().assertIsDisplayed()
        text(R.string.unblock_device).assertDoesNotExist()
        back()
        text(R.string.pulse_restart).performScrollTo().performClick()
        text(R.string.demo_tools_notice).performScrollTo().assertIsDisplayed()
        text(R.string.tools_reboot).assertDoesNotExist()
        banner()
        tab(R.string.pulse_system).performClick()
        text(R.string.demo_settings_notice).assertExists()
        text(R.string.settings_privacy_policy).assertDoesNotExist()
        text(R.string.logout).performScrollTo().performClick()
        loginEntry()
    }

    @Test fun networkShortcutsAndOverviewShowTheRequestedReadOnlyCards() {
        render(initial = DemoStage.ACTIVE)
        text(R.string.pulse_lan).performScrollTo().performClick()
        banner()
        text(R.string.label_dhcp_range).performScrollTo().assertIsDisplayed()
        text(R.string.wan_ip).assertDoesNotExist()
        rule.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        back()
        text(R.string.pulse_wan).performScrollTo().performClick()
        text(R.string.wan_ip).performScrollTo().assertIsDisplayed()
        text(R.string.label_dhcp_range).assertDoesNotExist()
        tab(R.string.pulse_network).performClick()
        text(R.string.wan_ip).assertExists()
        text(R.string.label_dhcp_range).assertExists()
        text(R.string.label_ntp_server).assertExists()
    }

    @Test fun applicationChildrenRetainSelectionAndBackPopsBeforeExiting() {
        render(initial = DemoStage.ACTIVE)
        tab(R.string.pulse_apps).performClick()
        for (id in listOf(R.string.pulse_per_device, R.string.pulse_blacklist)) {
            text(id).performScrollTo().performClick()
            selected(R.string.pulse_apps)
            banner()
            back()
            text(R.string.usage).assertExists()
        }
        back()
        selected(R.string.pulse_home)
        back()
        rule.mainClock.advanceTimeBy(2_600) // This fixture skipped the first live splash.
        loginEntry()
        text(R.string.demo_banner).assertDoesNotExist()
    }

    @Test fun backWhileEnteringRequestsWithdrawalWithoutShowingSample() {
        render(initial = DemoStage.ENTERING)
        text(R.string.demo_banner).assertDoesNotExist()
        text(R.string.login_try_demo).assertDoesNotExist()
        back()
        rule.mainClock.advanceTimeBy(2_600)
        loginEntry()
        text(R.string.demo_speed_notice).assertDoesNotExist()
    }

    @Test fun previewRecreationAndExitDiscardSearchAndNestedRoutes() {
        val restoration = render(initial = DemoStage.ACTIVE)
        repeat(2) { pass ->
            text(R.string.pulse_clients).performScrollTo().performClick()
            rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasSetTextAction())
            rule.onNode(hasSetTextAction()).performTextInput("tablet")
            rule.onNode(hasSetTextAction() and hasText("tablet")).assertExists()
            if (pass == 0) restoration.emulateSavedInstanceStateRestore() else {
                text(R.string.demo_exit).performClick()
                rule.mainClock.advanceTimeBy(2_600)
                loginEntry().performClick()
            }
            banner()
            selected(R.string.pulse_home)
            text(R.string.pulse_clients).performScrollTo().performClick()
            rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasSetTextAction())
            rule.onNode(hasSetTextAction() and hasText("tablet")).assertDoesNotExist()
            rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Studio-PC"))
            back()
        }
    }

    @Test fun onlyGenuineLiveStartsSyncLanguageNotPreviewExit() {
        var live by mutableStateOf(true)
        var syncs = 0
        rule.setContent { LanguageSyncOnStart(live) { syncs++ } }
        rule.runOnIdle { assertEquals(1, syncs); live = false }
        rule.waitForIdle()
        val scenario = rule.activityRule.scenario
        scenario.moveToState(Lifecycle.State.CREATED).moveToState(Lifecycle.State.RESUMED)
        rule.runOnIdle { assertEquals(1, syncs); live = true }
        rule.runOnIdle { assertEquals(1, syncs) }
        scenario.moveToState(Lifecycle.State.CREATED).moveToState(Lifecycle.State.RESUMED)
        rule.runOnIdle { assertEquals(2, syncs) }
    }

    @Test fun realLoginDisablesPreview() {
        render(busy = true)
        text(R.string.login_try_demo).assertIsNotEnabled()
    }

    @Test fun previewNavigatesWithoutLiveSlotsAndBothExitsResetTheStack() {
        render()
        loginEntry().performClick()
        banner()
        text(R.string.demo_speed_notice).assertExists()
        tab(R.string.pulse_apps).performClick()
        text(R.string.usage).performScrollTo().performClick()
        banner()
        text(R.string.demo_usage_notice).assertExists()
        text(R.string.usage_select_billing_cycle).assertDoesNotExist()
        rule.onNodeWithContentDescription(context.getString(R.string.usage_chart_description)).assertExists()
        val firstDay = rule.onNodeWithText("2026-12-25")
        firstDay.assertExists()
        text(R.string.demo_usage_today).performScrollTo().performClick()
        firstDay.assertDoesNotExist()
        text(R.string.usage_range_7).performClick()
        firstDay.assertExists()
        tab(R.string.pulse_system).performClick()
        banner()
        rule.onAllNodesWithText(context.getString(R.string.settings_privacy_policy)).assertCountEquals(0)
        text(R.string.settings_router_info).performScrollTo().performClick()
        rule.onNodeWithText("WF2409E-V4.0.1.4296").assertExists()
        banner()
        text(R.string.demo_exit).performClick()
        loginEntry().performClick()
        text(R.string.demo_speed_notice).assertExists()
        tab(R.string.pulse_system).performClick()
        text(R.string.logout).performScrollTo().performClick()
        text(R.string.login_try_demo).assertIsEnabled()
        rule.onAllNodesWithText(context.getString(R.string.demo_banner)).assertCountEquals(0)
    }

    @Test fun wirelessLimitsAndToolsShowSamplesInsteadOfEditors() {
        render()
        loginEntry().performClick()
        text(R.string.pulse_wifi).performScrollTo().performClick()
        banner()
        rule.onNodeWithText("Cedar-Guest").assertExists()
        rule.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        tab(R.string.pulse_apps).performClick()
        text(R.string.pulse_limits).performScrollTo().performClick()
        text(R.string.pulse_per_device).performScrollTo().performClick()
        rule.onNodeWithText("Studio-PC").assertExists()
        rule.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        tab(R.string.pulse_system).performClick()
        text(R.string.tools_title).performScrollTo().performClick()
        banner()
        text(R.string.demo_tools_notice).assertExists()
        rule.onAllNodesWithText(context.getString(R.string.tools_reboot)).assertCountEquals(0)
    }

    @Test fun sampleSearchAndDetailsHaveNoManagementActions() {
        render()
        loginEntry().performClick()
        text(R.string.pulse_clients).performScrollTo().performClick()
        banner()
        rule.onNodeWithText("WF2409E").assertExists()
        val list = rule.onNode(hasScrollToIndexAction())
        list.performScrollToNode(hasSetTextAction())
        rule.onNode(hasSetTextAction()).performTextInput("tablet")
        list.performScrollToNode(hasText("Guest-Tablet"))
        rule.onNodeWithText("Guest-Tablet").performClick()
        banner()
        text(R.string.demo_device_notice).assertExists()
        text(R.string.demo_blocked).assertExists()
        text(R.string.mac_address).assertExists()
        for (id in listOf(R.string.edit_device, R.string.block_device, R.string.unblock_device)) {
            rule.onAllNodesWithText(context.getString(id)).assertCountEquals(0)
        }
        text(R.string.demo_exit).performClick()
        text(R.string.login_try_demo).assertIsEnabled()
    }
}
