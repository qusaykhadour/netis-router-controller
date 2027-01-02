package com.qusay.netiscontroller.data.router

import javax.inject.Inject
import javax.inject.Singleton

/**
 * Immutable capability declaration for a verified router (vendor, model, firmware).
 * Unknown vendors, models, or firmware versions resolve to [ReadOnly], keeping all write paths disabled.
 */
data class RouterCapabilityProfile(
    val vendor: String,
    val model: String,
    val firmwareVersions: Set<String>,
    val supportsWifiWrite: Boolean,
    val supportsGuestWifiWrite: Boolean,
    val supportsMacFilterWrite: Boolean,
    val supportsQosWrite: Boolean,
    val supportsToolsWrite: Boolean,
    val supportsNetworkWrite: Boolean,
    val expectedWlanNum: Int,
    val guestSlotOffset: Int,
    val rebootSeconds: Int,
) {
    val allowsAnyWrite: Boolean
        get() = supportsWifiWrite ||
            supportsGuestWifiWrite ||
            supportsMacFilterWrite ||
            supportsQosWrite ||
            supportsToolsWrite ||
            supportsNetworkWrite

    fun matchesModel(identity: RouterIdentity): Boolean =
        identity.vender == vendor && identity.model == model

    fun matchesIdentity(identity: RouterIdentity): Boolean =
        matchesModel(identity) && identity.version != null && identity.version in firmwareVersions

    fun guestSlotIndex(radioIndex: Int?): Int? =
        if (guestSlotOffset <= 0) null else radioIndex?.takeIf { it in 0..1 }?.plus(guestSlotOffset)

    companion object {
        val ReadOnly = RouterCapabilityProfile(
            vendor = "",
            model = "",
            firmwareVersions = emptySet(),
            supportsWifiWrite = false,
            supportsGuestWifiWrite = false,
            supportsMacFilterWrite = false,
            supportsQosWrite = false,
            supportsToolsWrite = false,
            supportsNetworkWrite = false,
            expectedWlanNum = 0,
            guestSlotOffset = 0,
            rebootSeconds = 90,
        )
    }
}

interface RouterCapabilityRegistry {
    val profiles: List<RouterCapabilityProfile>

    /** True when the router's vendor and model are recognized for discovery and credential scoping. */
    fun isRecognizedModel(identity: RouterIdentity): Boolean =
        profiles.any { it.matchesModel(identity) }

    /**
     * Resolves verified capabilities for [identity].
     * Any unknown vendor, model, or firmware version resolves to [RouterCapabilityProfile.ReadOnly].
     */
    fun resolve(identity: RouterIdentity): RouterCapabilityProfile =
        profiles.firstOrNull { it.matchesIdentity(identity) } ?: RouterCapabilityProfile.ReadOnly

    companion object {
        val Wf2409eV4014296: RouterCapabilityProfile = VerifiedWf2409eV4014296

        val Default: RouterCapabilityRegistry = DefaultRouterCapabilityRegistry()
    }
}

private val VerifiedWf2409eV4014296 = RouterCapabilityProfile(
    vendor = "NETIS",
    model = "WF2409E",
    firmwareVersions = setOf("WF2409E-V4.0.1.4296"),
    supportsWifiWrite = true,
    supportsGuestWifiWrite = false,
    supportsMacFilterWrite = true,
    supportsQosWrite = true,
    supportsToolsWrite = true,
    supportsNetworkWrite = true,
    expectedWlanNum = 1,
    guestSlotOffset = 2,
    rebootSeconds = 90,
)

@Singleton
class DefaultRouterCapabilityRegistry @Inject constructor() : RouterCapabilityRegistry {
    override val profiles: List<RouterCapabilityProfile> = listOf(
        VerifiedWf2409eV4014296,
    )
}
