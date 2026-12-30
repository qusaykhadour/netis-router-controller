package com.qusay.netiscontroller.ui.screens

import android.net.Uri
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.slideInVertically
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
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
import androidx.fragment.app.FragmentActivity
import com.qusay.netiscontroller.data.prefs.AppAppearance
import com.qusay.netiscontroller.data.prefs.AppLanguage
import com.qusay.netiscontroller.data.prefs.AppTheme
import com.qusay.netiscontroller.data.router.AuthState
import com.qusay.netiscontroller.data.security.BiometricCredentialStore
import com.qusay.netiscontroller.domain.devices.KnownDeviceView
import com.qusay.netiscontroller.domain.model.RefreshResult
import com.qusay.netiscontroller.domain.model.RouterRepositoryState
import com.qusay.netiscontroller.domain.net.PollingPolicy
import com.qusay.netiscontroller.domain.usage.DateRange
import com.qusay.netiscontroller.domain.usage.UsageSummary
import com.qusay.netiscontroller.platform.scheduleAppUpdateChecks
import com.qusay.netiscontroller.ui.AppUiState
import com.qusay.netiscontroller.ui.AppViewModel
import com.qusay.netiscontroller.ui.components.ImeViewport
import com.qusay.netiscontroller.ui.components.NotificationPermissionEffect
import com.qusay.netiscontroller.ui.components.PulseHeroGutter
import com.qusay.netiscontroller.ui.components.StatusBanner
import com.qusay.netiscontroller.ui.components.pulseGlassSurface
import com.qusay.netiscontroller.ui.navigation.AppRoutes
import com.qusay.netiscontroller.ui.screens.devices.DeviceDetailScreen
import com.qusay.netiscontroller.ui.screens.devices.DevicesTabContent
import com.qusay.netiscontroller.ui.screens.devices.DevicesTabViewModel
import com.qusay.netiscontroller.ui.screens.export.ExportAction
import com.qusay.netiscontroller.ui.screens.export.ExportMessage
import com.qusay.netiscontroller.ui.screens.export.ExportViewModel
import com.qusay.netiscontroller.ui.screens.settings.NetworkScreen
import com.qusay.netiscontroller.ui.screens.settings.AppUpdateSettings
import com.qusay.netiscontroller.ui.screens.settings.AppUpdateViewModel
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun RouterApp(viewModel: AppViewModel = hiltViewModel()) {
    val appearance = viewModel.appearance.collectAsStateWithLifecycle().value ?: return
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val loggedIn = uiState.auth is AuthState.LoggedIn
    val context = LocalContext.current
    val activity = context.credentialActivity() as? FragmentActivity
    val vault = remember(context.applicationContext) { BiometricCredentialStore(context) }
    val scope = rememberCoroutineScope()
    val devicesViewModel: DevicesTabViewModel = hiltViewModel()
    val devices by devicesViewModel.devices.collectAsStateWithLifecycle()
    val todayUsage by devicesViewModel.todayUsage.collectAsStateWithLifecycle()
    val lastSampleAt by devicesViewModel.lastSampleAt.collectAsStateWithLifecycle()
    val macFilterActionRunning by devicesViewModel.macFilterActionRunning.collectAsStateWithLifecycle()
    val exportViewModel: ExportViewModel = hiltViewModel()
    val exportMessage by exportViewModel.message.collectAsStateWithLifecycle()
    val monitoringViewModel: MonitoringSettingsViewModel = hiltViewModel()
    val monitoring by monitoringViewModel.settings.collectAsStateWithLifecycle(initialValue = null)
    val updates: AppUpdateViewModel = hiltViewModel()
    val availableUpdate by updates.release.collectAsStateWithLifecycle()
    val speedTest: SpeedTestViewModel = hiltViewModel()
    NotificationPermissionEffect(enabled = loggedIn && monitoring?.let {
        it.newDeviceNotifications || (it.backgroundMonitoring && it.dailyUsageLimitMiB != null)
    } == true)

    LaunchedEffect(updates, lifecycleOwner, context.applicationContext) {
        scheduleAppUpdateChecks(context.applicationContext)
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { updates.checkOnOpen() }
    }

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
        val savePrompt by rememberUpdatedState(VaultPromptText(
            stringResource(R.string.login_biometric_save),
            stringResource(R.string.login_biometric_save_description),
            stringResource(R.string.cancel),
        ))
        LaunchedEffect(viewModel, activity, vault) {
            if (activity == null) return@LaunchedEffect
            viewModel.passwordSaves.collect { request ->
                if (viewModel.canOfferPasswordSave(request)) {
                    saveVerifiedRouterPassword(activity, vault, request.id, request.password, savePrompt) {
                        viewModel.canOfferPasswordSave(request)
                    }
                }
            }
        }
        val exportLocale = LocalConfiguration.current.locales[0]
        val snackbar = remember { SnackbarHostState() }
        val errorMessage by rememberUpdatedState(stringResource(R.string.appearance_save_failed))
        LaunchedEffect(viewModel) {
            viewModel.appearanceSaveFailures.collect { snackbar.showSnackbar(errorMessage) }
        }
        val resources by rememberUpdatedState(LocalContext.current.resources)
        LaunchedEffect(reader) {
            reader.results.collect { message -> snackbar.showSnackbar(resources.getString(message)) }
        }
        Box(Modifier.fillMaxSize()) {
            RouterAppContent(
                uiState = uiState,
                onLogin = { password, _ -> viewModel.login(password) },
                onManagedPasswordLogin = viewModel::login,
                onConnectHost = viewModel::connectToHost,
                onRetry = viewModel::retry,
                onLogout = { clearSavedPassword ->
                    if (!clearSavedPassword) viewModel.logout(false) else scope.launch {
                        withContext(Dispatchers.IO) { vault.forgetAll() }
                        viewModel.logout(true)
                    }
                },
                onPoll = viewModel::pollOnce,
                devices = if (loggedIn) devices else emptyList(),
                todayUsage = if (loggedIn) todayUsage else null,
                lastSampleAt = if (loggedIn) lastSampleAt else null,
                onToggleMacFilter = devicesViewModel::toggleMacFilter,
                macFilterActionRunning = macFilterActionRunning,
                usageScreen = {
                    UsageScreen(
                        exportMessage = exportMessage,
                        onExport = { action, uri, range -> exportViewModel.export(action, uri, range, exportLocale) },
                    )
                },
                exportMessage = exportMessage,
                onExport = { action, uri, range -> exportViewModel.export(action, uri, range, exportLocale) },
                monitoringSettings = {
                    monitoring?.let { MonitoringSettings(it, monitoringViewModel::setBackground,
                        monitoringViewModel::setDeviceAlerts, monitoringViewModel::setDailyLimit) }
                },
                appearance = appearance,
                onLanguageChange = viewModel::setAppLanguage,
                onThemeChange = viewModel::setAppTheme,
                speedTest = { SpeedTestRoute(speedTest) },
                appUpdates = { AppUpdateSettings(updates) },
                hasAppUpdate = availableUpdate != null,
            )
            val topInsets = WindowInsets.statusBars.union(WindowInsets.displayCutout)
                .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
            SnackbarHost(snackbar, Modifier.align(Alignment.TopCenter).windowInsetsPadding(topInsets).padding(12.dp)) { data ->
                Text(data.visuals.message, Modifier.pulseGlassSurface(20.dp).padding(horizontal = 16.dp, vertical = 12.dp),
                    color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium)
            }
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
    appearance: AppAppearance = AppAppearance(),
    onLanguageChange: (AppLanguage) -> Unit = {},
    onThemeChange: (AppTheme) -> Unit = {},
    onManagedPasswordLogin: ((String, String, Boolean) -> Unit)? = null,
    speedTest: (@Composable () -> Unit)? = null,
    appUpdates: (@Composable () -> Unit)? = null,
    hasAppUpdate: Boolean = false,
) {
    val signedIn = uiState.auth is AuthState.LoggedIn
    var splashShown by rememberSaveable { mutableStateOf(false) }
    var loginExitFinished by remember { mutableStateOf(signedIn && splashShown) }
    LaunchedEffect(signedIn) { if (!signedIn) loginExitFinished = false }
    Box(Modifier.fillMaxSize()) {
        Spacer(Modifier.matchParentSize().pulseBackground())
        ImeViewport {
            CompositionLocalProvider(LocalPulseCanvas provides true) {
                if (signedIn) {
                    val home = if (loginExitFinished) Modifier else Modifier.clearAndSetSemantics { }
                    Box(home.fillMaxSize()) {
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
                            appearance = appearance,
                            onLanguageChange = onLanguageChange,
                            onThemeChange = onThemeChange,
                            speedTest = speedTest,
                            appUpdates = appUpdates,
                            hasAppUpdate = hasAppUpdate,
                        )
                    }
                }
                if (!signedIn || !loginExitFinished) {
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
                        appearance = appearance,
                        onLanguageChange = onLanguageChange,
                        onThemeChange = onThemeChange,
                        showSplash = !splashShown,
                        onSplashShown = { splashShown = true },
                        onExitFinished = { loginExitFinished = true },
                        passwordManagerId = uiState.passwordManagerId,
                        onManagedPasswordLogin = onManagedPasswordLogin,
                    )
                }
            }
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
    appearance: AppAppearance,
    onLanguageChange: (AppLanguage) -> Unit,
    onThemeChange: (AppTheme) -> Unit,
    speedTest: (@Composable () -> Unit)?,
    appUpdates: (@Composable () -> Unit)?,
    hasAppUpdate: Boolean,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    // NavHost remembers destination lambdas; read the latest selection when Settings recomposes.
    val currentAppearance by rememberUpdatedState(appearance)
    val currentSpeedTest by rememberUpdatedState(speedTest)
    val currentAppUpdates by rememberUpdatedState(appUpdates)
    val currentUpdateBadge by rememberUpdatedState(hasAppUpdate)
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
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout),
        bottomBar = {
            if (currentRoute != AppRoutes.DEVICE_DETAIL) {
                PulseTabs(currentRoute, ::openTab)
            }
        },
    ) { paddingValues ->
        Column(modifier = Modifier.fillMaxSize().padding(paddingValues).consumeWindowInsets(paddingValues)
            .padding(bottom = 6.dp)) {
            if (repository.connection == com.qusay.netiscontroller.domain.model.ConnectionStatus.OFFLINE) {
                StatusBanner(
                    text = stringResource(R.string.offline_banner),
                    modifier = Modifier.padding(horizontal = PulseHeroGutter, vertical = 4.dp),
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
                composable(PulseRoutes.HOME) { HomeScreen(currentRepository, currentDevices, ::open, currentSpeedTest, currentUpdateBadge) }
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
                    DevicesTabContent(
                        devices = currentDevices,
                        routerState = currentRepository,
                        onOpenDevice = { mac -> navController.navigate(AppRoutes.deviceDetail(mac)) },
                        onRefresh = onRetry,
                        todayUsage = todayUsage,
                        lastSampleAt = lastSampleAt,
                        onBack = { navController.popBackStack() },
                        onOpenLimits = { open(PulseRoutes.CLIENTS) },
                        onToggleMacFilter = onToggleMacFilter,
                        macFilterActionRunning = macFilterActionRunning,
                    )
                }
                composable(
                    route = AppRoutes.DEVICE_DETAIL,
                    arguments = listOf(navArgument("mac") { type = NavType.StringType }),
                ) {
                    val toggleDevice: (String) -> Unit = { mac ->
                        currentDevices.firstOrNull { it.mac.equals(mac, ignoreCase = true) }?.let(onToggleMacFilter)
                    }
                    DeviceDetailScreen(
                        onBack = { navController.popBackStack() },
                        onBlockDevice = toggleDevice,
                        onUnblockDevice = toggleDevice,
                    )
                }
                composable(AppRoutes.USAGE) {
                    if (usageScreen != null) usageScreen() else EmptyUsageScreen()
                }
                composable(AppRoutes.SETTINGS) {
                    SettingsScreen(
                        onOpenRouterInfo = { navController.navigate(AppRoutes.ROUTER_INFO) },
                        onOpenTools = { navController.navigate(AppRoutes.ROUTER_TOOLS) { launchSingleTop = true } },
                        onOpenReboot = { open("${AppRoutes.ROUTER_TOOLS}/restart") },
                        onLogout = onLogout,
                        exportMessage = exportMessage,
                        onExport = onExport,
                        monitoringSettings = monitoringSettings,
                        appearance = currentAppearance,
                        onLanguageChange = onLanguageChange,
                        onThemeChange = onThemeChange,
                        appUpdates = currentAppUpdates,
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
                composable("${AppRoutes.ROUTER_TOOLS}/restart") {
                    RouterToolsScreen(onBack = { navController.popBackStack() }, confirmRebootOnEntry = true)
                }
            }
        }
    }
}
