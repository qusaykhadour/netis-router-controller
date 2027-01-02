package com.qusay.netiscontroller.data.repository

import com.qusay.netiscontroller.data.prefs.RouterPreferences
import com.qusay.netiscontroller.data.router.ApiFailure
import com.qusay.netiscontroller.data.router.ApiResult
import com.qusay.netiscontroller.data.router.FakeCredentialStore
import com.qusay.netiscontroller.data.router.GatewayCandidateSource
import com.qusay.netiscontroller.data.router.GatewayDiscovery
import com.qusay.netiscontroller.data.router.InMemoryCookieJar
import com.qusay.netiscontroller.data.router.NetisCgiClient
import com.qusay.netiscontroller.data.router.NetisRouterApi
import com.qusay.netiscontroller.data.router.RouterCandidate
import com.qusay.netiscontroller.data.router.RouterIdentity
import com.qusay.netiscontroller.data.router.SessionManager
import com.qusay.netiscontroller.data.router.TestOkHttp
import com.qusay.netiscontroller.data.router.WlanData
import com.qusay.netiscontroller.domain.model.ConnectionStatus
import com.qusay.netiscontroller.domain.model.RefreshResult
import com.qusay.netiscontroller.domain.model.SnapshotKey
import com.qusay.netiscontroller.testutil.InMemoryPreferencesDataStore
import com.qusay.netiscontroller.util.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.ZoneOffset
import java.util.concurrent.TimeUnit

class RouterRepositoryReadsTest {

