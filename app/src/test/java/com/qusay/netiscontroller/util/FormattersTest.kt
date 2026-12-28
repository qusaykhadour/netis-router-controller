package com.qusay.netiscontroller.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FormattersTest {

    @Test
    fun `bytesPerSecond formats binary units`() {
        assertNull(Formatters.bytesPerSecond(null))
        assertEquals("0 B/s", Formatters.bytesPerSecond(0))
        assertEquals("1.5 KB/s", Formatters.bytesPerSecond(1536))
        assertEquals("302.7 KB/s", Formatters.bytesPerSecond(310000))
        assertEquals("1.5 MB/s", Formatters.bytesPerSecond(1572864))
    }

    @Test
    fun `bytes formats binary units and keeps null distinct from zero`() {
        assertNull(Formatters.bytes(null))
        assertNull(Formatters.bytes(-1))
        assertEquals("0 B", Formatters.bytes(0))
        assertEquals("512 B", Formatters.bytes(512))
        assertEquals("1.5 KB", Formatters.bytes(1536))
        assertEquals("2.0 KB", Formatters.bytes(2048))
        assertEquals("1.5 MB", Formatters.bytes(1572864))
        assertEquals("1.0 GB", Formatters.bytes(1073741824))
    }

    @Test
    fun `percent formats integer value`() {
        assertEquals("14%", Formatters.percent(14))
        assertNull(Formatters.percent(null))
    }

    @Test
    fun `uptime formats days hours minutes`() {
        assertEquals("4d 12h 55m", Formatters.uptime(392114))
        assertEquals("2h 5m", Formatters.uptime(7500))
        assertEquals("5m", Formatters.uptime(300))
        assertEquals("30s", Formatters.uptime(30))
        assertNull(Formatters.uptime(null))
    }
}
