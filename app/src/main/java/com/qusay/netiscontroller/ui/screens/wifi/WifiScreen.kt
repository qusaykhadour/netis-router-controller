package com.qusay.netiscontroller.ui.screens.wifi

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qusay.netiscontroller.data.operations.OperationRequest
import com.qusay.netiscontroller.data.operations.WifiSettings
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
import com.qusay.netiscontroller.ui.components.ScreenHeader
import com.qusay.netiscontroller.ui.screens.settings.SettingsViewModel
import com.qusay.netiscontroller.ui.screens.settings.WirelessCards
import com.qusay.netiscontroller.ui.screens.pulseBackground

@Composable
fun WifiScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val saving by viewModel.wifiSaving.collectAsStateWithLifecycle()
    val wifiStatus by viewModel.wifiStatus.collectAsStateWithLifecycle()
    Column(modifier = Modifier.fillMaxSize()) {
        ScreenHeader(
            title = stringResource(R.string.settings_wifi),
            onBack = onBack,
            action = {
                IconButton(onClick = { viewModel.refreshAll() }) {
                    Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.dashboard_refresh))
                }
            },
        )
        WifiContent(
            state = state,
            onRefresh = viewModel::refreshAll,
            onApplyWifi = viewModel::applyWifi,
            canApplyWifi = viewModel.wifiWritesEnabled && !saving && state.connection == ConnectionStatus.CONNECTED,
            wifiStatus = if (saving) R.string.wifi_saving else wifiStatus,
        )
    }
}

@Composable
fun WifiContent(
    state: RouterRepositoryState,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    onApplyWifi: ((OperationRequest) -> Unit)? = null,
    canApplyWifi: Boolean = false,
    wifiStatus: Int? = null,
) {
    val wlan = state.wlan
    val radio = wlan?.radio
    val mainIndex = wlan?.wl2gIdx ?: 0
    val main = wlan?.slots?.firstOrNull { it.index == mainIndex }
    Column(
        modifier = modifier.fillMaxSize().pulseBackground().imePadding().verticalScroll(rememberScrollState()).padding(17.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        if (wlan == null || main == null) {
            Text(
                text = stringResource(R.string.wifi_no_data),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            val editable = if (onApplyWifi != null) WifiSettings.from(wlan, mainIndex) else null
            InfoCard(title = stringResource(R.string.wifi_main_network), icon = Icons.Outlined.Wifi) {
                Spacer(Modifier.height(8.dp))
                InfoRow(stringResource(R.string.ssid), main.ssid)
                InfoRow(
                    stringResource(R.string.label_status),
                    if (main.enabled) stringResource(R.string.value_enabled) else stringResource(R.string.value_disabled),
                )
                InfoRow(
                    stringResource(R.string.wifi_hidden_network),
                    if (main.hidden) stringResource(R.string.value_enabled) else stringResource(R.string.value_disabled),
                )
                InfoRow(stringResource(R.string.security_type), securityLabel(main.encrypt))
                InfoRow(stringResource(R.string.wifi_mode_label), modeLabel(main.wlanBand))
                InfoRow(stringResource(R.string.channel_width), widthLabel(main.channelWidth))
                InfoRow(stringResource(R.string.channel), channelLabel(main.channel))
                InfoRow(stringResource(R.string.wifi_actual_channel), radio?.actualChannel?.toString())
                InfoRow(
                    stringResource(R.string.wifi_wps),
                    when (main.wscEnabled) {
                        true -> stringResource(R.string.value_enabled)
                        false -> stringResource(R.string.value_disabled)
                        null -> null
                    },
                )
                InfoRow(stringResource(R.string.wifi_tx_power), main.rfPower?.let { "$it%" })
                if (editable != null && onApplyWifi != null) {
                    Spacer(Modifier.height(12.dp))
                    WifiSettingsEditor(editable, canApplyWifi, onApplyWifi)
                }
                if (wifiStatus != null) Text(stringResource(wifiStatus), style = MaterialTheme.typography.bodySmall)
            }

            val guests = wlan.slots.filter { it.index in GUEST_INDEX_RANGE }
            if (guests.isNotEmpty()) {
                InfoCard(title = stringResource(R.string.wifi_guest_networks), icon = Icons.Outlined.Group) {
                    Spacer(Modifier.height(8.dp))
                    for (guest in guests) {
                        GuestRow(guest)
                    }
                    Text(stringResource(R.string.wifi_guest_read_only), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            val clients = radio?.clients.orEmpty()
            InfoCard(title = stringResource(R.string.wifi_clients_count, clients.size), icon = Icons.Outlined.Devices) {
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

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(when {
                        editable == null -> R.string.wifi_read_only_note
                        !canApplyWifi -> R.string.wifi_write_unavailable
                        else -> R.string.pe_guest_slot
                    }),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.dashboard_refresh))
                }
            }
        }
        WirelessCards(wlan)
    }
}

@Composable
private fun GuestRow(guest: WlanSlot) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.weight(1f)) {
            Text(text = stringResource(R.string.wifi_slot, guest.index + 1), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(text = guest.ssid ?: stringResource(R.string.unavailable), style = MaterialTheme.typography.bodyMedium)
        }
        Text(
            text = if (guest.enabled) stringResource(R.string.value_enabled) else stringResource(R.string.value_disabled),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun securityLabel(value: Int?): String? = when (WifiEnums.security(value)) {
    WifiSecurity.OPEN -> stringResource(R.string.security_open)
    WifiSecurity.WPA_PSK -> stringResource(R.string.security_wpa_psk)
    WifiSecurity.WPA2_PSK -> stringResource(R.string.security_wpa2_psk)
    WifiSecurity.WPA_WPA2_PSK -> stringResource(R.string.security_wpa_wpa2_psk)
    null -> null
}

@Composable
private fun modeLabel(value: Int?): String? = when (WifiEnums.mode(value)) {
    WifiMode.B -> "802.11b"
    WifiMode.G -> "802.11g"
    WifiMode.N -> "802.11n"
    WifiMode.BG -> "802.11b/g"
    WifiMode.GN -> "802.11g/n"
    WifiMode.BGN -> "802.11b/g/n"
    null -> null
}

@Composable
private fun widthLabel(value: Int?): String? = when (WifiEnums.width(value)) {
    WifiWidth.M20 -> "20 MHz"
    WifiWidth.M40 -> "40 MHz"
    null -> null
}

@Composable
private fun channelLabel(value: Int?): String? = when (val option = WifiEnums.channel(value)) {
    ChannelOption.Auto -> stringResource(R.string.value_auto)
    is ChannelOption.Fixed -> option.channel.toString()
    null -> null
}

private val GUEST_INDEX_RANGE = 1..4
