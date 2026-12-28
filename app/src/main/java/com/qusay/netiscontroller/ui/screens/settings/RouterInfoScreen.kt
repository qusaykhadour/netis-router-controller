package com.qusay.netiscontroller.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.domain.model.RouterRepositoryState
import com.qusay.netiscontroller.ui.components.InfoCard
import com.qusay.netiscontroller.ui.components.ScreenHeader
import com.qusay.netiscontroller.ui.theme.TextSecondary
import com.qusay.netiscontroller.util.Formatters

@Composable
fun RouterInfoScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Column(modifier = Modifier.fillMaxSize()) {
        ScreenHeader(title = stringResource(R.string.router_info), onBack = onBack)
        RouterInfoContent(state = state)
    }
}

@Composable
fun RouterInfoContent(
    state: RouterRepositoryState,
    modifier: Modifier = Modifier,
) {
    val dashboard = state.dashboard
    val info = state.info
    val wanLan = state.wanLan
    val time = state.time
    val unavailable = stringResource(R.string.unavailable)
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        InfoCard(title = stringResource(R.string.router_info)) {
            Spacer(Modifier.height(8.dp))
            InfoRow(stringResource(R.string.dashboard_model), info?.identity?.model ?: dashboard?.model)
            InfoRow(stringResource(R.string.dashboard_version), info?.identity?.version ?: dashboard?.version)
            InfoRow(
                stringResource(R.string.dashboard_device_name),
                info?.deviceName ?: wanLan?.deviceName ?: dashboard?.deviceName,
            )
            InfoRow(stringResource(R.string.uptime), Formatters.uptime(info?.uptimeSeconds ?: dashboard?.uptimeSeconds))
            InfoRow(stringResource(R.string.dashboard_cpu), Formatters.percent(info?.cpuPercent ?: dashboard?.cpuPercent))
            InfoRow(stringResource(R.string.dashboard_ram), Formatters.percent(info?.memPercent ?: dashboard?.memPercent))
            InfoRow(stringResource(R.string.label_wireless_rate), info?.wirelessRate)
            InfoRow(stringResource(R.string.label_flash), info?.flash)
        }

        InfoCard(title = stringResource(R.string.dashboard_wan)) {
            Spacer(Modifier.height(8.dp))
            InfoRow(stringResource(R.string.wan_ip), wanLan?.wanIp ?: dashboard?.wanIp)
            InfoRow(stringResource(R.string.dashboard_gateway), wanLan?.wanDefGw ?: dashboard?.wanGateway)
            InfoRow(stringResource(R.string.dashboard_lan), wanLan?.lanIpAddr ?: dashboard?.lanIp)
            InfoRow(
                stringResource(R.string.dashboard_dns),
                listOfNotNull(wanLan?.dns1 ?: dashboard?.dns1, wanLan?.dns2 ?: dashboard?.dns2)
                    .takeIf { it.isNotEmpty() }?.joinToString(", "),
            )
            InfoRow(
                stringResource(R.string.label_ntp),
                when (time?.ntpEnabled) {
                    true -> stringResource(R.string.value_enabled)
                    false -> stringResource(R.string.value_disabled)
                    null -> null
                },
            )
            InfoRow(stringResource(R.string.label_router_time), time?.timeNow)
        }

        InfoCard(title = stringResource(R.string.dashboard_health)) {
            Spacer(Modifier.height(8.dp))
            InfoRow(stringResource(R.string.temperature), unavailable)
            InfoRow(stringResource(R.string.label_fiber), unavailable)
            InfoRow(stringResource(R.string.label_dsl), unavailable)
        }
        Text(
            text = stringResource(R.string.unsupported_note),
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
        )
    }
}

@Composable
internal fun InfoRow(label: String, value: String?) {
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
