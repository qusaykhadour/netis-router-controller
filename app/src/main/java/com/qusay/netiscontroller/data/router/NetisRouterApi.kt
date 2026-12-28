package com.qusay.netiscontroller.data.router

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Real router API: builds requests only from paths and apps verified in docs/router-api.md.
 * Every failure mode is explicit; HTTP 200 with HTML or unparsable JSON is never success.
 */
@Singleton
class NetisRouterApi @Inject constructor(
    private val client: NetisCgiClient,
) : RouterApi {

    override suspend fun login(password: String): ApiResult<Unit> {
        val outcome = client.postForm(
            NetisPaths.LOGIN,
            linkedMapOf("password" to Base64Codec.encodeUtf8(password)),
        )
        return when (outcome) {
            is CgiOutcome.NetworkError -> ApiResult.Failure(ApiFailure.Network(outcome.cause))
            is CgiOutcome.RejectedHost -> ApiResult.Failure(ApiFailure.RejectedHost)
            is CgiOutcome.Http -> {
                if (outcome.code !in 200..299) {
                    ApiResult.Failure(ApiFailure.Http(outcome.code))
                } else {
                    val array = LenientJson.parseArray(outcome.body)
                        ?: return ApiResult.Failure(ApiFailure.InvalidResponse)
                    val first = array.firstOrNull()?.primitiveString()
                    if (first == "SUCCESS") ApiResult.Success(Unit) else ApiResult.Failure(ApiFailure.LoginRejected)
                }
            }
        }
    }

    override suspend fun readBase(): ApiResult<BaseInfo> = readApp("base") { json ->
        BaseInfo(
            identity = json.identity(),
            connected = json.bool01("connected"),
            wlanSlotFlags = json.wlanSlots(),
        )
    }

    override suspend fun readRouterState(): ApiResult<RouterState> = readApp("routerState") { json ->
        RouterState(
            identity = json.identity(),
            uptimeSeconds = json.long("uptime"),
            connected = json.bool01("connected"),
            stWanIpAddr = json.str("st_wanIpAddr"),
            stWanSubMask = json.str("st_wanSubMask"),
            stWanDefGw = json.str("st_wanDefGw"),
            stWanMacAddr = json.str("st_wanMacAddr"),
            stDns1 = json.str("st_dns1"),
            stDns2 = json.str("st_dns2"),
            connSpeedBytesPerSec = json.long("conn_speed"),
            macFilterNum = json.int("macFilterNum"),
            macFilterList = json.macFilterList(),
            qosEnabled = json.bool01("qosEnabled"),
            qosRuleNum = json.int("qosRuleNum"),
            arpList = json.arpList(),
            wlanSlotFlags = json.wlanSlots(),
            connectedV6 = json.bool01("connectedv6"),
        )
    }

    override suspend fun readRouterInfo(): ApiResult<RouterInfo> = readApp("routerInfo") { json ->
        RouterInfo(
            identity = json.identity(),
            uptimeSeconds = json.long("uptime"),
            cpuPercent = json.int("cpu"),
            memPercent = json.int("mem"),
            connSpeedBytesPerSec = json.long("conn_speed"),
            connected = json.bool01("connected"),
            wanIp = json.str("st_wanIpAddr"),
            wanGateway = json.str("st_wanDefGw"),
            dns1 = json.str("st_dns1"),
            dns2 = json.str("st_dns2"),
            lanIp = json.str("st_lanIpAddr"),
            lanSubnetMask = json.str("st_lanSubMask"),
            dhcpEnabledRaw = json.int("dhcpEnabled"),
            dhcpClientStart = json.str("dhcpClientStart"),
            dhcpClientEnd = json.str("dhcpClientEnd"),
            deviceName = json.str("deviceName"),
            wirelessRate = json.str("wireless_rate"),
            flash = json.str("flash"),
        )
    }

    private suspend fun <T> readApp(app: String, map: (JsonObject) -> T): ApiResult<T> {
        val outcome = client.postForm(
            NetisPaths.SKK_GET,
            linkedMapOf("mode_name" to "skk_get", "wl_link" to "0", "app" to app),
        )
        return when (outcome) {
            is CgiOutcome.NetworkError -> ApiResult.Failure(ApiFailure.Network(outcome.cause))
            is CgiOutcome.RejectedHost -> ApiResult.Failure(ApiFailure.RejectedHost)
            is CgiOutcome.Http -> {
                if (outcome.code !in 200..299) {
                    ApiResult.Failure(ApiFailure.Http(outcome.code))
                } else {
                    val element = LenientJson.parse(outcome.body)
                        ?: return ApiResult.Failure(ApiFailure.SessionExpired)
                    if (!element.isJsonObject) {
                        return ApiResult.Failure(ApiFailure.InvalidResponse)
                    }
                    ApiResult.Success(map(element.asJsonObject))
                }
            }
        }
    }
}

