package com.qusay.netiscontroller.domain.net

import org.junit.Assert.assertEquals
import org.junit.Test

class PollingPolicyTest {

    @Test
    fun `backoff doubles from two seconds and caps at sixty seconds`() {
        assertEquals(2_000L, PollingPolicy.nextBackoffMs(0))
        assertEquals(2_000L, PollingPolicy.nextBackoffMs(1))
        assertEquals(4_000L, PollingPolicy.nextBackoffMs(2))
        assertEquals(8_000L, PollingPolicy.nextBackoffMs(3))
        assertEquals(16_000L, PollingPolicy.nextBackoffMs(4))
        assertEquals(32_000L, PollingPolicy.nextBackoffMs(5))
        assertEquals(60_000L, PollingPolicy.nextBackoffMs(6))
        assertEquals(60_000L, PollingPolicy.nextBackoffMs(10))
    }
}
