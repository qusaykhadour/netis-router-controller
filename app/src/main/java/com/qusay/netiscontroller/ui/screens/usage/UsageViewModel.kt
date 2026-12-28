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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

enum class UsageRangeOption { LAST_7, LAST_30, LAST_60, CURRENT_CYCLE, CUSTOM }

data class UsageUiState(
    val selected: UsageRangeOption = UsageRangeOption.LAST_30,
    val range: DateRange,
    val summary: UsageSummary? = null,
    val daily: List<DailyUsage> = emptyList(),
    val billingCycleStartDay: Int = 1,
    val lastSampleAt: Long? = null,
    val customStartEpochDay: Long? = null,
    val customEndEpochDay: Long? = null,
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

    private val selected = MutableStateFlow(UsageRangeOption.LAST_30)
    private val customRange = MutableStateFlow<Pair<Long, Long>?>(null)

    private fun rangeFor(option: UsageRangeOption, custom: Pair<Long, Long>?, billingDay: Int): DateRange =
        when (option) {
            UsageRangeOption.LAST_7 -> BillingCycle.lastDaysRange(clock.now(), 7, zone)
            UsageRangeOption.LAST_30 -> BillingCycle.lastDaysRange(clock.now(), 30, zone)
            UsageRangeOption.LAST_60 -> BillingCycle.lastDaysRange(clock.now(), 60, zone)
            UsageRangeOption.CURRENT_CYCLE -> BillingCycle.cycleRange(clock.now(), billingDay, zone)
            UsageRangeOption.CUSTOM -> custom?.let { (startDay, endDayInclusive) ->
                DateRange(
                    startInclusive = LocalDate.ofEpochDay(startDay).atStartOfDay(zone).toInstant().toEpochMilli(),
                    endExclusive = LocalDate.ofEpochDay(endDayInclusive + 1).atStartOfDay(zone).toInstant().toEpochMilli(),
                )
            } ?: BillingCycle.lastDaysRange(clock.now(), 30, zone)
        }

    private val configFlow = combine(selected, customRange, prefs.settings) { option, custom, settings ->
        val billingDay = settings.billingCycleStartDay
        RangeConfig(
            selected = option,
            range = rangeFor(option, custom, billingDay),
            customStartEpochDay = custom?.first,
            customEndEpochDay = custom?.second,
            billingCycleStartDay = billingDay,
        )
    }

    val uiState: StateFlow<UsageUiState> = configFlow.flatMapLatest { config ->
        combine(repo.observeSummary(config.range), repo.lastSample) { summary, lastSample ->
            UsageUiState(
                selected = config.selected,
                range = config.range,
                summary = summary,
                daily = UsageAggregator.daily(summary.buckets, config.range, zone),
                billingCycleStartDay = config.billingCycleStartDay,
                lastSampleAt = lastSample?.at,
                customStartEpochDay = config.customStartEpochDay,
                customEndEpochDay = config.customEndEpochDay,
            )
        }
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
        selected.value = option
    }

    fun setCustomRange(startEpochDay: Long, endEpochDayInclusive: Long) {
        if (startEpochDay > endEpochDayInclusive) return
        customRange.value = startEpochDay to endEpochDayInclusive
        selected.value = UsageRangeOption.CUSTOM
    }

    fun setBillingCycleStartDay(day: Int) {
        if (day !in 1..31) return
        viewModelScope.launch { prefs.setBillingCycleStartDay(day) }
    }
}
