package com.qusay.netiscontroller.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface DeviceDao {
    // The observation and snapshot DAOs share this DAO's AppDatabase.
    @Transaction
    suspend fun writeDeviceState(block: suspend () -> Unit) {
        block()
    }

    @Query("SELECT * FROM devices ORDER BY LOWER(COALESCE(customName, lastHostname, mac)) ASC")
    fun observeAll(): Flow<List<DeviceEntity>>

    @Query("SELECT * FROM devices WHERE mac = :mac")
    suspend fun get(mac: String): DeviceEntity?

    @Query("SELECT * FROM devices WHERE mac = :mac")
    fun observe(mac: String): Flow<DeviceEntity?>

    @Query("SELECT mac FROM devices")
    suspend fun allMacs(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(device: DeviceEntity)

    @Query("UPDATE devices SET customName = :name, category = :category, icon = :icon WHERE mac = :mac")
    suspend fun updateMetadata(mac: String, name: String?, category: String?, icon: String?)

    @Query("DELETE FROM devices")
    suspend fun clear()
}
