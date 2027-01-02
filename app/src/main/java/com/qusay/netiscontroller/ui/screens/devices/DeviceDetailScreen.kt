package com.qusay.netiscontroller.ui.screens.devices

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lan
import com.qusay.netiscontroller.ui.components.PulseGlassDialog
import com.qusay.netiscontroller.ui.components.PulsePopupOption
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qusay.netiscontroller.domain.blocking.MacFilterInspector
import com.qusay.netiscontroller.domain.blocking.MacFilterMode
import com.qusay.netiscontroller.domain.devices.DeviceCategory
import com.qusay.netiscontroller.domain.devices.DeviceConnection
import com.qusay.netiscontroller.domain.devices.DeviceIcon
import com.qusay.netiscontroller.domain.devices.KnownDeviceView
import com.qusay.netiscontroller.domain.model.RouterRepositoryState
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.ui.components.InfoCard
import com.qusay.netiscontroller.ui.components.InfoRow
import com.qusay.netiscontroller.ui.components.ScreenHeader
import com.qusay.netiscontroller.ui.components.bringFocusedInputIntoView
import com.qusay.netiscontroller.ui.screens.PulseScrollBottomPadding
import com.qusay.netiscontroller.ui.screens.pulseVerticalScroll
import java.text.SimpleDateFormat
import java.util.Date

@Composable
fun DeviceDetailScreen(
    onBack: () -> Unit,
    viewModel: DeviceDetailViewModel = hiltViewModel(),
    onBlockDevice: (String) -> Unit = {},
    onUnblockDevice: (String) -> Unit = {},
) {
    val device by viewModel.device.collectAsStateWithLifecycle()
    val routerState by viewModel.routerState.collectAsStateWithLifecycle()
    DeviceDetailContent(
        device = device,
        routerState = routerState,
        onBack = onBack,
        onSaveMetadata = { name, category, icon ->
            device?.let { viewModel.updateMetadata(it.mac, name, category, icon) }
        },
        onBlockDevice = onBlockDevice,
        onUnblockDevice = onUnblockDevice,
    )
}

