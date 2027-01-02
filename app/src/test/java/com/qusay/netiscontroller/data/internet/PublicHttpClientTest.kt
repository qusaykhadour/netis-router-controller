package com.qusay.netiscontroller.data.internet

import okhttp3.ConnectionSpec
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

class PublicHttpClientTest {

    @Test
    fun `public client enforces modern TLS, disables redirects, and rejects http requests`() {
        val publicClient = PublicHttpClient()
        assertEquals(listOf(ConnectionSpec.MODERN_TLS), publicClient.client.connectionSpecs)
        assertFalse(publicClient.client.followRedirects)
        assertFalse(publicClient.client.followSslRedirects)

        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(200).setBody("ok"))
            server.start()

            val request = Request.Builder().url(server.url("/releases/latest")).build()
            assertFalse(request.url.isHttps)

            try {
                publicClient.client.newCall(request).execute().use {
                    fail("Expected cleartext HTTP request to be rejected")
                }
            } catch (_: IOException) {
                // Expected: ConnectionSpec.MODERN_TLS / HTTPS-only enforcement rejects cleartext.
            }
            assertEquals(0, server.requestCount)
        }
    }

    @Test
    fun `network interceptor rejects non-https requests even if cleartext spec is added`() {
        val publicClient = PublicHttpClient()
        val relaxedSpecClient = publicClient.client.newBuilder()
            .connectionSpecs(listOf(ConnectionSpec.CLEARTEXT))
            .build()

        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(200).setBody("ok"))
            server.start()

            val request = Request.Builder().url(server.url("/releases/latest")).build()
            try {
                relaxedSpecClient.newCall(request).execute().use {
                    fail("Expected HTTPS-only network interceptor to reject cleartext request")
                }
            } catch (e: IOException) {
                assertTrue(e.message.orEmpty().contains("HTTPS", ignoreCase = true))
            }
            assertEquals(0, server.requestCount)
        }
    }
}
