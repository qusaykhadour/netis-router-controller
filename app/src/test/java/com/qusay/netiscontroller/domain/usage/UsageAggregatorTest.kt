package com.qusay.netiscontroller.domain.usage

import com.qusay.netiscontroller.data.local.UsageBucketEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class UsageAggregatorTest {

    private val utc = ZoneOffset.UTC

    private fun dayStart(date: String, zone: ZoneId = utc): Long =
        LocalDate.parse(date).atStartOfDay(zone).toInstant().toEpochMilli()

    private fun bucket(at: Long, seconds: Long, bytes: Long) =
        UsageBucketEntity(bucketStart = at, secondsSampled = seconds, estimatedBytes = bytes, sampleCount = 1)

    @Test
    fun `days with buckets sum bytes and seconds while days without data stay null`() {
        val range = DateRange(dayStart("2026-01-01"), dayStart("2026-01-06"))
        val buckets = listOf(
            bucket(dayStart("2026-01-01") + 10 * 3_600_000L, 3_600L, 1_000L),
            bucket(dayStart("2026-01-01") + 11 * 3_600_000L, 1_800L, 500L),
            bucket(dayStart("2026-01-05"), 7_200L, 3_000L),
        )

        val daily = UsageAggregator.daily(buckets, range, utc)

        assertEquals(5, daily.size)
        assertEquals(
            listOf("2026-01-01", "2026-01-02", "2026-01-03", "2026-01-04", "2026-01-05"),
            daily.map { it.date.toString() },
        )
        assertEquals(LocalDate.parse("2026-01-01"), daily[0].date)
        assertEquals(1_500L, daily[0].estimatedBytes)
        assertEquals(5_400L, daily[0].secondsCovered)
        assertEquals(5_400.0 / 86_400.0, daily[0].coverageRatio, 1e-9)

        for (index in 1..3) {
            assertNull(daily[index].estimatedBytes)
            assertEquals(0L, daily[index].secondsCovered)
            assertEquals(0.0, daily[index].coverageRatio, 0.0)
        }

        assertEquals(3_000L, daily[4].estimatedBytes)
        assertEquals(7_200L, daily[4].secondsCovered)
        assertEquals(7_200.0 / 86_400.0, daily[4].coverageRatio, 1e-9)
    }

    @Test
    fun `bucket with zero bytes is still a day with data`() {
        val range = DateRange(dayStart("2026-02-01"), dayStart("2026-02-03"))
        val buckets = listOf(bucket(dayStart("2026-02-01") + 3_600_000L, 300L, 0L))

        val daily = UsageAggregator.daily(buckets, range, utc)

        assertEquals(2, daily.size)
        assertEquals(0L, daily[0].estimatedBytes)
        assertEquals(300L, daily[0].secondsCovered)
        assertEquals(300.0 / 86_400.0, daily[0].coverageRatio, 1e-9)
        assertNull(daily[1].estimatedBytes)
    }

    @Test
    fun `buckets outside the half open range are ignored`() {
        val start = dayStart("2026-01-10")
        val end = dayStart("2026-01-12")
        val range = DateRange(start, end)
        val buckets = listOf(
            bucket(start - 3_600_000L, 3_600L, 9_999L),
            bucket(start, 60L, 100L),
            bucket(end, 60L, 8_888L),
        )

        val daily = UsageAggregator.daily(buckets, range, utc)

        assertEquals(2, daily.size)
        assertEquals(100L, daily[0].estimatedBytes)
        assertEquals(60L, daily[0].secondsCovered)
        assertNull(daily[1].estimatedBytes)
        assertEquals(0L, daily[1].secondsCovered)
    }

    @Test
    fun `empty or inverted range returns no rows`() {
        val at = dayStart("2026-01-10")
        assertTrue(UsageAggregator.daily(emptyList(), DateRange(at, at), utc).isEmpty())
        assertTrue(UsageAggregator.daily(emptyList(), DateRange(at, at - 1_000L), utc).isEmpty())
    }

    @Test
    fun `coverage ratio uses 23 hour day on spring DST`() {
        val ny = ZoneId.of("America/New_York")
        val start = dayStart("2026-03-08", ny)
        val end = dayStart("2026-03-09", ny)
        val range = DateRange(start, end)
        val buckets = listOf(bucket(start, 36_000L, 36_000L))

        val daily = UsageAggregator.daily(buckets, range, ny)

        assertEquals(1, daily.size)
        assertEquals("2026-03-08", daily.single().date.toString())
        assertEquals(36_000L, daily.single().secondsCovered)
        assertEquals(36_000.0 / 82_800.0, daily.single().coverageRatio, 1e-9)
    }

    @Test
    fun `coverage ratio uses 25 hour day on fall DST`() {
        val ny = ZoneId.of("America/New_York")
        val start = dayStart("2026-11-01", ny)
        val end = dayStart("2026-11-02", ny)
        val range = DateRange(start, end)
        val buckets = listOf(bucket(start, 45_000L, 45_000L))

        val daily = UsageAggregator.daily(buckets, range, ny)

        assertEquals(1, daily.size)
        assertEquals("2026-11-01", daily.single().date.toString())
        assertEquals(45_000L, daily.single().secondsCovered)
        assertEquals(0.5, daily.single().coverageRatio, 1e-9)
    }

    @Test
    fun `coverage ratio is clamped to one`() {
        val range = DateRange(dayStart("2026-04-01"), dayStart("2026-04-02"))
        val buckets = listOf(bucket(dayStart("2026-04-01"), 90_000L, 1_000L))

        val daily = UsageAggregator.daily(buckets, range, utc)

        assertEquals(1.0, daily.single().coverageRatio, 0.0)
    }
}
