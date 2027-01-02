package com.qusay.netiscontroller.ui.demo

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.domain.usage.DateRange
import com.qusay.netiscontroller.domain.usage.UsageAggregator
import com.qusay.netiscontroller.ui.components.InfoCard
import com.qusay.netiscontroller.ui.components.PulseHeroCard
import com.qusay.netiscontroller.ui.components.PulseHeroGutter
import com.qusay.netiscontroller.ui.components.StatusBanner
import com.qusay.netiscontroller.ui.screens.PulseScrollBottomPadding
import com.qusay.netiscontroller.ui.screens.pulseVerticalScroll
import com.qusay.netiscontroller.ui.screens.usage.DailyRow
import com.qusay.netiscontroller.ui.screens.usage.SummaryCard
import com.qusay.netiscontroller.ui.screens.usage.UsageChart
import com.qusay.netiscontroller.ui.theme.TabularMetricLargeStyle
import com.qusay.netiscontroller.ui.theme.tabular
import java.time.ZoneOffset

/** Only render the data components: no export launcher, billing settings or date picker. */
@Composable
fun DemoUsageScreen() {
    var showWeek by remember { mutableStateOf(true) }
    val summary = if (showWeek) DemoRouterFixtures.weekUsage else DemoRouterFixtures.todayUsage
    val daily = remember(summary) {
        UsageAggregator.daily(summary.buckets, DateRange(summary.startInclusive, summary.endExclusive), ZoneOffset.UTC)
    }
    Column(
        modifier = Modifier.fillMaxSize().pulseVerticalScroll()
            .padding(start = PulseHeroGutter, end = PulseHeroGutter, top = 22.dp, bottom = PulseScrollBottomPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.usage_title), style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface)
        StatusBanner(stringResource(R.string.demo_usage_notice), informational = true)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PeriodChip(stringResource(R.string.demo_usage_today), !showWeek) { showWeek = false }
            PeriodChip(stringResource(R.string.usage_range_7), showWeek) { showWeek = true }
        }

        // Scope tabular numerals to the shared summary and date rows, not the live screens.
        val type = MaterialTheme.typography
        MaterialTheme(typography = type.copy(bodyMedium = type.bodyMedium.tabular())) {
            SummaryCard(summary, daily)
            InfoCard(title = stringResource(R.string.usage_daily_title), icon = Icons.Outlined.BarChart) {
                Spacer(Modifier.height(8.dp))
                UsageChart(
                    daily = daily,
                    modifier = if (showWeek) Modifier else Modifier.align(Alignment.CenterHorizontally).widthIn(max = 96.dp),
                )
                Spacer(Modifier.height(8.dp))
                daily.forEach { DailyRow(it) }
            }
        }
    }
}

@Composable
private fun PeriodChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, style = MaterialTheme.typography.labelLarge.tabular()) },
        leadingIcon = if (selected) ({ Icon(Icons.Outlined.Check, contentDescription = null) }) else null,
    )
}

@Composable
fun DemoSpeedTestCard() {
    PulseHeroCard {
        Text(stringResource(R.string.speed_test_title), style = MaterialTheme.typography.titleMedium)
        Text(
            text = stringResource(R.string.demo_speed_notice),
            modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
        SampleMetric(stringResource(R.string.speed_test_download), stringResource(R.string.speed_test_mbps_value, 62.4))
        SampleMetric(stringResource(R.string.speed_test_upload), stringResource(R.string.speed_test_mbps_value, 14.8))
        SampleMetric(stringResource(R.string.speed_test_ping), stringResource(R.string.speed_test_ms_value, 23.0))
    }
}

@Composable
private fun SampleMetric(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(0.42f), style = MaterialTheme.typography.bodyMedium)
        Text(value, Modifier.weight(0.58f), style = TabularMetricLargeStyle,
            textAlign = TextAlign.End, color = MaterialTheme.colorScheme.onSurface)
    }
}
