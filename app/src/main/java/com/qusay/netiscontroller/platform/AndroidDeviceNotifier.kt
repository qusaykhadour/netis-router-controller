package com.qusay.netiscontroller.platform

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.qusay.netiscontroller.NetisApplication
import com.qusay.netiscontroller.R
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
        if (!prefs.settings.first().newDeviceNotifications) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(NetisApplication.CHANNEL_NEW_DEVICES) == null) return

        val unnamed = context.getString(R.string.device_unnamed)
        val names = devices.joinToString(", ") { it.displayName ?: unnamed }
        val text = context.getString(R.string.notification_new_devices_text, names)
        val notification = NotificationCompat.Builder(context, NetisApplication.CHANNEL_NEW_DEVICES)
            .setSmallIcon(R.drawable.ic_stat_new_device)
            .setContentTitle(context.getString(R.string.notification_new_devices_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        try {
            manager.notify(NOTIFICATION_ID, notification)
        } catch (e: SecurityException) {
            // Permission revoked between the check and notify: ignore, never crash.
        }
    }

    companion object {
        const val NOTIFICATION_ID = 1001
    }
}
