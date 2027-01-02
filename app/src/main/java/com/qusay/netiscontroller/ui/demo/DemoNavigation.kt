package com.qusay.netiscontroller.ui.demo

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.ui.components.InfoCard
import com.qusay.netiscontroller.ui.components.InfoRow
import com.qusay.netiscontroller.ui.components.NetisPanel
import com.qusay.netiscontroller.ui.components.PulseHeroGutter
import com.qusay.netiscontroller.ui.components.ScreenHeader
import com.qusay.netiscontroller.ui.navigation.AppRoutes
import com.qusay.netiscontroller.ui.screens.HomeScreen
import com.qusay.netiscontroller.ui.screens.Mark
import com.qusay.netiscontroller.ui.screens.PulseLine
import com.qusay.netiscontroller.ui.screens.PulseRoutes
import com.qusay.netiscontroller.ui.screens.PulseScrollBottomPadding
import com.qusay.netiscontroller.ui.screens.PulseSection
import com.qusay.netiscontroller.ui.screens.devices.DeviceDetailContent
import com.qusay.netiscontroller.ui.screens.devices.DevicesTabContent
import com.qusay.netiscontroller.ui.screens.pulseVerticalScroll
import com.qusay.netiscontroller.ui.screens.settings.NetworkPanel
import com.qusay.netiscontroller.ui.screens.settings.NetworkStatus
import com.qusay.netiscontroller.ui.screens.settings.RouterInfoContent
import com.qusay.netiscontroller.ui.screens.wifi.WifiContent
import com.qusay.netiscontroller.ui.screens.wifi.WifiGuestNetworks
import com.qusay.netiscontroller.ui.theme.tabular

internal fun demoNetworkPanels(route: String): List<NetworkPanel> = when (route) {
    PulseRoutes.LAN -> listOf(NetworkPanel.LAN)
    PulseRoutes.WAN -> listOf(NetworkPanel.WAN)
    else -> NetworkPanel.entries
}

