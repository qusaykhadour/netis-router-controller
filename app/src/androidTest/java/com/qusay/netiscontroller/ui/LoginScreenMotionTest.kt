package com.qusay.netiscontroller.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.qusay.netiscontroller.data.prefs.AppAppearance
import com.qusay.netiscontroller.data.prefs.AppLanguage
import com.qusay.netiscontroller.data.router.AuthState
import com.qusay.netiscontroller.data.router.RouterIdentity
import com.qusay.netiscontroller.ui.screens.LoginScreen
import com.qusay.netiscontroller.ui.theme.RouterPresentation
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LoginScreenMotionTest {
    @get:Rule val compose = createComposeRule()

    @Test fun splashHidesTheLoginFormBeforeRevealingIt() {
        compose.mainClock.autoAdvance = false
        open(AppLanguage.ENGLISH, showSplash = true)

        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("Admin password").assertDoesNotExist()
        compose.mainClock.advanceTimeBy(1_600)
        compose.onNodeWithText("Admin password").assertExists()
    }

    @Test fun passwordTitleIsCenteredInArabic() {
        open(AppLanguage.ARABIC)
        assertCentered("كلمة مرور الإدارة")
    }

    @Test fun passwordTitleIsCenteredInEnglish() {
        open(AppLanguage.ENGLISH)
        assertCentered("Admin password")
    }

    @Test fun successfulLoginFinishesOnlyAfterTheFormFades() {
        val auth = mutableStateOf<AuthState>(AuthState.LoggedOut)
        var exits = 0
        compose.mainClock.autoAdvance = false
        open(AppLanguage.ENGLISH, auth = { auth.value }, onExitFinished = { exits++ })
        compose.onNodeWithText("Admin password").assertExists()

        compose.runOnIdle {
            auth.value = AuthState.LoggedIn(
                RouterIdentity(
                    vender = "NETIS",
                    model = "Test",
                    version = "1",
                    deviceName = "Test",
                    axSupport = 0,
                    wl2gIdx = 0,
                    passwdRaw = "1",
                ),
                "192.168.1.1",
            )
        }
        compose.mainClock.advanceTimeBy(320)
        compose.onNodeWithText("Admin password").assertDoesNotExist()
        compose.runOnIdle { assertEquals(0, exits) }
        compose.mainClock.advanceTimeBy(920)
        compose.runOnIdle { assertEquals(1, exits) }
    }

    private fun open(
        language: AppLanguage,
        showSplash: Boolean = false,
        auth: () -> AuthState = { AuthState.LoggedOut },
        onExitFinished: () -> Unit = {},
    ) = compose.setContent {
        RouterPresentation(AppAppearance(language = language)) {
            LoginScreen(auth(), false, null, null, null, null, { _, _ -> }, {}, {},
                showSplash = showSplash, onExitFinished = onExitFinished)
        }
    }

    private fun assertCentered(title: String) {
        val root = compose.onRoot().fetchSemanticsNode().boundsInRoot.center.x
        val label = compose.onNodeWithText(title).performScrollTo().fetchSemanticsNode().boundsInRoot.center.x
        assertEquals(root, label, 1f)
    }
}
