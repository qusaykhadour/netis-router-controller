package com.qusay.netiscontroller.platform

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.data.internet.PublicRelease
import com.qusay.netiscontroller.data.prefs.RouterPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import javax.inject.Inject

internal fun appReleaseBrowserIntent(release: PublicRelease): Intent = Intent(Intent.ACTION_VIEW, Uri.parse(release.pageUrl)).apply {
    addCategory(Intent.CATEGORY_BROWSABLE)
    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    // Select a generic web browser instead of the GitHub app's host-specific app link.
    selector = Intent(Intent.ACTION_VIEW, Uri.parse("https:")).addCategory(Intent.CATEGORY_BROWSABLE)
}

internal fun hasUpdateNotificationPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

internal class AppUpdateNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
    private val prefs: RouterPreferences,
) {
    suspend fun post(release: PublicRelease): Boolean {
        if (!hasUpdateNotificationPermission(context)) return false
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        if (!manager.areNotificationsEnabled()) return false
        val configuration = context.resources.configuration
        val locale = prefs.settings.first().appearance.resourceLocale(configuration.locales[0])
        val res = context.createConfigurationContext(Configuration(configuration).apply { setLocale(locale) }).resources
        manager.createNotificationChannel(NotificationChannel(CHANNEL, res.getString(R.string.app_update_channel),
            NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = res.getString(R.string.app_update_channel_description)
        })
        if (manager.getNotificationChannel(CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE) return false

        val browser = PendingIntent.getActivity(context, NOTIFICATION_ID, appReleaseBrowserIntent(release),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val description = res.getString(R.string.app_update_notification_body, release.tag)
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_app_update)
            .setContentTitle(res.getString(R.string.app_update_notification_title))
            .setContentText(description)
            .setStyle(NotificationCompat.BigTextStyle().bigText(description))
            .setContentIntent(browser)
            .setAutoCancel(true)
            .build()
        return try {
            manager.notify(NOTIFICATION_ID, notification)
            true
        } catch (_: SecurityException) {
            false // Permission revoked between checking and posting.
        }
    }

    fun dismiss() { context.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID) }

    private companion object {
        const val CHANNEL = "app_releases"
        const val NOTIFICATION_ID = 1003
    }
}
