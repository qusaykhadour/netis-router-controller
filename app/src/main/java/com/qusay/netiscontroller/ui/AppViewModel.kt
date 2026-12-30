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
import com.qusay.netiscontroller.domain.model.RefreshResult
import com.qusay.netiscontroller.domain.model.RouterRepositoryState
import com.qusay.netiscontroller.ui.screens.LoginFailure
import com.qusay.netiscontroller.utils.NetworkUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

data class AppUiState(
    val auth: AuthState = AuthState.LoggedOut,
    val repository: RouterRepositoryState = RouterRepositoryState(),
    val isLoggingIn: Boolean = false,
    val loginFailure: LoginFailure? = null,
    val detectedHost: String? = null,
    val detectedModel: String? = null,
    val detectedVersion: String? = null,
    val rememberPassword: Boolean = false,
    val passwordManagerId: String? = null,
)

internal class RouterPasswordSave(val session: AuthState.LoggedIn, val id: String, val password: String)

@HiltViewModel
class AppViewModel @Inject constructor(
    private val repo: RouterRepository,
    private val session: SessionManager,
    private val prefs: RouterPreferences,
    private val networkUtils: NetworkUtils,
) : ViewModel() {

    private val isLoggingIn = MutableStateFlow(false)
    private val loginFailure = MutableStateFlow<LoginFailure?>(null)
    private val detectedHost = MutableStateFlow<String?>(null)
    private val appearanceSaveErrors = Channel<Unit>(Channel.CONFLATED)
    val appearanceSaveFailures = appearanceSaveErrors.receiveAsFlow()
    private val passwordSaveRequests = Channel<RouterPasswordSave>()
    internal val passwordSaves = passwordSaveRequests.receiveAsFlow()

    val appearance: StateFlow<AppAppearance?> = prefs.settings.map { it.appearance }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val uiState: StateFlow<AppUiState> = combine(
        session.authState,
        repo.state,
        repo.discovered,
        combine(prefs.settings, isLoggingIn, loginFailure, detectedHost) { settings, loggingIn, failure, host ->
            LocalState(loggingIn, failure, host, settings.rememberPassword)
        },
    ) { auth, repository, discovered, local ->
        val host = hostFromAuth(auth) ?: discovered?.candidate?.host ?: local.detectedHost
        val identity = when (auth) {
            is AuthState.LoggedIn -> auth.router
            is AuthState.NeedsInitialPassword -> auth.identity
            else -> discovered?.base?.identity
        }
        AppUiState(
            auth = auth,
            repository = repository,
            isLoggingIn = local.isLoggingIn || auth == AuthState.LoggingIn,
            loginFailure = local.loginFailure,
            detectedHost = host,
            detectedModel = identity?.model,
            detectedVersion = identity?.version,
            rememberPassword = local.rememberPassword,
            passwordManagerId = discovered?.takeIf { it.candidate.host == host }?.passwordManagerId(),
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AppUiState())

    private data class LocalState(
        val isLoggingIn: Boolean,
        val loginFailure: LoginFailure?,
        val detectedHost: String?,
        val rememberPassword: Boolean,
    )

    init {
        viewModelScope.launch { repo.start() }
        viewModelScope.launch {
            networkUtils.observeNetworkChanges().collect {
                if (session.authState.value is AuthState.LoggedIn) {
                    refreshNow()
                } else if (!isLoggingIn.value && networkUtils.isLocalNetworkAvailable()) {
                    launch { repo.start() }
                }
            }
        }
    }

    fun login(password: String, passwordManagerId: String? = null, fromBiometricVault: Boolean = false) {
        if (password.isBlank() || session.authState.value is AuthState.LoggedIn) return
        if (!isLoggingIn.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                loginFailure.value = null
                val result = repo.login(password, remember = false, passwordManagerId = passwordManagerId) { target, verified ->
                    if (!fromBiometricVault) passwordSaveRequests.trySend(RouterPasswordSave(verified, target.passwordManagerId(), password))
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

    internal fun canOfferPasswordSave(request: RouterPasswordSave): Boolean = session.authState.value === request.session

    fun connectToHost(host: String) {
        val normalized = StaticHostPolicy.normalizeHost(host)
        if (normalized == null || !StaticHostPolicy.isAllowedHost(normalized)) {
            loginFailure.value = LoginFailure.INVALID_HOST
            return
        }
        viewModelScope.launch {
            loginFailure.value = null
            when (val result = repo.connect(normalized)) {
                is ApiResult.Success -> detectedHost.value = result.value.candidate.host
                is ApiResult.Failure -> loginFailure.value = mapFailure(result.failure)
            }
        }
    }

    fun retry() {
        if (session.authState.value is AuthState.LoggedIn) {
            refreshNow()
        } else if (!isLoggingIn.value) {
            loginFailure.value = null
            viewModelScope.launch { repo.start() }
        }
    }

    suspend fun pollOnce(): RefreshResult = repo.refreshTick()

    fun refreshNow() {
        viewModelScope.launch { repo.refreshTick(force = true) }
    }

    fun logout(clearSavedPassword: Boolean) {
        viewModelScope.launch {
            repo.logout(clearSavedPassword)
            loginFailure.value = null
        }
    }

    fun setRememberPassword(enabled: Boolean) {
        viewModelScope.launch { session.setRememberPassword(enabled) }
    }

    fun setAppLanguage(language: AppLanguage) = updateAppearance { prefs.setAppLanguage(language) }

    fun setAppTheme(theme: AppTheme) = updateAppearance { prefs.setAppTheme(theme) }

    private fun updateAppearance(update: suspend () -> Unit) {
        viewModelScope.launch {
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
