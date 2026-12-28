package com.qusay.netiscontroller.data.repository

import androidx.room.withTransaction
import com.qusay.netiscontroller.data.local.AppDatabase
import com.qusay.netiscontroller.data.local.UsageBucketEntity
import com.qusay.netiscontroller.data.local.UsageDao
import com.qusay.netiscontroller.data.local.UsageSampleEntity
import com.qusay.netiscontroller.domain.usage.BucketDelta
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import javax.inject.Inject
import javax.inject.Singleton

interface UsageStore {
    suspend fun sample(): UsageSampleEntity?
    suspend fun clearSample()
    suspend fun applyIntegration(deltas: List<BucketDelta>, newSample: UsageSampleEntity)
    fun observeBuckets(fromInclusive: Long, toExclusive: Long): Flow<List<UsageBucketEntity>>
    suspend fun clearAll()
}

@Singleton
class RoomUsageStore @Inject constructor(
    private val db: AppDatabase,
    private val dao: UsageDao,
) : UsageStore {
    override suspend fun sample(): UsageSampleEntity? = dao.sample()

    override suspend fun clearSample() {
        dao.clearSample()
    }

    override suspend fun applyIntegration(deltas: List<BucketDelta>, newSample: UsageSampleEntity) {
        db.withTransaction {
            for (delta in deltas) {
                val previous = dao.bucket(delta.bucketStart)
                val updated = if (previous == null) {
                    UsageBucketEntity(
                        bucketStart = delta.bucketStart,
                        secondsSampled = delta.seconds,
                        estimatedBytes = delta.bytes,
                        sampleCount = 1,
                    )
                } else {
                    previous.copy(
                        secondsSampled = previous.secondsSampled + delta.seconds,
                        estimatedBytes = previous.estimatedBytes + delta.bytes,
                        sampleCount = previous.sampleCount + 1,
                    )
                }
                dao.putBucket(updated)
            }
            dao.putSample(newSample)
        }
    }

    override fun observeBuckets(fromInclusive: Long, toExclusive: Long): Flow<List<UsageBucketEntity>> {
        if (toExclusive <= fromInclusive) return flowOf(emptyList())
        return dao.observeBuckets(fromInclusive, toExclusive - 1)
    }

    override suspend fun clearAll() {
        db.withTransaction {
            dao.clearBuckets()
            dao.clearSample()
        }
    }
}
