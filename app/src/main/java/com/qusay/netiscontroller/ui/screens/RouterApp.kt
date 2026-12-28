package com.qusay.netiscontroller.ui.screens

import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import androidx.navigation.NavType
import androidx.navigation.navArgument
import com.qusay.netiscontroller.data.router.AuthState
import com.qusay.netiscontroller.domain.devices.KnownDeviceView
import com.qusay.netiscontroller.domain.model.RefreshResult
import com.qusay.netiscontroller.domain.model.RouterRepositoryState
import com.qusay.netiscontroller.domain.net.PollingPolicy
import com.qusay.netiscontroller.domain.usage.DateRange
import com.qusay.netiscontroller.domain.usage.UsageSummary
import com.qusay.netiscontroller.ui.AppUiState
import com.qusay.netiscontroller.ui.AppViewModel
import com.qusay.netiscontroller.ui.components.NotificationPermissionEffect
import com.qusay.netiscontroller.ui.components.StatusBanner
import com.qusay.netiscontroller.ui.navigation.AppRoutes
import com.qusay.netiscontroller.ui.screens.devices.DeviceDetailScreen
import com.qusay.netiscontroller.ui.screens.devices.DevicesTabContent
import com.qusay.netiscontroller.ui.screens.devices.DevicesTabViewModel
import com.qusay.netiscontroller.ui.screens.export.ExportAction
import com.qusay.netiscontroller.ui.screens.export.ExportMessage
import com.qusay.netiscontroller.ui.screens.export.ExportViewModel
import com.qusay.netiscontroller.ui.screens.settings.NetworkScreen
import com.qusay.netiscontroller.ui.screens.settings.RouterInfoScreen
import com.qusay.netiscontroller.ui.screens.settings.SettingsScreen
import com.qusay.netiscontroller.ui.screens.usage.EmptyUsageScreen
import com.qusay.netiscontroller.ui.screens.usage.UsageScreen
import com.qusay.netiscontroller.ui.screens.wifi.WifiScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@Composable
fun RouterApp(viewModel: AppViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val loggedIn = uiState.auth is AuthState.LoggedIn
    val devicesViewModel: DevicesTabViewModel = hiltViewModel()
    val devices by devicesViewModel.devices.collectAsStateWithLifecycle()
    val todayUsage by devicesViewModel.todayUsage.collectAsStateWithLifecycle()
    val lastSampleAt by devicesViewModel.lastSampleAt.collectAsStateWithLifecycle()
    val macFilterActionRunning by devicesViewModel.macFilterActionRunning.collectAsStateWithLifecycle()
    val exportViewModel: ExportViewModel = hiltViewModel()
    val exportMessage by exportViewModel.message.collectAsStateWithLifecycle()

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
        devices = if (loggedIn) devices else emptyList(),
        todayUsage = if (loggedIn) todayUsage else null,
        lastSampleAt = if (loggedIn) lastSampleAt else null,
        onToggleMacFilter = devicesViewModel::toggleMacFilter,
        macFilterActionRunning = macFilterActionRunning,
        usageScreen = {
            UsageScreen(
                exportMessage = exportMessage,
                onExport = { action, uri, range -> exportViewModel.export(action, uri, range) },
            )
        },
        exportMessage = exportMessage,
        onExport = { action, uri, range -> exportViewModel.export(action, uri, range) },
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
    devices: List<KnownDeviceView> = emptyList(),
    todayUsage: UsageSummary? = null,
    lastSampleAt: Long? = null,
    usageScreen: (@Composable () -> Unit)? = null,
    exportMessage: ExportMessage? = null,
    onExport: (ExportAction, Uri, DateRange?) -> Unit = { _, _, _ -> },
    onToggleMacFilter: (KnownDeviceView) -> Unit = {},
    macFilterActionRunning: Boolean = false,
) {
    if (uiState.auth is AuthState.LoggedIn) {
        LoggedInScaffold(
            repository = uiState.repository,
            devices = devices,
            todayUsage = todayUsage,
            lastSampleAt = lastSampleAt,
            usageScreen = usageScreen,
            exportMessage = exportMessage,
            onExport = onExport,
            onRetry = onRetry,
            onLogout = onLogout,
            onToggleMacFilter = onToggleMacFilter,
            macFilterActionRunning = macFilterActionRunning,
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
            onRetry = onRetry,
        )
    }
}

@Composable
private fun LoggedInScaffold(
    repository: RouterRepositoryState,
    devices: List<KnownDeviceView>,
    todayUsage: UsageSummary?,
    lastSampleAt: Long?,
    usageScreen: (@Composable () -> Unit)?,
    exportMessage: ExportMessage?,
    onExport: (ExportAction, Uri, DateRange?) -> Unit,
    onRetry: () -> Unit,
    onLogout: (Boolean) -> Unit,
    onToggleMacFilter: (KnownDeviceView) -> Unit,
    macFilterActionRunning: Boolean,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: AppRoutes.DEVICES
    NotificationPermissionEffect(enabled = true)

    fun openTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        containerColor = androidx.compose.material3.MaterialTheme.colorScheme.background,
        bottomBar = {
            if (currentRoute != AppRoutes.DEVICE_DETAIL) {
                NavigationBar {
                NavigationBarItem(
                    selected = currentRoute == AppRoutes.DEVICES,
                    onClick = { openTab(AppRoutes.DEVICES) },
                    icon = { Icon(Icons.Default.Devices, contentDescription = null) },
                    label = { Text(stringResource(R.string.devices)) },
                )
                NavigationBarItem(
                    selected = currentRoute == AppRoutes.USAGE,
                    onClick = { openTab(AppRoutes.USAGE) },
                    icon = { Icon(Icons.Default.ShowChart, contentDescription = null) },
                    label = { Text(stringResource(R.string.usage)) },
                )
                NavigationBarItem(
                    selected = currentRoute == AppRoutes.SETTINGS,
                    onClick = { openTab(AppRoutes.SETTINGS) },
                    icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                    label = { Text(stringResource(R.string.settings)) },
                )
                }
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
                    DevicesTabContent(
                        devices = devices,
                        routerState = repository,
                        onOpenDevice = { mac -> navController.navigate(AppRoutes.deviceDetail(mac)) },
                        onRefresh = onRetry,
                        todayUsage = todayUsage,
                        lastSampleAt = lastSampleAt,
                        onOpenWifi = { navController.navigate(AppRoutes.WIFI) { launchSingleTop = true } },
                        onOpenUsage = { openTab(AppRoutes.USAGE) },
                        onToggleMacFilter = onToggleMacFilter,
                        macFilterActionRunning = macFilterActionRunning,
                    )
                }
                composable(
                    route = AppRoutes.DEVICE_DETAIL,
                    arguments = listOf(navArgument("mac") { type = NavType.StringType }),
                ) {
                    DeviceDetailScreen(onBack = { navController.popBackStack() })
                }
                composable(AppRoutes.USAGE) {
                    if (usageScreen != null) usageScreen() else EmptyUsageScreen()
                }
                composable(AppRoutes.SETTINGS) {
                    SettingsScreen(
                        onOpenRouterInfo = { navController.navigate(AppRoutes.ROUTER_INFO) },
                        onOpenWifi = { navController.navigate(AppRoutes.WIFI) },
                        onOpenNetwork = { navController.navigate(AppRoutes.NETWORK) },
                        onLogout = onLogout,
                        exportMessage = exportMessage,
                        onExport = onExport,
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
