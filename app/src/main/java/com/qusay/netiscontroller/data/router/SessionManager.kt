package com.qusay.netiscontroller.data.router

import android.net.Network
import com.qusay.netiscontroller.data.prefs.RouterPreferences
import com.qusay.netiscontroller.data.security.CredentialStore
import com.qusay.netiscontroller.data.security.RouterCredentialTarget
import com.qusay.netiscontroller.utils.NetworkUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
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
 * confirms an initialized router. Discovery alone cannot open a session.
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
    private var skipAutomaticLogin = false
    private var activeTarget: RouterCredentialTarget? = null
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
        val router = (discovered as ApiResult.Success).value
        showDiscoveredRouter(router)
        val target = router.base.credentialTarget()
        if (!skipAutomaticLogin && target != null && client.currentEndpoint() == router.candidate) {
            val saved = loadRememberedPassword(target)
            if (saved != null) {
                skipAutomaticLogin = true
                val result = loginInternal(saved, expectedTarget = target)
                forgetIfRejected(result)
            }
        }
        discovered
    }

    suspend fun connect(manualHost: String? = null): ApiResult<DiscoveredRouter> = mutex.withLock {
        if (_authState.value is AuthState.LoggedIn) return@withLock ApiResult.Failure(ApiFailure.RejectedHost)
        skipAutomaticLogin = true
        discovery.discover(manualHost).also {
            if (it is ApiResult.Success) showDiscoveredRouter(it.value)
        }
    }

    suspend fun login(password: String, remember: Boolean): ApiResult<RouterIdentity> {
        if (password.isBlank()) return ApiResult.Failure(ApiFailure.LoginRejected)
        return mutex.withLock {
            val active = _authState.value as? AuthState.LoggedIn
            if (active != null) return@withLock ApiResult.Success(active.router)
            skipAutomaticLogin = true
            if (!remember) forgetPassword()
            loginInternal(password, remember = remember)
        }
    }

    /** Enabling from Settings applies at the next successful manual login. */
    suspend fun setRememberPassword(enabled: Boolean) = mutex.withLock {
        if (enabled) persistRememberOption(true) else forgetPassword()
    }

    private fun showDiscoveredRouter(router: DiscoveredRouter) {
        val identity = router.base.identity
        _authState.value = if (identity.passwdRaw == "0") {
            AuthState.NeedsInitialPassword(router.candidate.host, identity)
        } else {
            AuthState.LoggedOut
        }
    }

    private fun BaseInfo.credentialTarget() = credentialTarget(identity, wanMac)

    // A private IP can be shared by unrelated routers. The reported MAC is an additional
    // identity check, not cryptographic server authentication (this firmware uses HTTP).
    private fun credentialTarget(identity: RouterIdentity, rawMac: String?): RouterCredentialTarget? {
        if (identity.vender != "NETIS" || identity.model != "WF2409E" || identity.passwdRaw != "1") return null
        val endpoint = client.currentEndpoint() ?: return null
        val mac = rawMac?.trim()?.lowercase()?.takeIf { WAN_MAC.matches(it) } ?: return null
        if (mac == "00:00:00:00:00:00" || mac == "02:00:00:00:00:00" || mac.take(2).toInt(16) % 2 != 0) return null
        return RouterCredentialTarget(endpoint.host, endpoint.port, mac)
    }

    private suspend fun loadRememberedPassword(target: RouterCredentialTarget): String? {
        if (!prefs.settings.first().rememberPassword) return null
        return withContext(Dispatchers.IO) { credentials.loadRouterPassword(target) }?.takeIf { it.isNotBlank() }
    }

    private suspend fun persistRememberOption(enabled: Boolean): Boolean = try {
        prefs.setRememberPassword(enabled)
        true
    } catch (_: IOException) {
        false
    }

    private suspend fun forgetPassword() {
        persistRememberOption(false)
        withContext(Dispatchers.IO) { credentials.clearRouterPassword() }
    }

    private suspend fun forgetIfRejected(result: ApiResult<RouterIdentity>) {
        if (result == ApiResult.Failure(ApiFailure.LoginRejected)) forgetPassword()
    }

    private suspend fun loginInternal(
        password: String,
        remember: Boolean = false,
        renewing: Boolean = false,
        expectedTarget: RouterCredentialTarget? = null,
    ): ApiResult<RouterIdentity> {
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
        val state = (stateResult as ApiResult.Success).value
        val identity = state.identity
        val host = currentHost()
        if (identity.passwdRaw == "0") {
            _authState.value = AuthState.NeedsInitialPassword(host, identity)
            return ApiResult.Failure(ApiFailure.LoginRejected)
        }
        val target = credentialTarget(identity, state.stWanMacAddr)
        if (identity.passwdRaw != "1" || identity.model.isNullOrBlank() ||
            (expectedTarget != null && expectedTarget != target)
        ) {
            client.clearCookies()
            _authState.value = AuthState.Failed(ApiFailure.InvalidResponse)
            return ApiResult.Failure(ApiFailure.InvalidResponse)
        }
        if (!renewing) {
            if (remember) {
                val saved = target != null && withContext(Dispatchers.IO) {
                    credentials.saveRouterPassword(target, password)
                }
                if (!saved || !persistRememberOption(true)) forgetPassword()
            }
            monitoringNetwork = loginNetwork?.takeIf {
                host == loginHost && it == networkUtils?.directGatewayNetwork(host)
            }
        }
        activeTarget = target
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
            val target = activeTarget
            val endpoint = client.currentEndpoint()
            val saved = if (target != null && endpoint == RouterCandidate(target.host, target.port)) {
                loadRememberedPassword(target)
            } else null
            if (saved == null || target == null || !routerStillMatches(target)) {
                _authState.value = AuthState.SessionExpired(currentHost())
                return@withLock false
            }
            val reauth = loginInternal(saved, renewing = true, expectedTarget = target)
            if (reauth is ApiResult.Success) {
                true
            } else {
                forgetIfRejected(reauth)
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

    private suspend fun routerStillMatches(expected: RouterCredentialTarget): Boolean {
        val base = api.readBase()
        return base is ApiResult.Success && base.value.credentialTarget() == expected
    }

    /** Serializes read-only background work with login/logout without refreshing credentials. */
    internal suspend fun withActiveReadSession(expected: AuthState.LoggedIn, read: suspend () -> Unit) {
        mutex.withLock {
            if (_authState.value === expected) read()
        }
    }

    suspend fun logout(clearSavedPassword: Boolean = false) {
        mutex.withLock {
            skipAutomaticLogin = true
            activeTarget = null
            monitoringNetwork = null
            client.clearCookies()
            if (clearSavedPassword) forgetPassword()
            _authState.value = AuthState.LoggedOut
        }
    }

    private companion object {
        val WAN_MAC = Regex("(?:[0-9a-f]{2}:){5}[0-9a-f]{2}")
    }
}
