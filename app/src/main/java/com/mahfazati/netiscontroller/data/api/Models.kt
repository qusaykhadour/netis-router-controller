package com.mahfazati.netiscontroller.data.api

import com.google.gson.annotations.SerializedName

// ===== Authentication Models =====
data class LoginRequest(
    @SerializedName("method") val method: String = "login",
    @SerializedName("username") val username: String,
    @SerializedName("password") val password: String
)

data class LoginResponse(
    @SerializedName("code") val code: Int,
    @SerializedName("msg") val message: String?,
    @SerializedName("token") val token: String?
)

// ===== Router Info Models =====
data class RouterInfoRequest(
    @SerializedName("method") val method: String = "get_system_info"
)

data class RouterInfoResponse(
    @SerializedName("code") val code: Int,
    @SerializedName("model") val model: String?,
    @SerializedName("firmware") val firmware: String?,
    @SerializedName("hardware") val hardware: String?,
    @SerializedName("uptime") val uptime: Long?,
    @SerializedName("cpu_usage") val cpuUsage: Int?,
    @SerializedName("ram_usage") val ramUsage: Int?,
    @SerializedName("temperature") val temperature: Int?
)

// ===== Connected Devices Models =====
data class GetDevicesRequest(
    @SerializedName("method") val method: String = "get_lan_clients"
)

data class ConnectedDevice(
    @SerializedName("mac") val mac: String,
    @SerializedName("ip") val ip: String,
    @SerializedName("name") val name: String?,
    @SerializedName("type") val connectionType: String?, // "2.4G", "5G", "LAN"
    @SerializedName("rssi") val rssi: Int?,
    @SerializedName("speed") val linkSpeed: Int?,
    @SerializedName("online") val isOnline: Boolean
)

data class DevicesResponse(
    @SerializedName("code") val code: Int,
    @SerializedName("clients") val clients: List<ConnectedDevice>?
)

// ===== MAC Filtering / Blocking Models =====
data class MacFilterRequest(
    @SerializedName("method") val method: String,
    @SerializedName("mac") val mac: String,
    @SerializedName("action") val action: String, // "block" or "allow"
    @SerializedName("comment") val comment: String? = null
)

data class GetMacFilterRequest(
    @SerializedName("method") val method: String = "get_mac_filter_list"
)

data class MacFilterEntry(
    @SerializedName("mac") val mac: String,
    @SerializedName("action") val action: String,
    @SerializedName("comment") val comment: String?
)

data class MacFilterResponse(
    @SerializedName("code") val code: Int,
    @SerializedName("list") val list: List<MacFilterEntry>?,
    @SerializedName("mode") val mode: String? // "blacklist" or "whitelist"
)

// ===== Wi-Fi Settings Models =====
data class GetWifiRequest(
    @SerializedName("method") val method: String = "get_wireless_settings"
)

data class WifiSettings(
    @SerializedName("ssid") val ssid: String,
    @SerializedName("password") val password: String?,
    @SerializedName("security") val security: String?,
    @SerializedName("channel") val channel: Int?,
    @SerializedName("band") val band: String?, // "2.4G" or "5G"
    @SerializedName("enabled") val enabled: Boolean,
    @SerializedName("hidden") val hidden: Boolean
)

data class WifiResponse(
    @SerializedName("code") val code: Int,
    @SerializedName("wifi_list") val wifiList: List<WifiSettings>?
)

data class SetWifiRequest(
    @SerializedName("method") val method: String = "set_wireless_settings",
    @SerializedName("band") val band: String,
    @SerializedName("ssid") val ssid: String,
    @SerializedName("password") val password: String?,
    @SerializedName("security") val security: String?,
    @SerializedName("channel") val channel: Int?,
    @SerializedName("hidden") val hidden: Boolean
)

// ===== Generic API Response =====
data class ApiResponse(
    @SerializedName("code") val code: Int,
    @SerializedName("msg") val message: String?
)

// ===== WAN / Traffic Models =====
data class WanInfoRequest(
    @SerializedName("method") val method: String = "get_wan_info"
)

data class WanInfoResponse(
    @SerializedName("code") val code: Int,
    @SerializedName("wan_ip") val wanIp: String?,
    @SerializedName("dns1") val dns1: String?,
    @SerializedName("dns2") val dns2: String?,
    @SerializedName("status") val status: String?,
    @SerializedName("rx_bytes") val rxBytes: Long?,
    @SerializedName("tx_bytes") val txBytes: Long?
)
