package com.qusay.netiscontroller.domain.usage

import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.min
import kotlin.math.round

object UsageIntegrator {
    const val MAX_GAP_MS = 10_000L

    fun integrate(previous: SpeedSample, current: SpeedSample, zone: ZoneId): List<BucketDelta> {
        if (current.at <= previous.at) return emptyList()
        if (current.at - previous.at > MAX_GAP_MS) return emptyList()
        if (previous.bytesPerSec < 0 || current.bytesPerSec < 0) return emptyList()

        val avgBytesPerSec = (previous.bytesPerSec + current.bytesPerSec) / 2.0
        val parts = linkedMapOf<Long, BucketDelta>()
        var cursor = previous.at
        while (cursor < current.at) {
            val zoned = Instant.ofEpochMilli(cursor).atZone(zone)
            val bucketStart = zoned.truncatedTo(ChronoUnit.HOURS).toInstant().toEpochMilli()
            val nextBoundary = zoned.truncatedTo(ChronoUnit.HOURS).plusHours(1).toInstant().toEpochMilli()
            val segmentEnd = min(current.at, nextBoundary)
            val segmentMs = segmentEnd - cursor
            val seconds = segmentMs / 1000L
            val bytes = round(avgBytesPerSec * segmentMs / 1000.0).toLong()
            val existing = parts[bucketStart]
            parts[bucketStart] = if (existing == null) {
                BucketDelta(bucketStart, seconds, bytes)
            } else {
                existing.copy(seconds = existing.seconds + seconds, bytes = existing.bytes + bytes)
            }
            cursor = segmentEnd
        }
        return parts.values.toList()
    }
}
