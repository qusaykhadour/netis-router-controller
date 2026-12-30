package com.qusay.netiscontroller.data.internet

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.Call
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import java.io.IOException
import java.util.Random
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject

internal enum class SpeedPhase { Ping, Download, Upload }

internal data class SpeedProgress(val phase: SpeedPhase, val fraction: Float = 0f, val reading: Double? = null)

internal data class SpeedResult(val pingMs: Double, val downloadMbps: Double, val uploadMbps: Double)

internal data class SpeedTestLimits(
    val streams: Int = 4,
    val probeBytes: Int = 256 * 1024,
    val minimumBytesPerStream: Int = 64 * 1024,
    val maxDownloadBytesPerStream: Int = 12 * 1024 * 1024,
    val maxUploadBytesPerStream: Int = 4 * 1024 * 1024,
)

internal fun measurementMbps(bytes: Long, nanos: Long): Double =
    if (nanos <= 0 || bytes <= 0) 0.0 else bytes * 8_000.0 / nanos

internal fun medianPingMs(samples: List<Double>): Double = samples.sorted().let {
    val middle = it.size / 2
    if (it.size % 2 == 0) (it[middle - 1] + it[middle]) / 2 else it[middle]
}

internal fun recommendedStreamBytes(mbps: Double, streams: Int, minimum: Int, maximum: Int): Int =
    (mbps * 1_000_000 / 8 * 4 / streams).coerceIn(minimum.toDouble(), maximum.toDouble()).toInt()

/** Idle HTTPS latency and parallel payload throughput to a Cloudflare edge, not router counters. */
internal class CloudflareSpeedTest(
    private val client: Call.Factory,
    private val origin: HttpUrl,
    private val limits: SpeedTestLimits,
) {
    @Inject constructor(http: PublicHttpClient) : this(http.client, ENDPOINT, SpeedTestLimits())

    // Generated data only: no user content, credentials or results are sent in these requests.
    private val payload = ByteArray(32 * 1024).also { Random().nextBytes(it) }

    suspend fun measure(onProgress: (SpeedProgress) -> Unit): SpeedResult {
        onProgress(SpeedProgress(SpeedPhase.Ping))
        ping() // Warm DNS/TLS before timing the idle round trips.
        val pingMs = medianPingMs(List(3) { ping() })
        onProgress(SpeedProgress(SpeedPhase.Ping, 1f, pingMs))
        val download = measurePhase(SpeedPhase.Download, limits.maxDownloadBytesPerStream, onProgress, ::download)
        val upload = measurePhase(SpeedPhase.Upload, limits.maxUploadBytesPerStream, onProgress, ::upload)
        return SpeedResult(pingMs, download, upload)
    }

    private suspend fun ping(): Double {
        val start = System.nanoTime()
        return client.readResponse(downRequest(0)) { response ->
            if (!response.isSuccessful || response.header("Content-Type").orEmpty().startsWith("text/html", true)) {
                throw IOException("Cloudflare latency endpoint returned an invalid response")
            }
            (System.nanoTime() - start) / 1_000_000.0
        }
    }

    private suspend fun measurePhase(
        phase: SpeedPhase,
        maxBytes: Int,
        onProgress: (SpeedProgress) -> Unit,
        transfer: suspend (Int, AtomicLong) -> Unit,
    ): Double = coroutineScope {
        onProgress(SpeedProgress(phase))
        val probeStart = System.nanoTime()
        transfer(limits.probeBytes, AtomicLong())
        val probeRate = measurementMbps(limits.probeBytes.toLong(), System.nanoTime() - probeStart)
        val size = recommendedStreamBytes(probeRate, limits.streams, limits.minimumBytesPerStream, maxBytes)
        val totalBytes = size.toLong() * limits.streams
        val moved = AtomicLong()
        val start = System.nanoTime()
        val ticker = launch {
            while (true) {
                delay(250)
                val bytes = moved.get()
                val rate = measurementMbps(bytes, System.nanoTime() - start).takeIf { it > 0 }
                onProgress(SpeedProgress(phase, (bytes.toFloat() / totalBytes).coerceIn(0f, .99f), rate))
            }
        }
        val result = try {
            List(limits.streams) { async { transfer(size, moved) } }.awaitAll()
            // All streams completed successfully; do not add per-stream rates or count the probe.
            measurementMbps(totalBytes, System.nanoTime() - start)
        } finally {
            ticker.cancel()
        }
        onProgress(SpeedProgress(phase, 1f, result))
        result
    }

    private suspend fun download(bytes: Int, moved: AtomicLong) = client.readResponse(downRequest(bytes)) { response ->
        val body = response.body ?: throw IOException("Missing Cloudflare download body")
        val length = body.contentLength()
        if (!response.isSuccessful || body.contentType()?.subtype != "octet-stream" ||
            response.header("Content-Encoding")?.equals("identity", true) == false ||
            (length != -1L && length != bytes.toLong())
        ) throw IOException("Unexpected Cloudflare download response")

        val buffer = ByteArray(32 * 1024)
        val input = body.byteStream()
        var remaining = bytes
        while (remaining > 0) {
            val count = input.read(buffer, 0, minOf(remaining, buffer.size))
            if (count < 0) throw IOException("Incomplete Cloudflare download")
            remaining -= count
            moved.addAndGet(count.toLong())
        }
        if (input.read() != -1) throw IOException("Unexpected Cloudflare download length")
    }

    private suspend fun upload(bytes: Int, moved: AtomicLong) {
        val body = object : RequestBody() {
            override fun isOneShot() = true
            override fun contentType() = BINARY
            override fun contentLength() = bytes.toLong()

            override fun writeTo(sink: BufferedSink) {
                var remaining = bytes
                while (remaining > 0) {
                    val count = minOf(remaining, payload.size)
                    sink.write(payload, 0, count)
                    moved.addAndGet(count.toLong())
                    remaining -= count
                }
            }
        }
        val request = speedRequest(origin.newBuilder().addPathSegment("__up").build()).post(body).build()
        client.readResponse(request) { response ->
            if (!response.isSuccessful || response.header("Content-Type").orEmpty().startsWith("text/html", true)) {
                throw IOException("Cloudflare upload was not accepted")
            }
        }
    }

    private fun downRequest(bytes: Int): Request = speedRequest(origin.newBuilder().addPathSegment("__down")
        .addQueryParameter("bytes", bytes.toString()).build()).get().build()

    private fun speedRequest(url: HttpUrl) = Request.Builder().url(url)
        .header("Cache-Control", "no-cache, no-store")
        .header("Accept-Encoding", "identity")

    private companion object {
        val ENDPOINT = "https://speed.cloudflare.com/".toHttpUrl()
        val BINARY = "application/octet-stream".toMediaType()
    }
}
