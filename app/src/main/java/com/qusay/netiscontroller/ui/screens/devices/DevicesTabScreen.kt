package com.qusay.netiscontroller.ui.screens.devices

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Lan
import androidx.compose.material.icons.outlined.Laptop
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qusay.netiscontroller.domain.devices.DeviceConnection
import com.qusay.netiscontroller.domain.devices.DeviceStatus
import com.qusay.netiscontroller.domain.devices.KnownDeviceView
import com.qusay.netiscontroller.domain.blocking.MacFilterInspector
import com.qusay.netiscontroller.domain.blocking.MacFilterMode
import com.qusay.netiscontroller.domain.model.RouterRepositoryState
import com.qusay.netiscontroller.domain.usage.UsageSummary
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.ui.components.PulseGlassDialog
import com.qusay.netiscontroller.ui.components.PulseHeroGutter
import com.qusay.netiscontroller.ui.components.PulsePressIndication
import com.qusay.netiscontroller.ui.components.bringFocusedInputIntoView
import com.qusay.netiscontroller.ui.components.pulseGlassSurface
import com.qusay.netiscontroller.ui.screens.DashboardSection
import com.qusay.netiscontroller.ui.screens.PulseScrollBottomPadding
import com.qusay.netiscontroller.ui.screens.pulseLazyScrollFade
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
    val todayUsage by viewModel.todayUsage.collectAsStateWithLifecycle(minActiveState = Lifecycle.State.RESUMED)
    val lastSampleAt by viewModel.lastSampleAt.collectAsStateWithLifecycle()
    val macFilterActionRunning by viewModel.macFilterActionRunning.collectAsStateWithLifecycle()
    DevicesTabContent(
        devices = devices,
        routerState = routerState,
        onOpenDevice = onOpenDevice,
        onRefresh = onRefresh,
        todayUsage = todayUsage,
        lastSampleAt = lastSampleAt,
        onToggleMacFilter = viewModel::toggleMacFilter,
        macFilterActionRunning = macFilterActionRunning,
    )
}

@Composable
fun DevicesTabContent(
    devices: List<KnownDeviceView>,
    routerState: RouterRepositoryState,
    onOpenDevice: (String) -> Unit,
    onRefresh: (() -> Unit)?,
    modifier: Modifier = Modifier,
    todayUsage: UsageSummary? = null,
    lastSampleAt: Long? = null,
    onBack: (() -> Unit)? = null,
    onOpenLimits: (() -> Unit)? = null,
    onToggleMacFilter: ((KnownDeviceView) -> Unit)? = {},
    macFilterActionRunning: Boolean = false,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var pendingMacFilterMac by rememberSaveable { mutableStateOf<String?>(null) }
    val needle = query.trim().lowercase()
    val filtered = if (needle.isEmpty()) {
        devices
    } else {
        devices.filter { device ->
            listOfNotNull(device.customName, device.routerHostname, device.ip, device.mac)
                .any { it.lowercase().contains(needle) }
        }
    }
    val listState = rememberLazyListState()
    LazyColumn(
        modifier = modifier.fillMaxSize().pulseLazyScrollFade(listState),
        state = listState,
        contentPadding = PaddingValues(top = 22.dp, bottom = PulseScrollBottomPadding),
    ) {
        item(key = "dashboard") {
            DashboardSection(
                state = routerState,
                devices = devices,
                onRefresh = onRefresh,
                todayUsage = todayUsage,
                lastSampleAt = lastSampleAt,
                onBack = onBack,
                onOpenLimits = onOpenLimits,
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
                 modifier = Modifier.fillMaxWidth().padding(horizontal = PulseHeroGutter, vertical = 4.dp)
                     .bringFocusedInputIntoView(),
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
                val canManageMac = onToggleMacFilter != null && MacFilterInspector.mode(routerState.filter) == MacFilterMode.BLACKLIST
                DeviceRow(
                    device = device,
                    isBlocked = MacFilterInspector.isBlocked(device.mac, routerState.filter),
                    canManageMac = canManageMac,
                    actionEnabled = !macFilterActionRunning,
                    onClick = { onOpenDevice(device.mac) },
                    onToggleMacFilter = { pendingMacFilterMac = device.mac },
                )
            }
        }
    }

    val pendingDevice = devices.firstOrNull { it.mac == pendingMacFilterMac }
    if (pendingDevice != null && onToggleMacFilter != null) {
        val isBlocked = MacFilterInspector.isBlocked(pendingDevice.mac, routerState.filter)
        PulseGlassDialog(
            onDismissRequest = { pendingMacFilterMac = null },
            title = {
                Text(
                    stringResource(
                        if (isBlocked) R.string.unblock_device_confirm_title
                        else R.string.block_device_confirm_title,
                    ),
                )
            },
            text = {
                Text(
                    stringResource(
                        if (isBlocked) R.string.unblock_device_confirm_message
                        else R.string.block_device_confirm_message,
                        pendingDevice.displayName ?: stringResource(R.string.device_unnamed),
                        pendingDevice.mac,
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingMacFilterMac = null
                        onToggleMacFilter(pendingDevice)
                    },
                ) {
                    Text(stringResource(if (isBlocked) R.string.unblock_device else R.string.block_device))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingMacFilterMac = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun DeviceRow(
    device: KnownDeviceView,
    isBlocked: Boolean,
    canManageMac: Boolean,
    actionEnabled: Boolean,
    onClick: () -> Unit,
    onToggleMacFilter: () -> Unit,
) {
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
    Column(Modifier.fillMaxWidth().padding(horizontal = PulseHeroGutter, vertical = 5.dp)
        .pulseGlassSurface(21.dp).clickable(interactionSource = remember { MutableInteractionSource() },
            indication = PulsePressIndication, role = Role.Button, onClick = onClick)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.background(accent.copy(alpha = 0.12f), RoundedCornerShape(12.dp))) {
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
                if (isBlocked && !canManageMac) {
                    Text(stringResource(R.string.demo_blocked), style = MaterialTheme.typography.labelMedium, color = warningAccent)
                }
                if (device.isRandomMac) {
                    Text(stringResource(R.string.random_mac_badge), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                }
            }
            if (canManageMac) {
                IconButton(
                    onClick = onToggleMacFilter,
                    enabled = actionEnabled,
                ) {
                    Icon(
                        imageVector = if (isBlocked) Icons.Outlined.LockOpen else Icons.Outlined.Block,
                        contentDescription = stringResource(
                            if (isBlocked) R.string.unblock_device else R.string.block_device,
                        ),
                        tint = MaterialTheme.colorScheme.primary,
                    )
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
