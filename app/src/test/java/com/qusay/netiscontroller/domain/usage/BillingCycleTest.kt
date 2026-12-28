package com.qusay.netiscontroller.domain.usage

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

class BillingCycleTest {

    private val utc = ZoneOffset.UTC

    private fun ms(text: String): Long = Instant.parse(text).toEpochMilli()

    @Test
    fun `start day 1 gives the calendar month in UTC`() {
        val range = BillingCycle.cycleRange(ms("2026-01-15T12:00:00Z"), 1, utc)
        assertEquals(ms("2026-01-01T00:00:00Z"), range.startInclusive)
        assertEquals(ms("2026-02-01T00:00:00Z"), range.endExclusive)
    }

    @Test
    fun `start day 15 before the 15th starts in the previous month`() {
        val range = BillingCycle.cycleRange(ms("2026-01-10T12:00:00Z"), 15, utc)
        assertEquals(ms("2025-12-15T00:00:00Z"), range.startInclusive)
        assertEquals(ms("2026-01-15T00:00:00Z"), range.endExclusive)
    }

    @Test
    fun `start day 31 clamps to the last day of February in a non leap year`() {
        val beforeEnd = BillingCycle.cycleRange(ms("2026-02-15T12:00:00Z"), 31, utc)
        assertEquals(ms("2026-01-31T00:00:00Z"), beforeEnd.startInclusive)
        assertEquals(ms("2026-02-28T00:00:00Z"), beforeEnd.endExclusive)

        val onEnd = BillingCycle.cycleRange(ms("2026-02-28T12:00:00Z"), 31, utc)
        assertEquals(ms("2026-02-28T00:00:00Z"), onEnd.startInclusive)
        assertEquals(ms("2026-03-31T00:00:00Z"), onEnd.endExclusive)
    }

    @Test
    fun `last days range includes the current day as seven full days`() {
        val range = BillingCycle.lastDaysRange(ms("2026-01-15T10:00:00Z"), 7, utc)
        assertEquals(ms("2026-01-09T00:00:00Z"), range.startInclusive)
        assertEquals(ms("2026-01-16T00:00:00Z"), range.endExclusive)
        assertEquals(7L * 24 * 60 * 60 * 1000, range.endExclusive - range.startInclusive)
    }

    @Test
    fun `cycle range uses the local zone day boundaries`() {
        val kolkata = ZoneId.of("Asia/Kolkata") // UTC+5:30
        val range = BillingCycle.cycleRange(ms("2026-01-01T00:00:00Z"), 1, kolkata)
        assertEquals(ms("2025-12-31T18:30:00Z"), range.startInclusive)
        assertEquals(ms("2026-01-31T18:30:00Z"), range.endExclusive)
    }
}
