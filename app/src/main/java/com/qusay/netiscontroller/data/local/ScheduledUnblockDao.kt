package com.qusay.netiscontroller.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ScheduledUnblockDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(row: ScheduledUnblockEntity)

    @Query("SELECT * FROM scheduled_unblocks WHERE mac = :mac")
    suspend fun get(mac: String): ScheduledUnblockEntity?

    @Query("DELETE FROM scheduled_unblocks WHERE mac = :mac")
    suspend fun delete(mac: String)

    @Query("SELECT * FROM scheduled_unblocks ORDER BY fireAt ASC")
    fun observeAll(): Flow<List<ScheduledUnblockEntity>>

    @Query("SELECT * FROM scheduled_unblocks WHERE state = 'pending' ORDER BY fireAt ASC")
    suspend fun pending(): List<ScheduledUnblockEntity>

    @Query("DELETE FROM scheduled_unblocks")
    suspend fun clear()
}
