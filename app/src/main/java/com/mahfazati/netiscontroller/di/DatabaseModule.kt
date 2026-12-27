package com.mahfazati.netiscontroller.di

import android.content.Context
import androidx.room.Room
import com.mahfazati.netiscontroller.data.local.AppDatabase
import com.mahfazati.netiscontroller.data.local.BlockHistoryDao
import com.mahfazati.netiscontroller.data.local.DeviceDao
import com.mahfazati.netiscontroller.data.local.LearnModeLogDao
import com.mahfazati.netiscontroller.data.local.UsageHistoryDao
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
            "netis_router_database"
        )
            .fallbackToDestructiveMigration()
            .build()
    }

    @Provides
    fun provideDeviceDao(database: AppDatabase): DeviceDao = database.deviceDao()

    @Provides
    fun provideUsageHistoryDao(database: AppDatabase): UsageHistoryDao = database.usageHistoryDao()

    @Provides
    fun provideBlockHistoryDao(database: AppDatabase): BlockHistoryDao = database.blockHistoryDao()

    @Provides
    fun provideLearnModeLogDao(database: AppDatabase): LearnModeLogDao = database.learnModeLogDao()
}
