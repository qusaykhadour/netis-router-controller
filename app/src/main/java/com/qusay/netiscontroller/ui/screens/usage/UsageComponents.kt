package com.qusay.netiscontroller.ui.screens.usage

import android.content.res.Configuration
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DataUsage
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DisplayMode
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.domain.usage.DailyUsage
import com.qusay.netiscontroller.domain.usage.UsageSummary
import com.qusay.netiscontroller.ui.components.InfoCard
import com.qusay.netiscontroller.ui.components.InfoRow
import com.qusay.netiscontroller.ui.components.PulseGlassDialog
import com.qusay.netiscontroller.ui.components.bringFocusedInputIntoView
import com.qusay.netiscontroller.ui.components.dataSizeLabel
import com.qusay.netiscontroller.ui.theme.NetisRouterTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun UsageRangeSelector(
    selected: UsageRangeOption,
    onSelect: (UsageRangeOption) -> Unit,
    onSelectCustom: () -> Unit,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        RangeChip(
            label = stringResource(R.string.usage_range_7),
            selected = selected == UsageRangeOption.LAST_7,
            onClick = { onSelect(UsageRangeOption.LAST_7) },
        )
        RangeChip(
            label = stringResource(R.string.usage_range_30),
            selected = selected == UsageRangeOption.LAST_30,
            onClick = { onSelect(UsageRangeOption.LAST_30) },
        )
        RangeChip(
            label = stringResource(R.string.usage_range_60),
            selected = selected == UsageRangeOption.LAST_60,
            onClick = { onSelect(UsageRangeOption.LAST_60) },
        )
        RangeChip(
            label = stringResource(R.string.usage_range_cycle),
            selected = selected == UsageRangeOption.CURRENT_CYCLE,
            onClick = { onSelect(UsageRangeOption.CURRENT_CYCLE) },
        )
        RangeChip(
            label = stringResource(R.string.usage_range_custom),
            selected = selected == UsageRangeOption.CUSTOM,
            onClick = onSelectCustom,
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
internal fun BillingCycleCard(billingDay: Int, onChange: () -> Unit) {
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
internal fun UsageEmptyCard() {
    InfoCard(title = stringResource(R.string.usage_summary_title), icon = Icons.Outlined.DataUsage) {
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.usage_no_samples),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun SummaryCard(summary: UsageSummary, daily: List<DailyUsage>) {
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
internal fun DailyRow(day: DailyUsage) {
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
internal fun BillingCycleDialog(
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

internal fun pickerEpochDay(selectedMillis: Long?): Long? =
    selectedMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay() }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CustomDateDialog(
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
            val epochDay = pickerEpochDay(datePickerState.selectedDateMillis)
            TextButton(
                enabled = epochDay != null,
                onClick = { epochDay?.let(onDateSelected) },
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

private val PreviewUsageDaily = listOf(
    DailyUsage(LocalDate.of(2026, 12, 30), 2_400_000_000L, 86_400L, 1.0),
    DailyUsage(LocalDate.of(2026, 12, 31), 1_650_000_000L, 43_200L, 0.5),
)

private val PreviewUsageSummary = UsageSummary(
    startInclusive = 0L,
    endExclusive = 172_800_000L,
    estimatedBytes = 4_050_000_000L,
    secondsCovered = 129_600L,
    coverageRatio = 0.75,
    buckets = emptyList(),
)

@Preview(name = "Usage Cards EN Light", locale = "en", showBackground = true)
@Composable
private fun UsageCardsPreviewEn() {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        NetisRouterTheme(darkTheme = false, isRtl = false) {
            Surface(color = MaterialTheme.colorScheme.background) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    UsageRangeSelector(UsageRangeOption.LAST_30, {}, {})
                    BillingCycleCard(billingDay = 1, onChange = {})
                    SummaryCard(summary = PreviewUsageSummary, daily = PreviewUsageDaily)
                    DailyRow(PreviewUsageDaily.first())
                }
            }
        }
    }
}

@Preview(name = "Usage Cards AR Dark", locale = "ar", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true)
@Composable
private fun UsageCardsPreviewAr() {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        NetisRouterTheme(darkTheme = true, isRtl = true) {
            Surface(color = MaterialTheme.colorScheme.background) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    UsageRangeSelector(UsageRangeOption.LAST_30, {}, {})
                    BillingCycleCard(billingDay = 1, onChange = {})
                    SummaryCard(summary = PreviewUsageSummary, daily = PreviewUsageDaily)
                    DailyRow(PreviewUsageDaily.first())
                }
            }
        }
    }
}
