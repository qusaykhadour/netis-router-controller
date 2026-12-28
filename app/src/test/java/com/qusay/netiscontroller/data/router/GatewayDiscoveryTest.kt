package com.qusay.netiscontroller.data.router

import com.qusay.netiscontroller.data.prefs.AppSettings
import com.qusay.netiscontroller.data.prefs.RouterPreferences
import com.qusay.netiscontroller.testutil.InMemoryPreferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class GatewayDiscoveryTest {

    private lateinit var serverA: MockWebServer
    private lateinit var serverB: MockWebServer
    private lateinit var jar: InMemoryCookieJar
    private lateinit var client: NetisCgiClient
    private lateinit var api: NetisRouterApi
    private lateinit var prefs: RouterPreferences

    @Before
    fun setUp() {
        serverA = MockWebServer().apply { start() }
        serverB = MockWebServer().apply { start() }
        jar = InMemoryCookieJar()
        client = NetisCgiClient(TestOkHttp.client().newBuilder().cookieJar(jar).build(), jar)
        api = NetisRouterApi(client)
        prefs = RouterPreferences(InMemoryPreferencesDataStore())
    }

    @After
    fun tearDown() {
        serverA.shutdown()
        serverB.shutdown()
    }

    private fun baseJson(vender: String, model: String): String =
        "{\"vender\":\"$vender\",\"model\":\"$model\",\"version\":\"V1\",\"passwd\":\"1\",\"wlan\":[{\"id\":\"1\",\"wlanEnabled\":\"1\",\"wlanMode\":\"0\",},],}"

    @Test
    fun `skips non netis router and accepts netis wf2409e saving preferred host`() = runBlocking {
        serverA.enqueue(MockResponse().setBody(baseJson("OTHER", "X")))
        serverB.enqueue(MockResponse().setBody(baseJson("NETIS", "WF2409E")))
        val source = GatewayCandidateSource {
            listOf(
                RouterCandidate("127.0.0.1", serverA.port),
                RouterCandidate("127.0.0.1", serverB.port),
            )
        }
        val discovery = GatewayDiscovery(source, client, api, prefs)

        val result = discovery.discover()
        assertTrue(result is ApiResult.Success)
        val found = (result as ApiResult.Success).value
        assertEquals(serverB.port, found.candidate.port)
        assertEquals("WF2409E", found.base.identity.model)
        assertEquals("127.0.0.1", prefs.settingsValue().preferredHost)
        assertEquals(1, serverA.requestCount)
        assertEquals(1, serverB.requestCount)
    }

    @Test
    fun `manual public host is rejected without any request`() = runBlocking {
        val source = GatewayCandidateSource { listOf(RouterCandidate("127.0.0.1", serverB.port)) }
        val discovery = GatewayDiscovery(source, client, api, prefs)

        val result = discovery.discover("8.8.8.8")
        assertEquals(ApiResult.Failure(ApiFailure.RejectedHost), result)
        assertEquals(0, serverA.requestCount)
        assertEquals(0, serverB.requestCount)
    }

    @Test
    fun `all candidates invalid returns failure`() = runBlocking {
        serverA.enqueue(MockResponse().setBody(baseJson("OTHER", "X")))
        serverB.enqueue(MockResponse().setBody("<html>login</html>"))
        val source = GatewayCandidateSource {
            listOf(
                RouterCandidate("127.0.0.1", serverA.port),
                RouterCandidate("127.0.0.1", serverB.port),
            )
        }
        val discovery = GatewayDiscovery(source, client, api, prefs)
        val result = discovery.discover()
        assertTrue(result is ApiResult.Failure)
        assertNull(prefs.settingsValue().preferredHost)
    }

    @Test
    fun `saved preferred host is tried first and falls through when unreachable`() = runBlocking {
        prefs.setPreferredHost("127.0.0.2")
        serverB.enqueue(MockResponse().setBody(baseJson("NETIS", "WF2409E")))
        val source = GatewayCandidateSource { listOf(RouterCandidate("127.0.0.1", serverB.port)) }
        val discovery = GatewayDiscovery(source, client, api, prefs)

        val result = discovery.discover()
        assertTrue(result is ApiResult.Success)
        assertEquals("127.0.0.1", prefs.settingsValue().preferredHost)
        assertEquals(1, serverB.requestCount)
    }

    @Test
    fun `discovery base request carries no cookies`() = runBlocking {
        jar.saveFromResponse(
            "http://127.0.0.1:${serverB.port}/".toHttpUrl(),
            listOf(Cookie.parse("http://127.0.0.1:${serverB.port}/".toHttpUrl(), "sid=stale; Path=/")!!),
        )
        serverB.enqueue(MockResponse().setBody(baseJson("NETIS", "WF2409E")))
        val source = GatewayCandidateSource { listOf(RouterCandidate("127.0.0.1", serverB.port)) }
        val discovery = GatewayDiscovery(source, client, api, prefs)

        val result = discovery.discover()
        assertTrue(result is ApiResult.Success)
        val recorded = serverB.takeRequest()
        assertNull(recorded.getHeader("Cookie"))
        assertFalse(recorded.path!!.isEmpty())
    }

    @Test
    fun `candidate list is filtered by host policy and deduplicated`() = runBlocking {
        serverB.enqueue(MockResponse().setBody(baseJson("NETIS", "WF2409E")))
        val source = GatewayCandidateSource {
            listOf(
                RouterCandidate("8.8.8.8", 80),
                RouterCandidate("127.0.0.1", serverB.port),
                RouterCandidate("127.0.0.1", serverB.port),
            )
        }
        val discovery = GatewayDiscovery(source, client, api, prefs)
        val result = discovery.discover()
        assertTrue(result is ApiResult.Success)
        assertEquals(1, serverB.requestCount)
    }

    private suspend fun RouterPreferences.settingsValue(): AppSettings = settings.first()
}
