package com.qusay.netiscontroller.ui

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.data.operations.DiagnosticLine
import com.qusay.netiscontroller.data.operations.DiagnosticMode
import com.qusay.netiscontroller.ui.screens.tools.RouterToolsContent
import com.qusay.netiscontroller.ui.screens.tools.RouterToolsState
import com.qusay.netiscontroller.ui.theme.NetisRouterTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RouterToolsContentTest {
    @get:Rule val compose = createComposeRule()
    private var rebootCount = 0
    private var clearCount = 0
    private val starts = mutableListOf<Pair<String, DiagnosticMode>>()

    @Test fun closedGateAllowsReviewButCannotDispatch() {
        open(RouterToolsState(canWrite = false))
        val context = ApplicationProvider.getApplicationContext<Context>()
        compose.onNodeWithText(context.getString(R.string.tools_locked)).assertDoesNotExist()
        node("tools-start").assertIsNotEnabled()
        node("tools-reboot-review").performScrollTo().performClick()
        node("tools-reboot-warning").assertIsDisplayed()
        node("tools-reboot-confirm").assertIsNotEnabled()
        node("tools-reboot-cancel").performClick()
        compose.runOnIdle { assertEquals(0, rebootCount) }
    }

    @Test fun primaryControlsAreOnTheRightInRtl() {
        open(RouterToolsState(canWrite = false), LayoutDirection.Rtl)
        assertTrue(centerX("tools-ping") > centerX("tools-tracert"))
        assertTrue(centerX("tools-start") > centerX("tools-stop"))
    }

    @Test fun primaryControlsAreOnTheLeftInLtr() {
        open(RouterToolsState(canWrite = false), LayoutDirection.Ltr)
        assertTrue(centerX("tools-ping") < centerX("tools-tracert"))
        assertTrue(centerX("tools-start") < centerX("tools-stop"))
    }

    @Test fun onlyExplicitRebootConfirmationDispatchesOnce() {
        open(RouterToolsState(canWrite = true))
        node("tools-reboot-review").performScrollTo().performClick()
        node("tools-reboot-cancel").performClick()
        compose.runOnIdle { assertEquals(0, rebootCount) }
        node("tools-reboot-review").performScrollTo().performClick()
        node("tools-reboot-confirm").performClick()
        compose.runOnIdle { assertEquals(1, rebootCount) }
    }

    @Test fun selectsTraceAndOnlyStartsWithValidTarget() {
        open(RouterToolsState(canWrite = true))
        node("tools-start").assertIsNotEnabled()
        node("tools-tracert").performClick()
        node("tools-target").performTextReplacement("example.test")
        node("tools-start").performScrollTo().assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(listOf("example.test" to DiagnosticMode.Tracert), starts) }
    }

    @Test fun populatedOutputEnablesCopyAndClearAndShowsCountdown() {
        open(RouterToolsState(canWrite = true, rebootSeconds = 90, busy = true, lines = listOf(DiagnosticLine("time=12 ms", 12.0))))
        node("tools-copy").performScrollTo().assertIsEnabled()
        node("tools-latency").performScrollTo().assertIsDisplayed()
        node("tools-clear").performScrollTo().performClick()
        node("tools-reboot-countdown").performScrollTo().assertIsDisplayed()
        compose.runOnIdle { assertEquals(1, clearCount) }
    }

    private fun open(state: RouterToolsState, direction: LayoutDirection = LayoutDirection.Ltr) = compose.setContent {
        NetisRouterTheme {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                RouterToolsContent(state, {}, { target, mode -> starts += target to mode }, {}, { rebootCount++ }, { clearCount++ })
            }
        }
    }

    private fun centerX(tag: String): Float = node(tag).performScrollTo().fetchSemanticsNode().boundsInRoot.center.x
    private fun node(tag: String) = compose.onNodeWithTag(tag)
}
