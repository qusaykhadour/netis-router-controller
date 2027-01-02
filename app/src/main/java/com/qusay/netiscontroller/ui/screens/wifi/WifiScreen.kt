package com.qusay.netiscontroller.ui.screens.wifi

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qusay.netiscontroller.data.operations.OperationRequest
import com.qusay.netiscontroller.data.operations.WifiSettings
import com.qusay.netiscontroller.data.router.WlanData
import com.qusay.netiscontroller.data.router.WlanSlot
import com.qusay.netiscontroller.domain.model.ConnectionStatus
import com.qusay.netiscontroller.domain.model.RouterRepositoryState
import com.qusay.netiscontroller.domain.wifi.ChannelOption
import com.qusay.netiscontroller.domain.wifi.WifiEnums
import com.qusay.netiscontroller.domain.wifi.WifiMode
import com.qusay.netiscontroller.domain.wifi.WifiSecurity
import com.qusay.netiscontroller.domain.wifi.WifiWidth
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.ui.components.InfoCard
import com.qusay.netiscontroller.ui.components.InfoRow
import com.qusay.netiscontroller.ui.components.PulseHeroCard
import com.qusay.netiscontroller.ui.components.PulseHeroGutter
import com.qusay.netiscontroller.ui.components.ScreenHeader
import com.qusay.netiscontroller.ui.components.percentLabel
import com.qusay.netiscontroller.ui.screens.PulseScrollBottomPadding
import com.qusay.netiscontroller.ui.screens.settings.SettingsViewModel
import com.qusay.netiscontroller.ui.screens.settings.WirelessCards
import com.qusay.netiscontroller.ui.screens.pulseBackground
import com.qusay.netiscontroller.ui.screens.pulseVerticalScroll

@Composable
fun WifiScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val saving by viewModel.wifiSaving.collectAsStateWithLifecycle()
    val wifiStatus by viewModel.wifiStatus.collectAsStateWithLifecycle()
    WifiContent(
        state = state,
        onRefresh = viewModel::refreshAll,
        onApplyWifi = viewModel::applyWifi,
        canApplyWifi = viewModel.wifiWritesEnabled && !saving && state.connection == ConnectionStatus.CONNECTED,
        wifiStatus = if (saving) R.string.wifi_saving else wifiStatus,
        loadPassword = viewModel::currentWifiPassword,
        header = {
            ScreenHeader(stringResource(R.string.settings_wifi), onBack) {
                IconButton(onClick = { viewModel.refreshAll() }) {
                    Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.dashboard_refresh),
                        tint = MaterialTheme.colorScheme.onBackground)
                }
            }
        },
    )
}

@Composable
fun WifiContent(
    state: RouterRepositoryState,
    onRefresh: (() -> Unit)?,
    modifier: Modifier = Modifier,
    onApplyWifi: ((OperationRequest) -> Unit)? = null,
    canApplyWifi: Boolean = false,
    wifiStatus: Int? = null,
    loadPassword: (suspend (WifiSettings) -> String?)? = null,
    header: (@Composable () -> Unit)? = null,
) {
    val wlan = state.wlan
    val radio = wlan?.radio
    val main = wlan?.let { data -> data.mainSlot?.takeIf { it.index == data.wl2gIdx } }
    val unavailable = stringResource(R.string.unavailable)
    Column(
        modifier = modifier.fillMaxSize().pulseBackground().pulseVerticalScroll()
            .padding(start = PulseHeroGutter, end = PulseHeroGutter, top = 22.dp, bottom = PulseScrollBottomPadding),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        header?.invoke()
        if (wlan == null || main == null) {
            Text(
                text = stringResource(R.string.wifi_no_data),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            val editable = if (onRefresh != null && onApplyWifi != null) WifiSettings.from(wlan, main.index) else null
            PulseHeroCard {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Wifi, null, tint = MaterialTheme.colorScheme.primary)
                    Text(stringResource(R.string.wifi_main_network), style = MaterialTheme.typography.titleLarge)
                }
                InfoRow(stringResource(R.string.ssid), main.ssid)
                InfoRow(
                    stringResource(R.string.label_status),
                    statusLabel(main.enabledState) ?: unavailable,
                )
                InfoRow(
                    stringResource(R.string.wifi_hidden_network),
                    visibilityLabel(main.hiddenState) ?: unavailable,
                )
                InfoRow(stringResource(R.string.security_type), securityLabel(main.encrypt))
                InfoRow(stringResource(R.string.wifi_mode_label), modeLabel(main.wlanBand))
                InfoRow(stringResource(R.string.channel_width), widthLabel(main.channelWidth))
                InfoRow(stringResource(R.string.channel), channelLabel(main.channel))
                InfoRow(stringResource(R.string.wifi_actual_channel), radio?.actualChannel?.toString())
                InfoRow(
                    stringResource(R.string.wifi_wps),
                    statusLabel(main.wscEnabled) ?: unavailable,
                )
                InfoRow(stringResource(R.string.wifi_tx_power), percentLabel(main.rfPower))
                if (editable != null && onApplyWifi != null) {
                    Spacer(Modifier.height(12.dp))
                    WifiSettingsEditor(editable, canApplyWifi, loadPassword, onApplyWifi)
                } else {
                    Text(stringResource(if (onRefresh == null) R.string.demo_read_only else R.string.wifi_read_only_note),
                        style = MaterialTheme.typography.bodySmall)
                }
                if (wifiStatus != null) Text(stringResource(wifiStatus), style = MaterialTheme.typography.bodySmall)
            }
        }

        WifiGuestNetworks(wlan)

        if (main != null) {
            val clients = radio?.clients.orEmpty()
            val clientTitle = if (radio?.clientsReported == true) stringResource(R.string.wifi_clients_count, clients.size)
            else stringResource(R.string.wifi_clients_unavailable)
            InfoCard(title = clientTitle, icon = Icons.Outlined.Devices) {
                Spacer(Modifier.height(8.dp))
                for (client in clients) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                            text = client.host?.takeIf { it.isNotBlank() && it != "*" } ?: client.mac,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            text = client.rssi?.let { "$it" } ?: stringResource(R.string.unavailable),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        if (header == null && onRefresh != null) {
            IconButton(onClick = onRefresh, modifier = Modifier.align(Alignment.End)) {
                Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.dashboard_refresh))
            }
        }
        if (onRefresh != null) WirelessCards(wlan)
    }
}

