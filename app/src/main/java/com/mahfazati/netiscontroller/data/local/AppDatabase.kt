package com.mahfazati.netiscontroller.data.local

import androidx.room.*
import kotlinx.coroutines.flow.Flow

// ===== Entities =====
@Entity(tableName = "devices")
data class DeviceEntity(
    @PrimaryKey val mac: String,
    val customName: String?,
    val category: String?,
    val firstSeen: Long,
    val lastSeen: Long,
    val isBlocked: Boolean
)

@Entity(tableName = "usage_history")
data class UsageHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    val downloadBytes: Long,
    val uploadBytes: Long,
    val totalBytes: Long
)

@Entity(tableName = "block_history")
data class BlockHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mac: String,
    val action: String, // "block" or "unblock"
    val timestamp: Long,
    val success: Boolean
)

@Entity(tableName = "learn_mode_logs")
data class LearnModeLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    val method: String,
    val url: String,
    val requestBody: String?,
    val responseCode: Int,
    val responseBody: String?,
    val isHighlighted: Boolean
)

// ===== DAOs =====
@Dao
interface DeviceDao {
    @Query("SELECT * FROM devices ORDER BY lastSeen DESC")
    fun getAllDevices(): Flow<List<DeviceEntity>>

    @Query("SELECT * FROM devices WHERE mac = :mac")
    suspend fun getDevice(mac: String): DeviceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDevice(device: DeviceEntity)

    @Update
    suspend fun updateDevice(device: DeviceEntity)

    @Query("UPDATE devices SET customName = :name, category = :category WHERE mac = :mac")
    suspend fun updateDeviceMetadata(mac: String, name: String?, category: String?)

    @Query("UPDATE devices SET isBlocked = :blocked, lastSeen = :timestamp WHERE mac = :mac")
    suspend fun updateBlockStatus(mac: String, blocked: Boolean, timestamp: Long)
}

@Dao
interface UsageHistoryDao {
    @Query("SELECT * FROM usage_history ORDER BY timestamp DESC LIMIT :limit")
    fun getRecentUsage(limit: Int): Flow<List<UsageHistoryEntity>>

    @Query("SELECT * FROM usage_history WHERE timestamp BETWEEN :start AND :end ORDER BY timestamp ASC")
    suspend fun getUsageByRange(start: Long, end: Long): List<UsageHistoryEntity>

    @Insert
    suspend fun insertUsage(usage: UsageHistoryEntity)

    @Query("DELETE FROM usage_history")
    suspend fun clearAll()
}

@Dao
interface BlockHistoryDao {
    @Query("SELECT * FROM block_history ORDER BY timestamp DESC LIMIT 100")
    fun getRecentHistory(): Flow<List<BlockHistoryEntity>>

    @Insert
    suspend fun insertHistory(history: BlockHistoryEntity)

    @Query("DELETE FROM block_history")
    suspend fun clearAll()
}

@Dao
interface LearnModeLogDao {
    @Query("SELECT * FROM learn_mode_logs ORDER BY timestamp DESC LIMIT 500")
    fun getAllLogs(): Flow<List<LearnModeLogEntity>>

    @Query("SELECT * FROM learn_mode_logs WHERE isHighlighted = 1 ORDER BY timestamp DESC")
    fun getHighlightedLogs(): Flow<List<LearnModeLogEntity>>

    @Insert
    suspend fun insertLog(log: LearnModeLogEntity)

    @Query("DELETE FROM learn_mode_logs")
    suspend fun clearAll()
}

@Database(
    entities = [
        DeviceEntity::class,
        UsageHistoryEntity::class,
        BlockHistoryEntity::class,
        LearnModeLogEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun deviceDao(): DeviceDao
    abstract fun usageHistoryDao(): UsageHistoryDao
    abstract fun blockHistoryDao(): BlockHistoryDao
    abstract fun learnModeLogDao(): LearnModeLogDao
}
