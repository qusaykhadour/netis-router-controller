package com.qusay.netiscontroller.data.repository

import kotlinx.serialization.encodeToString
import com.qusay.netiscontroller.data.local.RouterSnapshotDao
import com.qusay.netiscontroller.data.local.RouterSnapshotEntity
import com.qusay.netiscontroller.data.prefs.RouterPreferences
import com.qusay.netiscontroller.data.router.ApiFailure
import com.qusay.netiscontroller.data.router.ApiResult
import com.qusay.netiscontroller.data.router.BaseInfo
import com.qusay.netiscontroller.data.router.FakeCredentialStore
import com.qusay.netiscontroller.data.router.GatewayCandidateSource
import com.qusay.netiscontroller.data.router.GatewayDiscovery
import com.qusay.netiscontroller.data.router.InMemoryCookieJar
import com.qusay.netiscontroller.data.router.NetisCgiClient
import com.qusay.netiscontroller.data.router.NetisRouterApi
import com.qusay.netiscontroller.data.router.RouterApi
import com.qusay.netiscontroller.data.router.RouterCandidate
import com.qusay.netiscontroller.data.router.FilterData
import com.qusay.netiscontroller.data.router.QosData
import com.qusay.netiscontroller.data.router.RouterInfo
import com.qusay.netiscontroller.data.router.RouterState
import com.qusay.netiscontroller.data.router.SysLogData
import com.qusay.netiscontroller.data.router.TimeData
import com.qusay.netiscontroller.data.router.WanLanData
import com.qusay.netiscontroller.data.router.WlanData
import com.qusay.netiscontroller.data.router.SessionManager
import com.qusay.netiscontroller.data.router.TestOkHttp
import com.qusay.netiscontroller.domain.model.ConnectionStatus
import com.qusay.netiscontroller.domain.model.DashboardSnapshot
import com.qusay.netiscontroller.domain.model.RefreshResult
import com.qusay.netiscontroller.domain.model.SnapshotKey
import com.qusay.netiscontroller.testutil.InMemoryPreferencesDataStore
import com.qusay.netiscontroller.util.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.ZoneOffset
import java.util.concurrent.TimeUnit

class FakeRouterSnapshotDao : RouterSnapshotDao {
    private val rows = MutableStateFlow<Map<String, RouterSnapshotEntity>>(emptyMap())
    private val flows = mutableMapOf<String, MutableStateFlow<RouterSnapshotEntity?>>()

    fun seed(entity: RouterSnapshotEntity) {
        rows.value = rows.value + (entity.key to entity)
        flowFor(entity.key).value = entity
    }

    fun payload(key: String): String? = rows.value[key]?.payload

    private fun flowFor(key: String): MutableStateFlow<RouterSnapshotEntity?> =
        flows.getOrPut(key) { MutableStateFlow(rows.value[key]) }

    override suspend fun get(key: String): RouterSnapshotEntity? = rows.value[key]

    override fun observe(key: String): Flow<RouterSnapshotEntity?> = flowFor(key)

    override suspend fun put(entity: RouterSnapshotEntity) {
        rows.value = rows.value + (entity.key to entity)
        flowFor(entity.key).value = entity
    }

    override suspend fun clear() {
        rows.value = emptyMap()
        flows.values.forEach { it.value = null }
    }
}

class RouterRepositoryTest {

