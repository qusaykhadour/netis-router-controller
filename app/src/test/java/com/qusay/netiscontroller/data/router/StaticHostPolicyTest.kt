package com.qusay.netiscontroller.data.router

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StaticHostPolicyTest {

    @Test
    fun `allows private loopback link-local and cgnat ipv4 hosts`() {
        val allowed = listOf(
            "10.0.0.1",
            "172.16.0.1",
            "172.31.255.254",
            "192.168.1.1",
            "169.254.1.1",
            "100.64.0.1",
            "100.127.255.254",
            "127.0.0.1",
        )
        allowed.forEach { host ->
            assertTrue("expected allowed: $host", StaticHostPolicy.isAllowedHost(host))
        }
    }

    @Test
    fun `allows loopback ula and link-local ipv6 hosts`() {
        val allowed = listOf("::1", "fc00::1", "fd12::1", "fe80::1")
        allowed.forEach { host ->
            assertTrue("expected allowed: $host", StaticHostPolicy.isAllowedHost(host))
        }
    }

    @Test
    fun `rejects public hosts and non literal inputs`() {
        val rejected = listOf(
            "8.8.8.8",
            "172.32.0.1",
            "100.128.0.1",
            "192.169.1.1",
            "1.1.1.1",
            "evil.com",
            "192.168.1.1.evil.com",
            "",
            "http://192.168.1.1",
            "192.168.1.1:80",
            "192.168.1.1/24",
            "fd12::1%eth0",
        )
        rejected.forEach { host ->
            assertFalse("expected rejected: $host", StaticHostPolicy.isAllowedHost(host))
        }
    }

    @Test
    fun `normalizeHost trims and normalizes ipv4`() {
        assertEquals("192.168.1.1", StaticHostPolicy.normalizeHost(" 192.168.1.1 "))
        assertEquals("10.0.0.1", StaticHostPolicy.normalizeHost("10.0.0.1"))
        assertEquals("192.168.1.1", StaticHostPolicy.normalizeHost("192.168.001.001"))
    }

    @Test
    fun `normalizeHost accepts ipv6 literal and rejects domains and malformed input`() {
        assertEquals("::1", StaticHostPolicy.normalizeHost("::1"))
        assertEquals("fe80::1", StaticHostPolicy.normalizeHost(" FE80::1 "))
        assertNull(StaticHostPolicy.normalizeHost("evil.com"))
        assertNull(StaticHostPolicy.normalizeHost("192.168.1.1.evil.com"))
        assertNull(StaticHostPolicy.normalizeHost(""))
        assertNull(StaticHostPolicy.normalizeHost("http://192.168.1.1"))
        assertNull(StaticHostPolicy.normalizeHost("192.168.1.1:80"))
        assertNull(StaticHostPolicy.normalizeHost("192.168.1.1/24"))
        assertNull(StaticHostPolicy.normalizeHost("999.1.1.1"))
    }

    @Test
    fun `does not treat ipv4 mapped ipv6 public address as allowed`() {
        // ::ffff:8.8.8.8 is a public IPv4 address in IPv6 form.
        assertFalse(StaticHostPolicy.isAllowedHost("::ffff:8.8.8.8"))
    }
}
