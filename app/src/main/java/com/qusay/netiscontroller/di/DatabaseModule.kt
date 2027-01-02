package com.qusay.netiscontroller.di

import android.content.Context
import androidx.room.Room
import com.qusay.netiscontroller.data.local.AppDatabase
import com.qusay.netiscontroller.data.local.DeviceDao
import com.qusay.netiscontroller.data.local.DeviceObservationDao
import com.qusay.netiscontroller.data.local.MIGRATION_1_2
import com.qusay.netiscontroller.data.local.MIGRATION_2_3
import com.qusay.netiscontroller.data.local.OperationDao
import com.qusay.netiscontroller.data.local.RouterSnapshotDao
import com.qusay.netiscontroller.data.local.ScheduledUnblockDao
import com.qusay.netiscontroller.data.local.UsageDao
import com.qusay.netiscontroller.data.repository.RoomUsageStore
import com.qusay.netiscontroller.data.repository.UsageStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase {
        return Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            "netis_router_database",
        )
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
            .build()
    }

    @Provides
    fun provideRouterSnapshotDao(database: AppDatabase): RouterSnapshotDao = database.routerSnapshotDao()

    @Provides
    fun provideDeviceDao(database: AppDatabase): DeviceDao = database.deviceDao()

    @Provides
    fun provideDeviceObservationDao(database: AppDatabase): DeviceObservationDao = database.deviceObservationDao()

    @Provides
    fun provideUsageDao(database: AppDatabase): UsageDao = database.usageDao()

    @Provides
    @Singleton
    fun provideUsageStore(database: AppDatabase, usageDao: UsageDao): UsageStore =
        RoomUsageStore(database, usageDao)

    @Provides
    fun provideOperationDao(database: AppDatabase): OperationDao = database.operationDao()

    @Provides
    fun provideScheduledUnblockDao(database: AppDatabase): ScheduledUnblockDao = database.scheduledUnblockDao()
}
