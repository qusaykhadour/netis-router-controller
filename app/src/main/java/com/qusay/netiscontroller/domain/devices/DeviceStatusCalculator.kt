package com.qusay.netiscontroller.domain.devices

enum class DeviceStatus { ONLINE, OFFLINE, STALE }

object DeviceStatusCalculator {
    const val STALE_AFTER_MS = 24L * 60 * 60 * 1000

    fun status(lastSeenOnline: Long?, lastDeviceSyncAt: Long?, now: Long): DeviceStatus {
        if (lastSeenOnline == null) return DeviceStatus.STALE
        if (now - lastSeenOnline >= STALE_AFTER_MS) return DeviceStatus.STALE
        if (lastDeviceSyncAt == null) return DeviceStatus.OFFLINE
        return if (lastSeenOnline >= lastDeviceSyncAt) DeviceStatus.ONLINE else DeviceStatus.OFFLINE
    }
}