    private lateinit var server: MockWebServer
    private lateinit var jar: InMemoryCookieJar
    private lateinit var client: NetisCgiClient
    private lateinit var api: RouterApi
    private var failNetwork = false
    private var beforeInfoReturn: suspend () -> Unit = {}
    private var filterResponse: ApiResult<FilterData> = ApiResult.Failure(ApiFailure.Network())
    private lateinit var creds: FakeCredentialStore
    private lateinit var prefs: RouterPreferences
    private lateinit var session: SessionManager
    private lateinit var dao: FakeRouterSnapshotDao
    private lateinit var store: RouterSnapshotStore
    private lateinit var scope: CoroutineScope
    private var now: Long = 1_000L
    private lateinit var usageStore: FakeUsageStore
    private lateinit var usageRepository: UsageRepository
    private lateinit var repository: RouterRepository

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
        jar = InMemoryCookieJar()
        client = NetisCgiClient(TestOkHttp.client().newBuilder().cookieJar(jar).build(), jar)
        assertTrue(client.setEndpoint("127.0.0.1", server.port))
        val delegate = NetisRouterApi(client)
        api = object : RouterApi {
            override suspend fun login(password: String): ApiResult<Unit> =
                if (failNetwork) ApiResult.Failure(ApiFailure.Network()) else delegate.login(password)

            override suspend fun readBase(): ApiResult<BaseInfo> =
                if (failNetwork) ApiResult.Failure(ApiFailure.Network()) else delegate.readBase()

            override suspend fun readRouterState(): ApiResult<RouterState> =
                if (failNetwork) ApiResult.Failure(ApiFailure.Network()) else delegate.readRouterState()

            override suspend fun readRouterInfo(): ApiResult<RouterInfo> =
                if (failNetwork) ApiResult.Failure(ApiFailure.Network()) else delegate.readRouterInfo().also { beforeInfoReturn() }

            override suspend fun readWlan(): ApiResult<WlanData> = ApiResult.Failure(ApiFailure.Network())

            override suspend fun readWanLan(): ApiResult<WanLanData> = ApiResult.Failure(ApiFailure.Network())

            override suspend fun readTime(): ApiResult<TimeData> = ApiResult.Failure(ApiFailure.Network())

            override suspend fun readFilter(): ApiResult<FilterData> = filterResponse

            override suspend fun readQos(): ApiResult<QosData> = ApiResult.Failure(ApiFailure.Network())

            override suspend fun readSysLog(): ApiResult<SysLogData> = ApiResult.Failure(ApiFailure.Network())
        }
        creds = FakeCredentialStore()
        prefs = RouterPreferences(InMemoryPreferencesDataStore())
        val source = GatewayCandidateSource { listOf(RouterCandidate("127.0.0.1", server.port)) }
        val discovery = GatewayDiscovery(source, client, api, prefs)
        session = SessionManager(client, api, creds, prefs, discovery)
        dao = FakeRouterSnapshotDao()
        store = RouterSnapshotStore(dao)
        scope = CoroutineScope(Dispatchers.Unconfined + SupervisorJob())
        val deviceRepository = DeviceRepository(
            FakeDeviceDao(), FakeDeviceObservationDao(), store, Clock { now }, FakeDeviceEventNotifier(), scope,
        )
        usageStore = FakeUsageStore()
        usageRepository = UsageRepository(usageStore, Clock { now }, ZoneOffset.UTC, prefs)
        repository = RouterRepository(session, api, store, deviceRepository, usageRepository, Clock { now }, scope)
    }

    @After
    fun tearDown() {
        scope.cancel()
        server.shutdown()
    }

    private fun stateJson(uptime: String = "392114", connSpeed: String = "310000"): String =
        javaClass.classLoader!!.getResourceAsStream("fixtures/routerState.json")!!
            .bufferedReader().use { it.readText() }
            .replace("\"uptime\":\"392114\"", "\"uptime\":\"$uptime\"")
            .replace("\"conn_speed\":\"310000\"", "\"conn_speed\":\"$connSpeed\"")

    private fun infoJson(): String =
        javaClass.classLoader!!.getResourceAsStream("fixtures/routerInfo.json")!!
            .bufferedReader().use { it.readText() }

    private fun enqueue(body: String) {
        server.enqueue(MockResponse().setResponseCode(200).setBody(body))
    }

    @Test
    fun `cache first shows stored dashboard immediately without any network request`() = runBlocking {
        val cached = DashboardSnapshot(model = "WF2409E", version = "V1", cpuPercent = 14)
        dao.seed(RouterSnapshotEntity(SnapshotKey.DASHBOARD.key, RouterSnapshotStore.DefaultJson.encodeToString(cached), 500L))

        assertEquals("WF2409E", repository.state.value.dashboard?.model)
        assertEquals(500L, repository.state.value.dashboardUpdatedAt)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `successful refresh updates dashboard stores safe json and resets failures`() = runBlocking {
        session.loginForPolling(server)
        enqueue(stateJson())
        enqueue(infoJson())

        val result = repository.refreshCore(now = 1_000L)
        assertTrue(result is RefreshResult.Updated)
        assertEquals(1_000L, (result as RefreshResult.Updated).at)

        val state = repository.state.value
        assertEquals(ConnectionStatus.CONNECTED, state.connection)
        assertEquals(1_000L, state.dashboardUpdatedAt)
        val dash = state.dashboard!!
        assertEquals("WF2409E", dash.model)
        assertEquals("WF2409E-V4.0.1.4296", dash.version)
        assertEquals("NETIS", dash.vendor)
        assertEquals("Netis-WF2409E", dash.deviceName)
        assertEquals(392114L, dash.uptimeSeconds)
        assertEquals(true, dash.connected)
        assertEquals("172.20.0.194", dash.wanIp)
        assertEquals("172.20.0.1", dash.wanGateway)
        assertEquals("8.8.8.8", dash.dns1)
        assertEquals("8.8.4.4", dash.dns2)
        assertEquals(310000L, dash.connSpeedBytesPerSec)
        assertEquals(14, dash.cpuPercent)
        assertEquals(56, dash.memPercent)
        assertEquals("192.168.1.1", dash.lanIp)
        assertEquals("255.255.255.0", dash.lanSubnetMask)

        val payload = dao.payload(SnapshotKey.DASHBOARD.key)!!
        listOf("password", "wpaPsk", "pppPassword", "pppUsername", "wscPin", "Cookie").forEach { secret ->
            assertFalse("payload must not contain $secret", payload.contains(secret))
        }
    }

    @Test
    fun `routerState refresh within info interval keeps deviceName from routerInfo`() = runBlocking {
        session.loginForPolling(server)
        enqueue(stateJson())
        enqueue(infoJson())
        repository.refreshCore(now = 1_000L)
        assertEquals("Netis-WF2409E", repository.state.value.dashboard?.deviceName)

        now = 2_000L
        enqueue(stateJson(uptime = "392200"))
        val result = repository.refreshCore(now = 2_000L)
        assertTrue(result is RefreshResult.Updated)
        val dash = repository.state.value.dashboard!!
        assertEquals(392200L, dash.uptimeSeconds)
        assertEquals("Netis-WF2409E", dash.deviceName)
        assertEquals(14, dash.cpuPercent)
        assertEquals(56, dash.memPercent)
    }

    @Test
    fun `network failure keeps old dashboard and marks offline then later success recovers`() = runBlocking {
        session.loginForPolling(server)
        enqueue(stateJson())
        enqueue(infoJson())
        repository.refreshCore(now = 1_000L)
        val oldDashboard = repository.state.value.dashboard
        val oldUpdatedAt = repository.state.value.dashboardUpdatedAt

        failNetwork = true
        val failed = repository.refreshCore(now = 5_000L)
        assertTrue(failed is RefreshResult.Failed)
        assertTrue((failed as RefreshResult.Failed).failure is ApiFailure.Network)
        val afterFail = repository.state.value
        assertEquals(oldDashboard, afterFail.dashboard)
        assertEquals(oldUpdatedAt, afterFail.dashboardUpdatedAt)
        assertEquals(ConnectionStatus.OFFLINE, afterFail.connection)
        assertEquals(1, afterFail.consecutiveFailures)
        assertTrue(afterFail.lastError is ApiFailure.Network)

        now = 10_000L
        failNetwork = false
        enqueue(stateJson())
        // Within INFO_MS with cached CPU/RAM, routerInfo is not requested.
        val recovered = repository.refreshCore(now = 10_000L)
        assertTrue(recovered is RefreshResult.Updated)
        val afterOk = repository.state.value
        assertEquals(ConnectionStatus.CONNECTED, afterOk.connection)
        assertEquals(0, afterOk.consecutiveFailures)
        assertEquals(null, afterOk.lastError)
        assertEquals(10_000L, afterOk.dashboardUpdatedAt)
    }

    @Test
    fun `routerInfo failure keeps fresh routerState and previous cpu ram`() = runBlocking {
        session.loginForPolling(server)
        enqueue(stateJson())
        enqueue(infoJson())
        repository.refreshCore(now = 1_000L)
        assertEquals(14, repository.state.value.dashboard?.cpuPercent)
        assertEquals(56, repository.state.value.dashboard?.memPercent)

        now = 40_000L
        enqueue(stateJson(uptime = "392500"))
        server.enqueue(MockResponse().setResponseCode(500))
        val result = repository.refreshCore(now = 40_000L)
        assertTrue(result is RefreshResult.Updated)
        val dash = repository.state.value.dashboard!!
        assertEquals(392500L, dash.uptimeSeconds)
        assertEquals(14, dash.cpuPercent)
        assertEquals(56, dash.memPercent)
        assertEquals(ConnectionStatus.CONNECTED, repository.state.value.connection)
    }

    @Test
    fun `logout and identical login during a read cannot commit the old poll`() = runBlocking {
        session.loginForPolling(server)
        val original = repository.activeSession
        enqueue(stateJson())
        enqueue(infoJson())
        beforeInfoReturn = {
            repository.logout(clearSavedPassword = false)
            session.loginForPolling(server)
        }
        val result = repository.refreshTick()
        assertEquals(original, repository.activeSession)
        assertTrue(original !== repository.activeSession)
        assertEquals(RefreshResult.Failed(ApiFailure.NotAuthenticated), result)
        assertFalse(repository.state.value.isRefreshing)
        assertTrue(usageStore.applyCalls.isEmpty())
        assertTrue(SnapshotKey.values().all { dao.payload(it.key) == null })
    }

    @Test
    fun `expiry during an auxiliary read breaks usage without replacing the dashboard`() = runBlocking {
        session.loginForPolling(server)
        enqueue(stateJson())
        enqueue(infoJson())
        assertTrue(repository.refreshTick() is RefreshResult.Updated)
        val cached = repository.state.value.dashboard
        enqueue(stateJson(uptime = "392500"))
        enqueue("<html>login</html>")
        assertEquals(RefreshResult.Failed(ApiFailure.SessionExpired), repository.refreshTick(now = 40_000L))
        assertEquals(ConnectionStatus.SESSION_EXPIRED, repository.state.value.connection)
        assertEquals(cached, repository.state.value.dashboard)
        assertEquals(null, usageStore.sample)
    }

    @Test
    fun `concurrent refresh returns Busy for the second caller`() = runBlocking {
        session.loginForPolling(server)
        server.enqueue(MockResponse().setResponseCode(200).setBody(stateJson()).setBodyDelay(500, TimeUnit.MILLISECONDS))
        server.enqueue(MockResponse().setResponseCode(200).setBody(infoJson()))
        val first = async(Dispatchers.Default) { repository.refreshCore(now = 1_000L) }
        delay(150)
        val second = repository.refreshCore(now = 1_000L)
        assertEquals(RefreshResult.Busy, second)
        assertTrue(first.await() is RefreshResult.Updated)
    }

    @Test
    fun `session expiry after failed reauth marks session expired and keeps cache`() = runBlocking {
        session.loginForPolling(server)
        enqueue(stateJson())
        enqueue(infoJson())
        repository.refreshCore(now = 1_000L)
        val cached = repository.state.value.dashboard

        creds.saved = null
        enqueue("<html>login</html>")
        val result = repository.refreshCore(now = 2_000L)
        assertTrue(result is RefreshResult.Failed)
        assertEquals(ApiFailure.SessionExpired, (result as RefreshResult.Failed).failure)
        assertEquals(ConnectionStatus.SESSION_EXPIRED, repository.state.value.connection)
        assertEquals(cached, repository.state.value.dashboard)
    }

    @Test
    fun `snapshot store returns null for corrupt payload and round trips`() = runBlocking {
        val value = DashboardSnapshot(model = "WF2409E", cpuPercent = 7)
        store.put(SnapshotKey.DASHBOARD, value, 123L)
        val loaded = store.get<DashboardSnapshot>(SnapshotKey.DASHBOARD)
        assertNotNull(loaded)
        assertEquals(value, loaded!!.value)
        assertEquals(123L, loaded.updatedAt)

        dao.seed(RouterSnapshotEntity(SnapshotKey.DASHBOARD.key, "{not json", 5L))
        assertEquals(null, store.get<DashboardSnapshot>(SnapshotKey.DASHBOARD))
    }

    @Test
    fun `refreshFilter updates live state and persists the safe filter snapshot`() = runBlocking {
        session.loginForPolling(server)
        val filter = FilterData(
            enabled = true,
            mode = 1,
            list = emptyList(),
            ipFilterEnabled = false,
            urlFilterEnabled = false,
            macFilterNum = 3,
        )
        filterResponse = ApiResult.Success(filter)

        val result = repository.refreshFilter(now = 2_000L)

        assertEquals(ApiResult.Success(filter), result)
        assertEquals(filter, repository.state.value.filter)
        assertEquals(2_000L, repository.state.value.filterUpdatedAt)
        assertEquals(filter, store.get<FilterData>(SnapshotKey.FILTER)?.value)
    }
}
