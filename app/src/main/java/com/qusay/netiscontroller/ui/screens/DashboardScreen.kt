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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalConfiguration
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
import com.qusay.netiscontroller.ui.components.PulseHeroCard
import com.qusay.netiscontroller.ui.components.PulseHeroGutter
import com.qusay.netiscontroller.ui.components.ScreenHeader
import com.qusay.netiscontroller.ui.components.StatusBanner
import com.qusay.netiscontroller.ui.components.dataSizeLabel
import com.qusay.netiscontroller.ui.components.percentLabel
import com.qusay.netiscontroller.ui.components.uptimeLabel
import com.qusay.netiscontroller.ui.theme.TabularMetricLargeStyle
import com.qusay.netiscontroller.ui.theme.successAccent
import com.qusay.netiscontroller.ui.theme.warningAccent
import java.text.SimpleDateFormat
import java.util.Date

@Composable
fun DashboardSection(
    state: RouterRepositoryState,
    onRefresh: (() -> Unit)?,
    modifier: Modifier = Modifier,
    devices: List<KnownDeviceView> = emptyList(),
    todayUsage: UsageSummary? = null,
    lastSampleAt: Long? = null,
    onBack: (() -> Unit)? = null,
    onOpenLimits: (() -> Unit)? = null,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val snapshot = state.dashboard
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = PulseHeroGutter, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ScreenHeader(stringResource(R.string.pulse_clients), onBack) {
            if (onRefresh != null) IconButton(onClick = onRefresh, enabled = !state.isRefreshing) {
                Icon(Icons.Default.Refresh, stringResource(R.string.dashboard_refresh))
            }
        }
        if (snapshot == null) {
            Text(stringResource(R.string.dashboard_no_data), color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            PulseHeroCard {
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
                        dataSizeLabel(snapshot.connSpeedBytesPerSec, perSecond = true) ?: stringResource(R.string.unavailable),
                        MaterialTheme.colorScheme.primary, Modifier.weight(1f),
                    )
                    val total = todayUsage?.takeIf { it.buckets.isNotEmpty() }?.let { dataSizeLabel(it.estimatedBytes) }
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
            if (expanded) DashboardDetails(state, snapshot, todayUsage, lastSampleAt)
        }
        if (state.connection == ConnectionStatus.OFFLINE || state.connection == ConnectionStatus.RECONNECTING) {
            StatusBanner(text = stringResource(R.string.stale_warning))
        }
        if (onOpenLimits != null) TextButton(onClick = onOpenLimits, modifier = Modifier.align(Alignment.End)) {
            Text(stringResource(R.string.pulse_per_device))
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Metric(stringResource(R.string.online), devices.count { it.status == DeviceStatus.ONLINE }.toString(), successAccent, Modifier.weight(1f))
            Metric(stringResource(R.string.offline), devices.count { it.status == DeviceStatus.OFFLINE }.toString(), MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
            Metric(stringResource(R.string.stale_device), devices.count { it.status == DeviceStatus.STALE }.toString(), warningAccent, Modifier.weight(1f))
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
        Text(value, style = TabularMetricLargeStyle, color = accent)
    }
}

@Composable
private fun DashboardDetails(
    state: RouterRepositoryState,
    snapshot: DashboardSnapshot,
    todayUsage: UsageSummary?,
    lastSampleAt: Long?,
) {
    val time = SimpleDateFormat("HH:mm:ss", LocalConfiguration.current.locales[0])
    InfoCard(stringResource(R.string.dashboard_router), icon = Icons.Outlined.Router) {
        InfoRow(stringResource(R.string.dashboard_version), snapshot.version)
        InfoRow(stringResource(R.string.dashboard_device_name), snapshot.deviceName)
        InfoRow(stringResource(R.string.uptime), uptimeLabel(snapshot.uptimeSeconds))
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
        InfoRow(stringResource(R.string.dashboard_cpu), percentLabel(snapshot.cpuPercent))
        InfoRow(stringResource(R.string.dashboard_ram), percentLabel(snapshot.memPercent))
        InfoRow(stringResource(R.string.dashboard_temperature), stringResource(R.string.dashboard_temperature_unsupported))
    }
    if (todayUsage != null && todayUsage.buckets.isNotEmpty()) {
        InfoCard(stringResource(R.string.usage_today_title)) {
            InfoRow(stringResource(R.string.usage_estimated_total), dataSizeLabel(todayUsage.estimatedBytes))
            if (todayUsage.coverageRatio > 0.0) {
                InfoRow(stringResource(R.string.usage_coverage), stringResource(R.string.value_percent_decimal, todayUsage.coverageRatio * 100.0))
            }
            lastSampleAt?.let { InfoRow(stringResource(R.string.usage_dashboard_last_sample), time.format(Date(it))) }
        }
    }
}
