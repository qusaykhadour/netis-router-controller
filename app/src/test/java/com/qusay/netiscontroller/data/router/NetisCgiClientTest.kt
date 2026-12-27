package com.qusay.netiscontroller.data.router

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
}
