package com.qusay.netiscontroller.di

import com.qusay.netiscontroller.domain.notifications.DeviceEventNotifier
import com.qusay.netiscontroller.platform.AndroidDeviceNotifier
import com.qusay.netiscontroller.platform.AppCompatLocaleController
import com.qusay.netiscontroller.platform.PlatformLocaleController
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class DeviceModule {
    @Binds
    @Singleton
    abstract fun bindDeviceEventNotifier(impl: AndroidDeviceNotifier): DeviceEventNotifier

    @Binds
    @Singleton
    abstract fun bindPlatformLocaleController(impl: AppCompatLocaleController): PlatformLocaleController
}
