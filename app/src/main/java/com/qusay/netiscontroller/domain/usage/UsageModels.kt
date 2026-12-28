package com.qusay.netiscontroller.domain.usage

import com.qusay.netiscontroller.data.local.UsageBucketEntity

data class SpeedSample(val at: Long, val bytesPerSec: Long)

data class BucketDelta(val bucketStart: Long, val seconds: Long, val bytes: Long)

data class DateRange(val startInclusive: Long, val endExclusive: Long)

data class UsageSummary(
    val startInclusive: Long,
    val endExclusive: Long,
    val estimatedBytes: Long,
    val secondsCovered: Long,
    val coverageRatio: Double,
    val buckets: List<UsageBucketEntity>,
)
