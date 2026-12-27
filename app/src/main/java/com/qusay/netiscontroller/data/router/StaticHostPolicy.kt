package com.qusay.netiscontroller.data.router

import java.net.Inet6Address
import java.net.InetAddress

/**
 * Host policy for router HTTP access.
 *
 * Only numeric IP literals in private, loopback, link-local or CGNAT ranges are allowed.
 * Never resolves DNS. Policy is enforced before every request is built.
 */
object StaticHostPolicy {

    fun isAllowedHost(host: String): Boolean {
        val normalized = normalizeHost(host) ?: return false
        return if (normalized.contains(':')) isAllowedIpv6(normalized) else isAllowedIpv4(normalized)
    }

    /**
     * Returns a canonical numeric IP literal (IPv4 or IPv6), or null when [raw] is not a
     * pure numeric literal (schemes, paths, ports, zone ids and domain names are rejected).
     */
    fun normalizeHost(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.contains(':')) {
            if (trimmed.count { it == ':' } < 2) return null
            if (!trimmed.all { it in "0123456789abcdefABCDEF:." }) return null
            return try {
                val addr = InetAddress.getByName(trimmed)
                if (addr is Inet6Address) canonicalIpv6(addr.address) else null
            } catch (e: Exception) {
                null
            }
        }
        return normalizeIpv4(trimmed)
    }

    private fun normalizeIpv4(raw: String): String? {
        val parts = raw.split('.')
        if (parts.size != 4) return null
        val octets = IntArray(4) { i ->
            val part = parts[i]
            if (part.isEmpty() || part.length > 3 || !part.all { it in '0'..'9' }) return null
            val value = part.toInt()
            if (value !in 0..255) return null
            value
        }
        return octets.joinToString(".")
    }

    private fun isAllowedIpv4(host: String): Boolean {
        val parts = host.split('.').map { it.toInt() }
        if (parts.size != 4) return false
        val (a, b) = parts
        return when (a) {
            10 -> true
            172 -> b in 16..31
            192 -> b == 168
            169 -> b == 254
            100 -> b in 64..127
            127 -> true
            else -> false
        }
    }

    private fun isAllowedIpv6(host: String): Boolean {
        val addr = try {
            InetAddress.getByName(host)
        } catch (e: Exception) {
            return false
        }
        if (addr !is Inet6Address) return false
        val bytes = addr.address
        if (bytes.size != 16) return false
        // ::1 loopback
        if (bytes.sliceArray(0 until 15).all { it == 0.toByte() } && bytes[15] == 1.toByte()) return true
        val b0 = bytes[0].toInt() and 0xff
        val b1 = bytes[1].toInt() and 0xff
        // fc00::/7 unique local
        if ((b0 and 0xfe) == 0xfc) return true
        // fe80::/10 link-local
        if (b0 == 0xfe && (b1 and 0xc0) == 0x80) return true
        return false
    }

    private fun canonicalIpv6(bytes: ByteArray): String {
        val groups = IntArray(8) { i ->
            ((bytes[i * 2].toInt() and 0xff) shl 8) or (bytes[i * 2 + 1].toInt() and 0xff)
        }
        var bestStart = -1
        var bestLen = 0
        var runStart = -1
        for (i in 0..8) {
            if (i < 8 && groups[i] == 0) {
                if (runStart < 0) runStart = i
            } else {
                if (runStart >= 0) {
                    val len = i - runStart
                    if (len > bestLen) {
                        bestStart = runStart
                        bestLen = len
                    }
                    runStart = -1
                }
            }
        }
        if (bestLen < 2) return groups.joinToString(":") { Integer.toHexString(it) }
        val prefix = (0 until bestStart).joinToString(":") { Integer.toHexString(groups[it]) }
        val suffix = (bestStart + bestLen until 8).joinToString(":") { Integer.toHexString(groups[it]) }
        return "$prefix::$suffix"
    }
}
