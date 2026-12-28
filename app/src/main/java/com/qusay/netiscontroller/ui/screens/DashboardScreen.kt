package com.qusay.netiscontroller.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import com.qusay.netiscontroller.ui.components.InfoRow
import com.qusay.netiscontroller.ui.components.StatusBanner
import com.qusay.netiscontroller.ui.theme.successAccent
import com.qusay.netiscontroller.ui.theme.warningAccent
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
    onOpenWifi: (() -> Unit)? = null,
    onOpenUsage: (() -> Unit)? = null,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val snapshot = state.dashboard
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.dashboard), Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
            IconButton(onClick = onRefresh, enabled = !state.isRefreshing) {
                Icon(Icons.Default.Refresh, stringResource(R.string.dashboard_refresh))
            }
        }
        if (state.connection == ConnectionStatus.OFFLINE || state.connection == ConnectionStatus.RECONNECTING) {
            StatusBanner(text = stringResource(R.string.stale_warning))
        }
        if (snapshot == null) {
            Text(stringResource(R.string.dashboard_no_data), color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ) {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.Router, null, tint = MaterialTheme.colorScheme.secondary)
                        Text(
                            snapshot.model ?: stringResource(R.string.unavailable),
                            Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = stringResource(connectionLabel(state.connection)),
                            color = if (state.connection == ConnectionStatus.CONNECTED) successAccent else warningAccent,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    HorizontalDivider(Modifier.padding(vertical = 12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Metric(
                            stringResource(R.string.dashboard_speed),
                            Formatters.bytesPerSecond(snapshot.connSpeedBytesPerSec) ?: stringResource(R.string.unavailable),
                            MaterialTheme.colorScheme.primary, Modifier.weight(1f),
                        )
                        val total = todayUsage?.takeIf { it.buckets.isNotEmpty() }?.let { Formatters.bytes(it.estimatedBytes) }
                        Metric(
                            stringResource(R.string.usage_today_title), total ?: stringResource(R.string.usage_no_samples_dashboard),
                            MaterialTheme.colorScheme.secondary, Modifier.weight(1f),
                        )
                    }
                    TextButton(onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(if (expanded) R.string.dashboard_collapse else R.string.dashboard_expand))
                        Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null)
                    }
                }
            }
            if (expanded) DashboardDetails(state, snapshot, todayUsage, lastSampleAt)
        }
        if (onOpenWifi != null || onOpenUsage != null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onOpenWifi != null) {
                    DashboardShortcut(stringResource(R.string.wifi_settings), Icons.Outlined.Wifi, onOpenWifi, Modifier.weight(1f))
                }
                if (onOpenUsage != null) {
                    DashboardShortcut(stringResource(R.string.usage_title), Icons.Outlined.ShowChart, onOpenUsage, Modifier.weight(1f))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Metric(stringResource(R.string.online), devices.count { it.status == DeviceStatus.ONLINE }.toString(), successAccent, Modifier.weight(1f))
            Metric(stringResource(R.string.offline), devices.count { it.status == DeviceStatus.OFFLINE }.toString(), MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
            Metric(stringResource(R.string.stale_device), devices.count { it.status == DeviceStatus.STALE }.toString(), warningAccent, Modifier.weight(1f))
        }
    }
}

@Composable
private fun DashboardShortcut(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    Surface(onClick = onClick, modifier = modifier, shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

private fun connectionLabel(status: ConnectionStatus) = when (status) {
    ConnectionStatus.CONNECTED -> R.string.connected
    ConnectionStatus.RECONNECTING -> R.string.status_reconnecting
    ConnectionStatus.OFFLINE -> R.string.offline
    ConnectionStatus.SESSION_EXPIRED -> R.string.status_session_expired
    ConnectionStatus.AUTH_REQUIRED -> R.string.status_auth_required
}

@Composable
private fun Metric(label: String, value: String, accent: Color, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleLarge, color = accent)
    }
}

@Composable
private fun DashboardDetails(
    state: RouterRepositoryState,
    snapshot: DashboardSnapshot,
    todayUsage: UsageSummary?,
    lastSampleAt: Long?,
) {
    val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    InfoCard(stringResource(R.string.dashboard_router), icon = Icons.Outlined.Router) {
        InfoRow(stringResource(R.string.dashboard_version), snapshot.version)
        InfoRow(stringResource(R.string.dashboard_device_name), snapshot.deviceName)
        InfoRow(stringResource(R.string.uptime), Formatters.uptime(snapshot.uptimeSeconds))
        InfoRow(stringResource(R.string.deny_rules), state.filter?.list?.count { it.rule == 0 }?.toString())
        state.dashboardUpdatedAt?.let {
            InfoRow(stringResource(R.string.dashboard_status), stringResource(R.string.dashboard_last_updated, time.format(Date(it))))
        }
    }
    InfoCard(stringResource(R.string.dashboard_wan), icon = Icons.Outlined.Language) {
        InfoRow(stringResource(R.string.dashboard_internet), snapshot.connected?.let {
            stringResource(if (it) R.string.connected else R.string.offline)
        })
        InfoRow(stringResource(R.string.wan_ip), snapshot.wanIp)
        InfoRow(stringResource(R.string.dashboard_gateway), snapshot.wanGateway)
        InfoRow(stringResource(R.string.mac_address), snapshot.wanMac)
        InfoRow(stringResource(R.string.dashboard_dns), listOfNotNull(snapshot.dns1, snapshot.dns2).joinToString(", ").ifBlank { null })
        InfoRow(stringResource(R.string.dashboard_lan), listOfNotNull(snapshot.lanIp, snapshot.lanSubnetMask).joinToString(" / ").ifBlank { null })
    }
    InfoCard(stringResource(R.string.router_info), icon = Icons.Outlined.MonitorHeart) {
        InfoRow(stringResource(R.string.dashboard_cpu), Formatters.percent(snapshot.cpuPercent))
        InfoRow(stringResource(R.string.dashboard_ram), Formatters.percent(snapshot.memPercent))
        InfoRow(stringResource(R.string.dashboard_temperature), stringResource(R.string.dashboard_temperature_unsupported))
    }
    if (todayUsage != null && todayUsage.buckets.isNotEmpty()) {
        InfoCard(stringResource(R.string.usage_today_title)) {
            InfoRow(stringResource(R.string.usage_estimated_total), Formatters.bytes(todayUsage.estimatedBytes))
            if (todayUsage.coverageRatio > 0.0) {
                InfoRow(stringResource(R.string.usage_coverage), String.format(Locale.US, "%.1f%%", todayUsage.coverageRatio * 100.0))
            }
            lastSampleAt?.let { InfoRow(stringResource(R.string.usage_dashboard_last_sample), time.format(Date(it))) }
        }
    }
}
