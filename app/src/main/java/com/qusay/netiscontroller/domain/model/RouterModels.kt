package com.qusay.netiscontroller.domain.model

import com.qusay.netiscontroller.data.router.ApiFailure
import com.qusay.netiscontroller.data.router.FilterData
import com.qusay.netiscontroller.data.router.QosData
import com.qusay.netiscontroller.data.router.RouterInfo
import com.qusay.netiscontroller.data.router.RouterState
import com.qusay.netiscontroller.data.router.TimeData
import com.qusay.netiscontroller.data.router.WanLanData
import com.qusay.netiscontroller.data.router.WlanData
import kotlinx.serialization.Serializable

@Serializable
data class DashboardSnapshot(
    val model: String? = null,
    val version: String? = null,
    val vendor: String? = null,
    val deviceName: String? = null,
    val uptimeSeconds: Long? = null,
    val connected: Boolean? = null,
    val wanIp: String? = null,
    val wanGateway: String? = null,
    val wanMac: String? = null,
    val dns1: String? = null,
    val dns2: String? = null,
    val connSpeedBytesPerSec: Long? = null,
    val cpuPercent: Int? = null,
    val memPercent: Int? = null,
    val lanIp: String? = null,
    val lanSubnetMask: String? = null,
)

enum class ConnectionStatus { CONNECTED, RECONNECTING, OFFLINE, SESSION_EXPIRED, AUTH_REQUIRED }

data class RouterRepositoryState(
    val connection: ConnectionStatus = ConnectionStatus.AUTH_REQUIRED,
    val dashboard: DashboardSnapshot? = null,
    val dashboardUpdatedAt: Long? = null,
    val info: RouterInfo? = null,
    val infoUpdatedAt: Long? = null,
    val wanLan: WanLanData? = null,
    val wanLanUpdatedAt: Long? = null,
    val wlan: WlanData? = null,
    val wlanUpdatedAt: Long? = null,
    val filter: FilterData? = null,
    val filterUpdatedAt: Long? = null,
    val time: TimeData? = null,
    val timeUpdatedAt: Long? = null,
    val qos: QosData? = null,
    val qosUpdatedAt: Long? = null,
    val isRefreshing: Boolean = false,
    val consecutiveFailures: Int = 0,
    val lastError: ApiFailure? = null,
    val lastAuxError: ApiFailure? = null,
)

sealed interface RefreshResult {
    data class Updated(val at: Long, val state: RouterState) : RefreshResult
    data class Failed(val failure: ApiFailure) : RefreshResult
    data object Busy : RefreshResult
}
