package com.qusay.netiscontroller.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.domain.devices.DeviceStatus
import com.qusay.netiscontroller.domain.devices.KnownDeviceView
import com.qusay.netiscontroller.domain.model.ConnectionStatus
import com.qusay.netiscontroller.domain.model.DashboardSnapshot
import com.qusay.netiscontroller.domain.model.RouterRepositoryState
import com.qusay.netiscontroller.domain.usage.UsageSummary
import com.qusay.netiscontroller.ui.components.InfoCard
import com.qusay.netiscontroller.ui.components.StatusBanner
import com.qusay.netiscontroller.ui.theme.TextSecondary
import com.qusay.netiscontroller.ui.theme.YellowHighlight
import com.qusay.netiscontroller.util.Formatters
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DashboardSection(
    state: RouterRepositoryState,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    devices: List<KnownDeviceView> = emptyList(),
    todayUsage: UsageSummary? = null,
    lastSampleAt: Long? = null,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.dashboard),
                style = MaterialTheme.typography.headlineMedium,
                color = YellowHighlight,
            )
            IconButton(onClick = onRefresh) {
                Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.dashboard_refresh))
            }
        }

        if (state.connection == ConnectionStatus.OFFLINE || state.connection == ConnectionStatus.RECONNECTING) {
            StatusBanner(text = stringResource(R.string.stale_warning))
        }

        val snapshot = state.dashboard
        if (snapshot == null) {
            Text(
                text = stringResource(R.string.dashboard_no_data),
                style = MaterialTheme.typography.bodyLarge,
                color = TextSecondary,
            )
        } else {
            ConnectionCard(state, snapshot)
            RouterCard(snapshot)
            NetworkCard(snapshot)
            HealthCard(snapshot)
            DeviceCountsCard(state, devices)
        }
        TodayUsageCard(todayUsage = todayUsage, lastSampleAt = lastSampleAt)
    }
}

@Composable
private fun TodayUsageCard(todayUsage: UsageSummary?, lastSampleAt: Long?) {
    InfoCard(title = stringResource(R.string.usage_today_title)) {
        Spacer(Modifier.height(8.dp))
        val buckets = todayUsage?.buckets
        if (buckets.isNullOrEmpty()) {
            Text(
                text = stringResource(R.string.usage_no_samples_dashboard),
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
            )
        } else {
            FieldRow(
                label = stringResource(R.string.usage_estimated_total),
                value = Formatters.bytes(todayUsage.estimatedBytes) ?: stringResource(R.string.unavailable),
            )
            if (todayUsage.coverageRatio > 0.0) {
                FieldRow(
                    label = stringResource(R.string.usage_coverage),
                    value = String.format(Locale.US, "%.1f%%", todayUsage.coverageRatio * 100.0),
                )
            }
            if (lastSampleAt != null) {
                val formatted = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(lastSampleAt))
                FieldRow(
                    label = stringResource(R.string.usage_dashboard_last_sample),
                    value = formatted,
                )
            }
        }
    }
}

@Composable
private fun DeviceCountsCard(state: RouterRepositoryState, devices: List<KnownDeviceView>) {
    InfoCard(title = stringResource(R.string.devices)) {
        Spacer(Modifier.height(8.dp))
        FieldRow(
            label = stringResource(R.string.online),
            value = devices.count { it.status == DeviceStatus.ONLINE }.toString(),
        )
        FieldRow(
            label = stringResource(R.string.offline),
            value = devices.count { it.status == DeviceStatus.OFFLINE }.toString(),
        )
        FieldRow(
            label = stringResource(R.string.stale_device),
            value = devices.count { it.status == DeviceStatus.STALE }.toString(),
        )
        FieldRow(
            label = stringResource(R.string.deny_rules),
            value = state.filter?.list?.count { it.rule == 0 }?.toString(),
        )
    }
}

@Composable
private fun ConnectionCard(state: RouterRepositoryState, snapshot: DashboardSnapshot) {
    InfoCard(title = stringResource(R.string.dashboard_status)) {
        Spacer(Modifier.height(8.dp))
        FieldRow(
            label = stringResource(R.string.connected),
            value = when (snapshot.connected) {
                true -> stringResource(R.string.connected)
                false -> stringResource(R.string.offline)
                null -> null
            },
        )
        FieldRow(
            label = stringResource(R.string.uptime),
            value = Formatters.uptime(snapshot.uptimeSeconds),
        )
        FieldRow(
            label = stringResource(R.string.dashboard_status),
            value = when (state.connection) {
                ConnectionStatus.CONNECTED -> stringResource(R.string.connected)
                ConnectionStatus.RECONNECTING -> stringResource(R.string.status_reconnecting)
                ConnectionStatus.OFFLINE -> stringResource(R.string.offline)
                ConnectionStatus.SESSION_EXPIRED -> stringResource(R.string.status_session_expired)
                ConnectionStatus.AUTH_REQUIRED -> stringResource(R.string.status_auth_required)
            },
        )
        state.dashboardUpdatedAt?.let { timestamp ->
            val formatted = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(timestamp))
            FieldRow(
                label = stringResource(R.string.dashboard),
                value = stringResource(R.string.dashboard_last_updated, formatted),
            )
        }
    }
}

@Composable
private fun RouterCard(snapshot: DashboardSnapshot) {
    InfoCard(title = stringResource(R.string.dashboard_router)) {
        Spacer(Modifier.height(8.dp))
        FieldRow(stringResource(R.string.dashboard_model), snapshot.model)
        FieldRow(stringResource(R.string.dashboard_version), snapshot.version)
        FieldRow(stringResource(R.string.dashboard_device_name), snapshot.deviceName)
    }
}

@Composable
private fun NetworkCard(snapshot: DashboardSnapshot) {
    InfoCard(title = stringResource(R.string.dashboard_wan)) {
        Spacer(Modifier.height(8.dp))
        FieldRow(stringResource(R.string.wan_ip), snapshot.wanIp)
        FieldRow(stringResource(R.string.dashboard_gateway), snapshot.wanGateway)
        FieldRow(stringResource(R.string.mac_address), snapshot.wanMac)
        FieldRow(
            label = stringResource(R.string.dashboard_dns),
            value = listOfNotNull(snapshot.dns1, snapshot.dns2).takeIf { it.isNotEmpty() }?.joinToString(", "),
        )
        FieldRow(
            label = stringResource(R.string.dashboard_lan),
            value = listOfNotNull(snapshot.lanIp, snapshot.lanSubnetMask).takeIf { it.isNotEmpty() }?.joinToString(" / "),
        )
        FieldRow(
            label = stringResource(R.string.dashboard_speed),
            value = Formatters.bytesPerSecond(snapshot.connSpeedBytesPerSec),
        )
    }
}

@Composable
private fun HealthCard(snapshot: DashboardSnapshot) {
    InfoCard(title = stringResource(R.string.router_info)) {
        Spacer(Modifier.height(8.dp))
        FieldRow(stringResource(R.string.dashboard_cpu), Formatters.percent(snapshot.cpuPercent))
        FieldRow(stringResource(R.string.dashboard_ram), Formatters.percent(snapshot.memPercent))
        FieldRow(
            label = stringResource(R.string.dashboard_temperature),
            value = stringResource(R.string.dashboard_temperature_unsupported),
        )
    }
}

@Composable
private fun FieldRow(label: String, value: String?) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        Text(
            text = value ?: stringResource(R.string.unavailable),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(start = 12.dp),
        )
    }
}