/** Closed graph: navigation and exit are the only capabilities supplied by the host. */
internal fun NavGraphBuilder.demoDestinations(open: (String) -> Unit, back: () -> Unit, exit: () -> Unit) {
    val sample = DemoRouterFixtures
    val router = sample.repository
    composable(PulseRoutes.HOME) {
        HomeScreen(router, sample.devices, open, speedTest = { DemoSpeedTestCard() })
    }
    composable(AppRoutes.DEVICES) {
        DevicesTabContent(
            devices = sample.devices, routerState = router,
            onOpenDevice = { open(AppRoutes.deviceDetail(it)) }, onRefresh = null,
            todayUsage = sample.todayUsage, lastSampleAt = sample.sampleTime,
            onBack = back, onOpenLimits = { open(PulseRoutes.CLIENTS) }, onToggleMacFilter = null,
        )
    }
    composable(AppRoutes.DEVICE_DETAIL, arguments = listOf(navArgument("mac") { type = NavType.StringType })) { entry ->
        val mac = entry.arguments?.getString("mac")
        DeviceDetailContent(sample.devices.firstOrNull { it.mac == mac }, router, back, onSaveMetadata = null)
    }
    composable(AppRoutes.USAGE) { DemoUsageScreen() }
    composable(PulseRoutes.BLOCKED) { PulseSection(PulseRoutes.BLOCKED, router, open) }
    composable(AppRoutes.WIFI) {
        WifiContent(router, onRefresh = null, header = { ScreenHeader(stringResource(R.string.pulse_wifi), back) })
    }
    composable(PulseRoutes.GUEST) {
        PreviewPage(R.string.pulse_guest, back) { WifiGuestNetworks(router.wlan) }
    }
    listOf(PulseRoutes.NETWORK, AppRoutes.NETWORK, PulseRoutes.WAN, PulseRoutes.LAN).forEach { route ->
        composable(route) {
            val title = when (route) {
                PulseRoutes.WAN -> R.string.pulse_wan
                PulseRoutes.LAN -> R.string.pulse_lan
                else -> R.string.pulse_network
            }
            PreviewPage(title, back.takeUnless { route == PulseRoutes.NETWORK }) {
                if (route == PulseRoutes.NETWORK || route == AppRoutes.NETWORK) {
                    NetisPanel {
                        Column {
                            PulseLine(Mark.Wifi, stringResource(R.string.pulse_wifi)) { open(AppRoutes.WIFI) }
                            PulseLine(Mark.Guest, stringResource(R.string.pulse_guest)) { open(PulseRoutes.GUEST) }
                        }
                    }
                }
                NetworkStatus(router, demoNetworkPanels(route))
            }
        }
    }
    composable(PulseRoutes.APPS) {
        PreviewPage(R.string.pulse_apps, null) {
            NetisPanel {
                Column {
                    PulseLine(Mark.Clock, stringResource(R.string.usage)) { open(AppRoutes.USAGE) }
                    PulseLine(Mark.Speed, stringResource(R.string.pulse_limits)) { open(PulseRoutes.QOS) }
                    PulseLine(Mark.Clients, stringResource(R.string.pulse_per_device)) { open(PulseRoutes.CLIENTS) }
                    PulseLine(Mark.Ban, stringResource(R.string.pulse_blacklist)) { open(PulseRoutes.BLOCKED) }
                }
            }
        }
    }
    composable(PulseRoutes.QOS) {
        PreviewPage(R.string.pulse_limits, back) {
            router.qos?.let { Limits(R.string.pulse_global, it.speedDown, it.speedUp, R.string.unit_megabits_per_second) }
            NetisPanel {
                PulseLine(Mark.Clients, stringResource(R.string.pulse_per_device)) { open(PulseRoutes.CLIENTS) }
            }
        }
    }
    composable(PulseRoutes.CLIENTS) {
        PreviewPage(R.string.pulse_per_device, back) {
            router.qos?.rules?.forEach { rule ->
                Limits(R.string.pulse_limits, rule.ceilDown, rule.ceilUp, R.string.unit_kilobytes_per_second, rule.macAddr)
            }
        }
    }
    composable(AppRoutes.SETTINGS) {
        PreviewPage(R.string.pulse_system, null, R.string.demo_settings_notice) {
            NetisPanel {
                Column {
                    PulseLine(Mark.Router, stringResource(R.string.settings_router_info)) { open(AppRoutes.ROUTER_INFO) }
                    PulseLine(Mark.Gear, stringResource(R.string.tools_title)) { open(AppRoutes.ROUTER_TOOLS) }
                }
            }
            Button(onClick = exit, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.logout))
            }
        }
    }
    composable(AppRoutes.ROUTER_INFO) {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader(stringResource(R.string.settings_router_info), back)
            RouterInfoContent(router)
        }
    }
    listOf(AppRoutes.ROUTER_TOOLS, "${AppRoutes.ROUTER_TOOLS}/restart").forEach { route ->
        composable(route) {
            PreviewPage(R.string.tools_title, back, R.string.demo_tools_notice) {
                NetisPanel {
                    PulseLine(Mark.Router, stringResource(R.string.settings_router_info)) { open(AppRoutes.ROUTER_INFO) }
                }
            }
        }
    }
}

@Composable
private fun PreviewPage(
    title: Int,
    back: (() -> Unit)?,
    notice: Int = R.string.demo_read_only,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier.fillMaxSize().pulseVerticalScroll()
            .padding(start = PulseHeroGutter, end = PulseHeroGutter, top = 12.dp, bottom = PulseScrollBottomPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenHeader(stringResource(title), back)
        Text(stringResource(notice), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        content()
    }
}

@Composable
private fun Limits(title: Int, down: Long?, up: Long?, unit: Int, mac: String? = null) {
    val type = MaterialTheme.typography
    MaterialTheme(typography = type.copy(bodyMedium = type.bodyMedium.tabular())) {
        InfoCard(stringResource(title)) {
            if (mac != null) {
                val client = DemoRouterFixtures.devices.firstOrNull { it.mac == mac }
                InfoRow(stringResource(R.string.dashboard_device_name), client?.displayName)
                InfoRow(stringResource(R.string.mac_address), mac)
            }
            val suffix = stringResource(unit)
            InfoRow(stringResource(R.string.speed_test_download), down?.let { "$it $suffix" })
            InfoRow(stringResource(R.string.speed_test_upload), up?.let { "$it $suffix" })
        }
    }
}
