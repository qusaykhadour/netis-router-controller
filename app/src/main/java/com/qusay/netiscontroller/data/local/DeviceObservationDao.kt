package com.qusay.netiscontroller.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query

@Dao
interface DeviceObservationDao {
    @Insert
    suspend fun insert(obs: DeviceObservationEntity)

    @Query("DELETE FROM device_observations WHERE ts < :cutoff")
    suspend fun deleteOlderThan(cutoff: Long)

    @Query("SELECT * FROM device_observations WHERE mac = :mac ORDER BY ts DESC LIMIT 1")
    suspend fun latest(mac: String): DeviceObservationEntity?

    @Query("DELETE FROM device_observations")
    suspend fun clear()
}
