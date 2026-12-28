package com.qusay.netiscontroller.domain.devices

enum class DeviceConnection { WIFI, ETHERNET_OR_OTHER }

data class WifiClient(
    val mac: String,
    val host: String?,
    val ssid: String?,
    val rssi: Int?,
    val txPackets: Long?,
    val rxPackets: Long?,
)

data class RouterOwned(
    val macs: Set<String>,
    val ips: Set<String>,
)

data class MergedClient(
    val mac: String,
    val ip: String?,
    val hostname: String?,
    val commentRawB64: String?,
    val connection: DeviceConnection,
    val ssid: String?,
    val rssi: Int?,
    val txPackets: Long?,
    val rxPackets: Long?,
    val isQos: Boolean,
    val qosIndex: Int?,
    val isRandomMac: Boolean,
)
