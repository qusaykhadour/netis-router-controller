package com.qusay.netiscontroller.ui.screens.usage

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qusay.netiscontroller.data.prefs.RouterPreferences
import com.qusay.netiscontroller.data.repository.UsageRepository
import com.qusay.netiscontroller.domain.usage.BillingCycle
import com.qusay.netiscontroller.domain.usage.DailyUsage
import com.qusay.netiscontroller.domain.usage.DateRange
import com.qusay.netiscontroller.domain.usage.UsageAggregator
import com.qusay.netiscontroller.domain.usage.UsageSummary
import com.qusay.netiscontroller.util.Clock
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

enum class UsageRangeOption { LAST_7, LAST_30, LAST_60, CURRENT_CYCLE, CUSTOM }

internal enum class UsageDisplay { LOADING, EMPTY, DATA }

data class UsageUiState(
    val selected: UsageRangeOption = UsageRangeOption.LAST_30,
    val range: DateRange,
    val summary: UsageSummary? = null,
    val daily: List<DailyUsage> = emptyList(),
    val billingCycleStartDay: Int = 1,
    val lastSampleAt: Long? = null,
    val customStartEpochDay: Long? = null,
    val customEndEpochDay: Long? = null,
) {
    internal val display: UsageDisplay
        get() = when {
            summary == null -> UsageDisplay.LOADING
            summary.buckets.isEmpty() -> UsageDisplay.EMPTY
            else -> UsageDisplay.DATA
        }

    internal val exportRange: DateRange? get() = summary?.let { range }
}

private data class Selection(
    val option: UsageRangeOption = UsageRangeOption.LAST_30,
    val custom: Pair<Long, Long>? = null,
)

private data class RangeConfig(
    val selected: UsageRangeOption,
    val range: DateRange,
    val customStartEpochDay: Long?,
    val customEndEpochDay: Long?,
    val billingCycleStartDay: Int,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class UsageViewModel @Inject constructor(
    repo: UsageRepository,
    private val prefs: RouterPreferences,
    private val clock: Clock,
    private val zone: ZoneId,
) : ViewModel() {

    private val selection = MutableStateFlow(Selection())
    private val localDay = MutableStateFlow(dateAt(clock.now()))

    private fun dateAt(millis: Long) = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

    // The screen owns this loop. Re-read wall time on every resume and after each wake.
    internal suspend fun refreshWhileResumed() {
        while (true) {
            val now = clock.now()
            val today = dateAt(now)
            localDay.value = today
            val midnight = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            delay((midnight - now).coerceAtLeast(1L))
        }
    }

    private fun rangeFor(option: UsageRangeOption, custom: Pair<Long, Long>?, billingDay: Int): DateRange =
        when (option) {
            UsageRangeOption.LAST_7 -> BillingCycle.lastDaysRange(clock.now(), 7, zone)
            UsageRangeOption.LAST_30 -> BillingCycle.lastDaysRange(clock.now(), 30, zone)
            UsageRangeOption.LAST_60 -> BillingCycle.lastDaysRange(clock.now(), 60, zone)
            UsageRangeOption.CURRENT_CYCLE -> BillingCycle.cycleRange(clock.now(), billingDay, zone)
            UsageRangeOption.CUSTOM -> requireNotNull(custom).let { (startDay, endDayInclusive) ->
                DateRange(
                    startInclusive = LocalDate.ofEpochDay(startDay).atStartOfDay(zone).toInstant().toEpochMilli(),
                    endExclusive = LocalDate.ofEpochDay(endDayInclusive + 1).atStartOfDay(zone).toInstant().toEpochMilli(),
                )
            }
        }

    private val configFlow = combine(selection, localDay, prefs.settings) { choice, _, settings ->
        val (option, custom) = choice
        val billingDay = settings.billingCycleStartDay
        RangeConfig(
            selected = option,
            range = rangeFor(option, custom, billingDay),
            customStartEpochDay = custom?.first,
            customEndEpochDay = custom?.second,
            billingCycleStartDay = billingDay,
        )
    }.distinctUntilChanged()

    val uiState: StateFlow<UsageUiState> = configFlow.flatMapLatest { config ->
        val pending = UsageUiState(
            selected = config.selected,
            range = config.range,
            billingCycleStartDay = config.billingCycleStartDay,
            customStartEpochDay = config.customStartEpochDay,
            customEndEpochDay = config.customEndEpochDay,
        )
        combine(repo.observeSummary(config.range), repo.lastSample) { summary, lastSample ->
            pending.copy(
                summary = summary,
                daily = UsageAggregator.daily(summary.buckets, config.range, zone),
                lastSampleAt = lastSample?.at,
            )
        }.onStart { emit(pending) }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = initialUiState(),
    )

    private fun initialUiState(): UsageUiState {
        val range = BillingCycle.lastDaysRange(clock.now(), 30, zone)
        return UsageUiState(
            selected = UsageRangeOption.LAST_30,
            range = range,
            summary = null,
            daily = UsageAggregator.daily(emptyList(), range, zone),
            billingCycleStartDay = 1,
            lastSampleAt = null,
            customStartEpochDay = null,
            customEndEpochDay = null,
        )
    }

    fun select(option: UsageRangeOption) {
        if (option != UsageRangeOption.CUSTOM) selection.update { it.copy(option = option) }
    }

    fun setCustomRange(startEpochDay: Long, endEpochDayInclusive: Long) {
        if (startEpochDay > endEpochDayInclusive) return
        selection.value = Selection(UsageRangeOption.CUSTOM, startEpochDay to endEpochDayInclusive)
    }

    fun setBillingCycleStartDay(day: Int) {
        if (day !in 1..31) return
        viewModelScope.launch { prefs.setBillingCycleStartDay(day) }
    }
}
