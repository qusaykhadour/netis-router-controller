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
import com.qusay.netiscontroller.domain.usage.SpeedSample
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.ZoneOffset

class RouterRepositoryUsageTest {

    private lateinit var server: MockWebServer
    private lateinit var session: SessionManager
    private lateinit var scope: CoroutineScope
    private lateinit var usageStore: FakeUsageStore
    private lateinit var usageRepository: UsageRepository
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
        val deviceRepository = DeviceRepository(
            FakeDeviceDao(),
            FakeDeviceObservationDao(),
            store,
            Clock { 1_000L },
            FakeDeviceEventNotifier(),
            scope,
        )
        usageStore = FakeUsageStore()
        usageRepository = UsageRepository(usageStore, Clock { 1_000L }, ZoneOffset.UTC, prefs)
        repository = RouterRepository(
            session, api, store, deviceRepository, usageRepository, Clock { 1_000L }, scope,
        )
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

    private suspend fun loginAndQueueTick() {
        session.loginForPolling(server)
        enqueue(fixture("routerState"))
        enqueue(fixture("routerInfo"))
        enqueue(fixture("wlan"))
        enqueue(fixture("filter"))
        enqueue(fixture("wan_lan"))
        enqueue(fixture("time"))
    }

    @Test
    fun `successful tick records conn_speed and failure and logout break the session`() = runBlocking {
        loginAndQueueTick()
        assertTrue(repository.refreshTick(now = 1_000L) is RefreshResult.Updated)
        assertEquals(SpeedSample(1_000L, 310_000L), usageRepository.lastSample.value)
        assertEquals(310_000L, usageStore.sample?.bytesPerSec)

        enqueue("<html>login</html>")
        assertTrue(repository.refreshTick(now = 2_000L) is RefreshResult.Failed)
        assertNull(usageRepository.lastSample.value)
        assertNull(usageStore.sample)

        loginAndQueueTick()
        assertTrue(repository.refreshTick(now = 3_000L) is RefreshResult.Updated)
        assertEquals(SpeedSample(3_000L, 310_000L), usageRepository.lastSample.value)

        repository.logout(clearSavedPassword = false)
        assertNull(usageRepository.lastSample.value)
        assertNull(usageStore.sample)
    }
}
