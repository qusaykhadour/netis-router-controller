package com.qusay.netiscontroller.domain.wifi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WifiEnumsTest {

    @Test
    fun `security maps only verified wire values`() {
        assertEquals(WifiSecurity.OPEN, WifiEnums.security(0))
        assertEquals(WifiSecurity.WPA_PSK, WifiEnums.security(2))
        assertEquals(WifiSecurity.WPA2_PSK, WifiEnums.security(4))
        assertEquals(WifiSecurity.WPA_WPA2_PSK, WifiEnums.security(6))
        assertNull(WifiEnums.security(null))
        assertNull(WifiEnums.security(1))
        assertNull(WifiEnums.security(3))
        assertNull(WifiEnums.security(5))
        assertNull(WifiEnums.security(16))
    }

    @Test
    fun `mode maps only verified wire values`() {
        assertEquals(WifiMode.B, WifiEnums.mode(1))
        assertEquals(WifiMode.G, WifiEnums.mode(2))
        assertEquals(WifiMode.N, WifiEnums.mode(8))
        assertEquals(WifiMode.BG, WifiEnums.mode(3))
        assertEquals(WifiMode.GN, WifiEnums.mode(10))
        assertEquals(WifiMode.BGN, WifiEnums.mode(11))
        assertNull(WifiEnums.mode(0))
        assertNull(WifiEnums.mode(4))
        assertNull(WifiEnums.mode(20))
        assertNull(WifiEnums.mode(null))
    }

    @Test
    fun `width maps 0 to 20MHz and 1 to 40MHz`() {
        assertEquals(WifiWidth.M20, WifiEnums.width(0))
        assertEquals(WifiWidth.M40, WifiEnums.width(1))
        assertNull(WifiEnums.width(2))
        assertNull(WifiEnums.width(-1))
        assertNull(WifiEnums.width(null))
    }

    @Test
    fun `channel maps 0 to Auto and 1 to 13 to Fixed`() {
        assertEquals(ChannelOption.Auto, WifiEnums.channel(0))
        for (channel in 1..13) {
            assertEquals(ChannelOption.Fixed(channel), WifiEnums.channel(channel))
        }
        assertNull(WifiEnums.channel(14))
        assertNull(WifiEnums.channel(-1))
        assertNull(WifiEnums.channel(null))
        assertNull(WifiEnums.channel(100))
    }
}
