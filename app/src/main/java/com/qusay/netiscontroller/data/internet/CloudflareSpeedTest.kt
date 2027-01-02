package com.qusay.netiscontroller.data.internet

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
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
    val retryBackoffMillis: Long = 300L,
    val phaseTimeoutMillis: Long = 15_000L,
    val maxTotalBytes: Long = 65L * 1024 * 1024,
)

internal fun measurementMbps(bytes: Long, nanos: Long): Double =
    if (nanos <= 0 || bytes <= 0) 0.0 else bytes * 8_000.0 / nanos

internal fun medianPingMs(samples: List<Double>): Double = samples.sorted().let {
    val middle = it.size / 2
    if (it.size % 2 == 0) (it[middle - 1] + it[middle]) / 2 else it[middle]
}

internal fun recommendedStreamBytes(
    mbps: Double,
    streams: Int,
    minimum: Int,
    maximum: Int,
    sampleSeconds: Int = 4,
): Int = (mbps * 1_000_000 / 8 * sampleSeconds / streams)
    .coerceIn(minimum.toDouble(), maximum.toDouble()).toInt()

/** Idle HTTPS latency and parallel payload throughput to a Cloudflare edge, not router counters. */
internal class CloudflareSpeedTest(
    private val client: Call.Factory,
    private val origin: HttpUrl,
    private val limits: SpeedTestLimits,
) {
    @Inject constructor(http: PublicHttpClient) : this(http.client, ENDPOINT, SpeedTestLimits())

    // Generated data only: no user content, credentials or results are sent in these requests.
    private val payload = ByteArray(32 * 1024).also { Random().nextBytes(it) }

    private data class PhasePlan(
        val streams: Int,
        val sampleSeconds: Int,
        val probeBytes: Int,
        val minimumBytesPerStream: Int,
        val maximumBytesPerStream: Int,
    )

    /** Counts payload bytes across all phases and retries, not HTTP headers. */
    private class TransferBudget(private val maximum: Long) {
        private val used = AtomicLong()

        fun reserve(requested: Int): Int {
            if (requested <= 0) return 0
            while (true) {
                val current = used.get()
                val remaining = (maximum - current).coerceAtLeast(0L)
                val grant = minOf(requested.toLong(), remaining).toInt()
                if (grant <= 0) return 0
                if (used.compareAndSet(current, current + grant)) return grant
            }
        }

        fun refund(bytes: Int) {
            if (bytes > 0) used.addAndGet(-bytes.toLong())
        }
    }

    suspend fun measure(onProgress: (SpeedProgress) -> Unit): SpeedResult {
        val budget = TransferBudget(limits.maxTotalBytes)
        onProgress(SpeedProgress(SpeedPhase.Ping))
        ping() // Warm DNS/TLS before timing the idle round trips.
        val pingMs = medianPingMs(List(3) { ping() })
        onProgress(SpeedProgress(SpeedPhase.Ping, 1f, pingMs))
        val download = measurePhaseWithFallback(
            SpeedPhase.Download, limits.maxDownloadBytesPerStream, onProgress, budget, ::download,
        )
        val upload = measurePhaseWithFallback(
            SpeedPhase.Upload, limits.maxUploadBytesPerStream, onProgress, budget, ::upload,
        )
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

    private fun phasePlans(maxBytes: Int): List<PhasePlan> {
        val primaryStreams = limits.streams.coerceIn(1, 4)
        val streamSteps = when {
            primaryStreams >= 4 -> listOf(4, 2, 1)
            primaryStreams >= 2 -> listOf(primaryStreams, 1)
            else -> listOf(1)
        }
        return streamSteps.mapIndexed { index, streams ->
            val divisor = 1 shl index
            val minimum = (limits.minimumBytesPerStream / divisor).coerceAtLeast(1)
            PhasePlan(
                streams = streams,
                sampleSeconds = (4 - index).coerceAtLeast(2),
                probeBytes = (limits.probeBytes / divisor).coerceAtLeast(1),
                minimumBytesPerStream = minimum,
                maximumBytesPerStream = (maxBytes / divisor).coerceAtLeast(minimum),
            )
        }
    }

    private suspend fun measurePhaseWithFallback(
        phase: SpeedPhase,
        maxBytes: Int,
        onProgress: (SpeedProgress) -> Unit,
        budget: TransferBudget,
        transfer: suspend (Int, AtomicLong, TransferBudget) -> Unit,
    ): Double = coroutineScope {
        var lastFailure: IOException? = null
        phasePlans(maxBytes).forEachIndexed { index, plan ->
            if (index > 0) delay(limits.retryBackoffMillis * index)
            try {
                val result = withTimeoutOrNull(limits.phaseTimeoutMillis) {
                    measurePhase(phase, plan, onProgress, budget, transfer)
                }
                if (result != null) return@coroutineScope result
                currentCoroutineContext().ensureActive()
                lastFailure = IOException("Cloudflare $phase attempt timed out")
            } catch (error: IOException) {
                lastFailure = error
            }
        }
        throw lastFailure ?: IOException("Cloudflare $phase failed")
    }

    private suspend fun measurePhase(
        phase: SpeedPhase,
        plan: PhasePlan,
        onProgress: (SpeedProgress) -> Unit,
        budget: TransferBudget,
        transfer: suspend (Int, AtomicLong, TransferBudget) -> Unit,
    ): Double = coroutineScope {
        onProgress(SpeedProgress(phase))
        val probeStart = System.nanoTime()
        transfer(plan.probeBytes, AtomicLong(), budget)
        val probeRate = measurementMbps(plan.probeBytes.toLong(), System.nanoTime() - probeStart)
        val size = recommendedStreamBytes(
            probeRate,
            plan.streams,
            plan.minimumBytesPerStream,
            plan.maximumBytesPerStream,
            plan.sampleSeconds,
        )
        val totalBytes = size.toLong() * plan.streams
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
            List(plan.streams) { async { transfer(size, moved, budget) } }.awaitAll()
            // All streams completed successfully; do not add per-stream rates or count the probe.
            measurementMbps(totalBytes, System.nanoTime() - start)
        } finally {
            ticker.cancel()
        }
        onProgress(SpeedProgress(phase, 1f, result))
        result
    }

    private suspend fun download(bytes: Int, moved: AtomicLong, budget: TransferBudget) = client.readResponse(downRequest(bytes)) { response ->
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
            val requested = budget.reserve(minOf(remaining, buffer.size))
            if (requested <= 0) throw IOException("Cloudflare speed test data cap reached")
            val count = try {
                input.read(buffer, 0, requested)
            } catch (error: IOException) {
                budget.refund(requested)
                throw error
            }
            if (count < 0) {
                budget.refund(requested)
                throw IOException("Incomplete Cloudflare download")
            }
            budget.refund(requested - count)
            remaining -= count
            moved.addAndGet(count.toLong())
        }
        if (input.read() != -1) throw IOException("Unexpected Cloudflare download length")
    }

    private suspend fun upload(bytes: Int, moved: AtomicLong, budget: TransferBudget) {
        val body = object : RequestBody() {
            override fun isOneShot() = true
            override fun contentType() = BINARY
            override fun contentLength() = bytes.toLong()

            override fun writeTo(sink: BufferedSink) {
                var remaining = bytes
                while (remaining > 0) {
                    val count = budget.reserve(minOf(remaining, payload.size))
                    if (count <= 0) throw IOException("Cloudflare speed test data cap reached")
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
