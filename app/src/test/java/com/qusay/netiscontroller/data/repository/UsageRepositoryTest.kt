package com.qusay.netiscontroller.data.repository

import com.qusay.netiscontroller.data.local.UsageBucketEntity
import com.qusay.netiscontroller.data.local.UsageSampleEntity
import com.qusay.netiscontroller.data.prefs.RouterPreferences
import com.qusay.netiscontroller.data.repository.UsageRepository
import com.qusay.netiscontroller.data.repository.UsageStore
import com.qusay.netiscontroller.domain.usage.BucketDelta
import com.qusay.netiscontroller.domain.usage.DateRange
import com.qusay.netiscontroller.domain.usage.SpeedSample
import com.qusay.netiscontroller.testutil.InMemoryPreferencesDataStore
import com.qusay.netiscontroller.util.Clock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

class FakeUsageStore : UsageStore {
    var sample: UsageSampleEntity? = null
    val buckets = MutableStateFlow<List<UsageBucketEntity>>(emptyList())
    val applyCalls = mutableListOf<Pair<List<BucketDelta>, UsageSampleEntity>>()
    var clearAllCalls = 0

    override suspend fun sample(): UsageSampleEntity? = sample

    override suspend fun clearSample() {
        sample = null
    }

    override suspend fun applyIntegration(deltas: List<BucketDelta>, newSample: UsageSampleEntity) {
        applyCalls.add(deltas to newSample)
        val map = buckets.value.associateBy { it.bucketStart }.toMutableMap()
        for (delta in deltas) {
            val prev = map[delta.bucketStart]
            map[delta.bucketStart] = if (prev == null) {
                UsageBucketEntity(delta.bucketStart, delta.seconds, delta.bytes, 1)
            } else {
                prev.copy(
                    secondsSampled = prev.secondsSampled + delta.seconds,
                    estimatedBytes = prev.estimatedBytes + delta.bytes,
                    sampleCount = prev.sampleCount + 1,
                )
            }
        }
        buckets.value = map.values.sortedBy { it.bucketStart }
        sample = newSample
    }

    override fun observeBuckets(fromInclusive: Long, toExclusive: Long): Flow<List<UsageBucketEntity>> =
        buckets.map { list -> list.filter { it.bucketStart in fromInclusive until toExclusive } }

    override suspend fun clearAll() {
        clearAllCalls++
        sample = null
        buckets.value = emptyList()
    }
}

private class BlockingUsageStore : UsageStore {
    private val delegate = FakeUsageStore()
    val applyStarted = CompletableDeferred<Unit>()
    val releaseApply = CompletableDeferred<Unit>()

    override suspend fun sample(): UsageSampleEntity? = delegate.sample()

    override suspend fun clearSample() {
        delegate.clearSample()
    }

    override suspend fun applyIntegration(deltas: List<BucketDelta>, newSample: UsageSampleEntity) {
        applyStarted.complete(Unit)
        releaseApply.await()
        delegate.applyIntegration(deltas, newSample)
    }

    override fun observeBuckets(fromInclusive: Long, toExclusive: Long): Flow<List<UsageBucketEntity>> =
        delegate.observeBuckets(fromInclusive, toExclusive)

    override suspend fun clearAll() {
        delegate.clearAll()
    }

    fun sampleValue(): UsageSampleEntity? = delegate.sample
}

class UsageRepositoryTest {

    private val utc = ZoneOffset.UTC
    private lateinit var store: FakeUsageStore
    private var now = 0L

    private fun prefs() = RouterPreferences(InMemoryPreferencesDataStore())

    private fun repository() = UsageRepository(store, Clock { now }, utc, prefs())

    private fun setUp() {
        store = FakeUsageStore()
    }

    @Test
    fun `first reading only stores the start sample and adds no delta`() = runBlocking {
        setUp()
        val repo = repository()
        repo.recordSpeedReading(100L, 1_000L)

        assertEquals(1, store.applyCalls.size)
        assertTrue(store.applyCalls[0].first.isEmpty())
        assertEquals(1_000L, store.applyCalls[0].second.sampledAt)
        assertEquals(100L, store.applyCalls[0].second.bytesPerSec)
        assertTrue(store.buckets.value.isEmpty())
        assertEquals(SpeedSample(1_000L, 100L), repo.lastSample.value)
    }

    @Test
    fun `three readings five seconds apart accumulate seconds bytes and sample count`() = runBlocking {
        setUp()
        val repo = repository()
        repo.recordSpeedReading(100L, 0L)
        repo.recordSpeedReading(200L, 5_000L)
        repo.recordSpeedReading(200L, 10_000L)

        val bucket = store.buckets.value.single()
        assertEquals(0L, bucket.bucketStart)
        assertEquals(10L, bucket.secondsSampled)
        assertEquals(750L + 1_000L, bucket.estimatedBytes)
        assertEquals(2, bucket.sampleCount)
    }

