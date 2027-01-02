package com.qusay.netiscontroller.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.data.router.AuthState
import com.qusay.netiscontroller.data.security.BiometricCredentialStore
import com.qusay.netiscontroller.domain.devices.KnownDeviceView
import com.qusay.netiscontroller.domain.model.RefreshResult
import com.qusay.netiscontroller.domain.net.PollingPolicy
import com.qusay.netiscontroller.domain.usage.UsageSummary
import com.qusay.netiscontroller.platform.rememberDistributionAppUpdates
import com.qusay.netiscontroller.platform.DistributionAppUpdates
import com.qusay.netiscontroller.ui.AppViewModel
import com.qusay.netiscontroller.ui.demo.DemoStage
import com.qusay.netiscontroller.ui.components.NotificationPermissionEffect
import com.qusay.netiscontroller.ui.components.pulseGlassSurface
import com.qusay.netiscontroller.ui.screens.devices.DevicesTabViewModel
import com.qusay.netiscontroller.ui.screens.export.ExportSection
import com.qusay.netiscontroller.ui.screens.export.ExportViewModel
import com.qusay.netiscontroller.ui.screens.settings.LocalPulseReader
import com.qusay.netiscontroller.ui.screens.settings.MonitoringSettings
import com.qusay.netiscontroller.ui.screens.settings.MonitoringSettingsViewModel
import com.qusay.netiscontroller.ui.screens.settings.PulseReader
import com.qusay.netiscontroller.ui.screens.usage.UsageScreen
import com.qusay.netiscontroller.ui.theme.RouterPresentation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Keep the observer installed across preview: exiting is not another lifecycle start.
@Composable
internal fun LanguageSyncOnStart(live: Boolean, sync: () -> Unit) {
    val owner = LocalLifecycleOwner.current
    val onStart by rememberUpdatedState(if (live) sync else null)
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { onStart?.invoke() }
    }
}