    private lateinit var server: MockWebServer
    private lateinit var session: SessionManager
    private lateinit var dao: FakeRouterSnapshotDao
    private lateinit var store: RouterSnapshotStore
    private lateinit var api: NetisRouterApi
    private lateinit var scope: CoroutineScope
    private lateinit var deviceRepository: DeviceRepository
    private lateinit var usageRepository: UsageRepository

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
        val jar = InMemoryCookieJar()
        val client = NetisCgiClient(TestOkHttp.client().newBuilder().cookieJar(jar).build(), jar)
        assertTrue(client.setEndpoint("127.0.0.1", server.port))
        api = NetisRouterApi(client)
        val source = GatewayCandidateSource { listOf(RouterCandidate("127.0.0.1", server.port)) }
        val discovery = GatewayDiscovery(source, client, api, RouterPreferences(InMemoryPreferencesDataStore()))
        session = SessionManager(client, api, FakeCredentialStore(), RouterPreferences(InMemoryPreferencesDataStore()), discovery)
        dao = FakeRouterSnapshotDao()
        store = RouterSnapshotStore(dao)
        scope = CoroutineScope(Dispatchers.Unconfined + SupervisorJob())
        deviceRepository = DeviceRepository(
            FakeDeviceDao(), FakeDeviceObservationDao(), store, Clock { 0L }, FakeDeviceEventNotifier(), scope,
        )
        usageRepository = UsageRepository(
            FakeUsageStore(),
            Clock { 0L },
            ZoneOffset.UTC,
            RouterPreferences(InMemoryPreferencesDataStore()),
        )
        runBlocking { session.loginForPolling(server) }
        repeat(2) { assertNotNull(server.takeRequest(2, TimeUnit.SECONDS)) }
    }

    @After
    fun tearDown() {
        scope.cancel()
        server.shutdown()
    }

    private fun newRepository(clockNow: () -> Long = { 0L }): RouterRepository =
        RouterRepository(session, api, store, deviceRepository, usageRepository, Clock { clockNow() }, scope)

    private fun fixture(name: String): String =
        javaClass.classLoader!!.getResourceAsStream("fixtures/$name.json")!!
            .bufferedReader().use { it.readText() }

    private fun enqueue(body: String, code: Int = 200) {
        server.enqueue(MockResponse().setResponseCode(code).setBody(body))
    }

    private fun enqueueAll() {
        enqueue(fixture("routerState"))
        enqueue(fixture("routerInfo"))
        enqueue(fixture("wlan"))
        enqueue(fixture("filter"))
        enqueue(fixture("wan_lan"))
        enqueue(fixture("time"))
    }

    private fun appOf(request: okhttp3.mockwebserver.RecordedRequest): String =
        request.body.readUtf8().substringAfter("app=")

    private fun takeApps(count: Int): List<String> = List(count) {
        appOf(checkNotNull(server.takeRequest(2, TimeUnit.SECONDS)) { "Missing poll request ${it + 1} of $count" })
    }

    @Test
    fun `cached snapshots for every key appear immediately without network`() = runBlocking {
        val repository = newRepository { 1_000L }
        val initialRequests = server.requestCount
        enqueueAll()
        assertTrue(repository.refreshTick(now = 1_000L) is RefreshResult.Updated)
        assertEquals(listOf("routerState", "routerInfo", "wlan", "filter", "wan_lan", "time"), takeApps(6))

        val reloaded = newRepository { 1_000L }
        val state = reloaded.state.value
        assertEquals(initialRequests + 6, server.requestCount)
        assertEquals("WF2409E", state.dashboard?.model)
        assertEquals(1_000L, state.dashboardUpdatedAt)
        assertEquals(14, state.info?.cpuPercent)
        assertEquals(1_000L, state.infoUpdatedAt)
        assertEquals(6, state.wlan?.slots?.size)
        assertEquals(1_000L, state.wlanUpdatedAt)
        assertEquals(2, state.filter?.list?.size)
        assertEquals(1_000L, state.filterUpdatedAt)
        assertEquals("192.168.1.1", state.wanLan?.lanIpAddr)
        assertEquals(1_000L, state.wanLanUpdatedAt)
        assertEquals("time.windows.com", state.time?.ntpServIp)
        assertEquals(1_000L, state.timeUpdatedAt)
    }

    @Test
    fun `refreshTick follows the polling intervals`() = runBlocking {
        val repository = newRepository { 0L }

        enqueueAll()
        assertTrue(repository.refreshTick(now = 1_000L) is RefreshResult.Updated)
        assertEquals(listOf("routerState", "routerInfo", "wlan", "filter", "wan_lan", "time"), takeApps(6))
        assertEquals(1_000L, repository.state.value.wlanUpdatedAt)

        enqueue(fixture("routerState"))
        assertTrue(repository.refreshTick(now = 6_000L) is RefreshResult.Updated)
        assertEquals(listOf("routerState"), takeApps(1))

        enqueue(fixture("routerState"))
        enqueue(fixture("wlan"))
        enqueue(fixture("filter"))
        assertTrue(repository.refreshTick(now = 16_000L) is RefreshResult.Updated)
        assertEquals(listOf("routerState", "wlan", "filter"), takeApps(3))
        assertEquals(16_000L, repository.state.value.wlanUpdatedAt)
        assertEquals(16_000L, repository.state.value.filterUpdatedAt)
        assertEquals(1_000L, repository.state.value.infoUpdatedAt)
        assertEquals(1_000L, repository.state.value.wanLanUpdatedAt)

        // At 31s: routerInfo (30s), wlan and filter (15s since 16s) are due; wan_lan/time are not (60s).
        enqueue(fixture("routerState"))
        enqueue(fixture("routerInfo"))
        enqueue(fixture("wlan"))
        enqueue(fixture("filter"))
        assertTrue(repository.refreshTick(now = 31_000L) is RefreshResult.Updated)
        assertEquals(listOf("routerState", "routerInfo", "wlan", "filter"), takeApps(4))
        assertEquals(31_000L, repository.state.value.infoUpdatedAt)

        enqueueAll()
        assertTrue(repository.refreshTick(now = 61_000L) is RefreshResult.Updated)
        assertEquals(listOf("routerState", "routerInfo", "wlan", "filter", "wan_lan", "time"), takeApps(6))
        val state = repository.state.value
        assertEquals(61_000L, state.dashboardUpdatedAt)
        assertEquals(61_000L, state.infoUpdatedAt)
        assertEquals(61_000L, state.wlanUpdatedAt)
        assertEquals(61_000L, state.filterUpdatedAt)
        assertEquals(61_000L, state.wanLanUpdatedAt)
        assertEquals(61_000L, state.timeUpdatedAt)
        assertNull(state.lastAuxError)
    }

    @Test
    fun `secondary wlan failure keeps cached wlan and is cleared by a later success`() = runBlocking {
        val cachedWlan = WlanData(
            identity = RouterIdentity("NETIS", "WF2409E", "V1", "Netis", 0, 0, "1"),
            wlanNum = 1,
            wl2gIdx = null,
            slots = emptyList(),
            radio = null,
        )
        store.put(SnapshotKey.WLAN, cachedWlan, 500L)
        val repository = newRepository { 0L }
        assertEquals(cachedWlan, repository.state.value.wlan)
        assertEquals(500L, repository.state.value.wlanUpdatedAt)

        enqueue(fixture("routerState"))
        enqueue(fixture("routerInfo"))
        enqueue("server error", code = 500)
        enqueue(fixture("filter"))
        enqueue(fixture("wan_lan"))
        enqueue(fixture("time"))
        val result = repository.refreshTick(now = 1_000L)
        assertTrue(result is RefreshResult.Updated)
        takeApps(6)

        val state = repository.state.value
        assertEquals(ConnectionStatus.CONNECTED, state.connection)
        assertEquals(cachedWlan, state.wlan)
        assertEquals(500L, state.wlanUpdatedAt)
        assertEquals(ApiFailure.Http(500), state.lastAuxError)
        assertEquals(1_000L, state.filterUpdatedAt)
        assertEquals(1_000L, state.wanLanUpdatedAt)

        enqueue(fixture("routerState"))
        enqueue(fixture("wlan"))
        enqueue(fixture("filter"))
        assertTrue(repository.refreshTick(now = 17_000L) is RefreshResult.Updated)
        assertEquals(listOf("routerState", "wlan", "filter"), takeApps(3))
        assertEquals(6, repository.state.value.wlan?.slots?.size)
        assertEquals(17_000L, repository.state.value.wlanUpdatedAt)
        assertNull(repository.state.value.lastAuxError)
    }

    @Test
    fun `force true reads every app immediately`() = runBlocking {
        val repository = newRepository { 0L }
        enqueueAll()
        repository.refreshTick(now = 1_000L)
        takeApps(6)

        enqueue(fixture("routerState"))
        repository.refreshTick(now = 6_000L)
        takeApps(1)

        enqueueAll()
        assertTrue(repository.refreshTick(now = 7_000L, force = true) is RefreshResult.Updated)
        assertEquals(listOf("routerState", "routerInfo", "wlan", "filter", "wan_lan", "time"), takeApps(6))
        val state = repository.state.value
        assertEquals(7_000L, state.infoUpdatedAt)
        assertEquals(7_000L, state.wlanUpdatedAt)
        assertEquals(7_000L, state.filterUpdatedAt)
        assertEquals(7_000L, state.wanLanUpdatedAt)
        assertEquals(7_000L, state.timeUpdatedAt)
    }

    @Test
    fun `refreshQos stores QOS snapshot and refreshSysLog stores nothing`() = runBlocking {
        val repository = newRepository { 3_000L }
        enqueue(fixture("qos"))
        val qos = repository.refreshQos()
        assertTrue(qos is ApiResult.Success)
        assertEquals("qos", appOf(server.takeRequest()))
        assertEquals(5, repository.state.value.qos?.rules?.size)
        assertEquals(3_000L, repository.state.value.qosUpdatedAt)
        assertNotNull(dao.payload(SnapshotKey.QOS.key))

        val payloadsBefore = SnapshotKey.values().associateWith { dao.payload(it.key) }
        enqueue(fixture("sys_log"))
        val log = repository.refreshSysLog()
        assertTrue(log is ApiResult.Success)
        assertEquals(32, (log as ApiResult.Success).value.entries.size)
        assertEquals("sys_log", appOf(server.takeRequest()))
        val payloadsAfter = SnapshotKey.values().associateWith { dao.payload(it.key) }
        assertEquals(payloadsBefore, payloadsAfter)
        assertNull(dao.payload("sys_log"))
        assertFalse(dao.payload(SnapshotKey.QOS.key)!!.contains("DHCPREQUEST"))
    }

    @Test
    fun `stored snapshots never contain secret keys or fixture secret values`() = runBlocking {
        val repository = newRepository { 4_000L }
        enqueueAll()
        repository.refreshTick(now = 4_000L)
        takeApps(6)
        enqueue(fixture("qos"))
        repository.refreshQos()
        server.takeRequest()

        val forbidden = listOf(
            "password", "wpaPsk", "wepKey", "wscPin", "pppUsername", "pppPassword",
            "U0VDUkVUX1dQQV9QU0s=", "U0VDUkVUX1dFUF9LRVk=", "U0VDUkVUX1BQUF9VU0VS", "U0VDUkVUX1BQUF9QQVNT",
        )
        val storedKeys = listOf(
            SnapshotKey.DASHBOARD, SnapshotKey.INFO, SnapshotKey.WLAN,
            SnapshotKey.WAN_LAN, SnapshotKey.FILTER, SnapshotKey.QOS, SnapshotKey.TIME,
        )
        for (key in storedKeys) {
            val payload = dao.payload(key.key)
            assertNotNull("missing snapshot ${key.key}", payload)
            for (needle in forbidden) {
                assertFalse("snapshot ${key.key} leaked $needle", payload!!.contains(needle))
            }
        }
    }
}
