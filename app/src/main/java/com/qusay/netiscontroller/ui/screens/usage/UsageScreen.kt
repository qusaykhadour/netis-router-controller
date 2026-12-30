package com.qusay.netiscontroller.ui.screens.usage

import android.net.Uri
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.DataUsage
import androidx.compose.material.icons.outlined.DateRange
import com.qusay.netiscontroller.ui.components.PulseGlassDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DisplayMode
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qusay.netiscontroller.domain.usage.DailyUsage
import com.qusay.netiscontroller.domain.usage.DateRange
import com.qusay.netiscontroller.domain.usage.UsageSummary
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.ui.components.InfoCard
import com.qusay.netiscontroller.ui.components.InfoRow
import com.qusay.netiscontroller.ui.components.StatusBanner
import com.qusay.netiscontroller.ui.components.bringFocusedInputIntoView
import com.qusay.netiscontroller.ui.components.dataSizeLabel
import com.qusay.netiscontroller.ui.screens.PulseScrollBottomPadding
import com.qusay.netiscontroller.ui.screens.export.ExportAction
import com.qusay.netiscontroller.ui.screens.export.ExportMessage
import com.qusay.netiscontroller.ui.screens.export.ExportSection
import com.qusay.netiscontroller.ui.screens.pulseVerticalScroll
import java.time.Instant
import java.time.ZoneOffset

@Composable
fun UsageScreen(
    viewModel: UsageViewModel = hiltViewModel(),
    modifier: Modifier = Modifier,
    exportMessage: ExportMessage? = null,
    onExport: (ExportAction, Uri, DateRange?) -> Unit = { _, _, _ -> },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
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
            summary = null,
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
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
    var showCustomStart by rememberSaveable { mutableStateOf(false) }
    var showCustomEnd by rememberSaveable { mutableStateOf(false) }
    var pendingStartDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var customError by remember { mutableStateOf(false) }

    val hasData = state.summary?.buckets?.isNotEmpty() == true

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

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RangeChip(
                label = stringResource(R.string.usage_range_7),
                selected = state.selected == UsageRangeOption.LAST_7,
                onClick = { onSelect(UsageRangeOption.LAST_7) },
            )
            RangeChip(
                label = stringResource(R.string.usage_range_30),
                selected = state.selected == UsageRangeOption.LAST_30,
                onClick = { onSelect(UsageRangeOption.LAST_30) },
            )
            RangeChip(
                label = stringResource(R.string.usage_range_60),
                selected = state.selected == UsageRangeOption.LAST_60,
                onClick = { onSelect(UsageRangeOption.LAST_60) },
            )
            RangeChip(
                label = stringResource(R.string.usage_range_cycle),
                selected = state.selected == UsageRangeOption.CURRENT_CYCLE,
                onClick = { onSelect(UsageRangeOption.CURRENT_CYCLE) },
            )
            RangeChip(
                label = stringResource(R.string.usage_range_custom),
                selected = state.selected == UsageRangeOption.CUSTOM,
                onClick = {
                    onSelect(UsageRangeOption.CUSTOM)
                    customError = false
                    showCustomStart = true
                },
            )
        }

        BillingCycleCard(
            billingDay = state.billingCycleStartDay,
            onChange = { showBillingDialog = true },
        )

        if (!hasData) {
            InfoCard(title = stringResource(R.string.usage_summary_title), icon = Icons.Outlined.DataUsage) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.usage_no_samples),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            val summary = state.summary as UsageSummary
            SummaryCard(summary = summary, daily = state.daily)
            InfoCard(title = stringResource(R.string.usage_daily_title), icon = Icons.Outlined.BarChart) {
                Spacer(Modifier.height(8.dp))
                UsageChart(daily = state.daily)
                Spacer(Modifier.height(8.dp))
                state.daily.forEach { day ->
                    DailyRow(day = day)
                }
            }
        }

        ExportSection(
            onExport = onExport,
            message = exportMessage,
            range = state.range,
        )

        if (customError) {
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

    if (showCustomStart) {
        CustomDateDialog(
            title = stringResource(R.string.usage_custom_range_start),
            onDismiss = { showCustomStart = false },
            onDateSelected = { epochDay ->
                pendingStartDay = epochDay
                showCustomStart = false
                showCustomEnd = true
            },
        )
    }

    if (showCustomEnd) {
        CustomDateDialog(
            title = stringResource(R.string.usage_custom_range_end),
            onDismiss = { showCustomEnd = false },
            onDateSelected = { endDay ->
                val startDay = pendingStartDay
                showCustomEnd = false
                if (startDay != null && startDay <= endDay) {
                    onCustomRange(startDay, endDay)
                } else {
                    customError = true
                }
            },
        )
    }
}

