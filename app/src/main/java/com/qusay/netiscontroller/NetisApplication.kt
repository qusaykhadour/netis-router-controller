package com.qusay.netiscontroller

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class NetisApplication : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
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

        // Remove the unused Phase 1 channel; it only carried monitoring alerts.
        notificationManager.deleteNotificationChannel(LEGACY_CHANNEL_DEVICE_ALERTS)
    }

    companion object {
        const val CHANNEL_NEW_DEVICES = "new_devices"
        private const val LEGACY_CHANNEL_DEVICE_ALERTS = "device_alerts"
    }
}
