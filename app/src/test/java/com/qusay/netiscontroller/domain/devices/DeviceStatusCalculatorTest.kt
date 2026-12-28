package com.qusay.netiscontroller.domain.devices

import org.junit.Assert.assertEquals
import org.junit.Test

class DeviceStatusCalculatorTest {

    private val dayMs = 24L * 60 * 60 * 1000
    private val now = 1_700_000_000_000L

    @Test
    fun `seen at last sync and recent is online`() {
        assertEquals(
            DeviceStatus.ONLINE,
            DeviceStatusCalculator.status(lastSeenOnline = now - 1_000L, lastDeviceSyncAt = now - 1_000L, now = now),
        )
    }

    @Test
    fun `newer sync than last seen is offline`() {
        assertEquals(
            DeviceStatus.OFFLINE,
            DeviceStatusCalculator.status(lastSeenOnline = now - 5_000L, lastDeviceSyncAt = now, now = now),
        )
    }

    @Test
    fun `older than 24 hours is stale even if it was present at last sync`() {
        assertEquals(
            DeviceStatus.STALE,
            DeviceStatusCalculator.status(lastSeenOnline = now - dayMs, lastDeviceSyncAt = now - dayMs, now = now),
        )
        assertEquals(
            DeviceStatus.STALE,
            DeviceStatusCalculator.status(lastSeenOnline = now - dayMs - 1, lastDeviceSyncAt = now, now = now),
        )
    }

    @Test
    fun `null last seen online is stale`() {
        assertEquals(
            DeviceStatus.STALE,
            DeviceStatusCalculator.status(lastSeenOnline = null, lastDeviceSyncAt = now, now = now),
        )
    }

    @Test
    fun `null last sync with recent appearance is offline`() {
        assertEquals(
            DeviceStatus.OFFLINE,
            DeviceStatusCalculator.status(lastSeenOnline = now - 1_000L, lastDeviceSyncAt = null, now = now),
        )
    }

    @Test
    fun `boundaries 23h59m59s and exactly 24h`() {
        val justUnder = dayMs - 1_000L
        assertEquals(
            DeviceStatus.ONLINE,
            DeviceStatusCalculator.status(
                lastSeenOnline = now - justUnder,
                lastDeviceSyncAt = now - justUnder,
                now = now,
            ),
        )
        assertEquals(
            DeviceStatus.STALE,
            DeviceStatusCalculator.status(
                lastSeenOnline = now - dayMs,
                lastDeviceSyncAt = now - dayMs,
                now = now,
            ),
        )
    }

    @Test
    fun `device seen in latest sync stays online without time moving`() {
        assertEquals(
            DeviceStatus.ONLINE,
            DeviceStatusCalculator.status(lastSeenOnline = now, lastDeviceSyncAt = now, now = now),
        )
    }
}
