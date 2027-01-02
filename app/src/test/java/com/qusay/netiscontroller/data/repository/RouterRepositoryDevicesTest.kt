package com.qusay.netiscontroller.data.repository

import com.qusay.netiscontroller.data.prefs.RouterPreferences
import com.qusay.netiscontroller.data.router.FakeCredentialStore
import com.qusay.netiscontroller.data.router.GatewayCandidateSource
import com.qusay.netiscontroller.data.router.GatewayDiscovery
import com.qusay.netiscontroller.data.router.InMemoryCookieJar
import com.qusay.netiscontroller.data.router.NetisCgiClient
import com.qusay.netiscontroller.data.router.NetisRouterApi
import com.qusay.netiscontroller.data.router.RouterCandidate
import com.qusay.netiscontroller.data.router.SessionManager
import com.qusay.netiscontroller.data.router.TestOkHttp
import com.qusay.netiscontroller.domain.model.RefreshResult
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.ZoneOffset

class RouterRepositoryDevicesTest {

    private lateinit var server: MockWebServer
    private lateinit var session: SessionManager
    private lateinit var deviceDao: FakeDeviceDao
    private lateinit var notifier: FakeDeviceEventNotifier
    private lateinit var scope: CoroutineScope
    private lateinit var repository: RouterRepository

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
        val jar = InMemoryCookieJar()
        val client = NetisCgiClient(TestOkHttp.client().newBuilder().cookieJar(jar).build(), jar)
        assertTrue(client.setEndpoint("127.0.0.1", server.port))
        val api = NetisRouterApi(client)
        val prefs = RouterPreferences(InMemoryPreferencesDataStore())
        val source = GatewayCandidateSource { listOf(RouterCandidate("127.0.0.1", server.port)) }
        val discovery = GatewayDiscovery(source, client, api, prefs)
        session = SessionManager(client, api, FakeCredentialStore(), prefs, discovery)
        val store = RouterSnapshotStore(FakeRouterSnapshotDao())
        scope = CoroutineScope(Dispatchers.Unconfined + SupervisorJob())
        deviceDao = FakeDeviceDao()
        notifier = FakeDeviceEventNotifier()
        val deviceRepository = DeviceRepository(
            deviceDao = deviceDao,
            observationDao = FakeDeviceObservationDao(),
            snapshotStore = store,
            clock = Clock { 1_000L },
            notifier = notifier,
            scope = scope,
        )
        val usageRepository = UsageRepository(
            FakeUsageStore(),
            Clock { 1_000L },
            ZoneOffset.UTC,
            prefs,
        )
        repository = RouterRepository(
            session, api, store, deviceRepository, usageRepository, Clock { 1_000L }, scope,
        )
        runBlocking { session.loginForPolling(server) }
    }

    @After
    fun tearDown() {
        scope.cancel()
        server.shutdown()
    }

    private fun fixture(name: String): String =
        javaClass.classLoader!!.getResourceAsStream("fixtures/$name.json")!!
            .bufferedReader().use { it.readText() }

    private fun enqueue(body: String) {
        server.enqueue(MockResponse().setResponseCode(200).setBody(body))
    }

    private fun enqueueAll() {
        enqueue(fixture("routerState"))
        enqueue(fixture("routerInfo"))
        enqueue(fixture("wlan"))
        enqueue(fixture("filter"))
        enqueue(fixture("wan_lan"))
        enqueue(fixture("time"))
    }

    @Test
    fun `successful tick merges arp and wifi clients excludes the router and notifies once`() = runBlocking {
        enqueueAll()
        val result = repository.refreshTick(now = 1_000L)
        assertTrue(result is RefreshResult.Updated)

        val byMac = deviceDao.all().associateBy { it.mac }
        assertEquals(6, byMac.size)
        // Router MACs and IPs are excluded.
        assertFalse(byMac.containsKey("30:07:5c:49:1b:c8"))
        assertFalse(byMac.containsKey("192.168.1.1"))

        // Wi-Fi client: ssid, rssi and packet counters from apLinkList.
        val phone = byMac.getValue("a2:db:84:84:0b:93")
        assertEquals("192.168.1.102", phone.lastIp)
        assertEquals("WIFI", phone.lastConnection)
        assertEquals("Elia110", phone.lastSsid)
        assertEquals(44, phone.lastRssi)
        assertEquals(2759955L, phone.lastTxPackets)
        assertEquals(2647661L, phone.lastRxPackets)
        assertEquals("Galaxy-A10", phone.lastHostname)

        // ARP-only wired device: no wifi fields.
        val wired = byMac.getValue("1a:4e:dc:ad:cc:ec")
        assertEquals("192.168.1.101", wired.lastIp)
        assertEquals("ETHERNET_OR_OTHER", wired.lastConnection)
        assertNull(wired.lastRssi)
        assertNull(wired.lastSsid)
        assertNull(wired.lastTxPackets)

        assertEquals(1, notifier.calls.size)
        assertEquals(6, notifier.calls.single().size)
        assertTrue(notifier.calls.single().any { it.mac == "a2:db:84:84:0b:93" })
    }

    @Test
    fun `second tick does not notify again`() = runBlocking {
        enqueueAll()
        repository.refreshTick(now = 1_000L)
        assertEquals(1, notifier.calls.size)

        enqueue(fixture("routerState"))
        val result = repository.refreshTick(now = 6_000L, force = false)
        assertTrue(result is RefreshResult.Updated)
        assertEquals(1, notifier.calls.size)
        assertEquals(6, deviceDao.all().size)
        assertEquals(6_000L, deviceDao.get("a2:db:84:84:0b:93")!!.lastSeen)
    }

    @Test
    fun `failed routerState does not sync or notify`() = runBlocking {
        enqueue("<html>login</html>")
        val result = repository.refreshTick(now = 1_000L)
        assertTrue(result is RefreshResult.Failed)
        assertTrue(deviceDao.all().isEmpty())
        assertTrue(notifier.calls.isEmpty())

        session.loginForPolling(server)
        enqueueAll()
        repository.refreshTick(now = 2_000L)
        assertEquals(1, notifier.calls.size)
        val before = deviceDao.all().associate { it.mac to it.lastSeen }

        enqueue("<html>login</html>")
        val failed = repository.refreshTick(now = 7_000L)
        assertTrue(failed is RefreshResult.Failed)
        assertEquals(before, deviceDao.all().associate { it.mac to it.lastSeen })
        assertEquals(1, notifier.calls.size)
    }
}
