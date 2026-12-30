package com.qusay.netiscontroller.domain.wifi

/** Verified Wi-Fi wire enums (docs/router-api.md). Unknown values map to null and are not shown. */
enum class WifiSecurity(val wireValue: Int) { OPEN(0), WPA_PSK(2), WPA2_PSK(4), WPA_WPA2_PSK(6) }

enum class WifiMode(val wireValue: Int) { B(1), G(2), N(8), BG(3), GN(10), BGN(11) }

enum class WifiWidth(val wireValue: Int) { M20(0), M40(1) }

sealed interface ChannelOption {
    data object Auto : ChannelOption
    data class Fixed(val channel: Int) : ChannelOption
}

object WifiEnums {
    fun security(value: Int?): WifiSecurity? = WifiSecurity.values().firstOrNull { it.wireValue == value }

    fun mode(value: Int?): WifiMode? = WifiMode.values().firstOrNull { it.wireValue == value }

    fun width(value: Int?): WifiWidth? = WifiWidth.values().firstOrNull { it.wireValue == value }

    fun isModeWidthPair(band: Int?, width: Int?): Boolean = mode(band) != null && when (width) {
        WifiWidth.M20.wireValue -> true
        WifiWidth.M40.wireValue -> band in setOf(8, 10, 11)
        else -> false
    }

    /** Keep the current selection selectable; unknown regions never imply channels 1–13. */
    fun channels(regDomain: Int?, current: Int?): List<Int> {
        val max = when (regDomain) {
            1, 11 -> 11
            3, 12, 13 -> 13
            else -> 0
        }
        return ((0..max).toList() + listOfNotNull(current?.takeIf { it in 1..13 })).distinct().sorted()
    }

    /** 0 = Auto, 1..13 = Fixed channel, anything else = null. */
    fun channel(value: Int?): ChannelOption? = when (value) {
        0 -> ChannelOption.Auto
        in 1..13 -> ChannelOption.Fixed(value!!)
        else -> null
    }
}
