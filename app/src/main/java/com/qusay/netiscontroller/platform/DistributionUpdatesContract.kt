package com.qusay.netiscontroller.platform

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable

internal data class DistributionAppUpdates(
    val hasAppUpdate: Boolean = false,
    @StringRes val settingsBadgeDescriptionRes: Int? = null,
    val settingsContent: (@Composable () -> Unit)? = null,
)
