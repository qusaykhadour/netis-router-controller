package com.qusay.netiscontroller.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.qusay.netiscontroller.data.prefs.AppAppearance
import com.qusay.netiscontroller.data.prefs.AppLanguage
import com.qusay.netiscontroller.ui.screens.settings.ApplicationCards
import com.qusay.netiscontroller.ui.screens.settings.SystemCards
import com.qusay.netiscontroller.ui.theme.RouterPresentation
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PulseAccordionTest {
    @get:Rule val compose = createComposeRule()

    @Test fun systemClosesThePreviousCard() =
        checkAccordion("Change admin password", "Ping watchdog") { SystemCards() }

    @Test fun applicationsClosesThePreviousCard() =
        checkAccordion("Port forwarding · Virtual Server", "Dynamic DNS · DDNS") { ApplicationCards {} }

    private fun checkAccordion(first: String, second: String, cards: @Composable () -> Unit) {
        compose.setContent {
            RouterPresentation(AppAppearance(language = AppLanguage.ENGLISH)) {
                Column(Modifier.verticalScroll(rememberScrollState())) { cards() }
            }
        }
        val expanded = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Expanded")
        val collapsed = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Collapsed")
        val firstCard = compose.onNode(hasText(first) and hasClickAction())
        val secondCard = compose.onNode(hasText(second) and hasClickAction())
        firstCard.performScrollTo().performClick().assert(expanded)
        secondCard.performScrollTo().performClick().assert(expanded)
        firstCard.assert(collapsed)
        secondCard.performScrollTo().performClick().assert(collapsed)
    }
}
