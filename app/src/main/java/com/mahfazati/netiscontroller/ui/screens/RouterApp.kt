package com.mahfazati.netiscontroller.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mahfazati.netiscontroller.ui.theme.YellowHighlight

@Composable
fun RouterApp(viewModel: RouterViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsState()
    var selectedTab by remember { mutableStateOf(0) }

    if (!uiState.isLoggedIn) {
        LoginScreen(
            onLoginClick = { user, pass, ip -> viewModel.login(user, pass, ip) },
            isLoading = uiState.isLoading,
            error = uiState.error
        )
    } else {
        Scaffold(
            bottomBar = {
                NavigationBar {
                    NavigationBarItem(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        icon = { Icon(Icons.Default.Dashboard, "Dashboard") },
                        label = { Text("Dashboard") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        icon = { Icon(Icons.Default.Devices, "Devices") },
                        label = { Text("Devices") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        icon = { Icon(Icons.Default.Settings, "Settings") },
                        label = { Text("Settings") }
                    )
                }
            }
        ) { paddingValues ->
            when (selectedTab) {
                0 -> DashboardScreen(uiState = uiState, onRefresh = viewModel::refreshAllData, onLogout = viewModel::logout)
                1 -> DevicesScreen(uiState = uiState, onBlock = viewModel::blockDevice, onUnblock = viewModel::unblockDevice, onRefresh = viewModel::refreshAllData)
                2 -> SettingsScreen(uiState = uiState, onLogout = viewModel::logout)
            }
        }
    }
}

@Composable
fun SettingsScreen(uiState: UiState, onLogout: () -> Unit) {
    Column(modifier = Modifier.padding(16.dp)) {
        Text("Settings", style = MaterialTheme.typography.headlineMedium, color = YellowHighlight)
        Text("Router Model: ${uiState.routerInfo?.model ?: "Unknown"}", modifier = Modifier.padding(top = 16.dp))
        Text("Firmware: ${uiState.routerInfo?.firmware ?: "Unknown"}")
        Button(onClick = onLogout, modifier = Modifier.padding(top = 32.dp).fillMaxWidth()) {
            Text("Logout")
        }
    }
}