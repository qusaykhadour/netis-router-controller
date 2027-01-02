package com.qusay.netiscontroller.data.router

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import com.qusay.netiscontroller.data.operations.networkFields
import com.qusay.netiscontroller.data.operations.networkCredentialsMatch
import com.qusay.netiscontroller.data.operations.primaryWan
import com.qusay.netiscontroller.data.operations.Feature
import com.qusay.netiscontroller.data.operations.WifiSettings
import com.qusay.netiscontroller.data.operations.isValidPassphrase
import com.qusay.netiscontroller.data.operations.snapshot
import com.qusay.netiscontroller.data.operations.modeFields
import com.qusay.netiscontroller.data.operations.reservations
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Real router API: builds requests only from paths and apps verified in docs/router-api.md.
 * Every failure mode is explicit; HTTP 200 with HTML or unparsable JSON is never success.
 */
@Singleton
class NetisRouterApi @Inject constructor(
    private val client: NetisCgiClient,
    private val capabilities: RouterCapabilityRegistry = RouterCapabilityRegistry.Default,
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
            wanMac = json.str("st_wanMacAddr"),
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
            uptimeSeconds = null, // The repository polls routerState for uptime separately.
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

    override suspend fun readWlan(): ApiResult<WlanData> = readApp("wlan", JsonObject::toWlanData)

    /** An editor-only read. The secret never enters WlanData, the repository, or logs. */
    internal suspend fun readMainWifiPassword(expected: WifiSettings): ApiResult<String?> = readApp("wlan") { json ->
        json.mainWifiPassword(expected, capabilities)
    }

    override suspend fun readWanLan(): ApiResult<WanLanData> = readApp("wan_lan") { json ->
        WanLanData(
            identity = json.identity(),
            connected = json.bool01("connected"),
            wanIp = json.str("st_wanIpAddr"),
            wanSubnetMask = json.str("st_wanSubMask"),
            wanDefGw = json.str("st_wanDefGw"),
            wanMac = json.str("st_wanMacAddr"),
            dns1 = json.str("st_dns1"),
            dns2 = json.str("st_dns2"),
            lanIpAddr = json.str("lanIpAddr"),
            lanSubMask = json.str("lanSubMask"),
            dhcpEnabledRaw = json.int("dhcpEnabled"),
            dhcpClientStart = json.str("dhcpClientStart"),
            dhcpClientEnd = json.str("dhcpClientEnd"),
            dhcpLeaseTime = json.long("dhcpLeaseTime"),
            stpEnabled = json.bool01("stpEnabled"),
            deviceName = json.str("deviceName"),
            domainName = json.str("domainName"),
            nic0Addr = json.str("nic0Addr"),
            nic1Addr = json.str("nic1Addr"),
            lanAutoDns = json.int("lanAutoDns"),
            connectionType = json.primaryWan()?.let {
                when (it.int("type") to it.int("dhcp")) {
                    1 to 0 -> WanConnectionType.DHCP
                    1 to 1 -> WanConnectionType.STATIC
                    2 to 2 -> WanConnectionType.PPPOE
                    2 to 0, 2 to 1 -> WanConnectionType.DUAL_PPPOE
                    3 to 0, 3 to 1 -> WanConnectionType.L2TP
                    4 to 0, 4 to 1 -> WanConnectionType.PPTP
                    else -> null
                }
            },
        )
    }

    override suspend fun readTime(): ApiResult<TimeData> = readApp("time") { json ->
        TimeData(
            timeNow = json.str("time_now"),
            sysDate = json.str("sys_date"),
            ntpEnabled = json.bool01("ntpEnabled"),
            ntpTimeZone = Base64Codec.decodeUtf8(json.str("ntpTimeZone")?.takeIf { it.isNotEmpty() }),
            ntpServIp = json.str("ntpServIp"),
        )
    }

    override suspend fun readFilter(): ApiResult<FilterData> = readApp("filter") { json ->
        FilterData(
            enabled = json.bool01("macFilterEnabled"),
            mode = json.int("macFilterMode"),
            list = json.macFilterList(),
            ipFilterEnabled = json.bool01("ipFilterEnabled"),
            urlFilterEnabled = json.bool01("urlFilterEnabled"),
            macFilterNum = json.int("macFilterNum"),
        )
    }

    override suspend fun readQos(): ApiResult<QosData> = readApp("qos") { json ->
        QosData(
            enabled = json.bool01("qosEnabled"),
            speedUp = json.long("qosSpeed_up"),
            speedDown = json.long("qosSpeed_down"),
            ruleCount = json.int("qosRuleNum"),
            rules = json.qosRules(),
            wireRateMbps = json.str("wire_rate")?.trim()?.takeWhile { it in '0'..'9' }?.toIntOrNull(),
        )
    }

    /** System log is returned to the caller only; it is never logged or cached. */
    override suspend fun readSysLog(): ApiResult<SysLogData> = readApp("sys_log") { json ->
        SysLogData(entries = json.sysLogEntries())
    }

    // Editor baselines are transient. Never publish the raw WAN/Mode objects to a snapshot store.
    internal suspend fun networkConfiguration() = readApp("wan_lan", ::networkFields)
    internal suspend fun addressReservations() = readApp("dhcpInfo", ::reservations)
    internal suspend fun operationMode() = readApp("mode", ::modeFields)

    internal suspend fun verifyNetworkCredentials(fields: Map<String, String>): ApiResult<Boolean> {
        val mode = "opmode_set" in fields
        return readApp(if (mode) "mode" else "wan_lan") { networkCredentialsMatch(it, fields, mode) }
    }

    internal suspend fun readPreview(page: Feature) = readApp(requireNotNull(page.readApp), page == Feature.LOG) {
        snapshot(page, it)
    }

    internal suspend fun <T> readPulse(page: Feature, map: (JsonObject) -> T) =
        readApp(requireNotNull(page.readApp), page == Feature.LOG, map)

    private suspend fun <T> readApp(app: String, map: (JsonObject) -> T): ApiResult<T> = readApp(app, false, map)

    private suspend fun <T> readApp(app: String, timestamp: Boolean, map: (JsonObject) -> T): ApiResult<T> {
        val outcome = client.postForm(
            NetisPaths.SKK_GET,
            linkedMapOf("mode_name" to "skk_get", "wl_link" to "0", "app" to app).apply {
                if (timestamp) put("time", System.currentTimeMillis().toString())
            },
        )
        return when (outcome) {
            is CgiOutcome.NetworkError -> ApiResult.Failure(ApiFailure.Network(outcome.cause))
            is CgiOutcome.RejectedHost -> ApiResult.Failure(ApiFailure.RejectedHost)
            is CgiOutcome.Http -> {
                if (outcome.code !in 200..299) {
                    ApiResult.Failure(ApiFailure.Http(outcome.code))
                } else {
                    val element = LenientJson.parse(outcome.body) ?: run {
                        // Empty or interrupted JSON is not a login page. Do not trigger renewal.
                        val body = outcome.body.trimStart()
                        val html = body.startsWith("<html", ignoreCase = true) ||
                            body.startsWith("<!doctype html", ignoreCase = true)
                        return ApiResult.Failure(if (html) ApiFailure.SessionExpired else ApiFailure.InvalidResponse)
                    }
                    val json = element as? JsonObject
                        ?: return ApiResult.Failure(ApiFailure.InvalidResponse)
                    if (app == "routerState" && json.isEmpty()) return ApiResult.Failure(ApiFailure.InvalidResponse)
                    // A missing list is not evidence of an empty log on an explicit refresh.
                    if (timestamp && app == "sys_log" && json["sys_log_list"] !is JsonArray) {
                        return ApiResult.Failure(ApiFailure.InvalidResponse)
                    }
                    ApiResult.Success(map(json))
                }
            }
        }
    }
}

