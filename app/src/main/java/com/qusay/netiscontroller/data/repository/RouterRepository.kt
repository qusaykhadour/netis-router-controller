package com.qusay.netiscontroller.data.repository

import com.qusay.netiscontroller.data.router.ApiFailure
import com.qusay.netiscontroller.data.router.ApiResult
import com.qusay.netiscontroller.data.router.DiscoveredRouter
import com.qusay.netiscontroller.data.router.RouterApi
import com.qusay.netiscontroller.data.router.RouterIdentity
import com.qusay.netiscontroller.data.router.SessionManager
import com.qusay.netiscontroller.di.ApplicationScope
import com.qusay.netiscontroller.domain.model.ConnectionStatus
import com.qusay.netiscontroller.domain.model.DashboardSnapshot
import com.qusay.netiscontroller.domain.model.RefreshResult
import com.qusay.netiscontroller.domain.model.RouterRepositoryState
import com.qusay.netiscontroller.domain.model.SnapshotKey
import com.qusay.netiscontroller.domain.net.PollingPolicy
import com.qusay.netiscontroller.util.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RouterRepository @Inject constructor(
    private val session: SessionManager,
    private val api: RouterApi,
    private val snapshotStore: RouterSnapshotStore,
    private val clock: Clock,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(RouterRepositoryState())
    val state: StateFlow<RouterRepositoryState> = _state.asStateFlow()

    private val _discovered = MutableStateFlow<DiscoveredRouter?>(null)
    val discovered: StateFlow<DiscoveredRouter?> = _discovered.asStateFlow()

    private val refreshMutex = Mutex()
    private val startMutex = Mutex()
    private var lastInfoAttemptAt: Long? = null

    init {
        scope.launch {
            snapshotStore.observe(SnapshotKey.DASHBOARD, DashboardSnapshot::class.java).collect { cached ->
                if (cached != null) {
                    _state.update { current ->
                        current.copy(
                            dashboard = cached.value,
                            dashboardUpdatedAt = cached.updatedAt,
                        )
                    }
                }
            }
        }
    }

    /** Runs discovery/bootstrap, then refreshes when logged in. Safe to call again after a failure. */
    suspend fun start() {
        if (!startMutex.tryLock()) return
        try {
            val boot = session.bootstrap()
            if (boot is ApiResult.Failure) return
            if (boot is ApiResult.Success) _discovered.value = boot.value
            if (session.authState.value is com.qusay.netiscontroller.data.router.AuthState.LoggedIn) {
                refreshCore()
            }
        } finally {
            startMutex.unlock()
        }
    }

    suspend fun refreshCore(now: Long = clock.now()): RefreshResult {
        if (!refreshMutex.tryLock()) return RefreshResult.Busy
        try {
            _state.update { it.copy(isRefreshing = true) }
            val stateResult = session.authorized { api.readRouterState() }
            if (stateResult is ApiResult.Failure) {
                val failure = stateResult.failure
                val connection = if (
                    failure == ApiFailure.SessionExpired || failure == ApiFailure.NotAuthenticated
                ) {
                    ConnectionStatus.SESSION_EXPIRED
                } else {
                    ConnectionStatus.OFFLINE
                }
                _state.update {
                    it.copy(
                        isRefreshing = false,
                        connection = connection,
                        consecutiveFailures = it.consecutiveFailures + 1,
                        lastError = failure,
                    )
                }
                return RefreshResult.Failed(failure)
            }

            val routerState = (stateResult as ApiResult.Success).value
            val identity = routerState.identity
            val cached = _state.value.dashboard

            var dashboard = DashboardSnapshot(
                model = identity.model,
                version = identity.version,
                vendor = identity.vender,
                deviceName = identity.deviceName ?: cached?.deviceName,
                uptimeSeconds = routerState.uptimeSeconds,
                connected = routerState.connected,
                wanIp = routerState.stWanIpAddr,
                wanGateway = routerState.stWanDefGw,
                wanMac = routerState.stWanMacAddr,
                dns1 = routerState.stDns1,
                dns2 = routerState.stDns2,
                connSpeedBytesPerSec = routerState.connSpeedBytesPerSec,
                cpuPercent = cached?.cpuPercent,
                memPercent = cached?.memPercent,
                lanIp = cached?.lanIp,
                lanSubnetMask = cached?.lanSubnetMask,
            )

            val hasCpuMem = cached?.cpuPercent != null && cached?.memPercent != null
            val lastAttempt = lastInfoAttemptAt
            val shouldReadInfo = !hasCpuMem || lastAttempt == null || (now - lastAttempt) >= PollingPolicy.INFO_MS
            if (shouldReadInfo) {
                lastInfoAttemptAt = now
                val infoResult = session.authorized { api.readRouterInfo() }
                if (infoResult is ApiResult.Success) {
                    val info = infoResult.value
                    dashboard = dashboard.copy(
                        cpuPercent = info.cpuPercent ?: cached?.cpuPercent,
                        memPercent = info.memPercent ?: cached?.memPercent,
                        lanIp = info.lanIp ?: cached?.lanIp,
                        lanSubnetMask = info.lanSubnetMask ?: cached?.lanSubnetMask,
                        deviceName = dashboard.deviceName ?: info.deviceName,
                        wanIp = dashboard.wanIp ?: info.wanIp,
                        wanGateway = dashboard.wanGateway ?: info.wanGateway,
                        dns1 = dashboard.dns1 ?: info.dns1,
                        dns2 = dashboard.dns2 ?: info.dns2,
                        connSpeedBytesPerSec = dashboard.connSpeedBytesPerSec ?: info.connSpeedBytesPerSec,
                        connected = dashboard.connected ?: info.connected,
                        uptimeSeconds = dashboard.uptimeSeconds ?: info.uptimeSeconds,
                    )
                }
            }

            snapshotStore.put(SnapshotKey.DASHBOARD, dashboard, now)
            _state.update {
                it.copy(
                    connection = ConnectionStatus.CONNECTED,
                    dashboard = dashboard,
                    dashboardUpdatedAt = now,
                    isRefreshing = false,
                    consecutiveFailures = 0,
                    lastError = null,
                )
            }
            return RefreshResult.Updated(now, routerState)
        } finally {
            refreshMutex.unlock()
        }
    }

    suspend fun login(password: String, remember: Boolean): ApiResult<RouterIdentity> {
        val result = session.login(password, remember)
        if (result is ApiResult.Success) {
            refreshCore()
        }
        return result
    }

    suspend fun connect(manualHost: String?): ApiResult<DiscoveredRouter> {
        val result = session.connect(manualHost)
        if (result is ApiResult.Success) _discovered.value = result.value
        return result
    }

    suspend fun logout(clearSavedPassword: Boolean) {
        session.logout(clearSavedPassword)
        _state.update { it.copy(connection = ConnectionStatus.AUTH_REQUIRED) }
    }
}
