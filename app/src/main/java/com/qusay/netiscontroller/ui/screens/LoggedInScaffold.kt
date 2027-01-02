package com.qusay.netiscontroller.ui.screens

import android.content.res.Configuration
import android.net.Uri
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.data.prefs.AppAppearance
import com.qusay.netiscontroller.data.prefs.AppLanguage
import com.qusay.netiscontroller.data.prefs.AppTheme
import com.qusay.netiscontroller.domain.devices.KnownDeviceView
import com.qusay.netiscontroller.domain.model.ConnectionStatus
import com.qusay.netiscontroller.domain.model.DashboardSnapshot
import com.qusay.netiscontroller.domain.model.RouterRepositoryState
import com.qusay.netiscontroller.domain.usage.DateRange
import com.qusay.netiscontroller.domain.usage.UsageSummary
import com.qusay.netiscontroller.ui.components.PulseHeroGutter
import com.qusay.netiscontroller.ui.components.StatusBanner
import com.qusay.netiscontroller.ui.demo.demoDestinations
import com.qusay.netiscontroller.ui.navigation.AppRoutes
import com.qusay.netiscontroller.ui.screens.devices.DeviceDetailScreen
import com.qusay.netiscontroller.ui.screens.devices.DevicesTabContent
import com.qusay.netiscontroller.ui.screens.export.ExportAction
import com.qusay.netiscontroller.ui.screens.export.ExportMessage
import com.qusay.netiscontroller.ui.screens.settings.NetworkScreen
import com.qusay.netiscontroller.ui.screens.settings.RouterInfoScreen
import com.qusay.netiscontroller.ui.screens.settings.SettingsScreen
import com.qusay.netiscontroller.ui.screens.tools.RouterToolsScreen
import com.qusay.netiscontroller.ui.screens.usage.EmptyUsageScreen
import com.qusay.netiscontroller.ui.screens.wifi.WifiScreen
import com.qusay.netiscontroller.ui.theme.NetisRouterTheme

@Composable
internal fun LoggedInScaffold(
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
    settingsExport: (@Composable () -> Unit)?,
    settingsBadgeDescription: String? = null,
    onExitDemo: (() -> Unit)? = null,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    // NavHost remembers destination lambdas; read the latest selection when Settings recomposes.
    val currentAppearance by rememberUpdatedState(appearance)
    val currentSpeedTest by rememberUpdatedState(speedTest)
    val currentAppUpdates by rememberUpdatedState(appUpdates)
    val currentUpdateBadge by rememberUpdatedState(hasAppUpdate)
    val currentSettingsBadgeDescription by rememberUpdatedState(settingsBadgeDescription)
    val currentSettingsExport by rememberUpdatedState(settingsExport)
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
                val demoParent = if (onExitDemo != null) navController.previousBackStackEntry?.destination?.route else null
                PulseTabs(currentRoute, ::openTab, demoParent)
            }
        },
    ) { paddingValues ->
        Column(
            modifier = Modifier.fillMaxSize().padding(paddingValues).consumeWindowInsets(paddingValues)
                .padding(bottom = 6.dp),
        ) {
            if (onExitDemo != null) {
                StatusBanner(
                    text = stringResource(R.string.demo_banner),
                    modifier = Modifier.padding(horizontal = PulseHeroGutter, vertical = 4.dp),
                    actionLabel = stringResource(R.string.demo_exit),
                    onAction = onExitDemo,
                    informational = true,
                )
            } else if (repository.connection == ConnectionStatus.OFFLINE) {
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
                    if (targetState.destination.route == PulseRoutes.HOME) {
                        EnterTransition.None
                    } else {
                        fadeIn(tween(300, easing = cssEase)) + slideInVertically(tween(300, easing = cssEase)) { lift }
                    }
                },
                exitTransition = { ExitTransition.None },
            ) {
                if (onExitDemo != null) {
                    // Register only read-only destinations. No live slots or actions cross this API.
                    demoDestinations(::open, { navController.popBackStack() }, onExitDemo)
                    return@NavHost
                }
                composable(PulseRoutes.HOME) {
                    HomeScreen(
                        currentRepository,
                        currentDevices,
                        ::open,
                        currentSpeedTest,
                        currentUpdateBadge,
                        currentSettingsBadgeDescription,
                    )
                }
                listOf(PulseRoutes.NETWORK, PulseRoutes.LAN, PulseRoutes.WAN).forEach { route ->
                    composable(route) {
                        NetworkScreen(onBack = { navController.popBackStack() }, initialRoute = route, open = ::open)
                    }
                }
                listOf(PulseRoutes.APPS, PulseRoutes.GUEST, PulseRoutes.BLOCKED).forEach { route ->
                    composable(route) { PulseSection(route, currentRepository, ::open) }
                }
                composable(PulseRoutes.QOS) { BandwidthScreen(false, currentDevices, ::open) }
                composable(PulseRoutes.CLIENTS) { BandwidthScreen(true, currentDevices, ::open) }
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
                        exportSection = currentSettingsExport,
                    )
                }
                composable(AppRoutes.ROUTER_INFO) { RouterInfoScreen(onBack = { navController.popBackStack() }) }
                composable(AppRoutes.WIFI) { WifiScreen(onBack = { navController.popBackStack() }) }
                composable(AppRoutes.NETWORK) { NetworkScreen(onBack = { navController.popBackStack() }, open = ::open) }
                composable(AppRoutes.ROUTER_TOOLS) { RouterToolsScreen(onBack = { navController.popBackStack() }) }
                composable("${AppRoutes.ROUTER_TOOLS}/restart") {
                    RouterToolsScreen(onBack = { navController.popBackStack() }, confirmRebootOnEntry = true)
                }
            }
        }
    }
}

