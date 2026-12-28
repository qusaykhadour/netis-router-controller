package com.qusay.netiscontroller.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface OperationDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: OperationHistoryEntity): Long

    @Query("SELECT * FROM operation_history ORDER BY requestedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<OperationHistoryEntity>>

    @Query("SELECT * FROM operation_history ORDER BY requestedAt ASC")
    suspend fun getAll(): List<OperationHistoryEntity>

    @Query("DELETE FROM operation_history")
    suspend fun clear()
}
