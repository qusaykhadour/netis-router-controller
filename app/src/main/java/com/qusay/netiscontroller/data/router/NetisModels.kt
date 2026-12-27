package com.qusay.netiscontroller.data.router

data class RouterIdentity(
    val vender: String?,
    val model: String?,
    val version: String?,
    val deviceName: String?,
    val axSupport: Int?,
    val wl2gIdx: Int?,
    val passwdRaw: String?,
)

data class BaseInfo(
    val identity: RouterIdentity,
    val connected: Boolean?,
    val wlanSlotFlags: List<WlanSlotFlag>,
)

data class WlanSlotFlag(
    val id: Int,
    val enabled: Boolean,
    val wlanMode: Int?,
)

data class ArpClient(
    val id: Int?,
    val ip: String,
    val mac: String,
    val hostNameRawB64: String?,
    val hostName: String?,
    val isQos: Boolean,
    val qosIndex: Int?,
    val qosUpLimit: Int?,
    val qosDownLimit: Int?,
)

data class MacFilterEntry(
    val id: Int?,
    val mac: String,
    val rule: Int?,
    val commentRawB64: String?,
    val comment: String?,
    val day: Int?,
    val time: String?,
)

data class RouterState(
    val identity: RouterIdentity,
    val uptimeSeconds: Long?,
    val connected: Boolean?,
    val stWanIpAddr: String?,
    val stWanSubMask: String?,
    val stWanDefGw: String?,
    val stWanMacAddr: String?,
    val stDns1: String?,
    val stDns2: String?,
    val connSpeedBytesPerSec: Long?,
    val macFilterNum: Int?,
    val macFilterList: List<MacFilterEntry>,
    val qosEnabled: Boolean?,
    val qosRuleNum: Int?,
    val arpList: List<ArpClient>,
    val wlanSlotFlags: List<WlanSlotFlag>,
    val connectedV6: Boolean?,
)

data class RouterInfo(
    val identity: RouterIdentity,
    val uptimeSeconds: Long?,
    val cpuPercent: Int?,
    val memPercent: Int?,
    val connSpeedBytesPerSec: Long?,
    val connected: Boolean?,
    val wanIp: String?,
    val wanGateway: String?,
    val dns1: String?,
    val dns2: String?,
    val lanIp: String?,
    val lanSubnetMask: String?,
    val dhcpEnabledRaw: Int?,
    val dhcpClientStart: String?,
    val dhcpClientEnd: String?,
    val deviceName: String?,
    val wirelessRate: String?,
    val flash: String?,
)