private fun JsonElement.primitiveString(): String? {
    if (isJsonNull || !isJsonPrimitive) return null
    return try {
        asString
    } catch (e: Exception) {
        null
    }
}

private fun JsonObject.str(key: String): String? = get(key)?.primitiveString()

private fun JsonObject.int(key: String): Int? =
    str(key)?.trim()?.removeSuffix("%")?.toIntOrNull()

private fun JsonObject.long(key: String): Long? =
    str(key)?.trim()?.toLongOrNull()

private fun JsonObject.bool01(key: String): Boolean? = when (str(key)?.trim()) {
    "1" -> true
    "0" -> false
    else -> null
}

private fun JsonObject.arrayOrEmpty(key: String): List<JsonElement> {
    val element = get(key) ?: return emptyList()
    if (!element.isJsonArray) return emptyList()
    return (element as JsonArray).toList()
}

private fun JsonObject.identity(): RouterIdentity = RouterIdentity(
    vender = str("vender"),
    model = str("model"),
    version = str("version"),
    deviceName = str("deviceName"),
    axSupport = int("ax_support"),
    wl2gIdx = int("wl2g_idx"),
    passwdRaw = str("passwd"),
)

private fun JsonObject.wlanSlots(): List<WlanSlotFlag> =
    arrayOrEmpty("wlan").mapNotNull { element ->
        if (!element.isJsonObject) return@mapNotNull null
        val json = element.asJsonObject
        val id = json.int("id") ?: return@mapNotNull null
        WlanSlotFlag(
            id = id,
            enabled = json.bool01("wlanEnabled") ?: false,
            wlanMode = json.int("wlanMode"),
        )
    }

private fun JsonObject.arpList(): List<ArpClient> =
    arrayOrEmpty("arpList").mapNotNull { element ->
        if (!element.isJsonObject) return@mapNotNull null
        val json = element.asJsonObject
        val ip = json.str("arp_ip")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val mac = json.str("arp_mac")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val rawName = json.str("arp_host_name")?.takeIf { it.isNotEmpty() }
        val qosIndex = json.int("is_qos_idx")
        ArpClient(
            id = json.int("id"),
            ip = ip,
            mac = mac,
            hostNameRawB64 = rawName,
            hostName = Base64Codec.decodeUtf8(rawName),
            isQos = qosIndex != null && qosIndex != 0,
            qosIndex = qosIndex,
            qosUpLimit = json.int("qos_up_limit"),
            qosDownLimit = json.int("qos_down_limit"),
        )
    }

private fun JsonObject.macFilterList(): List<MacFilterEntry> =
    arrayOrEmpty("macFilterList").mapNotNull { element ->
        if (!element.isJsonObject) return@mapNotNull null
        val json = element.asJsonObject
        val mac = json.str("macAddr")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val rawComment = json.str("comment")?.takeIf { it.isNotEmpty() }
        MacFilterEntry(
            id = json.int("id"),
            mac = mac,
            rule = json.int("rule"),
            commentRawB64 = rawComment,
            comment = Base64Codec.decodeUtf8(rawComment),
            day = json.int("day"),
            time = json.str("time"),
        )
    }
