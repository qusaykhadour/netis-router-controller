package com.qusay.netiscontroller.data.router

import com.qusay.netiscontroller.data.prefs.RouterPreferences
import com.qusay.netiscontroller.data.security.CredentialStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

sealed interface AuthState {
    data object LoggedOut : AuthState
    data object LoggingIn : AuthState
    data class LoggedIn(val router: RouterIdentity, val host: String) : AuthState
    data class NeedsInitialPassword(val host: String, val identity: RouterIdentity) : AuthState
    data class SessionExpired(val host: String) : AuthState
    data class Failed(val reason: ApiFailure) : AuthState
}

/**
 * Owns login state. Login succeeds only when login.cgi returns "SUCCESS", routerState
 * parses, and passwd != "0". Secrets are never logged.
 */
@Singleton
class SessionManager @Inject constructor(
    private val client: NetisCgiClient,
    private val api: RouterApi,
    private val credentials: CredentialStore,
    private val prefs: RouterPreferences,
    private val discovery: GatewayDiscovery,
) {
    private val _authState = MutableStateFlow<AuthState>(AuthState.LoggedOut)
    val authState: StateFlow<AuthState> = _authState.asStateFlow()

    private val mutex = Mutex()
    private var reauthEpoch = 0

    private fun currentHost(): String = client.currentHost().orEmpty()

    suspend fun bootstrap(): ApiResult<DiscoveredRouter> {
        val discovered = discovery.discover()
        if (discovered is ApiResult.Failure) {
            _authState.value = AuthState.Failed(discovered.failure)
            return discovered
        }
        val saved = credentials.loadRouterPassword()
        if (saved == null) {
            if (_authState.value !is AuthState.NeedsInitialPassword) {
                _authState.value = AuthState.LoggedOut
            }
            return discovered
        }
        val loginResult = login(saved, remember = true)
        return if (loginResult is ApiResult.Success) {
            discovered
        } else {
            ApiResult.Failure((loginResult as ApiResult.Failure).failure)
        }
    }

    suspend fun connect(manualHost: String? = null): ApiResult<DiscoveredRouter> {
        return discovery.discover(manualHost)
    }

    suspend fun login(password: String, remember: Boolean): ApiResult<RouterIdentity> {
        return mutex.withLock { loginInternal(password, remember) }
    }

    private suspend fun loginInternal(password: String, remember: Boolean): ApiResult<RouterIdentity> {
        _authState.value = AuthState.LoggingIn
        when (val loginResult = api.login(password)) {
            is ApiResult.Failure -> {
                _authState.value = AuthState.Failed(loginResult.failure)
                return loginResult
            }
            is ApiResult.Success -> Unit
        }
        val stateResult = api.readRouterState()
        if (stateResult is ApiResult.Failure) {
            _authState.value = AuthState.Failed(stateResult.failure)
            return stateResult
        }
        val identity = (stateResult as ApiResult.Success).value.identity
        val host = currentHost()
        if (identity.passwdRaw == "0") {
            _authState.value = AuthState.NeedsInitialPassword(host, identity)
            return ApiResult.Failure(ApiFailure.LoginRejected)
        }
        _authState.value = AuthState.LoggedIn(identity, host)
        reauthEpoch++
        if (remember) credentials.saveRouterPassword(password) else credentials.clearRouterPassword()
        return ApiResult.Success(identity)
    }

    suspend fun <T> authorized(call: suspend () -> ApiResult<T>): ApiResult<T> {
        val epochAtStart = reauthEpoch
        val first = call()
        if (first !is ApiResult.Failure || first.failure != ApiFailure.SessionExpired) {
            return first
        }
        val retryAllowed = mutex.withLock {
            if (reauthEpoch != epochAtStart) {
                return@withLock true
            }
            val saved = credentials.loadRouterPassword()
            if (saved == null) {
                _authState.value = AuthState.SessionExpired(currentHost())
                return@withLock false
            }
            val reauth = loginInternal(saved, remember = false)
            if (reauth is ApiResult.Success) {
                true
            } else {
                _authState.value = AuthState.SessionExpired(currentHost())
                false
            }
        }
        if (!retryAllowed) {
            return ApiResult.Failure(ApiFailure.SessionExpired)
        }
        val second = call()
        if (second is ApiResult.Failure && second.failure == ApiFailure.SessionExpired) {
            _authState.value = AuthState.SessionExpired(currentHost())
            return ApiResult.Failure(ApiFailure.SessionExpired)
        }
        return second
    }

    suspend fun logout(clearSavedPassword: Boolean = false) {
        mutex.withLock {
            client.clearCookies()
            if (clearSavedPassword) {
                credentials.clearRouterPassword()
            }
            _authState.value = AuthState.LoggedOut
        }
    }
}
