package com.qusay.netiscontroller.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qusay.netiscontroller.data.prefs.AppAppearance
import com.qusay.netiscontroller.data.prefs.AppLanguage
import com.qusay.netiscontroller.data.prefs.AppTheme
import com.qusay.netiscontroller.data.prefs.RouterPreferences
import com.qusay.netiscontroller.data.router.ApiFailure
import com.qusay.netiscontroller.data.router.ApiResult
import com.qusay.netiscontroller.data.router.AuthState
import com.qusay.netiscontroller.data.router.SessionManager
import com.qusay.netiscontroller.data.router.StaticHostPolicy
import com.qusay.netiscontroller.data.router.passwordManagerId
import com.qusay.netiscontroller.data.repository.RouterRepository
import com.qusay.netiscontroller.data.security.BiometricRouterHintStore
import com.qusay.netiscontroller.domain.model.RefreshResult
import com.qusay.netiscontroller.domain.model.RouterRepositoryState
import com.qusay.netiscontroller.platform.AppLocaleSync
import com.qusay.netiscontroller.platform.LiveWorkGate
import com.qusay.netiscontroller.ui.demo.DemoStage
import com.qusay.netiscontroller.ui.screens.LoginFailure
import com.qusay.netiscontroller.utils.NetworkUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject

data class AppUiState(
    val auth: AuthState = AuthState.LoggedOut,
    val repository: RouterRepositoryState = RouterRepositoryState(),
    val isLoggingIn: Boolean = false,
    val loginFailure: LoginFailure? = null,
    val detectedHost: String? = null,
    val detectedModel: String? = null,
    val detectedVersion: String? = null,
    val passwordManagerId: String? = null,
)

/** One verified login, in memory only. Never put this in AppUiState or saved instance state. */
internal class RouterPasswordSave(val session: AuthState.LoggedIn, val id: String, password: String) {
    private val secret = AtomicReference<ByteArray?>(password.toByteArray(Charsets.UTF_8))

    fun <T> consume(action: (ByteArray) -> T): T? {
        val bytes = secret.getAndSet(null) ?: return null
        return try {
            action(bytes)
        } finally {
            bytes.fill(0)
        }
    }

    fun clear() { secret.getAndSet(null)?.fill(0) }
}

