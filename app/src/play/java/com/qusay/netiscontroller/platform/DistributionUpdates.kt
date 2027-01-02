package com.qusay.netiscontroller.platform

import android.app.NotificationManager
import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.work.WorkManager

private const val LEGACY_SELF_UPDATE_WORK = "public_app_release_check"

@Composable
internal fun rememberDistributionAppUpdates(): DistributionAppUpdates {
    val context = LocalContext.current.applicationContext
    LaunchedEffect(context) {
        // Cancel any periodic self-update work left over if a user migrated from the direct flavor.
        runCatching { WorkManager.getInstance(context).cancelUniqueWork(LEGACY_SELF_UPDATE_WORK) }
    }
    return DistributionAppUpdates()
}

internal fun syncAppReleaseChannel(manager: NotificationManager, res: Resources) {
    // Google Play handles app updates; remove any legacy app_releases channel if present.
    manager.deleteNotificationChannel(NotificationChannels.CHANNEL_APP_RELEASES)
}
