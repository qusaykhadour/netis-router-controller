package com.qusay.netiscontroller.ui.screens

import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.automirrored.outlined.ShowChart
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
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
import androidx.navigation.NavType
import androidx.navigation.navArgument
import com.qusay.netiscontroller.data.prefs.AppAppearance
import com.qusay.netiscontroller.data.prefs.AppLanguage
import com.qusay.netiscontroller.data.prefs.AppTheme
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
import com.qusay.netiscontroller.ui.screens.settings.MonitoringSettings
import com.qusay.netiscontroller.ui.screens.settings.MonitoringSettingsViewModel
import com.qusay.netiscontroller.ui.screens.settings.RouterInfoScreen
import com.qusay.netiscontroller.ui.screens.settings.SettingsScreen
import com.qusay.netiscontroller.ui.screens.tools.RouterToolsScreen
import com.qusay.netiscontroller.ui.screens.usage.EmptyUsageScreen
import com.qusay.netiscontroller.ui.screens.usage.UsageScreen
import com.qusay.netiscontroller.ui.screens.wifi.WifiScreen
import com.qusay.netiscontroller.ui.theme.RouterPresentation
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@Composable
fun RouterApp(viewModel: AppViewModel = hiltViewModel()) {
    val appearance = viewModel.appearance.collectAsStateWithLifecycle().value ?: return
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
    val monitoringViewModel: MonitoringSettingsViewModel = hiltViewModel()
    val monitoring by monitoringViewModel.settings.collectAsStateWithLifecycle(initialValue = null)
    NotificationPermissionEffect(enabled = loggedIn && monitoring?.let {
        it.newDeviceNotifications || (it.backgroundMonitoring && it.dailyUsageLimitMiB != null)
    } == true)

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

    RouterPresentation(appearance) {
        val snackbar = remember { SnackbarHostState() }
        val errorMessage by rememberUpdatedState(stringResource(R.string.appearance_save_failed))
        LaunchedEffect(viewModel) {
            viewModel.appearanceSaveFailures.collect { snackbar.showSnackbar(errorMessage) }
        }
        Box(Modifier.fillMaxSize()) {
            RouterAppContent(
                uiState = uiState,
                onLogin = viewModel::login,
                onConnectHost = viewModel::connectToHost,
                onRetry = viewModel::retry,
                onLogout = viewModel::logout,
                onRememberPasswordChange = viewModel::setRememberPassword,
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
                monitoringSettings = {
                    monitoring?.let { MonitoringSettings(it, monitoringViewModel::setBackground,
                        monitoringViewModel::setDeviceAlerts, monitoringViewModel::setDailyLimit) }
                },
                appearance = appearance,
                onLanguageChange = viewModel::setAppLanguage,
                onThemeChange = viewModel::setAppTheme,
            )
            SnackbarHost(snackbar, Modifier.align(Alignment.TopCenter).safeDrawingPadding())
        }
    }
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
    monitoringSettings: (@Composable () -> Unit)? = null,
    onRememberPasswordChange: (Boolean) -> Unit = {},
    appearance: AppAppearance = AppAppearance(),
    onLanguageChange: (AppLanguage) -> Unit = {},
    onThemeChange: (AppTheme) -> Unit = {},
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
            monitoringSettings = monitoringSettings,
            rememberPassword = uiState.rememberPassword,
            onRememberPasswordChange = onRememberPasswordChange,
            appearance = appearance,
            onLanguageChange = onLanguageChange,
            onThemeChange = onThemeChange,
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
            rememberPasswordEnabled = uiState.rememberPassword,
            appearance = appearance,
            onLanguageChange = onLanguageChange,
            onThemeChange = onThemeChange,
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
    monitoringSettings: (@Composable () -> Unit)?,
    rememberPassword: Boolean,
    onRememberPasswordChange: (Boolean) -> Unit,
    appearance: AppAppearance,
    onLanguageChange: (AppLanguage) -> Unit,
    onThemeChange: (AppTheme) -> Unit,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    // NavHost remembers destination lambdas; read the latest selection when Settings recomposes.
    val currentAppearance by rememberUpdatedState(appearance)
    val currentRoute = backStackEntry?.destination?.route ?: AppRoutes.DEVICES

    fun openTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (currentRoute != AppRoutes.DEVICE_DETAIL) {
                val colors = MaterialTheme.colorScheme
                val shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
                NavigationBar(
                    modifier = Modifier.clip(shape).border(1.dp, colors.outlineVariant, shape),
                    containerColor = colors.surface,
                    tonalElevation = 4.dp,
                ) {
                    val tabs = listOf(
                        NetisTab(AppRoutes.DEVICES, R.string.devices, Icons.Outlined.Devices, Icons.Filled.Devices),
                        NetisTab(AppRoutes.USAGE, R.string.usage, Icons.AutoMirrored.Outlined.ShowChart, Icons.AutoMirrored.Filled.ShowChart),
                        NetisTab(AppRoutes.SETTINGS, R.string.settings, Icons.Outlined.Settings, Icons.Filled.Settings),
                    )
                    tabs.forEach { tab ->
                        val selected = currentRoute == tab.route || currentRoute.startsWith("${tab.route}/")
                        NavigationBarItem(
                            selected = selected,
                            onClick = { if (!selected || currentRoute != tab.route) openTab(tab.route) },
                            label = { Text(stringResource(tab.label)) },
                            icon = {
                                AnimatedContent(
                                    targetState = selected,
                                    transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(110)) },
                                    label = "Tab icon",
                                ) { active -> Icon(if (active) tab.filled else tab.outlined, null) }
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = colors.onPrimaryContainer,
                                indicatorColor = colors.primaryContainer,
                                selectedTextColor = colors.primary,
                                unselectedIconColor = colors.onSurfaceVariant,
                                unselectedTextColor = colors.onSurfaceVariant,
                            ),
                        )
                    }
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
                enterTransition = { fadeIn(tween(180)) },
                exitTransition = { fadeOut(tween(120)) },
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
                        onOpenTools = { navController.navigate(AppRoutes.ROUTER_TOOLS) { launchSingleTop = true } },
                        onLogout = onLogout,
                        exportMessage = exportMessage,
                        onExport = onExport,
                        monitoringSettings = monitoringSettings,
                        rememberPassword = rememberPassword,
                        onRememberPasswordChange = onRememberPasswordChange,
                        appearance = currentAppearance,
                        onLanguageChange = onLanguageChange,
                        onThemeChange = onThemeChange,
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
                composable(AppRoutes.ROUTER_TOOLS) {
                    RouterToolsScreen(onBack = { navController.popBackStack() })
                }
            }
        }
    }
}

private data class NetisTab(val route: String, val label: Int, val outlined: ImageVector, val filled: ImageVector)
