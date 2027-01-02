package com.qusay.netiscontroller.data.operations

import com.qusay.netiscontroller.data.router.Base64Codec
import com.qusay.netiscontroller.data.router.RouterCapabilityRegistry
import com.qusay.netiscontroller.data.router.WlanData
import com.qusay.netiscontroller.data.router.webGuestIndex
import com.qusay.netiscontroller.domain.devices.DeviceMerger
import com.qusay.netiscontroller.domain.wifi.WifiEnums

/** No current password is retained in this snapshot or in the ordinary WLAN read model. */
data class WifiSettings(
    val slotIndex: Int,
    val radioIndex: Int,
    val ssid: String,
    val enabled: Boolean,
    val hidden: Boolean,
    val encrypt: Int,
    val band: Int?,
    val width: Int?,
    val channel: Int?,
    val mac: String,
    val regDomain: Int? = null,
) {
    val isGuest: Boolean get() = slotIndex != radioIndex
    val secured: Boolean get() = encrypt != 0
    internal val channelOptions: List<Int> get() = WifiEnums.channels(regDomain, channel)

    internal fun accepts(edit: WifiEdit): Boolean {
        if (!isSupported() || !edit.ssid.isValidSsid()) return false
        if (isGuest && edit.channel != null || !isGuest && (edit.channel == null || edit.channel !in channelOptions)) return false
        val after = editedSettings(edit)
        if (!after.isSupported()) return false
        if (!isGuest && !WifiEnums.isModeWidthPair(after.band, after.width)) return false
        if (isGuest && (edit.band != null || edit.width != null)) return false
        return if (after.secured) edit.password.isValidPassphrase() else edit.password.isEmpty()
    }

    fun plan(edit: WifiEdit): OperationRequest? {
        if (!accepts(edit)) return null
        val after = editedSettings(edit)
        if (after == this && edit.password.isEmpty()) return null

        val ssidB64 = Base64Codec.encodeUtf8(edit.ssid)
        val passwordB64 = if (after.secured) Base64Codec.encodeUtf8(edit.password) else null
        if (!isGuest) return OperationRequest.wifi(
            edit.enabled, after.hidden, ssidB64, after.encrypt, passwordB64,
            requireNotNull(after.band), requireNotNull(after.width), requireNotNull(edit.channel), radioIndex,
        ).copy(wifiBaseline = this)

        return OperationRequest(
            type = OperationType.Wifi,
            fields = buildMap {
                put("mode_name", "skk_set")
                put("app", "multiple_ssid")
                put("multiple_ssid_set", "save")
                put("wl_link", "0")
                put("access", "0")
                put("wl_idx", slotIndex.toString())
                put("wlanMacAddr", mac)
                put("ssid", ssidB64)
                put("wlanEnabled", if (edit.enabled) "1" else "0")
                put("encrypt", after.encrypt.toString())
                if (passwordB64 != null) put("wpaPsk", passwordB64)
                put("broadSSID", if (after.hidden) "1" else "0")
                put("multiple_sele", "1")
            },
            wifiBaseline = this,
        )
    }

    internal fun editedSettings(edit: WifiEdit) = copy(ssid = edit.ssid, enabled = edit.enabled,
        channel = edit.channel, hidden = edit.hidden ?: hidden, encrypt = edit.encrypt ?: encrypt,
        band = edit.band ?: band, width = edit.width ?: width)

    private fun isSupported(): Boolean = encrypt in setOf(0, 2, 4, 6) && radioIndex in 0..5 &&
        DeviceMerger.normalizeMac(mac) != null && if (isGuest) {
            slotIndex == webGuestIndex(radioIndex) && channel == null
        } else {
            band in setOf(1, 2, 8, 3, 10, 11) && width in setOf(0, 1) && channel?.let { it in 0..13 } == true
        }

    companion object {
        fun from(
            wlan: WlanData,
            slotIndex: Int,
            capabilities: RouterCapabilityRegistry = RouterCapabilityRegistry.Default,
        ): WifiSettings? {
            val profile = capabilities.resolve(wlan.identity)
            if (!profile.supportsWifiWrite || wlan.wlanNum != profile.expectedWlanNum) return null
            val radioIndex = wlan.wl2gIdx ?: return null
            val slot = wlan.slots.singleOrNull { it.index == slotIndex } ?: return null
            if (!slot.writeFlagsKnown || (slotIndex != radioIndex && slot.access != 0)) return null
            return WifiSettings(
                slotIndex = slotIndex,
                radioIndex = radioIndex,
                ssid = slot.ssid ?: return null,
                enabled = slot.enabled,
                hidden = slot.hidden,
                encrypt = slot.encrypt ?: return null,
                band = slot.wlanBand.takeIf { slotIndex == radioIndex },
                width = slot.channelWidth.takeIf { slotIndex == radioIndex },
                channel = slot.channel.takeIf { slotIndex == radioIndex },
                mac = slot.wlanMacAddr?.let(DeviceMerger::normalizeMac) ?: return null,
                regDomain = slot.regDomain.takeIf { slotIndex == radioIndex },
            ).takeIf { it.isSupported() }
        }
    }
}

data class WifiEdit(val ssid: String, val enabled: Boolean, val channel: Int?, val password: String,
    val hidden: Boolean? = null, val encrypt: Int? = null, val band: Int? = null, val width: Int? = null) {
    override fun toString(): String = "WifiEdit(enabled=$enabled, channel=$channel)"
}

internal fun String.isValidSsid(): Boolean = isNotBlank() &&
    none(Char::isISOControl) && Charsets.UTF_8.newEncoder().canEncode(this) && toByteArray(Charsets.UTF_8).size <= 32

internal fun String.isValidPassphrase(): Boolean = length in 8..63 && all { it in ' '..'~' }
