package com.qusay.netiscontroller.data.router

import com.qusay.netiscontroller.di.NetworkModule
import kotlinx.coroutines.runBlocking
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class NetisCgiClientTest {

    private lateinit var server: MockWebServer
    private lateinit var client: NetisCgiClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = NetisCgiClient(TestOkHttp.client(), InMemoryCookieJar())
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `setEndpoint accepts router and loopback hosts and rejects public hosts and non literals`() {
        assertTrue(client.setEndpoint("192.168.1.1"))
        assertEquals("192.168.1.1", client.currentHost())
        assertTrue(client.setEndpoint("127.0.0.1", server.port))
        assertEquals("127.0.0.1", client.currentHost())

        assertFalse(client.setEndpoint("8.8.8.8"))
        assertFalse(client.setEndpoint("http://x"))
        assertFalse(client.setEndpoint("evil.com"))
        assertFalse(client.setEndpoint("192.168.1.1.evil.com"))
        assertEquals("127.0.0.1", client.currentHost())
    }

    @Test
    fun `postForm sends fields in order with required headers`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody("{\"ok\":\"1\"}"))
        assertTrue(client.setEndpoint("127.0.0.1", server.port))

        val fields = linkedMapOf("mode_name" to "skk_get", "wl_link" to "0", "app" to "routerState")
        val outcome = client.postForm("/cgi-bin/skk_get.cgi", fields)

        assertTrue(outcome is CgiOutcome.Http)
        assertEquals(200, (outcome as CgiOutcome.Http).code)
        assertEquals("{\"ok\":\"1\"}", outcome.body)

        val recorded = server.takeRequest()
        assertEquals("POST", recorded.method)
        assertEquals("/cgi-bin/skk_get.cgi", recorded.path)
        assertEquals("mode_name=skk_get&wl_link=0&app=routerState", recorded.body.readUtf8())
        assertTrue(recorded.getHeader("Content-Type")!!.startsWith("application/x-www-form-urlencoded"))
        assertEquals("XMLHttpRequest", recorded.getHeader("X-Requested-With"))
        assertTrue(recorded.getHeader("Referer")!!.endsWith("/index.html"))
    }

    @Test
    fun `rejects request when no allowed endpoint is set`() = runBlocking {
        val fresh = NetisCgiClient(TestOkHttp.client(), InMemoryCookieJar())
        assertFalse(fresh.setEndpoint("8.8.8.8"))
        assertNull(fresh.currentHost())
        val outcome = fresh.postForm("/cgi-bin/skk_get.cgi", linkedMapOf("app" to "base"))
        assertTrue(outcome is CgiOutcome.RejectedHost)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `keeps non 2xx responses as Http outcome`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(500).setBody("boom"))
        assertTrue(client.setEndpoint("127.0.0.1", server.port))
        val outcome = client.postForm("/cgi-bin/skk_get.cgi", linkedMapOf("app" to "base"))
        assertEquals(CgiOutcome.Http(500, "boom"), outcome)
    }

    @Test
    fun `empty and html bodies stay Http outcomes`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody("<html>login</html>"))
        assertTrue(client.setEndpoint("127.0.0.1", server.port))
        val outcome = client.postForm("/cgi-bin/skk_get.cgi", linkedMapOf("app" to "base"))
        assertEquals(CgiOutcome.Http(200, "<html>login</html>"), outcome)
    }

    @Test
    fun `network denial at router address becomes a recoverable failure without sending traffic`() = runBlocking {
        val denied = OkHttpClient.Builder().addInterceptor { throw SecurityException() }.build()
        val local = NetisCgiClient(denied, InMemoryCookieJar())
        assertTrue(local.setEndpoint("192.168.1.1"))
        val result = NetisRouterApi(local).readRouterState()
        assertTrue(result is ApiResult.Failure && result.failure is ApiFailure.Network)
    }

    @Test
    fun `connection failure returns NetworkError`() = runBlocking {
        val port = server.port
        server.shutdown()
        assertTrue(client.setEndpoint("127.0.0.1", port))
        val outcome = client.postForm("/cgi-bin/skk_get.cgi", linkedMapOf("app" to "base"))
        assertTrue(outcome is CgiOutcome.NetworkError)
    }

    @Test
    fun `cookies are kept in memory and cleared on demand`() = runBlocking {
        server.enqueue(MockResponse().addHeader("Set-Cookie", "sid=abc; Path=/").setBody("{}"))
        server.enqueue(MockResponse().setBody("{}"))
        assertTrue(client.setEndpoint("127.0.0.1", server.port))
        client.postForm("/cgi-bin/login.cgi", linkedMapOf("password" to "c2VjcmV0"))
        server.takeRequest()
        client.clearCookies()
        client.postForm("/cgi-bin/skk_get.cgi", linkedMapOf("app" to "base"))
        val second = server.takeRequest()
        assertNull(second.getHeader("Cookie"))
    }

    @Test
    fun `router okHttpClient and skk_get do not follow 3xx redirects`() = runBlocking {
        val jar = InMemoryCookieJar()
        val providedOkHttp = NetworkModule.provideOkHttpClient(jar)
        assertFalse(providedOkHttp.followRedirects)
        assertFalse(providedOkHttp.followSslRedirects)

        val prodClient = NetisCgiClient(providedOkHttp, jar)
        assertTrue(prodClient.setEndpoint("127.0.0.1", server.port))
        server.enqueue(
            MockResponse()
                .setResponseCode(302)
                .setHeader("Location", "http://example.com/captive")
                .setBody("redirect"),
        )
        server.enqueue(MockResponse().setResponseCode(200).setBody("{\"ok\":\"1\"}"))

        val outcome = prodClient.postForm("/cgi-bin/skk_get.cgi", linkedMapOf("app" to "base"))
        assertEquals(CgiOutcome.Http(302, "redirect"), outcome)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `skk_get also refuses redirects even when caller passes a default OkHttpClient`() = runBlocking {
        val defaultOkHttp = OkHttpClient()
        assertTrue(defaultOkHttp.followRedirects)
        val wrappedClient = NetisCgiClient(defaultOkHttp, InMemoryCookieJar())
        assertTrue(wrappedClient.setEndpoint("127.0.0.1", server.port))

        server.enqueue(
            MockResponse()
                .setResponseCode(302)
                .setHeader("Location", server.url("/followed").toString())
                .setBody("stop"),
        )
        server.enqueue(MockResponse().setResponseCode(200).setBody("should-not-be-reached"))

        val outcome = wrappedClient.postForm("/cgi-bin/skk_get.cgi", linkedMapOf("app" to "base"))
        assertEquals(CgiOutcome.Http(302, "stop"), outcome)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `accepts response at exact max size and rejects oversized fixed and chunked responses`() = runBlocking {
        assertTrue(client.setEndpoint("127.0.0.1", server.port))
        val limit = NetisCgiClient.MAX_RESPONSE_BYTES.toInt()

        val exactPayload = ByteArray(limit) { 'a'.code.toByte() }
        server.enqueue(MockResponse().setResponseCode(200).setBody(Buffer().write(exactPayload)))
        val exactOutcome = client.postForm("/cgi-bin/skk_get.cgi", linkedMapOf("app" to "base"))
        assertTrue(exactOutcome is CgiOutcome.Http)
        assertEquals(limit, (exactOutcome as CgiOutcome.Http).body.length)

        val oversizedPayload = ByteArray(limit + 1) { 'b'.code.toByte() }
        server.enqueue(MockResponse().setResponseCode(200).setBody(Buffer().write(oversizedPayload)))
        val fixedOutcome = client.postForm("/cgi-bin/skk_get.cgi", linkedMapOf("app" to "base"))
        assertTrue(fixedOutcome is CgiOutcome.NetworkError)

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setChunkedBody(Buffer().write(oversizedPayload), 64 * 1024),
        )
        val chunkedOutcome = client.postForm("/cgi-bin/skk_get.cgi", linkedMapOf("app" to "base"))
        assertTrue(chunkedOutcome is CgiOutcome.NetworkError)
    }

    @Test
    fun `referer header preserves custom port and brackets IPv6 literals`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody("{}"))
        assertTrue(client.setEndpoint("127.0.0.1", server.port))
        client.postForm("/cgi-bin/skk_get.cgi", linkedMapOf("app" to "base"))
        val ipv4CustomPortRequest = server.takeRequest()
        assertEquals(
            "http://127.0.0.1:${server.port}/index.html",
            ipv4CustomPortRequest.getHeader("Referer"),
        )

        val capturedReferers = mutableListOf<String?>()
        val capturingHttp = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val request = chain.request()
                capturedReferers += request.header("Referer")
                Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("{}".toResponseBody("application/json".toMediaType()))
                    .build()
            })
            .build()
        val interceptClient = NetisCgiClient(capturingHttp, InMemoryCookieJar())

        assertTrue(interceptClient.setEndpoint("192.168.1.1", 80))
        interceptClient.postForm("/cgi-bin/skk_get.cgi", linkedMapOf("app" to "base"))

        assertTrue(interceptClient.setEndpoint("::1", 80))
        interceptClient.postForm("/cgi-bin/skk_get.cgi", linkedMapOf("app" to "base"))

        assertTrue(interceptClient.setEndpoint("fd00::1", 8080))
        interceptClient.postForm("/cgi-bin/skk_get.cgi", linkedMapOf("app" to "base"))

        assertEquals(
            listOf(
                "http://192.168.1.1/index.html",
                "http://[::1]/index.html",
                "http://[fd00::1]:8080/index.html",
            ),
            capturedReferers,
        )
    }

    @Test
    fun `in-memory cookie jar filters expired cookies`() = runBlocking {
        var now = 1_000_000L
        val jar = InMemoryCookieJar { now }
        val url = "http://192.168.1.1/cgi-bin/skk_get.cgi".toHttpUrl()

        val activeCookie = Cookie.Builder()
            .name("sid")
            .value("live")
            .domain("192.168.1.1")
            .path("/")
            .expiresAt(now + 60_000L)
            .build()
        val alreadyExpiredCookie = Cookie.Builder()
            .name("stale")
            .value("dead")
            .domain("192.168.1.1")
            .path("/")
            .expiresAt(now - 1L)
            .build()

        jar.saveFromResponse(url, listOf(activeCookie, alreadyExpiredCookie))
        assertEquals(listOf("sid"), jar.loadForRequest(url).map { it.name })

        // Advance clock to exact expiry timestamp: expired cookie must not be sent.
        now += 60_000L
        assertTrue(jar.loadForRequest(url).isEmpty())

        // Also verify end-to-end with MockWebServer when server expires an existing cookie.
        val liveJar = InMemoryCookieJar()
        val liveClient = NetisCgiClient(NetworkModule.provideOkHttpClient(liveJar), liveJar)
        assertTrue(liveClient.setEndpoint("127.0.0.1", server.port))
        server.enqueue(MockResponse().addHeader("Set-Cookie", "sid=abc; Path=/").setBody("{}"))
        server.enqueue(MockResponse().addHeader("Set-Cookie", "sid=abc; Max-Age=0; Path=/").setBody("{}"))
        server.enqueue(MockResponse().setBody("{}"))

        liveClient.postForm("/cgi-bin/login.cgi", linkedMapOf("password" to "c2VjcmV0"))
        server.takeRequest()
        liveClient.postForm("/cgi-bin/skk_get.cgi", linkedMapOf("app" to "base"))
        assertEquals("sid=abc", server.takeRequest().getHeader("Cookie"))

        liveClient.postForm("/cgi-bin/skk_get.cgi", linkedMapOf("app" to "base"))
        assertNull(server.takeRequest().getHeader("Cookie"))
    }
}
