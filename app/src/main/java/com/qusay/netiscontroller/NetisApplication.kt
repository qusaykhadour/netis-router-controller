package com.qusay.netiscontroller

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.qusay.netiscontroller.platform.MonitoringScheduler
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class NetisApplication : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var monitoringScheduler: MonitoringScheduler

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
        monitoringScheduler.start()
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    private fun createNotificationChannels() {
        val notificationManager = getSystemService(NotificationManager::class.java)

        val newDevicesChannel = NotificationChannel(
            CHANNEL_NEW_DEVICES,
            getString(R.string.notification_channel_new_devices),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = getString(R.string.notification_channel_new_devices_desc)
        }
        notificationManager.createNotificationChannel(newDevicesChannel)

        notificationManager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_DAILY_USAGE,
                getString(R.string.notification_channel_daily_usage),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply { description = getString(R.string.notification_channel_daily_usage_desc) },
        )

        // Remove the unused Phase 1 channel; it only carried monitoring alerts.
        notificationManager.deleteNotificationChannel(LEGACY_CHANNEL_DEVICE_ALERTS)
    }

    companion object {
        const val CHANNEL_NEW_DEVICES = "new_devices"
        const val CHANNEL_DAILY_USAGE = "daily_usage"
        private const val LEGACY_CHANNEL_DEVICE_ALERTS = "device_alerts"
    }
}
