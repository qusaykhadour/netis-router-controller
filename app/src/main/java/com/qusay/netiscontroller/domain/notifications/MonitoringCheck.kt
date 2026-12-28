package com.qusay.netiscontroller.domain.notifications

import com.qusay.netiscontroller.data.prefs.AppSettings
import com.qusay.netiscontroller.domain.usage.UsageSummary

internal suspend fun runMonitoringCheck(
    settings: AppSettings,
    loggedIn: Boolean,
    refreshDevices: suspend () -> Unit,
    checkDailyUsage: suspend (Int) -> Unit,
) {
    if (!settings.backgroundMonitoring || !loggedIn) return
    if (settings.newDeviceNotifications) refreshDevices()
    settings.dailyUsageLimitMiB?.takeIf { it > 0 }?.let { checkDailyUsage(it) }
}

internal fun reachedDailyUsageLimit(summary: UsageSummary, limitMiB: Int): Boolean =
    limitMiB > 0 && summary.secondsCovered > 0 && summary.estimatedBytes >= limitMiB * 1_048_576L

internal fun parseDailyUsageLimit(value: String): Int? {
    val ascii = value.trim().map { char -> char.digitToIntOrNull() ?: return null }.joinToString("")
    return ascii.toIntOrNull()?.takeIf { it > 0 }
}
