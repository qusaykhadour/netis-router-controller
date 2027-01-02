package com.qusay.netiscontroller.platform

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import com.qusay.netiscontroller.NetisApplication
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.data.prefs.AppAppearance

internal object NotificationChannels {
    const val CHANNEL_APP_RELEASES = "app_releases"
    private const val LEGACY_CHANNEL_DEVICE_ALERTS = "device_alerts"

    fun localizedResources(context: Context, appearance: AppAppearance): Resources {
        val configuration = context.resources.configuration
        val locale = appearance.resourceLocale(configuration.locales[0])
        return context.createConfigurationContext(Configuration(configuration).apply { setLocale(locale) }).resources
    }

    fun sync(context: Context, appearance: AppAppearance) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val res = localizedResources(context, appearance)

        manager.createNotificationChannel(
            NotificationChannel(
                NetisApplication.CHANNEL_NEW_DEVICES,
                res.getString(R.string.notification_channel_new_devices),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = res.getString(R.string.notification_channel_new_devices_desc)
            },
        )

        manager.createNotificationChannel(
            NotificationChannel(
                NetisApplication.CHANNEL_DAILY_USAGE,
                res.getString(R.string.notification_channel_daily_usage),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = res.getString(R.string.notification_channel_daily_usage_desc)
            },
        )

        syncAppReleaseChannel(manager, res)

        // Remove the unused Phase 1 channel; it only carried monitoring alerts.
        manager.deleteNotificationChannel(LEGACY_CHANNEL_DEVICE_ALERTS)
    }
}
