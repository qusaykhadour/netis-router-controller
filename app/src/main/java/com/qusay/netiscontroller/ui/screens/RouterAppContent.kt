package com.qusay.netiscontroller.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.qusay.netiscontroller.data.prefs.AppAppearance
import com.qusay.netiscontroller.data.prefs.AppLanguage
import com.qusay.netiscontroller.data.prefs.AppTheme
import com.qusay.netiscontroller.data.router.AuthState
import com.qusay.netiscontroller.domain.devices.KnownDeviceView
import com.qusay.netiscontroller.domain.model.RefreshResult
import com.qusay.netiscontroller.domain.usage.DateRange
import com.qusay.netiscontroller.domain.usage.UsageSummary
import com.qusay.netiscontroller.ui.AppUiState
import com.qusay.netiscontroller.ui.PasswordLookup
import com.qusay.netiscontroller.ui.components.ImeViewport
import com.qusay.netiscontroller.ui.demo.DemoStage
import com.qusay.netiscontroller.ui.screens.export.ExportAction
import com.qusay.netiscontroller.ui.screens.export.ExportMessage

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
    settingsBadgeDescription: String? = null,
    settingsExport: (@Composable () -> Unit)? = null,
    demoStage: DemoStage = DemoStage.LIVE,
    onTryDemo: () -> Unit = {},
    onExitDemo: () -> Unit = {},
    passwordLookup: PasswordLookup? = null,
) {
    val signedIn = demoStage == DemoStage.LIVE && uiState.auth is AuthState.LoggedIn
    var splashShown by rememberSaveable { mutableStateOf(false) }
    var loginExitFinished by remember { mutableStateOf(signedIn && splashShown) }
    LaunchedEffect(signedIn) { if (!signedIn) loginExitFinished = false }
    Box(Modifier.fillMaxSize()) {
        Spacer(Modifier.matchParentSize().pulseBackground())
        ImeViewport {
            SessionCanvas(demoStage, appearance, onExitDemo) {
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
                            settingsBadgeDescription = settingsBadgeDescription,
                            settingsExport = settingsExport,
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
                        passwordLookup = passwordLookup,
                        onTryDemo = onTryDemo,
                    )
                }
            }
        }
    }
}

@Composable
private fun SessionCanvas(
    stage: DemoStage,
    appearance: AppAppearance,
    exit: () -> Unit,
    liveContent: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalPulseCanvas provides true) {
        stage.route(live = { liveContent() }) { sample ->
            BackHandler(onBack = exit)
            if (sample == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            } else {
                // Never restore a preview route/query into another session or after process death.
                CompositionLocalProvider(LocalSaveableStateRegistry provides null) {
                    LoggedInScaffold(
                        repository = sample.repository, devices = sample.devices,
                        todayUsage = sample.todayUsage, lastSampleAt = sample.sampleTime,
                        usageScreen = null, exportMessage = null, onExport = { _, _, _ -> },
                        onRetry = {}, onLogout = { exit() }, onToggleMacFilter = {},
                        macFilterActionRunning = false, monitoringSettings = null,
                        appearance = appearance, onLanguageChange = {}, onThemeChange = {},
                        speedTest = null, appUpdates = null, hasAppUpdate = false,
                        settingsExport = null, onExitDemo = exit,
                    )
                }
            }
        }
    }
}
