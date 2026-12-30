package com.qusay.netiscontroller.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import com.qusay.netiscontroller.R

@Composable
internal fun dataSizeLabel(bytes: Long?, perSecond: Boolean = false): String? {
    if (bytes == null || bytes < 0) return null
    if (bytes < 1024L) {
        return stringResource(if (perSecond) R.string.value_byte_rate else R.string.value_byte_count, bytes)
    }
    val units = stringArrayResource(if (perSecond) R.array.units_scaled_byte_rates else R.array.units_scaled_bytes)
    var size = bytes / 1024.0
    var unit = 0
    while (size >= 1024.0 && unit < units.lastIndex) {
        size /= 1024.0
        unit++
    }
    return stringResource(R.string.value_scaled_measure, size, units[unit])
}

@Composable
internal fun uptimeLabel(seconds: Long?, compact: Boolean = false): String? {
    if (seconds == null || seconds < 0) return null
    val days = seconds / 86_400
    val hours = seconds / 3_600 % 24
    val minutes = seconds / 60 % 60
    return when {
        compact -> stringResource(R.string.value_uptime_compact, days, hours, minutes)
        days > 0 -> stringResource(R.string.value_uptime_days, days, hours, minutes)
        hours > 0 -> stringResource(R.string.value_uptime_hours, hours, minutes)
        minutes > 0 -> stringResource(R.string.value_uptime_minutes, minutes)
        else -> stringResource(R.string.value_uptime_seconds, seconds % 60)
    }
}

@Composable
internal fun percentLabel(value: Int?): String? = value?.let { stringResource(R.string.value_percent_integer, it) }
