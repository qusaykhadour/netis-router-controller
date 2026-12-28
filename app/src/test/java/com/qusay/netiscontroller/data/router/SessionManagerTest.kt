package com.qusay.netiscontroller.data.router

import com.qusay.netiscontroller.data.prefs.RouterPreferences
import com.qusay.netiscontroller.data.security.CredentialStore
import com.qusay.netiscontroller.testutil.InMemoryPreferencesDataStore
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class FakeCredentialStore : CredentialStore {
    var saved: String? = null
    override fun saveRouterPassword(password: String) {
        saved = password
    }

    override fun loadRouterPassword(): String? = saved

    override fun clearRouterPassword() {
        saved = null
    }
}

class SessionManagerTest {

    private lateinit var server: MockWebServer
    private lateinit var jar: InMemoryCookieJar
    private lateinit var client: NetisCgiClient
    private lateinit var api: NetisRouterApi
    private lateinit var creds: FakeCredentialStore
    private lateinit var prefs: RouterPreferences
    private lateinit var discovery: GatewayDiscovery
    private lateinit var session: SessionManager

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
        jar = InMemoryCookieJar()
        client = NetisCgiClient(TestOkHttp.client().newBuilder().cookieJar(jar).build(), jar)
        api = NetisRouterApi(client)
        creds = FakeCredentialStore()
        prefs = RouterPreferences(InMemoryPreferencesDataStore())
        val source = GatewayCandidateSource { listOf(RouterCandidate("127.0.0.1", server.port)) }
        discovery = GatewayDiscovery(source, client, api, prefs)
        session = SessionManager(client, api, creds, prefs, discovery)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun stateJson(passwd: String): String =
        javaClass.classLoader!!.getResourceAsStream("fixtures/routerState.json")!!
            .bufferedReader().use { it.readText() }
            .replace("\"passwd\":\"1\"", "\"passwd\":\"$passwd\"")

    private fun baseJson(): String =
        javaClass.classLoader!!.getResourceAsStream("fixtures/base.json")!!
            .bufferedReader().use { it.readText() }

    private fun enqueue(body: String) {
        server.enqueue(MockResponse().setResponseCode(200).setBody(body))
    }

    private fun pointAtServer() {
        assertTrue(client.setEndpoint("127.0.0.1", server.port))
    }

    @Test
    fun `login success sends base64 password saves credential and becomes LoggedIn`() = runBlocking {
        pointAtServer()
        enqueue("[\"SUCCESS\"]")
        enqueue(stateJson("1"))

        val result = session.login("pw", remember = true)
        assertTrue(result is ApiResult.Success)
        assertEquals("cHc%3D", server.takeRequest().body.readUtf8().removePrefix("password="))
        server.takeRequest()
        assertEquals("pw", creds.saved)
        val state = session.authState.value
        assertTrue(state is AuthState.LoggedIn)
        assertEquals("127.0.0.1", (state as AuthState.LoggedIn).host)
        assertEquals("WF2409E", state.router.model)
    }

    @Test
    fun `login success followed by failed state read does not save password`() = runBlocking {
        pointAtServer()
        enqueue("[\"SUCCESS\"]")
        enqueue("<html>login</html>")

        val result = session.login("pw", remember = true)
        assertTrue(result is ApiResult.Failure)
        assertNull(creds.saved)
        assertTrue(session.authState.value !is AuthState.LoggedIn)
    }

    @Test
    fun `login FAIL is rejected and does not save`() = runBlocking {
        pointAtServer()
        enqueue("[\"FAIL\"]")

        val result = session.login("pw", remember = true)
        assertTrue(result is ApiResult.Failure)
        assertNull(creds.saved)
        assertTrue(session.authState.value is AuthState.Failed)
    }

    @Test
    fun `login with passwd zero requests initial password setup and does not save`() = runBlocking {
        pointAtServer()
        enqueue("[\"SUCCESS\"]")
        enqueue(stateJson("0"))

        val result = session.login("pw", remember = true)
        assertTrue(result is ApiResult.Failure)
        assertNull(creds.saved)
        assertTrue(session.authState.value is AuthState.NeedsInitialPassword)
    }

