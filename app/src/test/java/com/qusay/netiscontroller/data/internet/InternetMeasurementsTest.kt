package com.qusay.netiscontroller.data.internet

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class InternetMeasurementsTest {
    @Test fun measuredRateUsesDecimalMegabitsAndSharedElapsedTime() {
        assertEquals(16.0, measurementMbps(4_000_000, 2_000_000_000), 0.001)
        assertEquals(0.0, measurementMbps(4_000_000, 0), 0.001)
        assertEquals(8.0, medianPingMs(listOf(45.0, 7.0, 8.0)), 0.001)
        assertEquals(128 * 1024, recommendedStreamBytes(100.0, 4, 64 * 1024, 128 * 1024))
        assertEquals(64 * 1024, recommendedStreamBytes(0.01, 4, 64 * 1024, 128 * 1024))
    }

    @Test fun speedRunUsesParallelDownloadsAndUploadsWithoutBigBuffers() = runBlocking {
        MockWebServer().use { server ->
            val downloads = CountDownLatch(2)
            val uploads = CountDownLatch(2)
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    if (request.method == "POST") {
                        if (request.bodySize == 1024L) {
                            uploads.countDown()
                            if (!uploads.await(4, TimeUnit.SECONDS)) return MockResponse().setResponseCode(503)
                        }
                        return MockResponse().setBody("ok")
                    }
                    val size = request.requestUrl?.queryParameter("bytes")?.toInt() ?: return MockResponse().setResponseCode(400)
                    if (size == 1024) {
                        downloads.countDown()
                        if (!downloads.await(4, TimeUnit.SECONDS)) return MockResponse().setResponseCode(503)
                    }
                    return MockResponse().setHeader("Content-Type", "application/octet-stream")
                        .setBody(Buffer().write(ByteArray(size)))
                }
            }
            server.start()
            val progress = mutableListOf<SpeedProgress>()
            val result = CloudflareSpeedTest(OkHttpClient(), server.url("/"), SpeedTestLimits(2, 128, 1024, 1024, 1024))
                .measure { progress.add(it) }
            assertTrue(result.pingMs > 0 && result.downloadMbps > 0 && result.uploadMbps > 0)
            assertEquals(0L, downloads.count)
            assertEquals(0L, uploads.count)
            assertTrue(progress.any { it.phase == SpeedPhase.Download })
            assertTrue(progress.any { it.phase == SpeedPhase.Upload })
        }
    }

    @Test fun invalidTransferDoesNotReturnAResult() = runBlocking {
        MockWebServer().use { server ->
            repeat(4) { server.enqueue(MockResponse()) } // Warm-up and three ping calls.
            server.enqueue(MockResponse().setHeader("Content-Type", "application/octet-stream").setBody("short"))
            server.start()
            val result = runCatching { CloudflareSpeedTest(OkHttpClient(), server.url("/"), SpeedTestLimits()).measure {} }
            assertTrue(result.exceptionOrNull() is IOException)
        }
    }

    @Test fun cancellingMeasurementAlsoCancelsTheInFlightHttpCall() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
            server.start()
            val client = OkHttpClient()
            val work = launch { CloudflareSpeedTest(client, server.url("/"), SpeedTestLimits()).measure {} }
            assertNotNull(withContext(Dispatchers.IO) { server.takeRequest(4, TimeUnit.SECONDS) })
            work.cancelAndJoin()
            withTimeout(4_000) { while (client.dispatcher.runningCallsCount() != 0) delay(10) }
            assertEquals(1, server.requestCount)
        }
    }

    @Test fun versionsAreNumericAndOnlyPublishedStableTagsAreAccepted() {
        assertTrue(isNewerRelease("v2.10.0", "2.9.9"))
        assertTrue(isNewerRelease("v2.1.0", "2.1.0-beta.1"))
        assertFalse(isNewerRelease("v2.1.0", "2.1.0+5"))
        assertFalse(isNewerRelease("v2.0.10", "2.1.0"))
        assertFalse(isNewerRelease("v3.0.0-rc.1", "2.1.0"))
        assertFalse(isNewerRelease("3.00.0", "2.1.0"))
        assertFalse(isNewerRelease("release/fake", "2.1.0"))
    }

    @Test fun parsesNotesButNeverTrustsARemoteBrowserLink() {
        val release = parsePublicRelease("""{"tag_name":"v2.1.0","draft":false,"prerelease":false,"body":"Changes","html_url":"https://example.org/"}""")
        assertNotNull(release)
        requireNotNull(release)
        assertEquals("Changes", release.notes)
        assertEquals("https://github.com/qusaykhadour/netis-router-controller/releases/tag/v2.1.0", release.pageUrl)
        assertEquals(null, parsePublicRelease("""{"tag_name":"v2.1.0","draft":true,"prerelease":false}"""))
        assertEquals(null, parsePublicRelease("""{"tag_name":"v2.1.0","draft":false,"prerelease":true}"""))
        assertEquals(null, parsePublicRelease("""{"tag_name":"v2.1.0","draft":[],"prerelease":false}"""))
        assertEquals(null, parsePublicRelease("not json"))
    }
}
