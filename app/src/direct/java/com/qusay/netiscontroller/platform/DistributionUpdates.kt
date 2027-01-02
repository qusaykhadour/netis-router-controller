package com.qusay.netiscontroller.platform

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.ui.screens.settings.AppUpdateSettings
import com.qusay.netiscontroller.ui.screens.settings.AppUpdateViewModel

@Composable
internal fun rememberDistributionAppUpdates(): DistributionAppUpdates {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val updates: AppUpdateViewModel = hiltViewModel()
    val availableUpdate by updates.release.collectAsStateWithLifecycle()

    LaunchedEffect(updates, lifecycleOwner, context.applicationContext) {
        scheduleAppUpdateChecks(context.applicationContext)
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { updates.checkOnOpen() }
    }

    return DistributionAppUpdates(
        hasAppUpdate = availableUpdate != null,
        settingsBadgeDescriptionRes = R.string.app_update_settings_badge,
        settingsContent = { AppUpdateSettings(updates) },
    )
}

internal fun syncAppReleaseChannel(manager: NotificationManager, res: Resources) {
    manager.createNotificationChannel(
        NotificationChannel(
            NotificationChannels.CHANNEL_APP_RELEASES,
            res.getString(R.string.app_update_channel),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = res.getString(R.string.app_update_channel_description)
        },
    )
}
