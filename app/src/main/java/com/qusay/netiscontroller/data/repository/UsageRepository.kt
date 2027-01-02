package com.qusay.netiscontroller.data.repository

import com.qusay.netiscontroller.data.local.UsageBucketEntity
import com.qusay.netiscontroller.data.local.UsageSampleEntity
import com.qusay.netiscontroller.data.prefs.RouterPreferences
import com.qusay.netiscontroller.domain.usage.DateRange
import com.qusay.netiscontroller.domain.usage.SpeedSample
import com.qusay.netiscontroller.domain.usage.UsageIntegrator
import com.qusay.netiscontroller.domain.usage.UsageSummary
import com.qusay.netiscontroller.util.Clock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UsageRepository @Inject constructor(
    private val store: UsageStore,
    private val clock: Clock,
    private val zone: ZoneId,
    @Suppress("unused") private val prefs: RouterPreferences,
) {
    private val mutationMutex = Mutex()
    private val _lastSample = MutableStateFlow<SpeedSample?>(null)
    val lastSample: StateFlow<SpeedSample?> = _lastSample.asStateFlow()

    suspend fun recordSpeedReading(bytesPerSec: Long?, now: Long = clock.now()) = mutationMutex.withLock {
        if (bytesPerSec == null || bytesPerSec < 0L) {
            breakSessionLocked()
            return@withLock
        }
        val previous = _lastSample.value
            ?: store.sample()?.let { SpeedSample(it.sampledAt, it.bytesPerSec) }
        val current = SpeedSample(now, bytesPerSec)
        val deltas = if (previous != null) {
            UsageIntegrator.integrate(previous, current, zone)
        } else {
            emptyList()
        }
        store.applyIntegration(
            deltas = deltas,
            newSample = UsageSampleEntity(sampledAt = now, bytesPerSec = bytesPerSec),
        )
        _lastSample.value = current
    }

    suspend fun breakSession() = mutationMutex.withLock {
        breakSessionLocked()
    }

    private suspend fun breakSessionLocked() {
        _lastSample.value = null
        store.clearSample()
    }

    fun observeBuckets(fromInclusive: Long, toExclusive: Long): Flow<List<UsageBucketEntity>> =
        store.observeBuckets(fromInclusive, toExclusive)

    fun observeSummary(range: DateRange): Flow<UsageSummary> =
        store.observeBuckets(range.startInclusive, range.endExclusive).map { buckets ->
            val totalSeconds = buckets.sumOf { it.secondsSampled }
            val totalBytes = buckets.sumOf { it.estimatedBytes }
            val rangeSeconds = (range.endExclusive - range.startInclusive) / 1000.0
            val coverage = if (rangeSeconds > 0.0) {
                (totalSeconds / rangeSeconds).coerceIn(0.0, 1.0)
            } else {
                0.0
            }
            UsageSummary(
                startInclusive = range.startInclusive,
                endExclusive = range.endExclusive,
                estimatedBytes = totalBytes,
                secondsCovered = totalSeconds,
                coverageRatio = coverage,
                buckets = buckets,
            )
        }

    suspend fun clearAll() = mutationMutex.withLock {
        store.clearAll()
        _lastSample.value = null
    }
}