private fun previewRepositoryState(): RouterRepositoryState = RouterRepositoryState(
    connection = ConnectionStatus.CONNECTED,
    dashboard = DashboardSnapshot(
        model = "WF2409E",
        version = "WF2409E-V4.0.1.4296",
        lanIp = "192.168.1.1",
        uptimeSeconds = 86_400L,
    ),
    dashboardUpdatedAt = 1_000L,
)

@Preview(name = "Logged In Shell EN Light", locale = "en", showBackground = true)
@Composable
private fun LoggedInScaffoldPreviewEn() {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        NetisRouterTheme(darkTheme = false, isRtl = false) {
            Surface(color = MaterialTheme.colorScheme.background) {
                LoggedInScaffold(
                    repository = previewRepositoryState(),
                    devices = emptyList(),
                    todayUsage = null,
                    lastSampleAt = null,
                    usageScreen = null,
                    exportMessage = null,
                    onExport = { _, _, _ -> },
                    onRetry = {},
                    onLogout = {},
                    onToggleMacFilter = {},
                    macFilterActionRunning = false,
                    monitoringSettings = null,
                    appearance = AppAppearance(AppLanguage.ENGLISH, AppTheme.LIGHT),
                    onLanguageChange = {},
                    onThemeChange = {},
                    speedTest = null,
                    appUpdates = null,
                    hasAppUpdate = false,
                    settingsExport = null,
                )
            }
        }
    }
}

@Preview(name = "Logged In Shell AR Dark", locale = "ar", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true)
@Composable
private fun LoggedInScaffoldPreviewAr() {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        NetisRouterTheme(darkTheme = true, isRtl = true) {
            Surface(color = MaterialTheme.colorScheme.background) {
                LoggedInScaffold(
                    repository = previewRepositoryState(),
                    devices = emptyList(),
                    todayUsage = null,
                    lastSampleAt = null,
                    usageScreen = null,
                    exportMessage = null,
                    onExport = { _, _, _ -> },
                    onRetry = {},
                    onLogout = {},
                    onToggleMacFilter = {},
                    macFilterActionRunning = false,
                    monitoringSettings = null,
                    appearance = AppAppearance(AppLanguage.ARABIC, AppTheme.DARK),
                    onLanguageChange = {},
                    onThemeChange = {},
                    speedTest = null,
                    appUpdates = null,
                    hasAppUpdate = true,
                    settingsExport = null,
                )
            }
        }
    }
}
