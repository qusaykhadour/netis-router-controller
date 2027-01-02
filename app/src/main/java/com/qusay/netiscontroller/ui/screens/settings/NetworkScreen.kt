package com.qusay.netiscontroller.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lan
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qusay.netiscontroller.domain.model.RouterRepositoryState
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.ui.components.InfoCard
import com.qusay.netiscontroller.ui.components.InfoRow
import com.qusay.netiscontroller.ui.components.ScreenHeader
import com.qusay.netiscontroller.ui.screens.PulseRoutes
import com.qusay.netiscontroller.ui.screens.PulseScrollBottomPadding
import com.qusay.netiscontroller.ui.screens.pulseVerticalScroll
import com.qusay.netiscontroller.ui.navigation.AppRoutes

@Composable
fun NetworkScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
    initialRoute: String = AppRoutes.NETWORK,
    open: (String) -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Column(modifier = Modifier.fillMaxSize()) {
        if (initialRoute != PulseRoutes.NETWORK) {
            ScreenHeader(title = stringResource(R.string.settings_network), onBack = onBack)
        }
        NetworkEditor(state, initialRoute, open)
    }
}

@Composable
fun NetworkContent(
    state: RouterRepositoryState,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize().pulseVerticalScroll()
            .padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = PulseScrollBottomPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        NetworkStatus(state)
    }
}

internal enum class NetworkPanel { WAN, LAN, TIME }

@Composable
internal fun NetworkStatus(state: RouterRepositoryState, panels: List<NetworkPanel> = NetworkPanel.entries) {
    val wanLan = state.wanLan
    if (NetworkPanel.WAN in panels) {
        InfoCard(title = stringResource(R.string.dashboard_wan), icon = Icons.Outlined.Language) {
            Spacer(Modifier.height(8.dp))
            InfoRow(
                stringResource(R.string.label_connection),
                when (wanLan?.connected) {
                    true -> stringResource(R.string.connected)
                    false -> stringResource(R.string.disconnected)
                    null -> null
                },
            )
            InfoRow(stringResource(R.string.wan_ip), wanLan?.wanIp)
            InfoRow(stringResource(R.string.dashboard_gateway), wanLan?.wanDefGw)
            InfoRow(stringResource(R.string.mac_address), wanLan?.wanMac)
            InfoRow(
                stringResource(R.string.dashboard_dns),
                listOfNotNull(wanLan?.dns1, wanLan?.dns2).takeIf { it.isNotEmpty() }?.joinToString(", "),
            )
        }
    }
    if (NetworkPanel.LAN in panels) {
        InfoCard(title = stringResource(R.string.dashboard_lan), icon = Icons.Outlined.Lan) {
            Spacer(Modifier.height(8.dp))
            InfoRow(stringResource(R.string.ip_address), wanLan?.lanIpAddr)
            InfoRow(stringResource(R.string.label_subnet_mask), wanLan?.lanSubMask)
            InfoRow(stringResource(R.string.label_dhcp), wanLan?.dhcpEnabledRaw?.toString())
            InfoRow(
                stringResource(R.string.label_dhcp_range),
                if (wanLan?.dhcpClientStart != null && wanLan.dhcpClientEnd != null) {
                    "${wanLan.dhcpClientStart} – ${wanLan.dhcpClientEnd}"
                } else {
                    null
                },
            )
            InfoRow(
                stringResource(R.string.label_lease_time),
                wanLan?.dhcpLeaseTime?.let { stringResource(R.string.value_seconds, it) },
            )
            InfoRow(
                stringResource(R.string.label_stp),
                when (wanLan?.stpEnabled) {
                    true -> stringResource(R.string.value_enabled)
                    false -> stringResource(R.string.value_disabled)
                    null -> null
                },
            )
            InfoRow(stringResource(R.string.label_domain), wanLan?.domainName)
        }
    }
    if (NetworkPanel.TIME in panels) {
        val time = state.time
        InfoCard(title = stringResource(R.string.label_ntp), icon = Icons.Outlined.Schedule) {
            Spacer(Modifier.height(8.dp))
            InfoRow(
                stringResource(R.string.label_ntp),
                when (time?.ntpEnabled) {
                    true -> stringResource(R.string.value_enabled)
                    false -> stringResource(R.string.value_disabled)
                    null -> null
                },
            )
            InfoRow(stringResource(R.string.label_ntp_server), time?.ntpServIp)
            InfoRow(stringResource(R.string.label_timezone), time?.ntpTimeZone)
            InfoRow(stringResource(R.string.label_router_time), time?.timeNow)
        }
    }
}