private fun JsonElement.primitiveString(): String? {
    val primitive = this as? JsonPrimitive ?: return null
    if (primitive is JsonNull) return null
    return primitive.content
}

private fun JsonObject.str(key: String): String? = get(key)?.primitiveString()

private fun JsonObject.int(key: String): Int? =
    str(key)?.trim()?.removeSuffix("%")?.toIntOrNull()

private fun JsonObject.long(key: String): Long? =
    str(key)?.trim()?.toLongOrNull()

internal fun JsonObject.bool01(key: String): Boolean? = when (str(key)?.trim()?.lowercase()) {
    "1", "true" -> true
    "0", "false" -> false
    else -> null
}

private fun JsonObject.arrayOrEmpty(key: String): List<JsonElement> =
    (get(key) as? JsonArray).orEmpty()

private fun JsonObject.identity(): RouterIdentity = RouterIdentity(
    vender = str("vender"),
    model = str("model"),
    version = str("version"),
    deviceName = str("deviceName"),
    axSupport = int("ax_support"),
    wl2gIdx = int("wl2g_idx"),
    // The public model and snapshots only need the initialization flag, never arbitrary text.
    passwdRaw = str("passwd")?.takeIf { it == "0" || it == "1" },
)

private fun JsonObject.wlanSlots(): List<WlanSlotFlag> =
    arrayOrEmpty("wlan").mapNotNull { element ->
        val json = element as? JsonObject ?: return@mapNotNull null
        val id = json.int("id") ?: return@mapNotNull null
        WlanSlotFlag(
            id = id,
            enabled = json.bool01("wlanEnabled"),
            wlanMode = json.int("wlanMode"),
        )
    }