    @Test
    fun `gap of 15 seconds does not merge but the new reading becomes the new start`() = runBlocking {
        setUp()
        val repo = repository()
        repo.recordSpeedReading(100L, 0L)
        repo.recordSpeedReading(200L, 15_000L)
        assertTrue(store.buckets.value.isEmpty())
        assertTrue(store.applyCalls.last().first.isEmpty())
        assertEquals(SpeedSample(15_000L, 200L), repo.lastSample.value)

        repo.recordSpeedReading(300L, 20_000L)
        val bucket = store.buckets.value.single()
        assertEquals(5L, bucket.secondsSampled)
        assertEquals(1_250L, bucket.estimatedBytes)
    }

    @Test
    fun `breakSession prevents merging the next reading even two seconds later`() = runBlocking {
        setUp()
        val repo = repository()
        repo.recordSpeedReading(100L, 0L)
        repo.recordSpeedReading(200L, 5_000L)
        assertEquals(5L, store.buckets.value.single().secondsSampled)

        repo.breakSession()
        assertNull(repo.lastSample.value)
        assertNull(store.sample)

        repo.recordSpeedReading(300L, 7_000L)
        assertTrue(store.applyCalls.last().first.isEmpty())
        assertEquals(5L, store.buckets.value.single().secondsSampled)
        assertEquals(SpeedSample(7_000L, 300L), repo.lastSample.value)
    }

    @Test
    fun `null or negative speed breaks the session`() = runBlocking {
        setUp()
        val repo = repository()
        repo.recordSpeedReading(100L, 0L)
        repo.recordSpeedReading(null, 1_000L)
        assertNull(repo.lastSample.value)
        assertNull(store.sample)

        repo.recordSpeedReading(100L, 2_000L)
        repo.recordSpeedReading(-5L, 3_000L)
        assertNull(repo.lastSample.value)
        assertNull(store.sample)

        repo.recordSpeedReading(100L, 4_000L)
        assertTrue(store.applyCalls.last().first.isEmpty())
        assertTrue(store.buckets.value.isEmpty())
    }

    @Test
    fun `recreated repository continues from a stored sample only when it is recent`() = runBlocking {
        setUp()
        repository().recordSpeedReading(100L, 1_000L)

        val recreated = repository()
        recreated.recordSpeedReading(200L, 4_000L)
        val bucket = store.buckets.value.single()
        assertEquals(3L, bucket.secondsSampled)
        assertEquals(450L, bucket.estimatedBytes)

        val stale = repository()
        stale.recordSpeedReading(300L, 4_000L + 15_000L)
        assertEquals(3L, store.buckets.value.single().secondsSampled)
        assertEquals(SpeedSample(19_000L, 300L), stale.lastSample.value)
    }

    @Test
    fun `observeSummary computes totals and coverage ratio and zero coverage without data`() = runBlocking {
        setUp()
        val repo = repository()
        val range = DateRange(startInclusive = 0L, endExclusive = 3_600_000L)
        val empty = repo.observeSummary(range).first()
        assertEquals(0L, empty.estimatedBytes)
        assertEquals(0L, empty.secondsCovered)
        assertEquals(0.0, empty.coverageRatio, 0.0)
        assertTrue(empty.buckets.isEmpty())

        repo.recordSpeedReading(100L, 0L)
        repo.recordSpeedReading(200L, 5_000L)
        repo.recordSpeedReading(200L, 10_000L)
        val summary = repo.observeSummary(range).first()
        assertEquals(1_750L, summary.estimatedBytes)
        assertEquals(10L, summary.secondsCovered)
        assertEquals(10.0 / 3600.0, summary.coverageRatio, 1e-9)
        assertEquals(listOf(0L), summary.buckets.map { it.bucketStart })
    }

    @Test
    fun `clearAll clears samples and buckets`() = runBlocking {
        setUp()
        val repo = repository()
        repo.recordSpeedReading(100L, 0L)
        repo.recordSpeedReading(200L, 5_000L)
        assertEquals(1, store.buckets.value.size)

        repo.clearAll()
        assertEquals(1, store.clearAllCalls)
        assertNull(store.sample)
        assertTrue(store.buckets.value.isEmpty())
        assertNull(repo.lastSample.value)
    }

    @Test
    fun `logout break cannot be overwritten by an in-flight speed sample`() = runBlocking {
        val blockingStore = BlockingUsageStore()
        val repo = UsageRepository(blockingStore, Clock { now }, utc, prefs())

        withTimeout(5_000L) {
            val recording = launch { repo.recordSpeedReading(100L, 1_000L) }
            blockingStore.applyStarted.await()
            // Queue the break behind the writer, but keep this coroutine free to release it.
            val breaking = launch(start = CoroutineStart.UNDISPATCHED) { repo.breakSession() }
            assertTrue(breaking.isActive)
            blockingStore.releaseApply.complete(Unit)
            recording.join()
            breaking.join()
        }

        assertNull("an in-flight sample was written after breakSession", repo.lastSample.value)
        assertNull(blockingStore.sampleValue())
    }
}