    @Test
    fun `bootstrap logs in silently with saved password`() = runBlocking {
        creds.saved = "saved-pw"
        enqueue(baseJson())
        enqueue("[\"SUCCESS\"]")
        enqueue(stateJson("1"))

        val result = session.bootstrap()
        assertTrue(result is ApiResult.Success)
        assertTrue(session.authState.value is AuthState.LoggedIn)
        val loginRequest = server.takeRequest()
        assertEquals("/cgi-bin/skk_get.cgi", loginRequest.path)
        val login = server.takeRequest()
        assertEquals("/cgi-bin/login.cgi", login.path)
        assertEquals("password=c2F2ZWQtcHc%3D", login.body.readUtf8())
    }

    @Test
    fun `bootstrap without saved password ends LoggedOut`() = runBlocking {
        enqueue(baseJson())
        val result = session.bootstrap()
        assertTrue(result is ApiResult.Success)
        assertEquals(AuthState.LoggedOut, session.authState.value)
    }

    @Test
    fun `bootstrap with passwd zero ends NeedsInitialPassword`() = runBlocking {
        creds.saved = "saved-pw"
        enqueue(baseJson())
        enqueue("[\"SUCCESS\"]")
        enqueue(stateJson("0"))
        val result = session.bootstrap()
        assertTrue(result is ApiResult.Failure)
        assertTrue(session.authState.value is AuthState.NeedsInitialPassword)
    }

    @Test
    fun `authorized passes through normal success`() = runBlocking {
        pointAtServer()
        enqueue("[\"SUCCESS\"]")
        enqueue(stateJson("1"))
        session.login("pw", remember = true)
        server.takeRequest()
        server.takeRequest()

        enqueue(stateJson("1"))
        val result = session.authorized { api.readRouterState() }
        assertTrue(result is ApiResult.Success)
    }

    @Test
    fun `authorized reauthenticates once on SessionExpired then retries`() = runBlocking {
        pointAtServer()
        creds.saved = "pw"
        enqueue("[\"SUCCESS\"]")
        enqueue(stateJson("1"))
        session.login("pw", remember = true)
        server.takeRequest()
        server.takeRequest()

        enqueue("<html>login</html>")
        enqueue("[\"SUCCESS\"]")
        enqueue(stateJson("1"))
        enqueue(stateJson("1"))

        val result = session.authorized { api.readRouterState() }
        assertTrue(result is ApiResult.Success)
        assertEquals("/cgi-bin/skk_get.cgi", server.takeRequest().path)
        assertEquals("/cgi-bin/login.cgi", server.takeRequest().path)
        assertEquals("/cgi-bin/skk_get.cgi", server.takeRequest().path)
        assertEquals("/cgi-bin/skk_get.cgi", server.takeRequest().path)
        assertTrue(session.authState.value is AuthState.LoggedIn)
    }

    @Test
    fun `authorized fails with SessionExpired when reauthentication fails`() = runBlocking {
        pointAtServer()
        creds.saved = "pw"
        enqueue("[\"SUCCESS\"]")
        enqueue(stateJson("1"))
        session.login("pw", remember = true)
        server.takeRequest()
        server.takeRequest()

        enqueue("<html>login</html>")
        enqueue("[\"FAIL\"]")

        val result = session.authorized { api.readRouterState() }
        assertEquals(ApiResult.Failure(ApiFailure.SessionExpired), result)
        assertTrue(session.authState.value is AuthState.SessionExpired)
    }

    @Test
    fun `authorized does not loop a third time when retried response is again html`() = runBlocking {
        pointAtServer()
        creds.saved = "pw"
        enqueue("[\"SUCCESS\"]")
        enqueue(stateJson("1"))
        session.login("pw", remember = true)
        server.takeRequest()
        server.takeRequest()

        enqueue("<html>login</html>")
        enqueue("[\"SUCCESS\"]")
        enqueue(stateJson("1"))
        enqueue("<html>login</html>")

        val before = server.requestCount
        val result = session.authorized { api.readRouterState() }
        assertEquals(ApiResult.Failure(ApiFailure.SessionExpired), result)
        assertEquals(before + 4, server.requestCount)
        assertTrue(session.authState.value is AuthState.SessionExpired)
    }

    @Test
    fun `logout clears cookies state and optionally saved password without network`() = runBlocking {
        pointAtServer()
        creds.saved = "pw"
        enqueue("[\"SUCCESS\"]")
        enqueue(stateJson("1"))
        session.login("pw", remember = true)
        val requestsBefore = server.requestCount

        session.logout(clearSavedPassword = true)
        assertEquals(AuthState.LoggedOut, session.authState.value)
        assertNull(creds.saved)
        assertEquals(requestsBefore, server.requestCount)
    }
}
