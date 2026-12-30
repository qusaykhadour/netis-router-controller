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
    val wanMac: String? = null,
)

data class WlanSlotFlag(
    val id: Int,
    val enabled: Boolean?,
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

data class WlanSlot(
    val index: Int,
    val id: Int?,
    val ssid: String?,
    val enabled: Boolean,
    val hidden: Boolean,
    val encrypt: Int?,
    val wlanBand: Int?,
    val channel: Int?,
    val channelWidth: Int?,
    val wlanMacAddr: String?,
    val wscEnabled: Boolean?,
    val wscConfigured: Int?,
    val wlanMode: Int?,
    val access: Int?,
    val rfPower: Int?,
    val writeFlagsKnown: Boolean = false,
    // Compatibility flags remain for verified write snapshots; presentation uses tri-state reads.
    val enabledState: Boolean? = enabled.takeIf { writeFlagsKnown },
    val hiddenState: Boolean? = hidden.takeIf { writeFlagsKnown },
    val regDomain: Int? = null,
    val advanced: Map<String, String> = emptyMap(),
)

data class WlanRadioInfo(
    val actualChannel: Int?,
    val clients: List<com.qusay.netiscontroller.domain.devices.WifiClient>,
    val clientsReported: Boolean = true,
)

data class WlanData(
    val identity: RouterIdentity,
    val wlanNum: Int?,
    val wl2gIdx: Int?,
    val slots: List<WlanSlot>,
    val radio: WlanRadioInfo?,
    val upnpEnabled: Boolean? = null,
) {
    val mainSlot: WlanSlot? get() = slots.singleOrNull { it.index == wl2gIdx }
    // Preserve the firmware's virtual slots, but the web page only uses wl2g_idx + 2.
    val guestSlots: List<WlanSlot> get() = slots.filter { it.index in 1..4 && it.index != wl2gIdx }
    val webGuestSlot: WlanSlot? get() = slots.singleOrNull { it.index == webGuestIndex(wl2gIdx) }
}

internal fun webGuestIndex(radioIndex: Int?): Int? = radioIndex?.takeIf { it in 0..1 }?.plus(2)

enum class WanConnectionType { DHCP, STATIC, PPPOE, DUAL_PPPOE, L2TP, PPTP }

data class WanLanData(
    val identity: RouterIdentity,
    val connected: Boolean?,
    val wanIp: String?,
    val wanSubnetMask: String?,
    val wanDefGw: String?,
    val wanMac: String?,
    val dns1: String?,
    val dns2: String?,
    val lanIpAddr: String?,
    val lanSubMask: String?,
    val dhcpEnabledRaw: Int?,
    val dhcpClientStart: String?,
    val dhcpClientEnd: String?,
    val dhcpLeaseTime: Long?,
    val stpEnabled: Boolean?,
    val deviceName: String?,
    val domainName: String?,
    val nic0Addr: String?,
    val nic1Addr: String?,
    val lanAutoDns: Int?,
    val connectionType: WanConnectionType? = null,
)

data class TimeData(
    val timeNow: String?,
    val sysDate: String?,
    val ntpEnabled: Boolean?,
    val ntpTimeZone: String?,
    val ntpServIp: String?,
)

data class FilterData(
    val enabled: Boolean?,
    val mode: Int?,
    val list: List<MacFilterEntry>,
    val ipFilterEnabled: Boolean?,
    val urlFilterEnabled: Boolean?,
    /** The router's `macFilterNum`, used verbatim as the next rule id for add. */
    val macFilterNum: Int? = null,
)

data class QosRule(
    val id: Int?,
    val comment: String?,
    val macAddr: String?,
    val rateUp: Long?,
    val rateDown: Long?,
    val ceilUp: Long?,
    val ceilDown: Long?,
)

data class QosData(
    val enabled: Boolean?,
    val speedUp: Long?,
    val speedDown: Long?,
    val ruleCount: Int?,
    val rules: List<QosRule>,
    val wireRateMbps: Int? = null,
)

data class SysLogEntry(
    val id: String?,
    val time: String?,
    val msg: String?,
)

data class SysLogData(val entries: List<SysLogEntry>)
