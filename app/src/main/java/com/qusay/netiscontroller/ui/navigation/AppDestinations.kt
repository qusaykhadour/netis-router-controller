package com.qusay.netiscontroller.ui.navigation

object AppRoutes {
    const val DEVICES = "devices"
    const val USAGE = "usage"
    const val SETTINGS = "settings"
    const val ROUTER_INFO = "settings/router-info"
    const val WIFI = "settings/wifi"
    const val NETWORK = "settings/network"
    const val ROUTER_TOOLS = "settings/router-tools"
    const val DEVICE_DETAIL = "device/{mac}"

    fun deviceDetail(mac: String): String = "device/$mac"
}
