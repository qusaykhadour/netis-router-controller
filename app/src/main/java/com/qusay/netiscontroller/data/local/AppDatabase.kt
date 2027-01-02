package com.qusay.netiscontroller.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        RouterSnapshotEntity::class,
        DeviceEntity::class,
        DeviceObservationEntity::class,
        UsageSampleEntity::class,
        UsageBucketEntity::class,
        OperationHistoryEntity::class,
        ScheduledUnblockEntity::class,
    ],
    version = MIGRATION_2_3_VERSION,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun routerSnapshotDao(): RouterSnapshotDao
    abstract fun deviceDao(): DeviceDao
    abstract fun deviceObservationDao(): DeviceObservationDao
    abstract fun usageDao(): UsageDao
    abstract fun operationDao(): OperationDao
    abstract fun scheduledUnblockDao(): ScheduledUnblockDao
}
