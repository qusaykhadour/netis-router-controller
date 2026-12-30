package com.qusay.netiscontroller.data.repository

import com.qusay.netiscontroller.data.router.ApiFailure
import com.qusay.netiscontroller.data.operations.QosSnapshot
import com.qusay.netiscontroller.data.router.ApiResult
import com.qusay.netiscontroller.data.router.AuthState
import com.qusay.netiscontroller.data.router.DiscoveredRouter
import com.qusay.netiscontroller.data.router.FilterData
import com.qusay.netiscontroller.data.router.QosData
import com.qusay.netiscontroller.data.router.RouterApi
import com.qusay.netiscontroller.data.router.RouterIdentity
import com.qusay.netiscontroller.data.router.RouterInfo
import com.qusay.netiscontroller.data.router.RouterState
import com.qusay.netiscontroller.data.router.SessionManager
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
    private val deviceRepository: DeviceRepository,
    private val usageRepository: UsageRepository,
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
    private var lastWlanAttemptAt: Long? = null
    private var lastFilterAttemptAt: Long? = null
    private var lastSettingsAttemptAt: Long? = null

    init {
        observeSnapshot(SnapshotKey.DASHBOARD, DashboardSnapshot::class.java) { s, v, at ->
            s.copy(dashboard = v, dashboardUpdatedAt = at)
        }
        observeSnapshot(SnapshotKey.INFO, RouterInfo::class.java) { s, v, at ->
            s.copy(info = v, infoUpdatedAt = at)
        }
        observeSnapshot(SnapshotKey.WLAN, WlanData::class.java) { s, v, at ->
            s.copy(wlan = v, wlanUpdatedAt = at)
        }
        observeSnapshot(SnapshotKey.WAN_LAN, WanLanData::class.java) { s, v, at ->
            s.copy(wanLan = v, wanLanUpdatedAt = at)
        }
        observeSnapshot(SnapshotKey.FILTER, FilterData::class.java) { s, v, at ->
            s.copy(filter = v, filterUpdatedAt = at)
        }
        observeSnapshot(SnapshotKey.QOS, QosData::class.java) { s, v, at ->
            s.copy(qos = v, qosUpdatedAt = at)
        }
        observeSnapshot(SnapshotKey.TIME, TimeData::class.java) { s, v, at ->
            s.copy(time = v, timeUpdatedAt = at)
        }
    }

    private fun <T> observeSnapshot(
        key: SnapshotKey,
        clazz: Class<T>,
        apply: (RouterRepositoryState, T, Long) -> RouterRepositoryState,
    ) {
        scope.launch {
            snapshotStore.observe(key, clazz).collect { cached ->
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

    /**
     * Poll tick: always reads routerState; secondary reads run only when their interval elapsed
     * (or when forced). A secondary failure keeps the last cached value and sets lastAuxError.
     */
    suspend fun refreshTick(now: Long = clock.now(), force: Boolean = false): RefreshResult {
        if (!refreshMutex.tryLock()) return RefreshResult.Busy
        try {
            _state.update { it.copy(isRefreshing = true) }
            val stateResult = session.authorized { api.readRouterState() }
            if (stateResult is ApiResult.Failure) {
                val failure = stateResult.failure
                usageRepository.breakSession()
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

            var auxError: ApiFailure? = null

            val hasCpuMem = cached?.cpuPercent != null && cached?.memPercent != null
            val lastInfo = lastInfoAttemptAt
            val shouldReadInfo = force || !hasCpuMem || lastInfo == null || (now - lastInfo) >= PollingPolicy.INFO_MS
            if (shouldReadInfo) {
                lastInfoAttemptAt = now
                when (val infoResult = session.authorized { api.readRouterInfo() }) {
                    is ApiResult.Success -> {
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
                        )
                        snapshotStore.put(SnapshotKey.INFO, info, now)
                        _state.update { it.copy(info = info, infoUpdatedAt = now) }
                    }
                    is ApiResult.Failure -> auxError = auxError ?: infoResult.failure
                }
            }

            val lastWlan = lastWlanAttemptAt
            val shouldReadWlan = force || lastWlan == null || (now - lastWlan) >= PollingPolicy.WLAN_MS
            if (shouldReadWlan) {
                lastWlanAttemptAt = now
                when (val wlanResult = session.authorized { api.readWlan() }) {
                    is ApiResult.Success -> {
                        snapshotStore.put(SnapshotKey.WLAN, wlanResult.value, now)
                        _state.update { it.copy(wlan = wlanResult.value, wlanUpdatedAt = now) }
                    }
                    is ApiResult.Failure -> auxError = auxError ?: wlanResult.failure
                }
            }

            val lastFilter = lastFilterAttemptAt
            val shouldReadFilter = force || lastFilter == null || (now - lastFilter) >= PollingPolicy.FILTER_MS
            if (shouldReadFilter) {
                lastFilterAttemptAt = now
                when (val filterResult = session.authorized { api.readFilter() }) {
                    is ApiResult.Success -> {
                        snapshotStore.put(SnapshotKey.FILTER, filterResult.value, now)
                        _state.update { it.copy(filter = filterResult.value, filterUpdatedAt = now) }
                    }
                    is ApiResult.Failure -> auxError = auxError ?: filterResult.failure
                }
            }

            val lastSettings = lastSettingsAttemptAt
            val shouldReadSettings = force || lastSettings == null || (now - lastSettings) >= PollingPolicy.SETTINGS_MS
            if (shouldReadSettings) {
                lastSettingsAttemptAt = now
                when (val wanLanResult = session.authorized { api.readWanLan() }) {
                    is ApiResult.Success -> {
                        snapshotStore.put(SnapshotKey.WAN_LAN, wanLanResult.value, now)
                        _state.update { it.copy(wanLan = wanLanResult.value, wanLanUpdatedAt = now) }
                    }
                    is ApiResult.Failure -> auxError = auxError ?: wanLanResult.failure
                }
                when (val timeResult = session.authorized { api.readTime() }) {
                    is ApiResult.Success -> {
                        snapshotStore.put(SnapshotKey.TIME, timeResult.value, now)
                        _state.update { it.copy(time = timeResult.value, timeUpdatedAt = now) }
                    }
                    is ApiResult.Failure -> auxError = auxError ?: timeResult.failure
                }
            }

            syncDevices(routerState, now)
            usageRepository.recordSpeedReading(dashboard.connSpeedBytesPerSec, now)
            snapshotStore.put(SnapshotKey.DASHBOARD, dashboard, now)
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
            return RefreshResult.Updated(now, routerState)
        } finally {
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
        wlan: WlanData? = _state.value.wlan,
        wanLan: WanLanData? = _state.value.wanLan,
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
        val result = session.authorized { api.readQos() }
        if (result is ApiResult.Success) {
            val at = clock.now()
            snapshotStore.put(SnapshotKey.QOS, result.value, at)
            _state.update { it.copy(qos = result.value, qosUpdatedAt = at) }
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
        val result = session.authorized { api.readFilter() }
        if (result is ApiResult.Success) {
            snapshotStore.put(SnapshotKey.FILTER, result.value, now)
            _state.update { it.copy(filter = result.value, filterUpdatedAt = now) }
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
        val result = session.login(password, remember, passwordManagerId, onVerified)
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
        session.logout(clearSavedPassword)
        usageRepository.breakSession()
        _state.update { it.copy(connection = ConnectionStatus.AUTH_REQUIRED) }
    }
}
