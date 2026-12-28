package com.qusay.netiscontroller.ui

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.data.local.UsageBucketEntity
import com.qusay.netiscontroller.domain.usage.DailyUsage
import com.qusay.netiscontroller.domain.usage.DateRange
import com.qusay.netiscontroller.domain.usage.UsageSummary
import com.qusay.netiscontroller.ui.screens.usage.UsageContent
import com.qusay.netiscontroller.ui.screens.usage.UsageRangeOption
import com.qusay.netiscontroller.ui.screens.usage.UsageUiState
import com.qusay.netiscontroller.ui.theme.NetisRouterTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class UsageScreenContentTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()

    private val range = DateRange(startInclusive = 0L, endExclusive = 2 * 86_400_000L)

    private val dataState = UsageUiState(
        selected = UsageRangeOption.LAST_7,
        range = range,
        summary = UsageSummary(
            startInclusive = 0L,
            endExclusive = 2 * 86_400_000L,
            estimatedBytes = 2_048L,
            secondsCovered = 3_600L,
            coverageRatio = 0.04,
            buckets = listOf(UsageBucketEntity(0L, 3_600L, 2_048L, 2)),
        ),
        daily = listOf(
            DailyUsage(LocalDate.of(2026, 1, 1), 2_048L, 3_600L, 0.04),
            DailyUsage(LocalDate.of(2026, 1, 2), null, 0L, 0.0),
        ),
        billingCycleStartDay = 1,
        lastSampleAt = 1_700_000_000_000L,
        customStartEpochDay = null,
        customEndEpochDay = null,
    )

    private val noSamplesState = UsageUiState(
        selected = UsageRangeOption.LAST_30,
        range = range,
        summary = UsageSummary(
            startInclusive = 0L,
            endExclusive = range.endExclusive,
            estimatedBytes = 0L,
            secondsCovered = 0L,
            coverageRatio = 0.0,
            buckets = emptyList(),
        ),
        daily = emptyList(),
        billingCycleStartDay = 1,
        lastSampleAt = null,
        customStartEpochDay = null,
        customEndEpochDay = null,
    )

    private fun setContent(
        state: UsageUiState,
        onSelect: (UsageRangeOption) -> Unit = {},
        onCustomRange: (Long, Long) -> Unit = { _, _ -> },
        onBillingDay: (Int) -> Unit = {},
    ) {
        composeRule.setContent {
            NetisRouterTheme {
                UsageContent(
                    state = state,
                    onSelect = onSelect,
                    onCustomRange = onCustomRange,
                    onBillingDay = onBillingDay,
                )
            }
        }
    }

    @Test
    fun bannerAndAllRangeOptionsAreDisplayed() {
        setContent(dataState)

        composeRule.onNodeWithText(context.getString(R.string.usage_estimate_banner)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.usage_range_7)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.usage_range_30)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.usage_range_60)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.usage_range_cycle)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.usage_range_custom)).assertIsDisplayed()
    }

    @Test
    fun dayWithoutDataShowsNoDataAndNotZero() {
        setContent(dataState)

        val noData = composeRule.onAllNodesWithText(context.getString(R.string.usage_no_data_day))
            .fetchSemanticsNodes()
        assertTrue(noData.isNotEmpty())
        val withData = composeRule.onAllNodesWithText("2.0 KB").fetchSemanticsNodes()
        assertTrue(withData.isNotEmpty())
        composeRule.onAllNodesWithText("0 B").assertCountEquals(0)
    }

    @Test
    fun noSamplesShowsHonestExplanationWithoutChartOrZeroNumbers() {
        setContent(noSamplesState)

        val explanation = composeRule.onAllNodesWithText(context.getString(R.string.usage_no_samples))
            .fetchSemanticsNodes()
        assertTrue(explanation.isNotEmpty())
        composeRule.onAllNodesWithTag("usage_chart").assertCountEquals(0)
        composeRule.onAllNodesWithText("0 B").assertCountEquals(0)
        composeRule.onAllNodesWithText("0%").assertCountEquals(0)
    }

    @Test
    fun chartIsRenderedWhenDataExists() {
        setContent(dataState)

        composeRule.onNodeWithTag("usage_chart").assertExists()
    }

    @Test
    fun billingCycleDialogCallsOnBillingDayWithValidDayOnly() {
        var received: Int? = null
        setContent(dataState, onBillingDay = { received = it })

        composeRule.onNodeWithText(context.getString(R.string.usage_select_billing_cycle)).performClick()
        composeRule.onNode(hasSetTextAction()).performTextInput("15")
        composeRule.onNodeWithText(context.getString(R.string.apply)).performClick()
        composeRule.waitForIdle()
        assertEquals(15, received)

        composeRule.onNodeWithText(context.getString(R.string.usage_select_billing_cycle)).performClick()
        composeRule.onNode(hasSetTextAction()).performTextInput("32")
        composeRule.onNodeWithText(context.getString(R.string.apply)).performClick()
        composeRule.waitForIdle()
        assertEquals(15, received)
        composeRule.onNodeWithText(context.getString(R.string.usage_billing_cycle_invalid)).assertExists()
    }
}
