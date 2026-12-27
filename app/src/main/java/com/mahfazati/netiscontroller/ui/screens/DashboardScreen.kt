package com.mahfazati.netiscontroller.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mahfazati.netiscontroller.data.api.ConnectedDevice
import com.mahfazati.netiscontroller.ui.theme.*

@Composable
fun DashboardScreen(uiState: UiState, onRefresh: () -> Unit, onLogout: () -> Unit) {
    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Dashboard", style = MaterialTheme.typography.headlineMedium, color = YellowHighlight)
                IconButton(onClick = onLogout) { Icon(Icons.Default.ExitToApp, "Logout", tint = MaterialTheme.colorScheme.error) }
            }
        }
        item { RouterHealthCard(uiState) }
        item { QuickStatsCard(uiState) }
        item { Text("Connected Devices", style = MaterialTheme.typography.titleLarge, color = TextPrimary) }
        items(uiState.connectedDevices.take(5)) { device -> DeviceItemCard(device) }
        item {
            if (uiState.isLoading) Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = YellowHighlight) }
            else Button(onClick = onRefresh, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Refresh, null, modifier = Modifier.padding(end = 8.dp))
                Text("Refresh Data")
            }
        }
    }
}

@Composable
fun RouterHealthCard(uiState: UiState) {
    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = SurfaceCard)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("Router Health", style = MaterialTheme.typography.titleMedium, color = YellowHighlight)
            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                HealthIndicator("CPU", "${uiState.routerInfo?.cpuUsage ?: 0}%", Icons.Default.Memory)
                HealthIndicator("RAM", "${uiState.routerInfo?.ramUsage ?: 0}%", Icons.Default.Storage)
                HealthIndicator("Temp", "${uiState.routerInfo?.temperature ?: "N/A"}", Icons.Default.Thermostat)
            }
        }
    }
}

@Composable
fun HealthIndicator(label: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = YellowHighlight, modifier = Modifier.size(24.dp))
        Spacer(modifier = Modifier.height(4.dp))
        Text(value, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        Text(label, style = MaterialTheme.typography.labelMedium, color = TextSecondary)
    }
}

@Composable
fun QuickStatsCard(uiState: UiState) {
    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = DarkTeal)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("Quick Stats", style = MaterialTheme.typography.titleMedium, color = YellowHighlight)
            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                StatItem("Devices", "${uiState.connectedDevices.size}", Icons.Default.Devices)
                StatItem("Blocked", "${uiState.blockedDevices.size}", Icons.Default.Block)
                StatItem("WAN", uiState.wanInfo?.wanIp ?: "N/A", Icons.Default.Public)
            }
        }
    }
}

@Composable
fun StatItem(label: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(100.dp)) {
        Icon(icon, null, tint = YellowHighlight, modifier = Modifier.size(24.dp))
        Spacer(modifier = Modifier.height(4.dp))
        Text(value, style = MaterialTheme.typography.titleMedium, color = TextPrimary, maxLines = 1)
        Text(label, style = MaterialTheme.typography.labelMedium, color = TextSecondary)
    }
}

@Composable
fun DeviceItemCard(device: ConnectedDevice) {
    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = SurfaceCard)) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Devices, null, tint = Wifi5GColor, modifier = Modifier.size(32.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(device.name ?: "Unknown Device", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Text(device.mac, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                Text(device.ip, style = MaterialTheme.typography.labelMedium, color = TextTertiary)
            }
            Surface(shape = MaterialTheme.shapes.small, color = if (device.isOnline) SuccessGreen else ErrorRed) {
                Text(if (device.isOnline) "Online" else "Offline", modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), style = MaterialTheme.typography.labelMedium, color = DarkTealDark)
            }
        }
    }
}