package com.mahfazati.netiscontroller.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mahfazati.netiscontroller.ui.theme.*

@Composable
fun DevicesScreen(
    uiState: UiState,
    onBlock: (String) -> Unit,
    onUnblock: (String) -> Unit,
    onRefresh: () -> Unit
) {
    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("All Devices", style = MaterialTheme.typography.headlineMedium, color = YellowHighlight)
        }
        items(uiState.connectedDevices) { device ->
            DeviceActionCard(
                device = device,
                isBlocked = uiState.blockedDevices.any { it.mac.equals(device.mac, ignoreCase = true) },
                onBlock = onBlock,
                onUnblock = onUnblock
            )
        }
        item {
            if (uiState.isLoading) Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = YellowHighlight) }
            else Button(onClick = onRefresh, modifier = Modifier.fillMaxWidth()) { Text("Refresh List") }
        }
    }
}

@Composable
fun DeviceActionCard(device: com.mahfazati.netiscontroller.data.api.ConnectedDevice, isBlocked: Boolean, onBlock: (String) -> Unit, onUnblock: (String) -> Unit) {
    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = SurfaceCard)) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(device.name ?: "Unknown Device", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Text(device.mac, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                Text("IP: ${device.ip} | ${device.connectionType ?: "LAN"}", style = MaterialTheme.typography.labelMedium, color = TextTertiary)
            }
            if (isBlocked) {
                Button(onClick = { onUnblock(device.mac) }, colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen)) {
                    Icon(Icons.Default.CheckCircle, null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Unblock", color = DarkTealDark)
                }
            } else {
                Button(onClick = { onBlock(device.mac) }, colors = ButtonDefaults.buttonColors(containerColor = ErrorRed)) {
                    Icon(Icons.Default.Block, null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Block")
                }
            }
        }
    }
}