@Composable
fun RouterApp(viewModel: AppViewModel = hiltViewModel()) {
    val appearance = viewModel.appearance.collectAsStateWithLifecycle().value ?: return
    val demoStage by viewModel.demoStage.collectAsStateWithLifecycle()
    val live = demoStage == DemoStage.LIVE
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val loggedIn = live && uiState.auth is AuthState.LoggedIn
    val context = LocalContext.current
    val activity = context.credentialActivity() as? FragmentActivity
    val pendingSave by viewModel.pendingPasswordSave.collectAsStateWithLifecycle()
    val appUpdates = if (loggedIn) rememberDistributionAppUpdates() else DistributionAppUpdates()
    if (loggedIn) {
        val notificationsEnabled by viewModel.notificationsEnabled.collectAsStateWithLifecycle()
        // Android permission dialogs can pause the Activity and displace a biometric prompt.
        NotificationPermissionEffect(enabled = notificationsEnabled && !uiState.isLoggingIn && pendingSave == null)
    }

    LanguageSyncOnStart(live, viewModel::syncAppLanguage)

    if (loggedIn) LaunchedEffect(viewModel, lifecycleOwner) {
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

    // Keep the post-password result collector through real logout, never through process death.
    if (loggedIn) SideEffect(viewModel::onLiveSessionPresented)
    val reader: PulseReader? = if (live && (loggedIn || viewModel.retainPulseResults)) hiltViewModel() else null
    val loggedInDevices = if (loggedIn) rememberLoggedInDevicesState() else LoggedInDevicesState()

    CompositionLocalProvider(LocalPulseReader provides reader) {
        RouterPresentation(appearance) {
            val snackbar = remember { SnackbarHostState() }
            val scope = rememberCoroutineScope()
            val request = pendingSave
            if (loggedIn && activity != null && request != null && request.session === uiState.auth) {
                val saved = stringResource(R.string.login_biometric_saved)
                val failed = stringResource(R.string.login_biometric_save_failed)
                PasswordSaveDialog(activity, request, sessionIsCurrent = { viewModel.canOfferPasswordSave(request) }) { result ->
                    viewModel.finishPasswordSave(request)
                    if (result == PasswordSaveResult.SAVED || result == PasswordSaveResult.FAILED) {
                        scope.launch { snackbar.showSnackbar(if (result == PasswordSaveResult.SAVED) saved else failed) }
                    }
                }
            }
            val errorMessage by rememberUpdatedState(stringResource(R.string.appearance_save_failed))
            if (live) LaunchedEffect(viewModel) {
                viewModel.appearanceSaveFailures.collect { snackbar.showSnackbar(errorMessage) }
            }
            val resources by rememberUpdatedState(LocalContext.current.resources)
            LaunchedEffect(reader) {
                reader?.results?.collect { message -> snackbar.showSnackbar(resources.getString(message)) }
            }
            Box(Modifier.fillMaxSize()) {
                RouterAppContent(
                    uiState = uiState,
                    demoStage = demoStage,
                    passwordLookup = viewModel.passwordLookup,
                    onTryDemo = viewModel::enterDemo,
                    onExitDemo = viewModel::exitDemo,
                    onLogin = { password, _ -> viewModel.login(password) },
                    onManagedPasswordLogin = viewModel::login,
                    onConnectHost = viewModel::connectToHost,
                    onRetry = viewModel::retry,
                    onLogout = { clearSavedPassword ->
                        viewModel.logout(clearSavedPassword) {
                            withContext(Dispatchers.IO) { BiometricCredentialStore(context).forgetAll() }
                        }
                    },
                    onPoll = viewModel::pollOnce,
                    devices = loggedInDevices.devices,
                    todayUsage = loggedInDevices.todayUsage,
                    lastSampleAt = loggedInDevices.lastSampleAt,
                    onToggleMacFilter = loggedInDevices.onToggleMacFilter,
                    macFilterActionRunning = loggedInDevices.macFilterActionRunning,
                    usageScreen = { UsageDestination() },
                    monitoringSettings = { MonitoringSettingsDestination() },
                    appearance = appearance,
                    onLanguageChange = viewModel::setAppLanguage,
                    onThemeChange = viewModel::setAppTheme,
                    speedTest = { SpeedTestRoute(hiltViewModel()) },
                    appUpdates = appUpdates.settingsContent,
                    hasAppUpdate = appUpdates.hasAppUpdate,
                    settingsBadgeDescription = appUpdates.settingsBadgeDescriptionRes?.let { stringResource(it) },
                    settingsExport = { SettingsExportDestination() },
                )
                val topInsets = WindowInsets.statusBars.union(WindowInsets.displayCutout)
                    .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                if (live) SnackbarHost(snackbar, Modifier.align(Alignment.TopCenter).windowInsetsPadding(topInsets).padding(12.dp)) { data ->
                    Text(
                        data.visuals.message,
                        Modifier.pulseGlassSurface(20.dp).padding(horizontal = 16.dp, vertical = 12.dp),
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}

private data class LoggedInDevicesState(
    val devices: List<KnownDeviceView> = emptyList(),
    val todayUsage: UsageSummary? = null,
    val lastSampleAt: Long? = null,
    val macFilterActionRunning: Boolean = false,
    val onToggleMacFilter: (KnownDeviceView) -> Unit = {},
)

@Composable
private fun rememberLoggedInDevicesState(
    devicesViewModel: DevicesTabViewModel = hiltViewModel(),
): LoggedInDevicesState {
    val devices by devicesViewModel.devices.collectAsStateWithLifecycle()
    val todayUsage by devicesViewModel.todayUsage.collectAsStateWithLifecycle(minActiveState = Lifecycle.State.RESUMED)
    val lastSampleAt by devicesViewModel.lastSampleAt.collectAsStateWithLifecycle()
    val macFilterActionRunning by devicesViewModel.macFilterActionRunning.collectAsStateWithLifecycle()
    return LoggedInDevicesState(
        devices = devices,
        todayUsage = todayUsage,
        lastSampleAt = lastSampleAt,
        macFilterActionRunning = macFilterActionRunning,
        onToggleMacFilter = devicesViewModel::toggleMacFilter,
    )
}

@Composable
private fun UsageDestination(exportViewModel: ExportViewModel = hiltViewModel()) {
    val exportMessage by exportViewModel.message.collectAsStateWithLifecycle()
    val exportLocale = LocalConfiguration.current.locales[0]
    UsageScreen(
        exportMessage = exportMessage,
        onExport = { action, uri, range -> exportViewModel.export(action, uri, range, exportLocale) },
    )
}

@Composable
private fun MonitoringSettingsDestination(
    monitoringViewModel: MonitoringSettingsViewModel = hiltViewModel(),
) {
    val monitoring by monitoringViewModel.settings.collectAsStateWithLifecycle(initialValue = null)
    monitoring?.let {
        MonitoringSettings(
            it,
            monitoringViewModel::setBackground,
            monitoringViewModel::setDeviceAlerts,
            monitoringViewModel::setDailyLimit,
        )
    }
}

@Composable
private fun SettingsExportDestination(exportViewModel: ExportViewModel = hiltViewModel()) {
    val exportMessage by exportViewModel.message.collectAsStateWithLifecycle()
    val exportLocale = LocalConfiguration.current.locales[0]
    ExportSection(
        onExport = { action, uri, range -> exportViewModel.export(action, uri, range, exportLocale) },
        message = exportMessage,
    )
}
