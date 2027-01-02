package com.qusay.netiscontroller.data.repository

import com.qusay.netiscontroller.data.router.ApiFailure
import com.qusay.netiscontroller.data.operations.QosSnapshot
import com.qusay.netiscontroller.data.router.ApiResult
import com.qusay.netiscontroller.data.router.AuthState
import com.qusay.netiscontroller.data.router.BaseInfo
import com.qusay.netiscontroller.data.router.DiscoveredRouter
import com.qusay.netiscontroller.data.router.FilterData
import com.qusay.netiscontroller.data.router.QosData
import com.qusay.netiscontroller.data.router.RouterApi
import com.qusay.netiscontroller.data.router.RouterCandidate
import com.qusay.netiscontroller.data.router.RouterIdentity
import com.qusay.netiscontroller.data.router.RouterInfo
import com.qusay.netiscontroller.data.router.RouterState
import com.qusay.netiscontroller.data.router.SessionManager
import com.qusay.netiscontroller.data.router.passwordManagerId
import com.qusay.netiscontroller.data.router.SysLogData
import com.qusay.netiscontroller.data.router.TimeData
import com.qusay.netiscontroller.data.router.WanLanData
import com.qusay.netiscontroller.data.router.WlanData
import com.qusay.netiscontroller.data.security.RouterCredentialTarget
import com.qusay.netiscontroller.di.ApplicationScope
import com.qusay.netiscontroller.domain.blocking.ProtectedDevices
import com.qusay.netiscontroller.domain.devices.DeviceMerger
import com.qusay.netiscontroller.domain.devices.RouterOwned
import com.qusay.netiscontroller.domain.model.ConnectionStatus
import com.qusay.netiscontroller.domain.model.DashboardSnapshot
import com.qusay.netiscontroller.domain.model.RefreshResult
import com.qusay.netiscontroller.domain.model.RouterRepositoryState
import com.qusay.netiscontroller.domain.model.SnapshotKey
import com.qusay.netiscontroller.domain.net.PollingPolicy
import com.qusay.netiscontroller.platform.LiveWorkGate
import com.qusay.netiscontroller.util.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.serialization.KSerializer
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RouterRepository @Inject constructor(
    private val session: SessionManager,
    private val api: RouterApi,
    private val snapshotStore: RouterSnapshotStore,
    private val deviceRepository: DeviceRepository,
    private val usageRepository: UsageRepository,
    private val clock: Clock,
    @ApplicationScope private val scope: CoroutineScope,
    private val workGate: LiveWorkGate = LiveWorkGate(),
) {
    private val _state = MutableStateFlow(RouterRepositoryState())
    val state: StateFlow<RouterRepositoryState> = _state.asStateFlow()

    internal val activeSession: AuthState.LoggedIn? get() = session.authState.value as? AuthState.LoggedIn

    // Only cancellable feature work belongs here. Verified router writes own the session mutex.
    internal suspend fun <T : Any> forActiveSession(expected: AuthState.LoggedIn, action: suspend () -> T): T? =
        workGate.whileLive<T?>(null) {
            if (activeSession !== expected) null else action().takeIf { activeSession === expected }
        }

    private val _discovered = MutableStateFlow<DiscoveredRouter?>(null)
    val discovered: StateFlow<DiscoveredRouter?> = _discovered.asStateFlow()

    private val refreshMutex = Mutex()
    private val startMutex = Mutex()
    private var lastPollSession: AuthState.LoggedIn? = null
    private var polledWlan: WlanData? = null
    private var polledWanLan: WanLanData? = null
    private var lastInfoAttemptAt: Long? = null
    private var lastWlanAttemptAt: Long? = null
    private var lastFilterAttemptAt: Long? = null
    private var lastSettingsAttemptAt: Long? = null

    init {
        observeSnapshot(SnapshotKey.DASHBOARD, DashboardSnapshot.serializer()) { s, v, at ->
            s.copy(dashboard = v, dashboardUpdatedAt = at)
        }
        observeSnapshot(SnapshotKey.INFO, RouterInfo.serializer()) { s, v, at ->
            s.copy(info = v, infoUpdatedAt = at)
        }
        observeSnapshot(SnapshotKey.WLAN, WlanData.serializer()) { s, v, at ->
            s.copy(wlan = v, wlanUpdatedAt = at)
        }
        observeSnapshot(SnapshotKey.WAN_LAN, WanLanData.serializer()) { s, v, at ->
            s.copy(wanLan = v, wanLanUpdatedAt = at)
        }
        observeSnapshot(SnapshotKey.FILTER, FilterData.serializer()) { s, v, at ->
            s.copy(filter = v, filterUpdatedAt = at)
        }
        observeSnapshot(SnapshotKey.QOS, QosData.serializer()) { s, v, at ->
            s.copy(qos = v, qosUpdatedAt = at)
        }
        observeSnapshot(SnapshotKey.TIME, TimeData.serializer()) { s, v, at ->
            s.copy(time = v, timeUpdatedAt = at)
        }
    }

    private fun <T> observeSnapshot(
        key: SnapshotKey,
        serializer: KSerializer<T>,
        apply: (RouterRepositoryState, T, Long) -> RouterRepositoryState,
    ) {
        scope.launch {
            snapshotStore.observe(key, serializer).collect { cached ->
                if (cached != null) {
                    _state.update { current -> apply(current, cached.value, cached.updatedAt) }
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
                refreshTick()
            }
        } finally {
            startMutex.unlock()
        }
    }

    /** Phase 1 compatible entry point: a normal (non-forced) poll tick. */
    suspend fun refreshCore(now: Long = clock.now()): RefreshResult = refreshTick(now = now, force = false)

    private suspend fun failedTick(started: AuthState, failure: ApiFailure): RefreshResult.Failed {
        val current = session.authState.value
        val expired = current is AuthState.SessionExpired
        if (current !== started && !expired) return RefreshResult.Failed(ApiFailure.NotAuthenticated)
        val error = if (expired) ApiFailure.SessionExpired else failure
        val published = session.withCurrentAuthState(current) {
            usageRepository.breakSession()
            val connection = when (error) {
                ApiFailure.SessionExpired -> ConnectionStatus.SESSION_EXPIRED
                ApiFailure.NotAuthenticated -> ConnectionStatus.AUTH_REQUIRED
                else -> ConnectionStatus.OFFLINE
            }
            _state.update {
                it.copy(
                    isRefreshing = false,
                    connection = connection,
                    consecutiveFailures = it.consecutiveFailures + 1,
                    lastError = error,
                )
            }
        }
        return RefreshResult.Failed(if (published) error else ApiFailure.NotAuthenticated)
    }

    /**
     * Poll tick: always reads routerState; secondary reads run only when their interval elapsed
     * (or when forced). A secondary failure keeps the last cached value and sets lastAuxError.
     */
    suspend fun refreshTick(now: Long = clock.now(), force: Boolean = false): RefreshResult {
        if (!refreshMutex.tryLock()) return RefreshResult.Busy
        try {
            val started = session.authState.value
            _state.update { it.copy(isRefreshing = true) }
            val stateResult = session.authorized { api.readRouterState() }
            if (stateResult is ApiResult.Failure) return failedTick(started, stateResult.failure)
            if (started !is AuthState.LoggedIn || activeSession !== started) {
                return failedTick(started, ApiFailure.NotAuthenticated)
            }

            val routerState = (stateResult as ApiResult.Success).value
            val identity = routerState.identity
            val newSession = lastPollSession !== started
            val cached = if (newSession) null else _state.value.dashboard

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

            var auxError: ApiFailure? = null
            fun due(last: Long?, interval: Long) = force || newSession || last == null || now - last >= interval
            suspend fun <T> secondary(enabled: Boolean, read: suspend () -> ApiResult<T>): T? {
                if (!enabled || activeSession !== started) return null
                return when (val result = session.authorized(read)) {
                    is ApiResult.Success -> result.value
                    is ApiResult.Failure -> {
                        auxError = auxError ?: result.failure
                        null
                    }
                }
            }

            val readInfo = cached?.cpuPercent == null || cached.memPercent == null || due(lastInfoAttemptAt, PollingPolicy.INFO_MS)
            val readWlan = due(lastWlanAttemptAt, PollingPolicy.WLAN_MS)
            val readFilter = due(lastFilterAttemptAt, PollingPolicy.FILTER_MS)
            val readSettings = due(lastSettingsAttemptAt, PollingPolicy.SETTINGS_MS)
            val info = secondary(readInfo, api::readRouterInfo)
            val wlan = secondary(readWlan, api::readWlan)
            val filter = secondary(readFilter, api::readFilter)
            val wanLan = secondary(readSettings, api::readWanLan)
            val time = secondary(readSettings, api::readTime)

            // Keep network IO outside the session lock. Publish the whole poll only to the
            // session that started it, even if an identical router has since logged in again.
            val committed = session.withActiveReadSession(started) {
                if (info != null) {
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
                    )
                    snapshotStore.put(SnapshotKey.INFO, info, now)
                    _state.update { it.copy(info = info, infoUpdatedAt = now) }
                }
                if (wlan != null) {
                    snapshotStore.put(SnapshotKey.WLAN, wlan, now)
                    _state.update { it.copy(wlan = wlan, wlanUpdatedAt = now) }
                }
                if (filter != null) {
                    snapshotStore.put(SnapshotKey.FILTER, filter, now)
                    _state.update { it.copy(filter = filter, filterUpdatedAt = now) }
                }
                if (wanLan != null) {
                    snapshotStore.put(SnapshotKey.WAN_LAN, wanLan, now)
                    _state.update { it.copy(wanLan = wanLan, wanLanUpdatedAt = now) }
                }
                if (time != null) {
                    snapshotStore.put(SnapshotKey.TIME, time, now)
                    _state.update { it.copy(time = time, timeUpdatedAt = now) }
                }
                // Cached UI snapshots can predate this login. Do not count their clients as live.
                val currentWlan = wlan ?: polledWlan.takeUnless { newSession }
                val currentWanLan = wanLan ?: polledWanLan.takeUnless { newSession }
                syncDevices(routerState, now, currentWlan, currentWanLan)
                usageRepository.recordSpeedReading(dashboard.connSpeedBytesPerSec, now)
                snapshotStore.put(SnapshotKey.DASHBOARD, dashboard, now)
                lastPollSession = started
                polledWlan = currentWlan
                polledWanLan = currentWanLan
                if (readInfo) lastInfoAttemptAt = now
                if (readWlan) lastWlanAttemptAt = now
                if (readFilter) lastFilterAttemptAt = now
                if (readSettings) lastSettingsAttemptAt = now
                _state.update {
                    it.copy(
                        connection = ConnectionStatus.CONNECTED,
                        dashboard = dashboard,
                        dashboardUpdatedAt = now,
                        isRefreshing = false,
                        consecutiveFailures = 0,
                        lastError = null,
                        lastAuxError = auxError,
                    )
                }
            }
            if (!committed) return failedTick(started, ApiFailure.NotAuthenticated)
            return RefreshResult.Updated(now, routerState)
        } finally {
            // Clear the flag before releasing ownership, including cancellation during IO.
            _state.update { if (it.isRefreshing) it.copy(isRefreshing = false) else it }
            refreshMutex.unlock()
        }
    }

    /** Separate from foreground polling: no credentials, partial/stale list, or speed samples. */
    internal suspend fun refreshDevicesInBackground(active: AuthState.LoggedIn, canRead: () -> Boolean) {
        if (!refreshMutex.tryLock()) return
        try {
            session.withActiveReadSession(active) {
                if (!canRead()) return@withActiveReadSession
                val core = api.readRouterState() as? ApiResult.Success ?: return@withActiveReadSession
                val identity = core.value.identity
                if (identity.passwdRaw != "1" || identity.model != active.router.model ||
                    identity.vender != active.router.vender || !canRead()
                ) return@withActiveReadSession
                val wlan = api.readWlan() as? ApiResult.Success ?: return@withActiveReadSession
                if (canRead()) syncDevices(core.value, clock.now(), wlan.value, null, active.host)
            }
        } finally {
            refreshMutex.unlock()
        }
    }

    /** Merges ARP + Wi-Fi clients, excludes the router itself and syncs locally. */
    private suspend fun syncDevices(
        routerState: RouterState,
        now: Long,
        wlan: WlanData?,
        wanLan: WanLanData?,
        routerHost: String? = null,
    ) {
        val owned = RouterOwned(
            macs = (
                listOfNotNull(routerState.stWanMacAddr, wanLan?.wanMac, wanLan?.nic0Addr, wanLan?.nic1Addr)
                    .mapNotNull { DeviceMerger.normalizeMac(it) } +
                    wlan?.slots.orEmpty().mapNotNull { slot -> slot.wlanMacAddr?.let { DeviceMerger.normalizeMac(it) } }
                ).toSet(),
            ips = listOfNotNull(wanLan?.lanIpAddr, routerState.stWanDefGw, routerState.stWanIpAddr, routerHost)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toSet(),
        )
        val merged = DeviceMerger.merge(
            arp = routerState.arpList,
            wifi = wlan?.radio?.clients.orEmpty(),
            owned = owned,
        )
        deviceRepository.sync(merged, now)
    }

    /** On-demand QoS read (used when opening QoS and after Phase 3 operations). Stores snapshot QOS. */
    suspend fun refreshQos(): ApiResult<QosData> {
        val expected = activeSession ?: return ApiResult.Failure(ApiFailure.NotAuthenticated)
        val result = session.authorized { api.readQos() }
        if (result is ApiResult.Success) {
            val committed = session.withActiveReadSession(expected) {
                val at = clock.now()
                snapshotStore.put(SnapshotKey.QOS, result.value, at)
                _state.update { it.copy(qos = result.value, qosUpdatedAt = at) }
            }
            if (!committed) return ApiResult.Failure(ApiFailure.NotAuthenticated)
        }
        return result
    }

    internal suspend fun qosSnapshot(allowReauthentication: Boolean = true): QosSnapshot? {
        val active = session.authState.value as? AuthState.LoggedIn ?: return null
        val stateResult = if (allowReauthentication) session.authorized { api.readRouterState() } else api.readRouterState()
        val core = (stateResult as? ApiResult.Success)?.value ?: return null
        val router = core.stWanMacAddr?.let(DeviceMerger::normalizeMac) ?: return null
        val qos = ((if (allowReauthentication) refreshQos() else api.readQos()) as? ApiResult.Success)?.value ?: return null
        if (session.authState.value !== active || core.qosEnabled != qos.enabled || core.qosRuleNum != qos.ruleCount) return null
        return QosSnapshot(qos, core.arpList, router)
    }

    /** Refreshes the MAC filter and updates the read-only state/snapshot. */
    suspend fun refreshFilter(now: Long = clock.now()): ApiResult<FilterData> {
        val expected = activeSession ?: return ApiResult.Failure(ApiFailure.NotAuthenticated)
        val result = session.authorized { api.readFilter() }
        if (result is ApiResult.Success) {
            val committed = session.withActiveReadSession(expected) {
                snapshotStore.put(SnapshotKey.FILTER, result.value, now)
                _state.update { it.copy(filter = result.value, filterUpdatedAt = now) }
            }
            if (!committed) return ApiResult.Failure(ApiFailure.NotAuthenticated)
        }
        return result
    }

    /** Returns router-owned addresses that must never be targeted by a MAC rule. */
    fun protectedDevices(): ProtectedDevices {
        val current = _state.value
        val dashboard = current.dashboard
        val wanLan = current.wanLan
        val wlan = current.wlan
        val routerMacs = listOfNotNull(
            dashboard?.wanMac,
            wanLan?.wanMac,
            wanLan?.nic0Addr,
            wanLan?.nic1Addr,
        ).mapNotNull(DeviceMerger::normalizeMac).toMutableSet().apply {
            wlan?.slots.orEmpty().mapNotNull { it.wlanMacAddr?.let(DeviceMerger::normalizeMac) }.forEach(::add)
        }
        val routerIps = listOfNotNull(
            dashboard?.lanIp,
            dashboard?.wanIp,
            dashboard?.wanGateway,
            wanLan?.lanIpAddr,
            wanLan?.wanIp,
            wanLan?.wanDefGw,
        ).map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        val gatewayIps = listOfNotNull(dashboard?.wanGateway, wanLan?.wanDefGw)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()
        return ProtectedDevices(
            localIps = managingIpv4Addresses(),
            routerMacs = routerMacs,
            routerIps = routerIps,
            gatewayIps = gatewayIps,
        )
    }

    internal fun managingIpv4Addresses(): Set<String> = session.managingIpv4Addresses()

    /** On-demand system log read. Never cached and never logged. */
    suspend fun refreshSysLog(): ApiResult<SysLogData> = session.authorized { api.readSysLog() }

    suspend fun login(
        password: String,
        remember: Boolean,
        passwordManagerId: String? = null,
        onVerified: (RouterCredentialTarget, AuthState.LoggedIn) -> Unit = { _, _ -> },
    ): ApiResult<RouterIdentity> {
        val result = session.login(password, remember, passwordManagerId) { target, verified ->
            // A manual login can cancel discovery after the endpoint is selected. Keep the
            // verified account for the next form; managed login still rechecks base before use.
            if (_discovered.value?.passwordManagerId() != target.passwordManagerId()) {
                _discovered.value = DiscoveredRouter(
                    RouterCandidate(target.host, target.port),
                    BaseInfo(verified.router, connected = null, wlanSlotFlags = emptyList(), wanMac = target.wanMac),
                )
            }
            onVerified(target, verified)
        }
        if (result is ApiResult.Success) {
            refreshTick()
        }
        return result
    }

    suspend fun connect(manualHost: String?): ApiResult<DiscoveredRouter> {
        val result = session.connect(manualHost)
        if (result is ApiResult.Success) _discovered.value = result.value
        return result
    }

    suspend fun logout(clearSavedPassword: Boolean) {
        session.logout(clearSavedPassword) {
            usageRepository.breakSession()
            _state.update { it.copy(connection = ConnectionStatus.AUTH_REQUIRED) }
        }
    }
}