@Composable
fun DeviceDetailContent(
    device: KnownDeviceView?,
    routerState: RouterRepositoryState,
    onBack: () -> Unit,
    onSaveMetadata: ((String?, String?, String?) -> Unit)?,
    modifier: Modifier = Modifier,
    onBlockDevice: (String) -> Unit = {},
    onUnblockDevice: (String) -> Unit = {},
) {
    var showDialog by rememberSaveable { mutableStateOf(false) }
    var showBlockConfirmation by rememberSaveable { mutableStateOf(false) }
    val isBlocked = device?.let { MacFilterInspector.isBlocked(it.mac, routerState.filter) } == true
    val canManageMac = onSaveMetadata != null && MacFilterInspector.mode(routerState.filter) == MacFilterMode.BLACKLIST
    val title = device?.displayName ?: stringResource(R.string.device_unnamed)
    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(title = title, onBack = onBack)
        if (device == null) {
            Text(
                text = stringResource(R.string.device_not_found),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        } else {
            Column(
                modifier = Modifier.fillMaxSize().pulseVerticalScroll()
                    .padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = PulseScrollBottomPadding),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (onSaveMetadata == null) {
                    Text(stringResource(R.string.demo_device_notice), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (isBlocked) Text(stringResource(R.string.demo_blocked), color = MaterialTheme.colorScheme.secondary)
                }
                InfoCard(title = stringResource(R.string.devices), icon = Icons.Outlined.Devices) {
                    Spacer(Modifier.height(8.dp))
                    InfoRow(
                        stringResource(R.string.custom_name),
                        device.customName ?: device.routerHostname,
                    )
                    InfoRow(stringResource(R.string.dashboard_device_name), device.routerHostname)
                    InfoRow(stringResource(R.string.ip_address), device.ip)
                    InfoRow(stringResource(R.string.mac_address), device.mac)
                    InfoRow(
                        stringResource(R.string.label_status),
                        statusLabel(device.status),
                    )
                    InfoRow(
                        stringResource(R.string.connection_type),
                        when (device.connection) {
                            DeviceConnection.WIFI -> stringResource(R.string.connection_wifi)
                            DeviceConnection.ETHERNET_OR_OTHER -> stringResource(R.string.connection_wired)
                            null -> null
                        },
                    )
                }
                InfoCard(title = stringResource(R.string.settings_network), icon = Icons.Outlined.Lan) {
                    Spacer(Modifier.height(8.dp))
                    InfoRow(stringResource(R.string.ssid), device.ssid)
                    InfoRow(stringResource(R.string.signal_strength), device.rssi?.toString())
                    InfoRow(
                        stringResource(R.string.label_tx_packets),
                        device.txPackets?.let { pluralStringResource(R.plurals.value_packets, pluralQuantity(it), it) },
                    )
                    InfoRow(
                        stringResource(R.string.label_rx_packets),
                        device.rxPackets?.let { pluralStringResource(R.plurals.value_packets, pluralQuantity(it), it) },
                    )
                    InfoRow(stringResource(R.string.label_first_seen), formatTimestamp(device.firstSeen))
                    InfoRow(stringResource(R.string.label_last_seen), formatTimestamp(device.lastSeen))
                    if (device.isRandomMac) {
                        InfoRow(stringResource(R.string.random_mac_badge), stringResource(R.string.value_enabled))
                    }
                }

                if (canManageMac) {
                    if (isBlocked) {
                        Button(
                            onClick = { onUnblockDevice(device.mac) },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondary,
                            ),
                        ) {
                            Text(stringResource(R.string.unblock_device))
                        }
                    } else {
                        Button(
                            onClick = { showBlockConfirmation = true },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                            ),
                        ) {
                            Text(stringResource(R.string.block_device))
                        }
                    }
                }

                if (onSaveMetadata != null) OutlinedButton(
                    onClick = { showDialog = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.edit_device))
                }

                InfoCard(title = stringResource(R.string.unavailable_fields_title), icon = Icons.Outlined.Info) {
                    Spacer(Modifier.height(8.dp))
                    InfoRow(stringResource(R.string.label_link_speed), null)
                    InfoRow(stringResource(R.string.label_connection_duration), null)
                    InfoRow(stringResource(R.string.label_instant_speed), null)
                    InfoRow(stringResource(R.string.label_device_usage), null)
                }
            }
        }
    }

    if (canManageMac && showBlockConfirmation && device != null) {
        PulseGlassDialog(
            onDismissRequest = { showBlockConfirmation = false },
            title = { Text(stringResource(R.string.block_device_confirm_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.block_device_confirm_message,
                        device.displayName ?: stringResource(R.string.device_unnamed),
                        device.mac,
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showBlockConfirmation = false
                        onBlockDevice(device.mac)
                    },
                ) { Text(stringResource(R.string.block_device)) }
            },
            dismissButton = {
                TextButton(onClick = { showBlockConfirmation = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (onSaveMetadata != null && showDialog && device != null) {
        EditDeviceDialog(
            device = device,
            onDismiss = { showDialog = false },
            onSave = { name, category, icon ->
                showDialog = false
                onSaveMetadata(name, category, icon)
            },
        )
    }
}

@Composable
private fun EditDeviceDialog(
    device: KnownDeviceView,
    onDismiss: () -> Unit,
    onSave: (String?, String?, String?) -> Unit,
) {
    var name by remember { mutableStateOf(device.customName.orEmpty()) }
    var category by remember { mutableStateOf(device.category) }
    var icon by remember { mutableStateOf(device.icon) }

    PulseGlassDialog(
        onDismissRequest = onDismiss,
        acceptsTextInput = true,
        title = { Text(stringResource(R.string.edit_device)) },
        flushBody = true,
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp).bringFocusedInputIntoView(),
                    label = { Text(stringResource(R.string.custom_name)) },
                    singleLine = true,
                    shape = RoundedCornerShape(13.dp),
                )
                Text(stringResource(R.string.category), Modifier.padding(horizontal = 18.dp),
                    style = MaterialTheme.typography.labelLarge)
                Column(Modifier.selectableGroup()) {
                    for (option in DeviceCategory.values()) {
                        PulsePopupOption(categoryLabel(option), category == option.name,
                            { category = if (category == option.name) null else option.name })
                    }
                }
                Text(stringResource(R.string.label_icon), Modifier.padding(horizontal = 18.dp),
                    style = MaterialTheme.typography.labelLarge)
                Column(Modifier.selectableGroup()) {
                    for (option in DeviceIcon.values()) {
                        PulsePopupOption(iconLabel(option), icon == option.name,
                            { icon = if (icon == option.name) null else option.name })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(name.trim().takeIf { it.isNotEmpty() }, category, icon)
                },
            ) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

@Composable
private fun categoryLabel(category: DeviceCategory): String = when (category) {
    DeviceCategory.PHONE -> stringResource(R.string.category_phone)
    DeviceCategory.COMPUTER -> stringResource(R.string.category_computer)
    DeviceCategory.TV -> stringResource(R.string.category_tv)
    DeviceCategory.IOT -> stringResource(R.string.category_iot)
    DeviceCategory.CONSOLE -> stringResource(R.string.category_console)
    DeviceCategory.OTHER -> stringResource(R.string.category_other)
}

@Composable
private fun iconLabel(icon: DeviceIcon): String = when (icon) {
    DeviceIcon.PHONE -> stringResource(R.string.icon_phone)
    DeviceIcon.LAPTOP -> stringResource(R.string.icon_laptop)
    DeviceIcon.TV -> stringResource(R.string.icon_tv)
    DeviceIcon.IOT -> stringResource(R.string.icon_iot)
    DeviceIcon.GAME -> stringResource(R.string.icon_game)
    DeviceIcon.UNKNOWN -> stringResource(R.string.icon_unknown)
}

@Composable
private fun formatTimestamp(timestamp: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm", LocalConfiguration.current.locales[0]).format(Date(timestamp))

private fun pluralQuantity(count: Long): Int =
    if (count in 0L..Int.MAX_VALUE.toLong()) count.toInt() else (100L + count.mod(100L)).toInt()
