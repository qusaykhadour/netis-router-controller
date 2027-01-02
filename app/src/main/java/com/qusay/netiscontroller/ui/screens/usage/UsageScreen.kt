package com.qusay.netiscontroller.ui.screens.usage

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.mapSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.domain.usage.DateRange
import com.qusay.netiscontroller.domain.usage.UsageSummary
import com.qusay.netiscontroller.ui.components.InfoCard
import com.qusay.netiscontroller.ui.components.StatusBanner
import com.qusay.netiscontroller.ui.screens.PulseScrollBottomPadding
import com.qusay.netiscontroller.ui.screens.export.ExportAction
import com.qusay.netiscontroller.ui.screens.export.ExportMessage
import com.qusay.netiscontroller.ui.screens.export.ExportSection
import com.qusay.netiscontroller.ui.screens.pulseVerticalScroll

@Composable
fun UsageScreen(
    modifier: Modifier = Modifier,
    viewModel: UsageViewModel = hiltViewModel(),
    exportMessage: ExportMessage? = null,
    onExport: (ExportAction, Uri, DateRange?) -> Unit = { _, _, _ -> },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, viewModel) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { viewModel.refreshWhileResumed() }
    }
    UsageContent(
        state = state,
        onSelect = viewModel::select,
        onCustomRange = viewModel::setCustomRange,
        onBillingDay = viewModel::setBillingCycleStartDay,
        modifier = modifier,
        exportMessage = exportMessage,
        onExport = onExport,
    )
}

@Composable
fun EmptyUsageScreen(modifier: Modifier = Modifier) {
    val range = DateRange(startInclusive = 0L, endExclusive = 1L)
    UsageContent(
        state = UsageUiState(
            selected = UsageRangeOption.LAST_30,
            range = range,
            summary = UsageSummary(
                startInclusive = range.startInclusive,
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
        ),
        onSelect = {},
        onCustomRange = { _, _ -> },
        onBillingDay = {},
        modifier = modifier,
    )
}

internal class CustomDateDraft(open: Boolean = false, start: Long? = null, invalid: Boolean = false) {
    var open by mutableStateOf(open)
        private set
    var start by mutableStateOf(start)
        private set
    var invalid by mutableStateOf(invalid)
        private set

    fun begin() {
        start = null
        invalid = false
        open = true
    }

    fun dismiss() {
        open = false
        start = null
        invalid = false
    }

    fun pickStart(day: Long) {
        if (open && start == null) start = day
    }

    fun pickEnd(day: Long, commit: (Long, Long) -> Unit) {
        val first = start ?: return
        if (!open) return
        dismiss()
        if (first <= day) commit(first, day) else invalid = true
    }
}

private val customDraftSaver = mapSaver(
    save = { draft: CustomDateDraft ->
        mapOf("open" to draft.open, "start" to draft.start, "invalid" to draft.invalid)
    },
    restore = { CustomDateDraft(it["open"] as Boolean, it["start"] as Long?, it["invalid"] as Boolean) },
)

@Composable
fun UsageContent(
    state: UsageUiState,
    onSelect: (UsageRangeOption) -> Unit,
    onCustomRange: (Long, Long) -> Unit,
    onBillingDay: (Int) -> Unit,
    modifier: Modifier = Modifier,
    exportMessage: ExportMessage? = null,
    onExport: (ExportAction, Uri, DateRange?) -> Unit = { _, _, _ -> },
) {
    var showBillingDialog by rememberSaveable { mutableStateOf(false) }
    val draft = rememberSaveable(saver = customDraftSaver) { CustomDateDraft() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .pulseVerticalScroll()
            .padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = PulseScrollBottomPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.usage_title),
            style = MaterialTheme.typography.headlineMedium,
        )
        StatusBanner(text = stringResource(R.string.usage_estimate_banner), informational = true)

        UsageRangeSelector(
            selected = state.selected,
            onSelect = {
                draft.dismiss()
                onSelect(it)
            },
            onSelectCustom = draft::begin,
        )

        BillingCycleCard(
            billingDay = state.billingCycleStartDay,
            onChange = { showBillingDialog = true },
        )

        when (state.display) {
            UsageDisplay.LOADING -> LinearProgressIndicator()
            UsageDisplay.EMPTY -> UsageEmptyCard()
            UsageDisplay.DATA -> {
                SummaryCard(summary = requireNotNull(state.summary), daily = state.daily)
                InfoCard(title = stringResource(R.string.usage_daily_title), icon = Icons.Outlined.BarChart) {
                    Spacer(Modifier.height(8.dp))
                    UsageChart(daily = state.daily)
                    Spacer(Modifier.height(8.dp))
                    state.daily.forEach { day -> DailyRow(day = day) }
                }
            }
        }

        state.exportRange?.let { range ->
            ExportSection(onExport = onExport, message = exportMessage, range = range)
        }

        if (draft.invalid) {
            Text(
                text = stringResource(R.string.usage_custom_range_invalid),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }

    if (showBillingDialog) {
        BillingCycleDialog(
            onDismiss = { showBillingDialog = false },
            onConfirm = { day ->
                onBillingDay(day)
                showBillingDialog = false
            },
        )
    }

    if (draft.open && draft.start == null) {
        CustomDateDialog(
            title = stringResource(R.string.usage_custom_range_start),
            onDismiss = draft::dismiss,
            onDateSelected = draft::pickStart,
        )
    }

    if (draft.open && draft.start != null) {
        CustomDateDialog(
            title = stringResource(R.string.usage_custom_range_end),
            onDismiss = draft::dismiss,
            onDateSelected = { draft.pickEnd(it, onCustomRange) },
        )
    }
}
