package com.qusay.netiscontroller.ui.screens

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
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
import com.qusay.netiscontroller.ui.screens.settings.LocalPulseReader
import com.qusay.netiscontroller.ui.screens.settings.PulseReader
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

    val reader: PulseReader = hiltViewModel()
    CompositionLocalProvider(LocalPulseReader provides reader) {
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
    val signedIn = uiState.auth is AuthState.LoggedIn
    val exitEase = CubicBezierEasing(.5f,.05f,.27f,1f)
    val away = with(LocalDensity.current) { 20.dp.roundToPx() }
    Box(Modifier.fillMaxSize()) {
    if (signedIn) {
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
    }
    AnimatedVisibility(visible = !signedIn, enter = EnterTransition.None,
        exit = fadeOut(tween(440,easing=exitEase)) + scaleOut(tween(440,easing=exitEase),targetScale=1.065f) +
            slideOutVertically(tween(440,easing=exitEase)) { -away }) {
        LoginScreen(
            auth = uiState.auth,
            isLoggingIn = uiState.isLoggingIn || signedIn,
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
    val currentRoute = backStackEntry?.destination?.route ?: PulseRoutes.HOME
    val currentRepository by rememberUpdatedState(repository)
    val currentDevices by rememberUpdatedState(devices)
    val lift = with(LocalDensity.current) { 19.dp.roundToPx() }
    fun open(route: String) { navController.navigate(route) { launchSingleTop = true } }

    fun openTab(route: String) {
        navController.navigate(route) {
            // A tab always opens its own root; never restore an old editor over the requested tab.
            popUpTo(navController.graph.findStartDestination().id)
            launchSingleTop = true
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (currentRoute != AppRoutes.DEVICE_DETAIL) {
                PulseTabs(currentRoute, ::openTab)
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
                startDestination = PulseRoutes.HOME,
                modifier = Modifier.weight(1f),
                enterTransition = {
                    if (targetState.destination.route == PulseRoutes.HOME) EnterTransition.None
                    else fadeIn(tween(300,easing=cssEase)) + slideInVertically(tween(300,easing=cssEase)) { lift }
                },
                exitTransition = { ExitTransition.None },
            ) {
                composable(PulseRoutes.HOME) { HomeScreen(currentRepository,currentDevices,::open) }
                listOf(PulseRoutes.NETWORK, PulseRoutes.LAN, PulseRoutes.WAN).forEach { route ->
                    composable(route) {
                        NetworkScreen(onBack = { navController.popBackStack() }, initialRoute = route, open = ::open)
                    }
                }
                listOf(PulseRoutes.APPS,PulseRoutes.GUEST,PulseRoutes.BLOCKED).forEach { route ->
                    composable(route) { PulseSection(route,currentRepository,::open) }
                }
                composable(PulseRoutes.QOS) { BandwidthScreen(false,currentDevices,::open) }
                composable(PulseRoutes.CLIENTS) { BandwidthScreen(true,currentDevices,::open) }
                composable(AppRoutes.DEVICES) {
                    Column(Modifier.fillMaxSize()) {
                    TextButton(onClick={ open(PulseRoutes.CLIENTS) }) { Text(stringResource(R.string.pulse_per_device)) }
                    DevicesTabContent(
                        devices = currentDevices,
                        routerState = currentRepository,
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
                    NetworkScreen(onBack = { navController.popBackStack() }, open = ::open)
                }
                composable(AppRoutes.ROUTER_TOOLS) {
                    RouterToolsScreen(onBack = { navController.popBackStack() })
                }
            }
        }
    }
}
