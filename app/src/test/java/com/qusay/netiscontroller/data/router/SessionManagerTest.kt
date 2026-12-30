package com.qusay.netiscontroller.data.router

import com.qusay.netiscontroller.data.prefs.RouterPreferences
import com.qusay.netiscontroller.data.security.CredentialStore
import com.qusay.netiscontroller.data.security.RouterCredentialTarget
import com.qusay.netiscontroller.testutil.InMemoryPreferencesDataStore
import kotlinx.coroutines.flow.first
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
    private var target: RouterCredentialTarget? = null
    override fun saveRouterPassword(target: RouterCredentialTarget, password: String): Boolean {
        this.target = target
        saved = password
        return true
    }

    override fun loadRouterPassword(target: RouterCredentialTarget): String? = saved.takeIf { this.target == target }

    override fun clearRouterPassword() {
        saved = null
        target = null
    }
}

class LoginSessionManagerTest {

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

    private suspend fun rememberThenRestart(): SessionManager {
        pointAtServer()
        enqueue("[\"SUCCESS\"]")
        enqueue(stateJson("1"))
        assertTrue(session.login("test-password", remember = true) is ApiResult.Success)
        return SessionManager(client, api, creds, prefs, discovery)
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
    fun `blank passwords never reach the router`() = runBlocking {
        pointAtServer()
        enqueue("[\"SUCCESS\"]")
        enqueue(stateJson("1"))
        assertEquals(ApiResult.Failure(ApiFailure.LoginRejected), session.login("  ", true))
        assertEquals(0, server.requestCount)
        assertEquals(AuthState.LoggedOut, session.authState.value)
    }

    @Test
    fun `login requires confirmed router state not an empty object`() = runBlocking {
        pointAtServer()
        enqueue("[\"SUCCESS\"]")
        enqueue("{}")
        assertTrue(session.login("pw", true) is ApiResult.Failure)
        assertTrue(session.authState.value !is AuthState.LoggedIn)
        assertNull(creds.saved)
    }

    @Test
    fun `late expiry after logout cannot reopen the session with saved credentials`() = runBlocking {
        pointAtServer()
        enqueue("[\"SUCCESS\"]")
        enqueue(stateJson("1"))
        session.login("pw", true)
        enqueue("[\"SUCCESS\"]")
        enqueue(stateJson("1"))
        val result = session.authorized {
            session.logout()
            ApiResult.Failure(ApiFailure.SessionExpired)
        }
        assertTrue(result is ApiResult.Failure)
        assertEquals(AuthState.LoggedOut, session.authState.value)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun `queued discovery cannot replace a signed in session or reset its endpoint`() = runBlocking {
        pointAtServer()
        enqueue("[\"SUCCESS\"]")
        enqueue(stateJson("1"))
        assertTrue(session.login("pw", true) is ApiResult.Success)
        val loggedIn = session.authState.value
        enqueue(baseJson())
        session.bootstrap()
        assertEquals(loggedIn, session.authState.value)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun `bootstrap never logs in silently with an old unbound password`() = runBlocking {
        prefs.setRememberPassword(true)
        creds.saved = "saved-pw"
        enqueue(baseJson())

        val result = session.bootstrap()
        assertTrue(result is ApiResult.Success)
        assertEquals(AuthState.LoggedOut, session.authState.value)
        assertEquals(1, server.requestCount)
        assertEquals("/cgi-bin/skk_get.cgi", server.takeRequest().path)
    }

    @Test
    fun `restart requires manual login even on the same router with a saved password`() = runBlocking {
        val restarted = rememberThenRestart()
        enqueue(baseJson())
        restarted.bootstrap()
        assertEquals(AuthState.LoggedOut, restarted.authState.value)
        assertEquals(3, server.requestCount)
        enqueue("[\"SUCCESS\"]")
        enqueue(stateJson("1"))
        assertTrue(restarted.login("test-password", remember = false) is ApiResult.Success)
        assertEquals(5, server.requestCount)
        assertNull(creds.saved)
        assertEquals(false, prefs.settings.first().rememberPassword)
    }

    @Test
    fun `login stays manual when a different router uses the same address`() = runBlocking {
        val restarted = rememberThenRestart()
        enqueue(baseJson().replace(Regex("\"st_wanMacAddr\":\"[^\"]+\""), "\"st_wanMacAddr\":\"10:20:30:40:50:60\""))
        restarted.bootstrap()
        assertEquals(AuthState.LoggedOut, restarted.authState.value)
        assertEquals(3, server.requestCount)
    }

    @Test
    fun `repeated discovery cannot submit the remembered password`() = runBlocking {
        val restarted = rememberThenRestart()
        enqueue(baseJson())
        restarted.bootstrap()
        prefs.setPreferredHost(null) // Our loopback fixture uses an ephemeral port, not port 80.
        enqueue(baseJson())
        restarted.bootstrap()
        assertEquals(AuthState.LoggedOut, restarted.authState.value)
        assertEquals(4, server.requestCount)
    }

    @Test
    fun `login stays signed out after normal logout until another app launch`() = runBlocking {
        rememberThenRestart()
        session.logout()
        enqueue(baseJson())
        session.bootstrap()
        assertEquals(AuthState.LoggedOut, session.authState.value)
        assertEquals("test-password", creds.saved)
        assertEquals(3, server.requestCount)
    }

    @Test
    fun `disabling automatic login in settings forgets the secret without ending the session`() = runBlocking {
        val restarted = rememberThenRestart()
        session.setRememberPassword(false)
        assertTrue(session.authState.value is AuthState.LoggedIn)
        assertNull(creds.saved)
        assertEquals(false, prefs.settings.first().rememberPassword)
        enqueue(baseJson())
        restarted.bootstrap()
        assertEquals(AuthState.LoggedOut, restarted.authState.value)
        assertEquals(3, server.requestCount)
    }

    @Test
    fun `login never sends another request on a redirect`() = runBlocking {
        pointAtServer()
        server.enqueue(MockResponse().setResponseCode(307).setHeader("Location", "/unexpected"))
        enqueue("[\"SUCCESS\"]")
        assertEquals(ApiResult.Failure(ApiFailure.Http(307)), session.login("test-password", true))
        assertEquals(1, server.requestCount)
        assertNull(creds.saved)
    }

    @Test
    fun `bootstrap without saved password ends LoggedOut`() = runBlocking {
        enqueue(baseJson())
        val result = session.bootstrap()
        assertTrue(result is ApiResult.Success)
        assertEquals(AuthState.LoggedOut, session.authState.value)
    }

    @Test
    fun `bootstrap with passwd zero shows initial password guidance without logging in`() = runBlocking {
        val initialPasswordBase = baseJson().replace("\"passwd\":\"1\"", "\"passwd\":\"0\"")
        enqueue(initialPasswordBase)
        val result = session.bootstrap()
        assertTrue(result is ApiResult.Success)
        assertTrue(session.authState.value is AuthState.NeedsInitialPassword)
        assertEquals(1, server.requestCount)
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
        enqueue(baseJson())
        enqueue("[\"SUCCESS\"]")
        enqueue(stateJson("1"))
        enqueue(stateJson("1"))

        val result = session.authorized { api.readRouterState() }
        assertTrue(result is ApiResult.Success)
        assertEquals("/cgi-bin/skk_get.cgi", server.takeRequest().path)
        assertEquals("mode_name=skk_get&wl_link=0&app=base", server.takeRequest().body.readUtf8())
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
        enqueue(baseJson())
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
        enqueue(baseJson())
        enqueue("[\"SUCCESS\"]")
        enqueue(stateJson("1"))
        enqueue("<html>login</html>")

        val before = server.requestCount
        val result = session.authorized { api.readRouterState() }
        assertEquals(ApiResult.Failure(ApiFailure.SessionExpired), result)
        assertEquals(before + 5, server.requestCount)
        assertTrue(session.authState.value is AuthState.SessionExpired)
    }

    @Test
    fun `password manager login verifies router identity before sending the password`() = runBlocking {
        pointAtServer()
        enqueue(baseJson())
        val base = (api.readBase() as ApiResult.Success).value
        server.takeRequest()
        val id = DiscoveredRouter(RouterCandidate("127.0.0.1", server.port), base).passwordManagerId()!!

        enqueue(baseJson().replace(Regex("\"st_wanMacAddr\":\"[^\"]+\""), "\"st_wanMacAddr\":\"10:20:30:40:50:60\""))
        val before = server.requestCount
        val result = session.login("fake-saved-password", remember = false, passwordManagerId = id) { _, _ ->
            error("A different router must not trigger a save")
        }
        assertEquals(ApiResult.Failure(ApiFailure.RejectedHost), result)
        assertEquals(before + 1, server.requestCount)
        assertEquals("/cgi-bin/skk_get.cgi", server.takeRequest().path)
    }

    @Test
    fun `successful password manager login offers a save for the verified router only`() = runBlocking {
        pointAtServer()
        enqueue(baseJson())
        val base = (api.readBase() as ApiResult.Success).value
        server.takeRequest()
        val id = DiscoveredRouter(RouterCandidate("127.0.0.1", server.port), base).passwordManagerId()!!

        enqueue(baseJson())
        enqueue("[\"SUCCESS\"]")
        enqueue(stateJson("1"))
        val confirmed = mutableListOf<String>()
        val result = session.login("fake-saved-password", remember = false, passwordManagerId = id) { target, loggedIn ->
            assertTrue(session.authState.value === loggedIn)
            confirmed += target.passwordManagerId()
        }
        assertTrue(result is ApiResult.Success)
        assertEquals(listOf(id), confirmed)
        assertNull(creds.saved)
        assertEquals("/cgi-bin/skk_get.cgi", server.takeRequest().path)
        assertEquals("/cgi-bin/login.cgi", server.takeRequest().path)
        assertEquals("/cgi-bin/skk_get.cgi", server.takeRequest().path)
    }

    @Test
    fun `a rejected manual password does not offer a credential save`() = runBlocking {
        pointAtServer()
        enqueue("[\"FAIL\"]")
        val result = session.login("fake-rejected-password", remember = false) { _, _ ->
            error("Rejected passwords must not be offered for saving")
        }
        assertEquals(ApiResult.Failure(ApiFailure.LoginRejected), result)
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
        assertEquals(false, prefs.settings.first().rememberPassword)
        assertEquals(requestsBefore, server.requestCount)
    }
}
