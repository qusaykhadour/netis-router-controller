package com.qusay.netiscontroller.data.router

import android.net.Network
import com.qusay.netiscontroller.data.prefs.RouterPreferences
import com.qusay.netiscontroller.data.security.CredentialStore
import com.qusay.netiscontroller.data.security.RouterCredentialTarget
import com.qusay.netiscontroller.utils.NetworkUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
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
    private val capabilities: RouterCapabilityRegistry = RouterCapabilityRegistry.Default,
) {
    private val _authState = MutableStateFlow<AuthState>(AuthState.LoggedOut)
    val authState: StateFlow<AuthState> = _authState.asStateFlow()

    private val mutex = Mutex()
    private var activeTarget: RouterCredentialTarget? = null
    @Volatile private var writeTarget: RouterCredentialTarget? = null
    @Volatile private var reauthEpoch = 0
    @Volatile internal var monitoringNetwork: Network? = null
        private set

    private fun currentHost(): String = client.currentHost().orEmpty()

    /** Discovery resets cookies and the endpoint. Skip it if login won the race. */
    suspend fun bootstrap(): ApiResult<DiscoveredRouter>? = mutex.withLock {
        if (_authState.value is AuthState.LoggedIn) return@withLock null
        val discovered = discovery.discover()
        currentCoroutineContext().ensureActive() // Storage may acknowledge a write after cancellation.
        if (discovered is ApiResult.Failure) {
            _authState.value = AuthState.Failed(discovered.failure)
            return@withLock discovered
        }
        val router = (discovered as ApiResult.Success).value
        showDiscoveredRouter(router)
        discovered
    }

    suspend fun connect(manualHost: String? = null): ApiResult<DiscoveredRouter> = mutex.withLock {
        if (_authState.value is AuthState.LoggedIn) return@withLock ApiResult.Failure(ApiFailure.RejectedHost)
        discovery.discover(manualHost).also {
            currentCoroutineContext().ensureActive()
            if (it is ApiResult.Success) showDiscoveredRouter(it.value)
        }
    }

    suspend fun login(
        password: String,
        remember: Boolean,
        passwordManagerId: String? = null,
        onVerified: (RouterCredentialTarget, AuthState.LoggedIn) -> Unit = { _, _ -> },
    ): ApiResult<RouterIdentity> {
        if (password.isBlank()) return ApiResult.Failure(ApiFailure.LoginRejected)
        return mutex.withLock {
            val active = _authState.value as? AuthState.LoggedIn
            if (active != null) return@withLock ApiResult.Success(active.router)
            val expected = if (passwordManagerId != null) {
                val base = api.readBase()
                if (base is ApiResult.Failure) return@withLock base
                val target = (base as ApiResult.Success).value.credentialTarget()
                if (target?.passwordManagerId() != passwordManagerId) return@withLock ApiResult.Failure(ApiFailure.RejectedHost)
                target
            } else null
            if (!remember) forgetPassword()
            loginInternal(password, remember = remember, expectedTarget = expected, onVerified = onVerified)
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

    private fun BaseInfo.credentialTarget() =
        routerCredentialTarget(client.currentEndpoint(), identity, wanMac, capabilities)

    // A private IP can be shared by unrelated routers. The reported MAC is an additional
    // identity check, not cryptographic server authentication (this firmware uses HTTP).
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
        onVerified: (RouterCredentialTarget, AuthState.LoggedIn) -> Unit = { _, _ -> },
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
        val target = routerCredentialTarget(client.currentEndpoint(), identity, state.stWanMacAddr, capabilities)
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
        // Autofill logins never reuse a local secret, including after session expiry.
        activeTarget = target.takeIf { remember || renewing }
        writeTarget = target
        reauthEpoch++
        val loggedIn = AuthState.LoggedIn(identity, host)
        _authState.value = loggedIn
        if (!renewing && target != null) onVerified(target, loggedIn)
        return ApiResult.Success(identity)
    }

    suspend fun <T> authorized(call: suspend () -> ApiResult<T>): ApiResult<T> {
        val context = currentCoroutineContext()
        context.ensureActive()
        val epochAtStart = reauthEpoch
        val first = call()
        context.ensureActive() // Never renew or publish a read from a cancelled poll.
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
        context.ensureActive()
        val second = call()
        context.ensureActive()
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

    internal val activeCapabilities: RouterCapabilityProfile
        get() {
            val active = authState.value as? AuthState.LoggedIn ?: return RouterCapabilityProfile.ReadOnly
            val target = writeTarget ?: return RouterCapabilityProfile.ReadOnly
            if (active.router.passwdRaw != "1" || active.host != target.host ||
                client.currentEndpoint() != RouterCandidate(target.host, target.port)
            ) return RouterCapabilityProfile.ReadOnly
            return capabilities.resolve(active.router)
        }

    internal fun canWrite(capability: (RouterCapabilityProfile) -> Boolean): Boolean =
        capability(activeCapabilities)

    internal val canWriteSupportedRouter: Boolean
        get() = activeCapabilities.allowsAnyWrite

    internal fun managingIpv4Addresses(): Set<String> = networkUtils?.managingIpv4Addresses(currentHost()).orEmpty()

    /** Commands are not retried through authorized(), and logout cannot swap the endpoint mid-command. */
    internal suspend fun <T> withVerifiedWriteSession(
        expected: AuthState.LoggedIn?,
        capability: (RouterCapabilityProfile) -> Boolean = { it.allowsAnyWrite },
        block: suspend () -> T,
    ): T? = mutex.withLock {
        if (expected == null || expected !== authState.value || !canWrite(capability)) return@withLock null
        val state = (api.readRouterState() as? ApiResult.Success)?.value ?: return@withLock null
        val profile = capabilities.resolve(state.identity)
        if (!capability(profile) ||
            state.identity.model != expected.router.model ||
            state.identity.version != expected.router.version ||
            state.identity.passwdRaw != "1" ||
            routerCredentialTarget(client.currentEndpoint(), state.identity, state.stWanMacAddr, capabilities) != writeTarget
        ) return@withLock null
        block()
    }

    /** Called only inside the verified session lock, after an acknowledged password change. */
    internal suspend fun verifyChangedPassword(password: String): Boolean {
        val expected = writeTarget
        activeTarget = null
        writeTarget = null
        forgetPassword()
        client.clearCookies()
        val accepted = api.login(password) is ApiResult.Success && expected != null && routerStillMatches(expected)
        // Require a fresh, manual login rather than keeping other password stores in sync silently.
        client.clearCookies()
        monitoringNetwork = null
        _authState.value = AuthState.SessionExpired(currentHost())
        return accepted
    }

    /** Publish a local result only if the exact state that produced it is still current. */
    internal suspend fun withCurrentAuthState(expected: AuthState, publish: suspend () -> Unit): Boolean = mutex.withLock {
        if (_authState.value !== expected) return@withLock false
        publish()
        true
    }

    /** Serializes read-only background work with login/logout without refreshing credentials. */
    internal suspend fun withActiveReadSession(expected: AuthState.LoggedIn, read: suspend () -> Unit): Boolean =
        withCurrentAuthState(expected, read)

    /** Complete local cleanup before a subsequent login can publish its first sample. */
    suspend fun logout(clearSavedPassword: Boolean = false, onLoggedOut: suspend () -> Unit = {}) {
        mutex.withLock {
            activeTarget = null
            writeTarget = null
            monitoringNetwork = null
            client.clearCookies()
            if (clearSavedPassword) forgetPassword()
            _authState.value = AuthState.LoggedOut
            onLoggedOut()
        }
    }

}