@HiltViewModel
class AppViewModel internal constructor(
    private val repo: RouterRepository,
    private val session: SessionManager,
    private val prefs: RouterPreferences,
    private val biometricRouterHints: BiometricRouterHintStore,
    private val localeSync: AppLocaleSync,
    private val observeNetworkChanges: () -> Flow<Unit>,
    private val isLocalNetworkAvailable: () -> Boolean,
    private val runDiscovery: suspend () -> Unit = { repo.start() },
    private val workGate: LiveWorkGate = LiveWorkGate(),
) : ViewModel() {

    @Inject
    internal constructor(
        repo: RouterRepository,
        session: SessionManager,
        prefs: RouterPreferences,
        biometricRouterHints: BiometricRouterHintStore,
        networkUtils: NetworkUtils,
        localeSync: AppLocaleSync,
        workGate: LiveWorkGate,
    ) : this(
        repo = repo,
        session = session,
        prefs = prefs,
        biometricRouterHints = biometricRouterHints,
        localeSync = localeSync,
        observeNetworkChanges = networkUtils::observeNetworkChanges,
        isLocalNetworkAvailable = networkUtils::isLocalNetworkAvailable,
        workGate = workGate,
    )

    private val isLoggingIn = MutableStateFlow(false)
    private val loginFailure = MutableStateFlow<LoginFailure?>(null)
    private val detectedHost = MutableStateFlow<String?>(null)
    private val detectedModel = MutableStateFlow<String?>(null)
    private val biometricRouterKey = MutableStateFlow<String?>(null)
    private val appearanceSaveErrors = Channel<Unit>(Channel.CONFLATED)
    val appearanceSaveFailures = appearanceSaveErrors.receiveAsFlow()
    private val passwordSave = MutableStateFlow<RouterPasswordSave?>(null)
    internal val pendingPasswordSave = passwordSave.asStateFlow()
    private val stage = MutableStateFlow(DemoStage.LIVE)
    val demoStage = stage.asStateFlow()
    val demoActive = stage.map { it == DemoStage.ACTIVE }.stateIn(viewModelScope, SharingStarted.Eagerly, false)
    private var demoRequested = false
    private var liveScope = newLiveScope()
    internal val passwordLookup = PasswordLookup { liveScope.isActive && !loginInProgressOrActive() }
    private var networkJob: Job? = null
    private var discoveryJob: Job? = null

    val appearance: StateFlow<AppAppearance?> = prefs.settings.map { it.appearance }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val notificationsEnabled: StateFlow<Boolean> = prefs.settings
        .map { it.newDeviceNotifications || (it.backgroundMonitoring && it.dailyUsageLimitMiB != null) }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val localState = combine(isLoggingIn, loginFailure, detectedHost) { loggingIn, failure, host ->
        LocalState(loggingIn, failure, host, null, null)
    }.combine(detectedModel) { state, model -> state.copy(detectedModel = model) }
        .combine(biometricRouterKey) { state, key -> state.copy(biometricRouterKey = key) }

    val uiState: StateFlow<AppUiState> = combine(
        session.authState,
        repo.state,
        repo.discovered,
        localState,
    ) { auth, repository, discovered, local ->
        val host = hostFromAuth(auth) ?: discovered?.candidate?.host ?: local.detectedHost
        val identity = when (auth) {
            is AuthState.LoggedIn -> auth.router
            is AuthState.NeedsInitialPassword -> auth.identity
            else -> discovered?.base?.identity
        }
        val model = identity?.model ?: local.detectedModel
        val discoveredPasswordManagerId = discovered?.takeIf { it.candidate.host == host }?.passwordManagerId()
        val rememberedPasswordManagerId = local.biometricRouterKey
            ?.takeIf { local.detectedHost != null && local.detectedHost == host }
        AppUiState(
            auth = auth,
            repository = repository,
            isLoggingIn = local.isLoggingIn || auth == AuthState.LoggingIn,
            loginFailure = local.loginFailure,
            detectedHost = host,
            detectedModel = model,
            detectedVersion = identity?.version,
            passwordManagerId = discoveredPasswordManagerId ?: rememberedPasswordManagerId,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AppUiState())

    private data class LocalState(
        val isLoggingIn: Boolean,
        val loginFailure: LoginFailure?,
        val detectedHost: String?,
        val detectedModel: String?,
        val biometricRouterKey: String?,
    )

    init {
        biometricRouterHints.loadLastBiometricRouter()?.let { hint ->
            detectedHost.value = hint.lastRouterAddress
            detectedModel.value = hint.lastRouterModel
            biometricRouterKey.value = hint.lastBiometricRouterKey
        }
        // A stopped or recreating Activity must not lose the offer or retain it indefinitely.
        viewModelScope.launch {
            passwordSave.collectLatest { request ->
                if (request == null) return@collectLatest
                withTimeoutOrNull(120_000L) { session.authState.first { it !== request.session } }
                finishPasswordSave(request)
            }
        }
        startDiscovery()
        watchNetwork()
    }

    // Keep the real state flows alive, but give all router work a cancellable lifetime.
    private fun newLiveScope(): CoroutineScope =
        viewModelScope + SupervisorJob(viewModelScope.coroutineContext.job)

    private fun loginInProgressOrActive(): Boolean = isLoggingIn.value ||
        when (session.authState.value) {
            AuthState.LoggingIn, is AuthState.LoggedIn -> true
            else -> false
        }

    internal var retainPulseResults = false
        private set
    internal fun onLiveSessionPresented() {
        if (liveScope.isActive && session.authState.value is AuthState.LoggedIn) retainPulseResults = true
    }
    fun enterDemo() {
        if (!liveScope.isActive || passwordLookup.busy || loginInProgressOrActive()) return
        passwordLookup.onPreviewEntry()
        retainPulseResults = false
        demoRequested = true
        stage.value = DemoStage.ENTERING
        val pending = workGate.pause(this)
        val live = liveScope.coroutineContext.job
        live.cancel() // Close the gate synchronously, including queued callbacks.
        viewModelScope.launch {
            live.join()
            pending.joinAll()
            if (!demoRequested || loginInProgressOrActive()) {
                restoreLiveScope()
                if (loginInProgressOrActive()) watchNetwork()
            } else {
                stage.value = DemoStage.ACTIVE
            }
        }
    }

    fun exitDemo() {
        demoRequested = false // Also withdraw a request still waiting for cancellation.
        if (stage.value == DemoStage.ACTIVE) restoreLiveScope()
    }

    override fun onCleared() {
        passwordSave.value?.let(::finishPasswordSave)
        workGate.resume(this)
    }
    private fun restoreLiveScope() {
        // Do not bootstrap or register a network callback until an explicit Login action.
        demoRequested = false
        liveScope = newLiveScope()
        workGate.resume(this)
        stage.value = DemoStage.LIVE
    }

    private fun watchNetwork() {
        if (networkJob?.isActive == true) return
        networkJob = liveScope.launch {
            observeNetworkChanges().collectLatest {
                ensureActive()
                if (session.authState.value is AuthState.LoggedIn) {
                    refreshNow()
                } else if (!isLoggingIn.value && isLocalNetworkAvailable()) {
                    startDiscovery()
                }
            }
        }
    }

    private fun startDiscovery() {
        val previous = discoveryJob
        discoveryJob = liveScope.launch {
            previous?.cancelAndJoin()
            ensureActive()
            runDiscovery()
        }
    }

    fun login(password: String, passwordManagerId: String? = null, fromBiometricVault: Boolean = false) {
        if (!liveScope.isActive || passwordLookup.busy || password.isBlank() || session.authState.value is AuthState.LoggedIn) return
        if (!isLoggingIn.compareAndSet(false, true)) return
        watchNetwork()
        discoveryJob?.cancel()
        liveScope.launch {
            try {
                loginFailure.value = null
                // Active UI logins rely on BiometricCredentialStore / Credential Manager rather than
                // the legacy CredentialStore; passing remember = false also clears any legacy secret.
                val result = repo.login(password, remember = false, passwordManagerId = passwordManagerId) { target, verified ->
                    passwordSave.value?.let(::finishPasswordSave)
                    if (!fromBiometricVault) {
                        passwordSave.value = RouterPasswordSave(verified, target.passwordManagerId(), password)
                    }
                }
                if (result is ApiResult.Failure) {
                    loginFailure.value = if (session.authState.value is AuthState.NeedsInitialPassword) {
                        LoginFailure.INITIAL_PASSWORD_REQUIRED
                    } else {
                        mapFailure(result.failure)
                    }
                }
            } finally {
                isLoggingIn.value = false
            }
        }
    }

    internal fun canOfferPasswordSave(request: RouterPasswordSave): Boolean =
        liveScope.isActive && passwordSave.value === request && session.authState.value === request.session

    internal fun finishPasswordSave(request: RouterPasswordSave) {
        if (passwordSave.compareAndSet(request, null)) request.clear()
    }

    fun connectToHost(host: String) {
        if (!liveScope.isActive) return
        val normalized = StaticHostPolicy.normalizeHost(host)
        if (normalized == null || !StaticHostPolicy.isAllowedHost(normalized)) {
            loginFailure.value = LoginFailure.INVALID_HOST
            return
        }
        detectedHost.value = normalized
        detectedModel.value = null
        watchNetwork()
        discoveryJob?.cancel()
        liveScope.launch {
            loginFailure.value = null
            val result = repo.connect(normalized)
            ensureActive()
            when (result) {
                is ApiResult.Success -> {
                    detectedHost.value = result.value.candidate.host
                    detectedModel.value = result.value.base.identity.model
                }
                is ApiResult.Failure -> loginFailure.value = mapFailure(result.failure)
            }
        }
    }

    fun retry() {
        if (!liveScope.isActive) return
        watchNetwork()
        if (session.authState.value is AuthState.LoggedIn) {
            refreshNow()
        } else if (!isLoggingIn.value) {
            loginFailure.value = null
            startDiscovery()
        }
    }

    suspend fun pollOnce(): RefreshResult {
        val scope = liveScope
        if (!scope.isActive) return RefreshResult.Busy
        val tick = scope.async { repo.refreshTick() }
        return try {
            tick.await()
        } finally {
            tick.cancel() // Respect cancellation of the caller's lifecycle as well as demo entry.
        }
    }

    fun refreshNow() {
        liveScope.launch { repo.refreshTick(force = true) }
    }

    fun logout(clearSavedPassword: Boolean, clearVault: suspend () -> Unit = {}) {
        val active = session.authState.value as? AuthState.LoggedIn ?: return
        liveScope.launch {
            if (session.authState.value !== active) return@launch
            passwordSave.value?.let(::finishPasswordSave)
            if (clearSavedPassword) clearVault()
            repo.logout(clearSavedPassword)
            loginFailure.value = null
        }
    }

    fun setAppLanguage(language: AppLanguage) = updateAppearance { localeSync.applyInAppLanguage(language) }

    fun syncAppLanguage() {
        liveScope.launch {
            try {
                localeSync.syncWithPlatform()
            } catch (_: IOException) {
                // Keep existing in-memory state if local preferences are transiently unreadable.
            }
        }
    }

    fun setAppTheme(theme: AppTheme) = updateAppearance { prefs.setAppTheme(theme) }

    private fun updateAppearance(update: suspend () -> Unit) {
        liveScope.launch {
            try {
                update()
            } catch (_: IOException) {
                appearanceSaveErrors.trySend(Unit)
            }
        }
    }

    private fun mapFailure(failure: ApiFailure): LoginFailure = when (failure) {
        ApiFailure.LoginRejected -> LoginFailure.WRONG_CREDENTIALS
        ApiFailure.RejectedHost -> LoginFailure.INVALID_HOST
        ApiFailure.InvalidResponse -> LoginFailure.UNSUPPORTED_ROUTER
        ApiFailure.SessionExpired, ApiFailure.NotAuthenticated -> LoginFailure.UNKNOWN
        is ApiFailure.Network, is ApiFailure.Http -> LoginFailure.NETWORK
    }

    private fun hostFromAuth(auth: AuthState): String? = when (auth) {
        is AuthState.LoggedIn -> auth.host
        is AuthState.NeedsInitialPassword -> auth.host
        is AuthState.SessionExpired -> auth.host
        else -> null
    }
}
