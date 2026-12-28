package com.qusay.netiscontroller.domain.usage

import com.qusay.netiscontroller.data.local.UsageBucketEntity
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class DailyUsage(
    val date: LocalDate,
    val estimatedBytes: Long?,
    val secondsCovered: Long,
    val coverageRatio: Double,
)

object UsageAggregator {
    fun daily(buckets: List<UsageBucketEntity>, range: DateRange, zone: ZoneId): List<DailyUsage> {
        if (range.endExclusive <= range.startInclusive) return emptyList()
        val startDate = Instant.ofEpochMilli(range.startInclusive).atZone(zone).toLocalDate()
        val endDate = Instant.ofEpochMilli(range.endExclusive).atZone(zone).toLocalDate()
        val byDate = buckets
            .filter { it.bucketStart in range.startInclusive until range.endExclusive }
            .groupBy { Instant.ofEpochMilli(it.bucketStart).atZone(zone).toLocalDate() }
        val result = mutableListOf<DailyUsage>()
        var date = startDate
        while (date < endDate) {
            val dayBuckets = byDate[date]
            val dayLength = Duration.between(
                date.atStartOfDay(zone),
                date.plusDays(1).atStartOfDay(zone),
            ).seconds.coerceAtLeast(1L)
            if (dayBuckets == null) {
                result += DailyUsage(
                    date = date,
                    estimatedBytes = null,
                    secondsCovered = 0L,
                    coverageRatio = 0.0,
                )
            } else {
                val seconds = dayBuckets.sumOf { it.secondsSampled }
                result += DailyUsage(
                    date = date,
                    estimatedBytes = dayBuckets.sumOf { it.estimatedBytes },
                    secondsCovered = seconds,
                    coverageRatio = (seconds / dayLength.toDouble()).coerceIn(0.0, 1.0),
                )
            }
            date = date.plusDays(1)
        }
        return result
    }
}