@Composable
private fun RangeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
    )
}

@Composable
private fun BillingCycleCard(billingDay: Int, onChange: () -> Unit) {
    InfoCard(title = stringResource(R.string.usage_billing_cycle_title), icon = Icons.Outlined.DateRange) {
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.usage_billing_cycle_value, billingDay),
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(4.dp))
        OutlinedButton(onClick = onChange) {
            Text(stringResource(R.string.usage_select_billing_cycle))
        }
    }
}

@Composable
private fun SummaryCard(summary: UsageSummary, daily: List<DailyUsage>) {
    InfoCard(title = stringResource(R.string.usage_summary_title), icon = Icons.Outlined.DataUsage) {
        Spacer(Modifier.height(8.dp))
        InfoRow(
            label = stringResource(R.string.usage_estimated_total),
            value = dataSizeLabel(summary.estimatedBytes) ?: stringResource(R.string.unavailable),
        )
        InfoRow(
            label = stringResource(R.string.usage_coverage),
            value = stringResource(R.string.value_percent_decimal, summary.coverageRatio * 100.0),
        )
        InfoRow(
            label = stringResource(R.string.usage_days_with_data),
            value = stringResource(R.string.value_page_number, daily.count { it.estimatedBytes != null }, daily.size),
        )
    }
}

@Composable
private fun DailyRow(day: DailyUsage) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = day.date.toString(),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val bytes = day.estimatedBytes
        Text(
            text = if (bytes == null) {
                stringResource(R.string.usage_no_data_day)
            } else {
                dataSizeLabel(bytes) ?: stringResource(R.string.unavailable)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = if (bytes == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun BillingCycleDialog(
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    var input by rememberSaveable { mutableStateOf("") }
    var invalid by remember { mutableStateOf(false) }
    PulseGlassDialog(
        onDismissRequest = onDismiss,
        acceptsTextInput = true,
        title = { Text(stringResource(R.string.usage_billing_cycle_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = input,
                    onValueChange = {
                        input = it.filter { ch -> ch.isDigit() }.take(2)
                        invalid = false
                    },
                    label = { Text(stringResource(R.string.usage_billing_cycle_day)) },
                    modifier = Modifier.fillMaxWidth().bringFocusedInputIntoView(),
                    singleLine = true,
                    shape = RoundedCornerShape(13.dp),
                )
                if (invalid) {
                    Text(
                        text = stringResource(R.string.usage_billing_cycle_invalid),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val parsed = input.toIntOrNull()
                    if (parsed != null && parsed in 1..31) {
                        onConfirm(parsed)
                    } else {
                        invalid = true
                    }
                },
            ) {
                Text(stringResource(R.string.apply))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomDateDialog(
    title: String,
    onDismiss: () -> Unit,
    onDateSelected: (Long) -> Unit,
) {
    val datePickerState = rememberDatePickerState()
    val typedDate = datePickerState.displayMode == DisplayMode.Input
    PulseGlassDialog(
        onDismissRequest = onDismiss,
        acceptsTextInput = true,
        wide = true,
        flushBody = true,
        scrollBody = typedDate,
        confirmButton = {
            TextButton(
                onClick = {
                    val selected = datePickerState.selectedDateMillis
                    if (selected != null) {
                        val epochDay = Instant.ofEpochMilli(selected).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()
                        onDateSelected(epochDay)
                    }
                },
            ) {
                Text(stringResource(R.string.usage_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
        text = {
            DatePicker(
                state = datePickerState,
                modifier = if (typedDate) Modifier.bringFocusedInputIntoView().focusGroup() else Modifier,
                colors = DatePickerDefaults.colors(containerColor = Color.Transparent),
                title = { Text(text = title, modifier = Modifier.padding(16.dp)) },
            )
        },
    )
}
