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

        val alertsChannel = NotificationChannel(
            CHANNEL_DEVICE_ALERTS,
            "Device Alerts",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Notifications for new devices and blocking actions"
        }

        notificationManager.createNotificationChannel(alertsChannel)
    }

    companion object {
        const val CHANNEL_DEVICE_ALERTS = "device_alerts"
    }
}
