package com.qusay.netiscontroller.data.router

import com.qusay.netiscontroller.data.security.RouterCredentialTarget
import java.security.MessageDigest

private val wanMacPattern = Regex("(?:[0-9a-f]{2}:){5}[0-9a-f]{2}")

internal fun routerCredentialTarget(
    endpoint: RouterCandidate?,
    identity: RouterIdentity,
    rawMac: String?,
    capabilities: RouterCapabilityRegistry = RouterCapabilityRegistry.Default,
): RouterCredentialTarget? {
    if (endpoint == null || !capabilities.isRecognizedModel(identity) || identity.passwdRaw != "1") return null
    val mac = rawMac?.trim()?.lowercase()?.takeIf(wanMacPattern::matches) ?: return null
    if (mac == "00:00:00:00:00:00" || mac == "02:00:00:00:00:00" || mac.take(2).toInt(16) % 2 != 0) return null
    return RouterCredentialTarget(endpoint.host, endpoint.port, mac)
}

internal fun DiscoveredRouter.passwordManagerId(): String? =
    routerCredentialTarget(candidate, base.identity, base.wanMac)?.passwordManagerId()

/** Private IPs are reusable, so namespace credentials by router without exposing its raw MAC. */
internal fun RouterCredentialTarget.passwordManagerId(): String {
    val fingerprint = MessageDigest.getInstance("SHA-256").digest("netis-password-manager-v1|$host|$port|$wanMac".toByteArray())
        .take(12).joinToString("") { "%02x".format(it) }
    return "admin@$host/$fingerprint"
}
