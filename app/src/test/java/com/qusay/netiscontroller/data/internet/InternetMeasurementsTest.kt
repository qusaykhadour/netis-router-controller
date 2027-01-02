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
import java.util.concurrent.atomic.AtomicBoolean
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

    @Test fun failedPlansFallBackFromFourToTwoToOneStreams() = runBlocking {
        MockWebServer().use { server ->
            val failedDownloadProbes = AtomicBoolean(false)
            val failedUploadProbes = AtomicBoolean(false)
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val downloadBytes = request.requestUrl?.queryParameter("bytes")?.toIntOrNull()
                    if (downloadBytes != null) {
                        if (downloadBytes in setOf(128, 64)) {
                            failedDownloadProbes.set(true)
                            return MockResponse().setResponseCode(503)
                        }
                        return MockResponse().setHeader("Content-Type", "application/octet-stream")
                            .setBody(Buffer().write(ByteArray(downloadBytes)))
                    }
                    if (request.method == "POST") {
                        if (request.bodySize in setOf(128L, 64L)) {
                            failedUploadProbes.set(true)
                            return MockResponse().setResponseCode(503)
                        }
                        return MockResponse().setHeader("Content-Type", "application/octet-stream").setBody("ok")
                    }
                    return MockResponse().setResponseCode(400)
                }
            }
            server.start()

            val result = CloudflareSpeedTest(
                OkHttpClient(), server.url("/"),
                SpeedTestLimits(4, 128, 64, 1024, 1024, retryBackoffMillis = 1L),
            ).measure {}

            assertTrue(result.downloadMbps > 0 && result.uploadMbps > 0)
            assertTrue(failedDownloadProbes.get())
            assertTrue(failedUploadProbes.get())
            val requests = buildList {
                repeat(server.requestCount) { add(server.takeRequest()) }
            }
            val downloadProbeSizes = requests.mapNotNull { it.requestUrl?.queryParameter("bytes")?.toIntOrNull() }
            assertTrue(downloadProbeSizes.containsAll(listOf(128, 64, 32)))
        }
    }

    @Test fun timedOutAttemptFallsBackToTheSmallerPlan() = runBlocking {
        MockWebServer().use { server ->
            val delayed = AtomicBoolean(false)
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val bytes = request.requestUrl?.queryParameter("bytes")?.toIntOrNull()
                    if (bytes != null) {
                        val response = MockResponse().setHeader("Content-Type", "application/octet-stream")
                            .setBody(Buffer().write(ByteArray(bytes)))
                        return if (bytes == 128 && delayed.compareAndSet(false, true)) {
                            response.setBodyDelay(1, TimeUnit.SECONDS)
                        } else {
                            response
                        }
                    }
                    return MockResponse().setHeader("Content-Type", "application/octet-stream").setBody("ok")
                }
            }
            server.start()

            val client = OkHttpClient.Builder()
                .readTimeout(100, TimeUnit.MILLISECONDS)
                .writeTimeout(1, TimeUnit.SECONDS)
                .retryOnConnectionFailure(false)
                .build()
            val result = CloudflareSpeedTest(
                client, server.url("/"),
                SpeedTestLimits(4, 128, 64, 1024, 1024, retryBackoffMillis = 1L),
            ).measure {}

            assertTrue(result.downloadMbps > 0 && result.uploadMbps > 0)
            assertTrue(delayed.get())
            val requests = buildList {
                repeat(server.requestCount) { add(server.takeRequest()) }
            }
            val probeSizes = requests.mapNotNull { it.requestUrl?.queryParameter("bytes")?.toIntOrNull() }
            assertTrue(probeSizes.contains(64))
        }
    }

    @Test fun invalidTransferDoesNotReturnAResult() = runBlocking {
        MockWebServer().use { server ->
            repeat(4) { server.enqueue(MockResponse()) } // Warm-up and three ping calls.
            // Reject each probe (4, 2, then 1 stream) without waiting for an empty response queue.
            repeat(3) {
                server.enqueue(MockResponse().setHeader("Content-Type", "application/octet-stream").setBody("short"))
            }
            server.start()
            val limits = SpeedTestLimits(retryBackoffMillis = 1L)
            val result = runCatching { CloudflareSpeedTest(OkHttpClient(), server.url("/"), limits).measure {} }
            assertTrue(result.exceptionOrNull() is IOException)
            assertEquals(7, server.requestCount)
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
}
