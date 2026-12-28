package com.qusay.netiscontroller.data.router

import android.net.Network
import com.qusay.netiscontroller.data.prefs.RouterPreferences
import com.qusay.netiscontroller.data.security.CredentialStore
import com.qusay.netiscontroller.utils.NetworkUtils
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
 * confirms an initialized router. Discovery and stale refreshes cannot open a session.
 */
@Singleton
class SessionManager @Inject constructor(
    private val client: NetisCgiClient,
    private val api: RouterApi,
    private val credentials: CredentialStore,
    private val prefs: RouterPreferences,
    private val discovery: GatewayDiscovery,
    private val networkUtils: NetworkUtils? = null,
) {
    private val _authState = MutableStateFlow<AuthState>(AuthState.LoggedOut)
    val authState: StateFlow<AuthState> = _authState.asStateFlow()

    private val mutex = Mutex()
    @Volatile private var reauthEpoch = 0
    @Volatile internal var monitoringNetwork: Network? = null
        private set

    private fun currentHost(): String = client.currentHost().orEmpty()

    /** Discovery resets cookies and the endpoint. Skip it if login won the race. */
    suspend fun bootstrap(): ApiResult<DiscoveredRouter>? = mutex.withLock {
        if (_authState.value is AuthState.LoggedIn) return@withLock null
        val discovered = discovery.discover()
        if (discovered is ApiResult.Failure) {
            _authState.value = AuthState.Failed(discovered.failure)
            return@withLock discovered
        }
        // A remembered password is for renewing an active session, never for discovery.
        val identity = (discovered as ApiResult.Success).value.base.identity
        _authState.value = if (identity.passwdRaw == "0") {
            AuthState.NeedsInitialPassword(discovered.value.candidate.host, identity)
        } else {
            AuthState.LoggedOut
        }
        discovered
    }

    suspend fun connect(manualHost: String? = null): ApiResult<DiscoveredRouter> = mutex.withLock {
        if (_authState.value is AuthState.LoggedIn) return@withLock ApiResult.Failure(ApiFailure.RejectedHost)
        discovery.discover(manualHost)
    }

    suspend fun login(password: String, remember: Boolean): ApiResult<RouterIdentity> {
        if (password.isBlank()) return ApiResult.Failure(ApiFailure.LoginRejected)
        return mutex.withLock { loginInternal(password, remember) }
    }

    private suspend fun loginInternal(password: String, remember: Boolean, renewing: Boolean = false): ApiResult<RouterIdentity> {
        val loginHost = currentHost()
        val loginNetwork = if (renewing) null else networkUtils?.directGatewayNetwork(loginHost)
        if (!renewing) _authState.value = AuthState.LoggingIn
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
        if (identity.passwdRaw != "1" || identity.model.isNullOrBlank()) {
            _authState.value = AuthState.Failed(ApiFailure.InvalidResponse)
            return ApiResult.Failure(ApiFailure.InvalidResponse)
        }
        if (!renewing) {
            if (remember) credentials.saveRouterPassword(password) else credentials.clearRouterPassword()
            monitoringNetwork = loginNetwork?.takeIf {
                host == loginHost && it == networkUtils?.directGatewayNetwork(host)
            }
        }
        reauthEpoch++
        _authState.value = AuthState.LoggedIn(identity, host)
        return ApiResult.Success(identity)
    }

    suspend fun <T> authorized(call: suspend () -> ApiResult<T>): ApiResult<T> {
        val epochAtStart = reauthEpoch
        val first = call()
        if (first !is ApiResult.Failure || first.failure != ApiFailure.SessionExpired) {
            return first
        }
        val retryAllowed = mutex.withLock {
            // A delayed response may arrive after the user signed out.
            if (_authState.value !is AuthState.LoggedIn) return@withLock false
            if (reauthEpoch != epochAtStart) {
                return@withLock true
            }
            val saved = credentials.loadRouterPassword()
            if (saved.isNullOrBlank()) {
                _authState.value = AuthState.SessionExpired(currentHost())
                return@withLock false
            }
            val reauth = loginInternal(saved, remember = true, renewing = true)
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
        val retryEpoch = reauthEpoch
        val second = call()
        if (second is ApiResult.Failure && second.failure == ApiFailure.SessionExpired) {
            mutex.withLock {
                if (_authState.value is AuthState.LoggedIn && retryEpoch == reauthEpoch) {
                    _authState.value = AuthState.SessionExpired(currentHost())
                }
            }
            return ApiResult.Failure(ApiFailure.SessionExpired)
        }
        return second
    }

    /** Serializes read-only background work with login/logout without refreshing credentials. */
    internal suspend fun withActiveReadSession(expected: AuthState.LoggedIn, read: suspend () -> Unit) {
        mutex.withLock {
            if (_authState.value === expected) read()
        }
    }

    suspend fun logout(clearSavedPassword: Boolean = false) {
        mutex.withLock {
            monitoringNetwork = null
            client.clearCookies()
            if (clearSavedPassword) {
                credentials.clearRouterPassword()
            }
            _authState.value = AuthState.LoggedOut
        }
    }
}
