package com.qusay.netiscontroller.ui.screens.devices

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Lan
import androidx.compose.material.icons.outlined.Laptop
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qusay.netiscontroller.domain.devices.DeviceConnection
import com.qusay.netiscontroller.domain.devices.DeviceStatus
import com.qusay.netiscontroller.domain.devices.KnownDeviceView
import com.qusay.netiscontroller.domain.model.RouterRepositoryState
import com.qusay.netiscontroller.domain.usage.UsageSummary
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.ui.screens.DashboardSection
import com.qusay.netiscontroller.ui.theme.successAccent
import com.qusay.netiscontroller.ui.theme.warningAccent

@Composable
fun DevicesTabScreen(
    onOpenDevice: (String) -> Unit,
    viewModel: DevicesTabViewModel,
    onRefresh: () -> Unit,
) {
    val devices by viewModel.devices.collectAsStateWithLifecycle()
    val routerState by viewModel.routerState.collectAsStateWithLifecycle()
    val todayUsage by viewModel.todayUsage.collectAsStateWithLifecycle()
    val lastSampleAt by viewModel.lastSampleAt.collectAsStateWithLifecycle()
    DevicesTabContent(
        devices = devices,
        routerState = routerState,
        onOpenDevice = onOpenDevice,
        onRefresh = onRefresh,
        todayUsage = todayUsage,
        lastSampleAt = lastSampleAt,
    )
}

@Composable
fun DevicesTabContent(
    devices: List<KnownDeviceView>,
    routerState: RouterRepositoryState,
    onOpenDevice: (String) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    todayUsage: UsageSummary? = null,
    lastSampleAt: Long? = null,
    onOpenWifi: (() -> Unit)? = null,
    onOpenUsage: (() -> Unit)? = null,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val needle = query.trim().lowercase()
    val filtered = if (needle.isEmpty()) {
        devices
    } else {
        devices.filter { device ->
            listOfNotNull(device.customName, device.routerHostname, device.ip, device.mac)
                .any { it.lowercase().contains(needle) }
        }
    }
    LazyColumn(modifier = modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 20.dp)) {
        item(key = "dashboard") {
            DashboardSection(
                state = routerState,
                devices = devices,
                onRefresh = onRefresh,
                todayUsage = todayUsage,
                lastSampleAt = lastSampleAt,
                onOpenWifi = onOpenWifi,
                onOpenUsage = onOpenUsage,
            )
        }
        item(key = "search") {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text(stringResource(R.string.search_devices)) },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = if (query.isEmpty()) null else {
                    {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Default.Close, stringResource(R.string.clear_search))
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        if (filtered.isEmpty()) {
            item(key = "empty") {
                Text(
                    text = stringResource(if (devices.isEmpty()) R.string.devices_empty else R.string.devices_no_matches),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
        } else {
            items(filtered, key = { it.mac }) { device ->
                DeviceRow(device = device, onClick = { onOpenDevice(device.mac) })
            }
        }
    }
}

@Composable
private fun DeviceRow(device: KnownDeviceView, onClick: () -> Unit) {
    val accent = when (device.status) {
        DeviceStatus.ONLINE -> successAccent
        DeviceStatus.OFFLINE -> MaterialTheme.colorScheme.onSurfaceVariant
        DeviceStatus.STALE -> warningAccent
    }
    val icon = when (device.icon) {
        "PHONE" -> Icons.Outlined.PhoneAndroid
        "LAPTOP" -> Icons.Outlined.Laptop
        "TV" -> Icons.Outlined.Tv
        "IOT" -> Icons.Outlined.Sensors
        "GAME" -> Icons.Outlined.SportsEsports
        else -> when (device.connection) {
            DeviceConnection.WIFI -> Icons.Outlined.Wifi
            DeviceConnection.ETHERNET_OR_OTHER -> Icons.Outlined.Lan
            null -> Icons.Outlined.Devices
        }
    }
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(shape = MaterialTheme.shapes.small, color = accent.copy(alpha = 0.12f)) {
                Icon(icon, null, Modifier.padding(10.dp).size(22.dp), tint = accent)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = device.customName ?: device.routerHostname ?: stringResource(R.string.device_unnamed),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Text(statusLabel(device.status), style = MaterialTheme.typography.labelMedium, color = accent)
                }
                Text(device.ip ?: stringResource(R.string.unavailable), style = MaterialTheme.typography.bodyMedium)
                Text(device.mac, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (device.isRandomMac) {
                    Text(stringResource(R.string.random_mac_badge), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                }
            }
        }
    }
}

@Composable
fun statusLabel(status: DeviceStatus): String = when (status) {
    DeviceStatus.ONLINE -> stringResource(R.string.online)
    DeviceStatus.OFFLINE -> stringResource(R.string.offline)
    DeviceStatus.STALE -> stringResource(R.string.stale_device)
}
