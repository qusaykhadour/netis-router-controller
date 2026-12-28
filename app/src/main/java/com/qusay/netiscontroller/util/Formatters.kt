package com.qusay.netiscontroller.util

import java.util.Locale

object Formatters {

    fun bytesPerSecond(value: Long?): String? {
        if (value == null || value < 0) return null
        if (value < 1024L) return "$value B/s"
        val units = listOf("KB/s", "MB/s", "GB/s")
        var scaled = value.toDouble() / 1024.0
        var index = 0
        while (scaled >= 1024.0 && index < units.lastIndex) {
            scaled /= 1024.0
            index++
        }
        return String.format(Locale.US, "%.1f %s", scaled, units[index])
    }

    fun percent(value: Int?): String? = value?.let { "$it%" }

    fun bytes(value: Long?): String? {
        if (value == null || value < 0) return null
        if (value < 1024L) return "$value B"
        val units = listOf("KB", "MB", "GB", "TB")
        var scaled = value.toDouble() / 1024.0
        var index = 0
        while (scaled >= 1024.0 && index < units.lastIndex) {
            scaled /= 1024.0
            index++
        }
        return String.format(Locale.US, "%.1f %s", scaled, units[index])
    }

    fun uptime(seconds: Long?): String? {
        if (seconds == null || seconds < 0) return null
        val days = seconds / 86_400
        val hours = (seconds % 86_400) / 3_600
        val minutes = (seconds % 3_600) / 60
        val secs = seconds % 60
        return when {
            days > 0 -> "${days}d ${hours}h ${minutes}m"
            hours > 0 -> "${hours}h ${minutes}m"
            minutes > 0 -> "${minutes}m"
            else -> "${secs}s"
        }
    }
}
