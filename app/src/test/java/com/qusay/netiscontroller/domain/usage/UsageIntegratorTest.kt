package com.qusay.netiscontroller.domain.usage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

class UsageIntegratorTest {

    private val utc = ZoneOffset.UTC

    private fun instantMs(text: String): Long = Instant.parse(text).toEpochMilli()

    @Test
    fun `sample 100 to 200 over 5 seconds gives one delta of 5 seconds and 750 bytes`() {
        val deltas = UsageIntegrator.integrate(SpeedSample(0L, 100L), SpeedSample(5_000L, 200L), utc)
        assertEquals(listOf(BucketDelta(0L, 5L, 750L)), deltas)
    }

    @Test
    fun `zero speed still counts covered seconds with zero bytes`() {
        val deltas = UsageIntegrator.integrate(SpeedSample(0L, 0L), SpeedSample(5_000L, 0L), utc)
        assertEquals(listOf(BucketDelta(0L, 5L, 0L)), deltas)
    }

    @Test
    fun `gap of exactly ten seconds is accepted and 10001ms is rejected`() {
        val ok = UsageIntegrator.integrate(SpeedSample(0L, 100L), SpeedSample(10_000L, 200L), utc)
        assertEquals(listOf(BucketDelta(0L, 10L, 1500L)), ok)
        assertTrue(UsageIntegrator.integrate(SpeedSample(0L, 100L), SpeedSample(10_001L, 200L), utc).isEmpty())
    }

    @Test
    fun `non increasing timestamps and negative speeds give no delta`() {
        assertTrue(UsageIntegrator.integrate(SpeedSample(5_000L, 100L), SpeedSample(5_000L, 200L), utc).isEmpty())
        assertTrue(UsageIntegrator.integrate(SpeedSample(5_000L, 100L), SpeedSample(4_000L, 200L), utc).isEmpty())
        assertTrue(UsageIntegrator.integrate(SpeedSample(0L, -1L), SpeedSample(5_000L, 200L), utc).isEmpty())
        assertTrue(UsageIntegrator.integrate(SpeedSample(0L, 100L), SpeedSample(5_000L, -5L), utc).isEmpty())
    }

    @Test
    fun `crossing an hour boundary splits into two buckets with proportional time`() {
        val prev = instantMs("2026-01-01T10:59:58Z")
        val cur = instantMs("2026-01-01T11:00:03Z")
        val deltas = UsageIntegrator.integrate(SpeedSample(prev, 100L), SpeedSample(cur, 200L), utc)
        assertEquals(
            listOf(
                BucketDelta(instantMs("2026-01-01T10:00:00Z"), 2L, 300L),
                BucketDelta(instantMs("2026-01-01T11:00:00Z"), 3L, 450L),
            ),
            deltas,
        )
    }

    @Test
    fun `changing the zone changes the bucket boundaries`() {
        // Kolkata is UTC+5:30, so hour boundaries fall at :30 UTC.
        val prev = instantMs("2026-01-01T11:29:58Z")
        val cur = instantMs("2026-01-01T11:30:03Z")
        val kolkata = ZoneId.of("Asia/Kolkata")
        val deltas = UsageIntegrator.integrate(SpeedSample(prev, 100L), SpeedSample(cur, 200L), kolkata)
        assertEquals(
            listOf(
                BucketDelta(instantMs("2026-01-01T10:30:00Z"), 2L, 300L),
                BucketDelta(instantMs("2026-01-01T11:30:00Z"), 3L, 450L),
            ),
            deltas,
        )
        val utcDeltas = UsageIntegrator.integrate(SpeedSample(prev, 100L), SpeedSample(cur, 200L), utc)
        assertTrue(deltas.first().bucketStart != utcDeltas.first().bucketStart)
    }

    @Test
    fun `DST spring forward splits at the real hour boundary without throwing`() {
        val zone = ZoneId.of("America/New_York")
        // 2026-03-08 01:59:58 EST (UTC-5) -> 03:00:03 EDT (UTC-4); 02:00 local does not exist.
        val prev = instantMs("2026-03-08T06:59:58Z")
        val cur = instantMs("2026-03-08T07:00:03Z")
        val deltas = UsageIntegrator.integrate(SpeedSample(prev, 100L), SpeedSample(cur, 200L), zone)
        assertEquals(2, deltas.size)
        assertEquals(BucketDelta(instantMs("2026-03-08T06:00:00Z"), 2L, 300L), deltas[0])
        assertEquals(BucketDelta(instantMs("2026-03-08T07:00:00Z"), 3L, 450L), deltas[1])
        assertEquals(5L, deltas.sumOf { it.seconds })
    }
}
