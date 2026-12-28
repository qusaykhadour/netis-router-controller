package com.qusay.netiscontroller.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.data.router.AuthState
import com.qusay.netiscontroller.domain.model.RefreshResult
import com.qusay.netiscontroller.domain.model.RouterRepositoryState
import com.qusay.netiscontroller.domain.net.PollingPolicy
import com.qusay.netiscontroller.ui.AppUiState
import com.qusay.netiscontroller.ui.AppViewModel
import com.qusay.netiscontroller.ui.components.PlaceholderText
import com.qusay.netiscontroller.ui.components.StatusBanner
import com.qusay.netiscontroller.ui.navigation.AppRoutes
import com.qusay.netiscontroller.ui.screens.settings.NetworkScreen
import com.qusay.netiscontroller.ui.screens.settings.RouterInfoScreen
import com.qusay.netiscontroller.ui.screens.settings.SettingsScreen
import com.qusay.netiscontroller.ui.screens.wifi.WifiScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@Composable
fun RouterApp(viewModel: AppViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val loggedIn = uiState.auth is AuthState.LoggedIn

    LaunchedEffect(loggedIn) {
        if (!loggedIn) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                val result = viewModel.pollOnce()
                val delayMs = if (result is RefreshResult.Failed) {
                    PollingPolicy.nextBackoffMs(viewModel.uiState.value.repository.consecutiveFailures)
                } else {
                    PollingPolicy.TICK_MS
                }
                delay(delayMs)
            }
        }
    }

    RouterAppContent(
        uiState = uiState,
        onLogin = viewModel::login,
        onConnectHost = viewModel::connectToHost,
        onRetry = viewModel::retry,
        onLogout = viewModel::logout,
        onPoll = viewModel::pollOnce,
    )
}

@Composable
fun RouterAppContent(
    uiState: AppUiState,
    onLogin: (String, Boolean) -> Unit,
    onConnectHost: (String) -> Unit,
    onRetry: () -> Unit,
    onLogout: (Boolean) -> Unit,
    onPoll: suspend () -> RefreshResult,
) {
    if (uiState.auth is AuthState.LoggedIn) {
        LoggedInScaffold(
            repository = uiState.repository,
            onRetry = onRetry,
            onLogout = onLogout,
        )
    } else {
        LoginScreen(
            auth = uiState.auth,
            isLoggingIn = uiState.isLoggingIn,
            failure = uiState.loginFailure,
            detectedHost = uiState.detectedHost,
            detectedModel = uiState.detectedModel,
            detectedVersion = uiState.detectedVersion,
            onLogin = onLogin,
            onConnectHost = onConnectHost,
        )
    }
}

@Composable
private fun LoggedInScaffold(
    repository: RouterRepositoryState,
    onRetry: () -> Unit,
    onLogout: (Boolean) -> Unit,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: AppRoutes.DEVICES

    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = currentRoute == AppRoutes.DEVICES,
                    onClick = {
                        navController.navigate(AppRoutes.DEVICES) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    icon = { Icon(Icons.Default.Devices, contentDescription = null) },
                    label = { Text(stringResource(R.string.devices)) },
                )
                NavigationBarItem(
                    selected = currentRoute == AppRoutes.USAGE,
                    onClick = {
                        navController.navigate(AppRoutes.USAGE) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    icon = { Icon(Icons.Default.ShowChart, contentDescription = null) },
                    label = { Text(stringResource(R.string.usage)) },
                )
                NavigationBarItem(
                    selected = currentRoute == AppRoutes.SETTINGS,
                    onClick = {
                        navController.navigate(AppRoutes.SETTINGS) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                    label = { Text(stringResource(R.string.settings)) },
                )
            }
        },
    ) { paddingValues ->
        Column(modifier = Modifier.fillMaxSize().padding(paddingValues)) {
            if (repository.connection == com.qusay.netiscontroller.domain.model.ConnectionStatus.OFFLINE) {
                StatusBanner(
                    text = stringResource(R.string.offline_banner),
                    actionLabel = stringResource(R.string.retry),
                    onAction = onRetry,
                )
            }
            NavHost(
                navController = navController,
                startDestination = AppRoutes.DEVICES,
                modifier = Modifier.weight(1f),
            ) {
                composable(AppRoutes.DEVICES) {
                    Column(
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                    ) {
                        DashboardSection(state = repository, onRefresh = onRetry)
                        Box(modifier = Modifier.padding(vertical = 8.dp)) {
                            PlaceholderText(text = stringResource(R.string.devices_placeholder))
                        }
                    }
                }
                composable(AppRoutes.USAGE) {
                    UsageScreen()
                }
                composable(AppRoutes.SETTINGS) {
                    SettingsScreen(
                        onOpenRouterInfo = { navController.navigate(AppRoutes.ROUTER_INFO) },
                        onOpenWifi = { navController.navigate(AppRoutes.WIFI) },
                        onOpenNetwork = { navController.navigate(AppRoutes.NETWORK) },
                        onLogout = onLogout,
                    )
                }
                composable(AppRoutes.ROUTER_INFO) {
                    RouterInfoScreen(onBack = { navController.popBackStack() })
                }
                composable(AppRoutes.WIFI) {
                    WifiScreen(onBack = { navController.popBackStack() })
                }
                composable(AppRoutes.NETWORK) {
                    NetworkScreen(onBack = { navController.popBackStack() })
                }
            }
        }
    }
}
