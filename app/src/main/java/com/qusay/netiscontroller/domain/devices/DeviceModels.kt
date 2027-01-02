package com.qusay.netiscontroller.domain.devices

import kotlinx.serialization.Serializable

enum class DeviceConnection { WIFI, ETHERNET_OR_OTHER }

/** Local-only device labels chosen by the user; never sent to the router. */
enum class DeviceCategory { PHONE, COMPUTER, TV, IOT, CONSOLE, OTHER }

enum class DeviceIcon { PHONE, LAPTOP, TV, IOT, GAME, UNKNOWN }

@Serializable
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

data class KnownDeviceView(
    val mac: String,
    val displayName: String?,
    val routerHostname: String?,
    val customName: String?,
    val category: String?,
    val icon: String?,
    val ip: String?,
    val connection: DeviceConnection?,
    val ssid: String?,
    val rssi: Int?,
    val txPackets: Long?,
    val rxPackets: Long?,
    val isRandomMac: Boolean,
    val status: DeviceStatus,
    val firstSeen: Long,
    val lastSeen: Long,
    val lastSeenOnline: Long?,
)

/** Safe payload for SnapshotKey.DEVICES: no names, MACs or IPs. */
@Serializable
data class DevicesSyncSnapshot(val activeCount: Int = 0)

data class DeviceSyncResult(val newDevices: List<KnownDeviceView>, val totalKnown: Int)
