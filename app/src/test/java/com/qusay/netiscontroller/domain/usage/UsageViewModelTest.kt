package com.qusay.netiscontroller.domain.usage

import androidx.lifecycle.viewModelScope
import com.qusay.netiscontroller.data.local.UsageBucketEntity
import com.qusay.netiscontroller.data.prefs.RouterPreferences
import com.qusay.netiscontroller.data.repository.FakeUsageStore
import com.qusay.netiscontroller.data.repository.UsageRepository
import com.qusay.netiscontroller.testutil.InMemoryPreferencesDataStore
import com.qusay.netiscontroller.ui.screens.usage.CustomDateDraft
import com.qusay.netiscontroller.ui.screens.usage.UsageDisplay
import com.qusay.netiscontroller.ui.screens.usage.UsageRangeOption
import com.qusay.netiscontroller.ui.screens.usage.UsageUiState
import com.qusay.netiscontroller.ui.screens.usage.UsageViewModel
import com.qusay.netiscontroller.ui.screens.usage.pickerEpochDay
import com.qusay.netiscontroller.util.Clock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class UsageViewModelTest {

    private val utc = ZoneOffset.UTC
    private val fixedNow = Instant.parse("2026-01-15T12:00:00Z").toEpochMilli()
    private var now = fixedNow
    private val clock = Clock { now }
    private val dispatcher = UnconfinedTestDispatcher()
    private lateinit var store: FakeUsageStore
    private lateinit var prefs: RouterPreferences
    private lateinit var repo: UsageRepository
    private lateinit var viewModel: UsageViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        store = FakeUsageStore()
        prefs = RouterPreferences(InMemoryPreferencesDataStore())
        repo = UsageRepository(store, clock, utc, prefs)
        viewModel = UsageViewModel(repo, prefs, clock, utc)
    }

    @After
    fun tearDown() {
        viewModel.viewModelScope.cancel()
        Dispatchers.resetMain()
    }

    private fun dayStart(date: String): Long =
        LocalDate.parse(date).atStartOfDay(utc).toInstant().toEpochMilli()

    private suspend fun await(predicate: (UsageUiState) -> Boolean): UsageUiState =
        withTimeout(2_000) { viewModel.uiState.first(predicate) }

    private fun advanceClock(millis: Long) {
        now += millis
        dispatcher.scheduler.advanceTimeBy(millis)
        dispatcher.scheduler.runCurrent()
    }

    @Test
    fun retainedRelativeQueriesRollAtMidnightWithMatchingSummaryAndExport() {
        viewModel.viewModelScope.launch { viewModel.refreshWhileResumed() }
        for ((option, count) in listOf(UsageRangeOption.LAST_7 to 7, UsageRangeOption.LAST_30 to 30, UsageRangeOption.LAST_60 to 60)) {
            viewModel.select(option)
            val midnight = viewModel.uiState.value.range.endExclusive
            advanceClock(midnight - now)
            val state = viewModel.uiState.value
            assertEquals(midnight + 86_400_000L, state.range.endExclusive)
            assertEquals(midnight - (count - 1) * 86_400_000L, state.range.startInclusive)
            assertEquals(count, state.daily.size)
            assertEquals(state.range, state.exportRange)
            assertEquals(state.range.startInclusive, state.summary!!.startInclusive)
            assertEquals(state.range.endExclusive, state.summary!!.endExclusive)
        }
    }

    @Test
    fun billingRollsWhileVisibleAndCatchesUpAfterPauseWithoutMovingCustom() {
        viewModel.setBillingCycleStartDay(16)
        viewModel.select(UsageRangeOption.CURRENT_CYCLE)
        val visible = viewModel.viewModelScope.launch { viewModel.refreshWhileResumed() }
        advanceClock(dayStart("2026-01-16") - now)
        assertEquals(dayStart("2026-01-16"), viewModel.uiState.value.range.startInclusive)
        visible.cancel()
        now = dayStart("2026-03-17")
        viewModel.viewModelScope.launch { viewModel.refreshWhileResumed() }
        assertEquals(dayStart("2026-03-16"), viewModel.uiState.value.range.startInclusive)
        assertEquals(dayStart("2026-04-16"), viewModel.uiState.value.exportRange?.endExclusive)
        viewModel.setCustomRange(10L, 12L)
        val custom = viewModel.uiState.value
        advanceClock(86_400_000L)
        assertEquals(custom, viewModel.uiState.value)
    }

    @Test
    fun localMidnightUsesShortAndLongDstDaysRatherThanFixedTimers() {
        val zone = ZoneId.of("America/New_York")
        for ((date, hours) in listOf("2026-03-08" to 23, "2026-11-01" to 25)) {
            val today = LocalDate.parse(date)
            now = today.atStartOfDay(zone).toInstant().toEpochMilli()
            val vm = UsageViewModel(repo, prefs, clock, zone)
            try {
                vm.viewModelScope.launch { vm.refreshWhileResumed() }
                advanceClock(hours * 3_600_000L - 1)
                assertEquals(today, vm.uiState.value.daily.last().date)
                advanceClock(1)
                assertEquals(today.plusDays(1), vm.uiState.value.daily.last().date)
                vm.setCustomRange(today.toEpochDay(), today.toEpochDay())
                val range = requireNotNull(vm.uiState.value.exportRange)
                assertEquals(hours * 3_600_000L, range.endExclusive - range.startInclusive)
            } finally { vm.viewModelScope.cancel() }
        }
    }

    @Test
    fun cancellingEitherStageAndRestoredDraftNeverChangesSevenDaySelection() {
        viewModel.select(UsageRangeOption.LAST_7)
        val before = viewModel.uiState.value
        viewModel.select(UsageRangeOption.CUSTOM)
        val draft = CustomDateDraft()
        draft.begin()
        draft.dismiss()
        assertFalse(draft.open)
        assertEquals(before, viewModel.uiState.value)
        draft.begin()
        draft.pickStart(42L)
        val restored = CustomDateDraft(draft.open, draft.start, draft.invalid)
        assertEquals(42L, restored.start)
        restored.dismiss()
        restored.pickEnd(43L, viewModel::setCustomRange)
        assertNull(restored.start)
        assertEquals(before, viewModel.uiState.value)
    }

    @Test
    fun invertedPairKeepsPriorCustomAndValidSameDayRetryCommitsOnce() {
        viewModel.setCustomRange(100L, 105L)
        val before = viewModel.uiState.value
        val draft = CustomDateDraft()
        draft.begin()
        draft.pickStart(130L)
        draft.pickEnd(129L, viewModel::setCustomRange)
        assertTrue(draft.invalid)
        assertNull(draft.start)
        assertEquals(before, viewModel.uiState.value)
        draft.begin()
        assertFalse(draft.invalid)
        draft.pickStart(140L)
        var commits = 0
        repeat(2) {
            draft.pickEnd(140L) { start, end ->
                commits++
                viewModel.setCustomRange(start, end)
            }
        }
        assertEquals(1, commits)
        assertEquals(DateRange(140L * 86_400_000L, 141L * 86_400_000L), viewModel.uiState.value.exportRange)
        assertFalse(draft.open)
    }

    @Test
    fun delayedInitialAndReentryQueriesCannotExportUntilEmptyOrPopulated() {
        viewModel.viewModelScope.cancel()
        Dispatchers.setMain(StandardTestDispatcher(dispatcher.scheduler))
        repeat(2) { visit ->
            viewModel = UsageViewModel(repo, prefs, clock, utc)
            val pending = viewModel.uiState.value
            assertEquals(UsageDisplay.LOADING, pending.display)
            assertNull(pending.exportRange)
            dispatcher.scheduler.runCurrent()
            val resolved = viewModel.uiState.value
            assertEquals(if (visit == 0) UsageDisplay.EMPTY else UsageDisplay.DATA, resolved.display)
            assertEquals(resolved.range, resolved.exportRange)
            viewModel.viewModelScope.cancel()
            dispatcher.scheduler.runCurrent()
            store.buckets.value = listOf(UsageBucketEntity(fixedNow, 100L, 256L, 2))
        }
    }

    @Test
    fun emptyOrInvalidPickerResultHasNoConfirmationAndValidDateUsesUtc() {
        assertNull(pickerEpochDay(null))
        assertEquals(-1L, pickerEpochDay(-86_400_000L))
        assertEquals(0L, pickerEpochDay(0L))
        assertEquals(LocalDate.parse("2026-03-08").toEpochDay(), pickerEpochDay(dayStart("2026-03-08")))
    }

    @Test
    fun `default selection is last 30 days including today`() = runBlocking {
        val state = await { it.daily.size == 30 && it.range.endExclusive == dayStart("2026-01-16") }

        assertEquals(UsageRangeOption.LAST_30, state.selected)
        assertEquals(dayStart("2025-12-17"), state.range.startInclusive)
        assertEquals(dayStart("2026-01-16"), state.range.endExclusive)
        assertEquals(30, state.daily.size)
        assertEquals(1, state.billingCycleStartDay)
        assertNull(state.customStartEpochDay)
        assertNull(state.customEndEpochDay)
    }

    @Test
    fun `last 7 30 and 60 day ranges all include today`() = runBlocking {
        viewModel.select(UsageRangeOption.LAST_7)
        val seven = await { it.selected == UsageRangeOption.LAST_7 && it.daily.size == 7 }
        assertEquals(dayStart("2026-01-09"), seven.range.startInclusive)
        assertEquals(dayStart("2026-01-16"), seven.range.endExclusive)

        viewModel.select(UsageRangeOption.LAST_60)
        val sixty = await { it.selected == UsageRangeOption.LAST_60 && it.daily.size == 60 }
        assertEquals(dayStart("2025-11-17"), sixty.range.startInclusive)
        assertEquals(dayStart("2026-01-16"), sixty.range.endExclusive)

        viewModel.select(UsageRangeOption.LAST_30)
        val thirty = await { it.selected == UsageRangeOption.LAST_30 }
        assertEquals(dayStart("2025-12-17"), thirty.range.startInclusive)
        assertEquals(dayStart("2026-01-16"), thirty.range.endExclusive)
        assertEquals(30, thirty.daily.size)
    }

    @Test
    fun `current cycle uses the persisted billing cycle start day`() = runBlocking {
        viewModel.select(UsageRangeOption.CURRENT_CYCLE)
        val first = await { it.selected == UsageRangeOption.CURRENT_CYCLE }
        assertEquals(dayStart("2026-01-01"), first.range.startInclusive)
        assertEquals(dayStart("2026-02-01"), first.range.endExclusive)
        assertEquals(31, first.daily.size)

        viewModel.setBillingCycleStartDay(20)
        val updated = await {
            it.billingCycleStartDay == 20 && it.range.startInclusive == dayStart("2025-12-20")
        }
        assertEquals(UsageRangeOption.CURRENT_CYCLE, updated.selected)
        assertEquals(dayStart("2026-01-20"), updated.range.endExclusive)
        assertEquals(20, prefs.settings.first().billingCycleStartDay)
    }

    @Test
    fun `invalid billing cycle days are rejected and keep the previous value`() = runBlocking {
        viewModel.setBillingCycleStartDay(15)
        await { it.billingCycleStartDay == 15 }

        viewModel.setBillingCycleStartDay(0)
        viewModel.setBillingCycleStartDay(32)
        viewModel.setBillingCycleStartDay(-1)

        assertEquals(15, viewModel.uiState.value.billingCycleStartDay)
        assertEquals(15, prefs.settings.first().billingCycleStartDay)
    }

    @Test
    fun `custom range converts inclusive epoch days into a half open range`() = runBlocking {
        val startDay = LocalDate.parse("2026-01-03").toEpochDay()
        val endDay = LocalDate.parse("2026-01-05").toEpochDay()

        viewModel.setCustomRange(startDay, endDay)
        val state = await { it.selected == UsageRangeOption.CUSTOM && it.customEndEpochDay == endDay }

        assertEquals(dayStart("2026-01-03"), state.range.startInclusive)
        assertEquals(dayStart("2026-01-06"), state.range.endExclusive)
        assertEquals(3, state.daily.size)
        assertEquals(startDay, state.customStartEpochDay)

        viewModel.setCustomRange(endDay, startDay)
        assertEquals(startDay, viewModel.uiState.value.customStartEpochDay)
        assertEquals(endDay, viewModel.uiState.value.customEndEpochDay)
    }

    @Test
    fun `state reflects stored buckets summary daily totals and last sample`() = runBlocking {
        val bucketAt = dayStart("2026-01-15") + 3_600_000L
        store.buckets.value = listOf(UsageBucketEntity(bucketAt, 1_800L, 4_096L, 2))
        repo.recordSpeedReading(500L, fixedNow)

        val state = await { it.summary?.buckets?.size == 1 && it.lastSampleAt == fixedNow }

        assertEquals(4_096L, state.summary?.estimatedBytes)
        assertEquals(1_800L, state.summary?.secondsCovered)
        assertEquals(fixedNow, state.lastSampleAt)

        val today = state.daily.first { it.date == LocalDate.parse("2026-01-15") }
        assertEquals(4_096L, today.estimatedBytes)
        assertEquals(1_800L, today.secondsCovered)
        assertNull(state.daily.first { it.date == LocalDate.parse("2026-01-14") }.estimatedBytes)
    }
}
