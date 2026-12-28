package com.qusay.netiscontroller.ui.screens.devices

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.domain.devices.DeviceStatus
import com.qusay.netiscontroller.domain.devices.KnownDeviceView
import com.qusay.netiscontroller.domain.model.RouterRepositoryState
import com.qusay.netiscontroller.domain.usage.UsageSummary
import com.qusay.netiscontroller.ui.screens.DashboardSection
import com.qusay.netiscontroller.ui.theme.SurfaceCard
import com.qusay.netiscontroller.ui.theme.TextSecondary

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
    Column(modifier = modifier.fillMaxSize()) {
        DashboardSection(
            state = routerState,
            devices = devices,
            onRefresh = onRefresh,
            todayUsage = todayUsage,
            lastSampleAt = lastSampleAt,
        )
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text(stringResource(R.string.search_devices)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        )
        if (devices.isEmpty()) {
            Text(
                text = stringResource(R.string.devices_empty),
                style = MaterialTheme.typography.bodyLarge,
                color = TextSecondary,
                modifier = Modifier.padding(16.dp),
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 8.dp),
            ) {
                items(filtered, key = { it.mac }) { device ->
                    DeviceRow(device = device, onClick = { onOpenDevice(device.mac) })
                }
            }
        }
    }
}

@Composable
private fun DeviceRow(device: KnownDeviceView, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = SurfaceCard),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = device.customName ?: device.routerHostname ?: stringResource(R.string.device_unnamed),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = statusLabel(device.status),
                    style = MaterialTheme.typography.labelLarge,
                    color = TextSecondary,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = device.ip ?: stringResource(R.string.unavailable),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                if (device.isRandomMac) {
                    Text(
                        text = stringResource(R.string.random_mac_badge),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            }
            Text(
                text = device.mac,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

@Composable
fun statusLabel(status: DeviceStatus): String = when (status) {
    DeviceStatus.ONLINE -> stringResource(R.string.online)
    DeviceStatus.OFFLINE -> stringResource(R.string.offline)
    DeviceStatus.STALE -> stringResource(R.string.stale_device)
}
