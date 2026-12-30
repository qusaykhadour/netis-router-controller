package com.qusay.netiscontroller.platform

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.qusay.netiscontroller.NetisApplication
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.data.prefs.AppAppearance
import com.qusay.netiscontroller.data.prefs.RouterPreferences
import com.qusay.netiscontroller.domain.devices.KnownDeviceView
import com.qusay.netiscontroller.domain.notifications.DeviceEventNotifier
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/** Posts one local notification for newly seen devices, when permission and user setting allow it. */
@Singleton
class AndroidDeviceNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
    private val prefs: RouterPreferences,
) : DeviceEventNotifier {

    override suspend fun notifyNewDevices(devices: List<KnownDeviceView>) {
        if (devices.isEmpty()) return
        val settings = prefs.settings.first()
        if (!settings.newDeviceNotifications) return
        val channel = NetisApplication.CHANNEL_NEW_DEVICES
        val manager = allowedManager(channel) ?: return

        val resources = notificationResources(settings.appearance)
        val unnamed = resources.getString(R.string.device_unnamed)
        val names = devices.joinToString(", ") { it.displayName ?: unnamed }
        val text = resources.getString(R.string.notification_new_devices_text, names)
        post(manager, channel, NOTIFICATION_ID, resources.getString(R.string.notification_new_devices_title), text)
    }

    internal suspend fun notifyDailyUsage(epochDay: Long, limitMiB: Int) {
        val channel = NetisApplication.CHANNEL_DAILY_USAGE
        val manager = allowedManager(channel) ?: return
        if (!prefs.claimDailyUsageAlert(epochDay, limitMiB)) return
        val resources = notificationResources(prefs.settings.first().appearance)
        post(
            manager, channel, DAILY_USAGE_NOTIFICATION_ID,
            resources.getString(R.string.notification_daily_usage_title),
            resources.getString(R.string.notification_daily_usage_text, limitMiB),
        )
    }

    private fun notificationResources(appearance: AppAppearance): Resources {
        val configuration = context.resources.configuration
        val locale = appearance.resourceLocale(configuration.locales[0])
        return context.createConfigurationContext(Configuration(configuration).apply { setLocale(locale) }).resources
    }

    private fun allowedManager(channel: String): NotificationManager? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return null
        val manager = context.getSystemService(NotificationManager::class.java) ?: return null
        val importance = manager.getNotificationChannel(channel)?.importance ?: return null
        return manager.takeIf { it.areNotificationsEnabled() && importance != NotificationManager.IMPORTANCE_NONE }
    }

    private fun post(manager: NotificationManager, channel: String, id: Int, title: String, text: String) {
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_new_device)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        try {
            manager.notify(id, notification)
        } catch (e: SecurityException) {
            // Permission revoked between the check and notify: ignore, never crash.
        }
    }

    companion object {
        const val NOTIFICATION_ID = 1001
        private const val DAILY_USAGE_NOTIFICATION_ID = 1002
    }
}
