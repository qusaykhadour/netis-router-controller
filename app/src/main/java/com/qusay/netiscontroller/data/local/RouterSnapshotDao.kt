package com.qusay.netiscontroller.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface RouterSnapshotDao {
    @Query("SELECT * FROM router_snapshots WHERE `key` = :key")
    suspend fun get(key: String): RouterSnapshotEntity?

    @Query("SELECT * FROM router_snapshots WHERE `key` = :key")
    fun observe(key: String): Flow<RouterSnapshotEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(entity: RouterSnapshotEntity)

    @Query("DELETE FROM router_snapshots")
    suspend fun clear()
}