@Composable
internal fun WifiGuestNetworks(wlan: WlanData?) {
    if (wlan == null) return
    // Multiple SSID is the web admin's specific guest slot, not any secondary WLAN.
    val guestIndex = wlan.wl2gIdx?.takeIf { it >= 0 }?.plus(2)
    val guest = wlan.webGuestSlot?.takeIf { it.index == guestIndex }
    InfoCard(title = stringResource(R.string.wifi_guest_networks), icon = Icons.Outlined.Group) {
        Spacer(Modifier.height(8.dp))
        if (guest == null) Text(stringResource(R.string.unavailable))
        else {
            GuestRow(guest)
            Text(stringResource(R.string.wifi_guest_read_only), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun GuestRow(guest: WlanSlot) {
    val unavailable = stringResource(R.string.unavailable)
    InfoRow(stringResource(R.string.ssid), guest.ssid)
    InfoRow(stringResource(R.string.label_status), statusLabel(guest.enabledState) ?: unavailable)
    InfoRow(stringResource(R.string.net_security), securityLabel(guest.encrypt))
    InfoRow(stringResource(R.string.wifi_hidden_network), visibilityLabel(guest.hiddenState) ?: unavailable)
}

@Composable private fun statusLabel(value: Boolean?): String? = value?.let {
    stringResource(if (it) R.string.value_enabled else R.string.value_disabled)
}

@Composable internal fun visibilityLabel(hidden: Boolean?): String? = hidden?.let {
    stringResource(if (it) R.string.wifi_name_hidden else R.string.wifi_name_visible)
}

@Composable
internal fun securityLabel(value: Int?): String? = when (WifiEnums.security(value)) {
    WifiSecurity.OPEN -> stringResource(R.string.security_open)
    WifiSecurity.WPA_PSK -> stringResource(R.string.security_wpa_psk)
    WifiSecurity.WPA2_PSK -> stringResource(R.string.security_wpa2_psk)
    WifiSecurity.WPA_WPA2_PSK -> stringResource(R.string.security_wpa_wpa2_psk)
    null -> null
}

@Composable
internal fun modeLabel(value: Int?): String? = when (WifiEnums.mode(value)) {
    WifiMode.B -> stringResource(R.string.wifi_mode_b)
    WifiMode.G -> stringResource(R.string.wifi_mode_g)
    WifiMode.N -> stringResource(R.string.wifi_mode_n)
    WifiMode.BG -> stringResource(R.string.wifi_mode_bg)
    WifiMode.GN -> stringResource(R.string.wifi_mode_gn)
    WifiMode.BGN -> stringResource(R.string.wifi_mode_bgn)
    null -> null
}

@Composable
internal fun widthLabel(value: Int?): String? = when (WifiEnums.width(value)) {
    WifiWidth.M20 -> stringResource(R.string.wifi_width_mhz, 20)
    WifiWidth.M40 -> stringResource(R.string.wifi_width_mhz, 40)
    null -> null
}

@Composable
private fun channelLabel(value: Int?): String? = when (val option = WifiEnums.channel(value)) {
    ChannelOption.Auto -> stringResource(R.string.value_auto)
    is ChannelOption.Fixed -> option.channel.toString()
    null -> null
}
