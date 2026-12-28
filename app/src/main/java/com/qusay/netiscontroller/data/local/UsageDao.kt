package com.qusay.netiscontroller.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface UsageDao {
    @Query("SELECT * FROM usage_samples WHERE id = 1")
    suspend fun sample(): UsageSampleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putSample(s: UsageSampleEntity)

    @Query("DELETE FROM usage_samples")
    suspend fun clearSample()

    @Query("SELECT * FROM usage_buckets WHERE bucketStart = :start")
    suspend fun bucket(start: Long): UsageBucketEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putBucket(b: UsageBucketEntity)

    @Query("SELECT * FROM usage_buckets WHERE bucketStart BETWEEN :from AND :to ORDER BY bucketStart ASC")
    fun observeBuckets(from: Long, to: Long): Flow<List<UsageBucketEntity>>

    @Query("SELECT * FROM usage_buckets ORDER BY bucketStart ASC")
    suspend fun allBuckets(): List<UsageBucketEntity>

    @Query("DELETE FROM usage_buckets")
    suspend fun clearBuckets()
}
