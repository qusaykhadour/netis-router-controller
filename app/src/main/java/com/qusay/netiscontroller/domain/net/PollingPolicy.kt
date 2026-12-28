package com.qusay.netiscontroller.domain.net

object PollingPolicy {
    const val TICK_MS = 5_000L
    const val INFO_MS = 30_000L
    const val WLAN_MS = 15_000L
    const val FILTER_MS = 15_000L
    const val SETTINGS_MS = 60_000L
    const val BACKOFF_MIN_MS = 2_000L
    const val BACKOFF_MAX_MS = 60_000L

    fun nextBackoffMs(consecutiveFailures: Int): Long {
        if (consecutiveFailures <= 1) return BACKOFF_MIN_MS
        var value = BACKOFF_MIN_MS
        repeat(consecutiveFailures - 1) {
            value *= 2
            if (value >= BACKOFF_MAX_MS) return BACKOFF_MAX_MS
        }
        return value.coerceAtMost(BACKOFF_MAX_MS)
    }
}
