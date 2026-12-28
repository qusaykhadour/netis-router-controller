package com.qusay.netiscontroller.domain.usage

import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

object BillingCycle {
    fun cycleRange(now: Long, startDay: Int, zone: ZoneId): DateRange {
        val localDate = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val requestedDay = startDay.coerceIn(1, 31)
        val currentMonth = YearMonth.from(localDate)
        val clampedCurrent = minOf(requestedDay, currentMonth.lengthOfMonth())
        val startMonth = if (localDate.dayOfMonth >= clampedCurrent) currentMonth else currentMonth.minusMonths(1)
        val start = startMonth.atDay(minOf(requestedDay, startMonth.lengthOfMonth()))
            .atStartOfDay(zone)
            .toInstant()
            .toEpochMilli()
        val endMonth = startMonth.plusMonths(1)
        val end = endMonth.atDay(minOf(requestedDay, endMonth.lengthOfMonth()))
            .atStartOfDay(zone)
            .toInstant()
            .toEpochMilli()
        return DateRange(startInclusive = start, endExclusive = end)
    }

    fun lastDaysRange(now: Long, days: Int, zone: ZoneId): DateRange {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val start = today.minusDays((days - 1).toLong()).atStartOfDay(zone).toInstant().toEpochMilli()
        val end = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return DateRange(startInclusive = start, endExclusive = end)
    }
}