private fun JsonObject.arpList(): List<ArpClient> =
    arrayOrEmpty("arpList").mapNotNull { element ->
        val json = element as? JsonObject ?: return@mapNotNull null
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

internal fun JsonObject.toWlanData() = WlanData(
    identity = identity(),
    wlanNum = int("wlanNum"),
    wl2gIdx = int("wl2g_idx"),
    slots = wlanReadSlots(),
    radio = wlanRadio(),
    upnpEnabled = bool01("upnpEnabled"),
)

internal fun JsonObject.mainWifiPassword(
    expected: WifiSettings,
    capabilities: RouterCapabilityRegistry = RouterCapabilityRegistry.Default,
): String? {
    if (expected.isGuest || !expected.secured || WifiSettings.from(toWlanData(), expected.slotIndex, capabilities) != expected) return null
    val slot = wlanObjectAt(expected.slotIndex) ?: return null
    val encoded = (slot["wpaPsk"] as? JsonPrimitive)?.takeIf { it.isString }?.content
    return Base64Codec.decodeUtf8(encoded)?.takeIf { it.isValidPassphrase() }
}

internal fun JsonObject.wlanObjectAt(index: Int): JsonObject? =
    arrayOrEmpty("wlan").getOrNull(index) as? JsonObject

private fun JsonObject.wlanReadSlots(): List<WlanSlot> =
    arrayOrEmpty("wlan").mapIndexedNotNull { index, element ->
        val json = element as? JsonObject ?: return@mapIndexedNotNull null
        val enabled = json.bool01("wlanEnabled")
        // broadSSID describes hiding, despite the name. WPS uses wscEnabled, not wscConfigured.
        val hidden = json.bool01("broadSSID")
        WlanSlot(
            index = index,
            id = json.int("id"),
            ssid = Base64Codec.decodeUtf8(json.str("ssid")?.takeIf { it.isNotEmpty() }),
            enabled = enabled == true,
            hidden = hidden == true,
            encrypt = json.int("encrypt"),
            wlanBand = json.int("wlanBand"),
            channel = json.int("channel"),
            channelWidth = json.int("channelWidth"),
            wlanMacAddr = json.str("wlanMacAddr"),
            wscEnabled = json.bool01("wscEnabled"),
            wscConfigured = json.int("wscConfigured"),
            wlanMode = json.int("wlanMode"),
            access = json.int("access"),
            rfPower = json.int("rfPower"),
            writeFlagsKnown = enabled != null && hidden != null,
            enabledState = enabled,
            hiddenState = hidden,
            regDomain = json.int("regDomain"),
            advanced = buildMap {
                for (name in listOf("fragThreshold", "rtsThreshold", "regDomain", "preambleType")) {
                    json.int(name)?.let { put(name, it.toString()) }
                }
                for (name in listOf("aggregation", "blockRelay", "shortGI", "wmm", "protection")) {
                    json.bool01(name)?.let { put(name, if (it) "1" else "0") }
                }
            },
        )
    }

private fun JsonObject.wlanRadio(): WlanRadioInfo? {
    val info = arrayOrEmpty("wlanInfo").firstOrNull() as? JsonObject
        ?: return null
    val clients = info.arrayOrEmpty("apLinkList").mapNotNull { element ->
        val json = element as? JsonObject ?: return@mapNotNull null
        val mac = json.str("mac")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        com.qusay.netiscontroller.domain.devices.WifiClient(
            mac = mac,
            host = json.str("host"),
            ssid = Base64Codec.decodeUtf8(json.str("ssid")?.takeIf { it.isNotEmpty() }),
            rssi = json.int("rssi"),
            txPackets = json.long("tx_packets"),
            rxPackets = json.long("rx_packets"),
        )
    }
    return WlanRadioInfo(actualChannel = info.int("st_channel"), clients = clients,
        clientsReported = info["apLinkList"] is JsonArray)
}

private fun JsonObject.qosRules(): List<QosRule> =
    arrayOrEmpty("qosList").mapNotNull { element ->
        val json = element as? JsonObject ?: return@mapNotNull null
        val rawComment = json.str("comment")?.takeIf { it.isNotEmpty() }
        QosRule(
            id = json.int("id"),
            comment = Base64Codec.decodeUtf8(rawComment),
            macAddr = json.str("macAddr")?.takeIf { it.isNotBlank() },
            rateUp = json.long("rate_up"),
            rateDown = json.long("rate_down"),
            ceilUp = json.long("ceil_up"),
            ceilDown = json.long("ceil_down"),
        )
    }

private fun JsonObject.sysLogEntries(): List<SysLogEntry> =
    arrayOrEmpty("sys_log_list").mapNotNull { element ->
        val json = element as? JsonObject ?: return@mapNotNull null
        val entry = SysLogEntry(
            id = json.str("id"),
            time = json.str("time"),
            msg = json.str("msg"),
        )
        if (entry.id == null && entry.time == null && entry.msg == null) null else entry
    }

private fun JsonObject.macFilterList(): List<MacFilterEntry> =
    arrayOfFilterEntries()

private fun JsonObject.arrayOfFilterEntries(): List<MacFilterEntry> =
    arrayOrEmpty("macFilterList").mapNotNull { element ->
        val json = element as? JsonObject ?: return@mapNotNull null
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
