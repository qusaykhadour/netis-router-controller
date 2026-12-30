package com.qusay.netiscontroller.data.operations

import com.google.gson.JsonObject
import com.qusay.netiscontroller.data.repository.RouterRepository
import com.qusay.netiscontroller.data.router.*
import com.qusay.netiscontroller.di.NetworkWrites
import com.qusay.netiscontroller.domain.blocking.*
import com.qusay.netiscontroller.domain.model.ConnectionStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import javax.inject.Inject
import javax.inject.Singleton

private fun JsonObject.text(key: String) = get(key)?.takeIf { it.isJsonPrimitive }?.asString
private fun JsonObject.pick(keys: String): Fields = keys.split(' ').mapNotNull { key -> text(key)?.let { key to it } }.toMap()

internal fun JsonObject.primaryWan(): JsonObject? {
    val rows = get("wan")?.takeIf { it.isJsonArray }?.asJsonArray?.mapNotNull {
        it.takeIf { row -> row.isJsonObject }?.asJsonObject
    }.orEmpty()
    val wan = rows.singleOrNull { it.text("id") == "1" }
        ?: rows.singleOrNull()?.takeIf { it.text("id") == null } ?: return null
    return wan.takeIf { it.text("ifIndex")?.let { index -> index == "1" } != false }
}

internal fun networkFields(json: JsonObject): Fields {
    val root = json.pick("lanIpAddr lanSubMask lanDefGw dhcpEnabled dhcpClientStart dhcpClientEnd dhcpLeaseTime lanAutoDns lanDns1 lanDns2 " +
        "nic0Addr nic1Addr macClone st_wanMacAddr ipv6LanDhcp ipv6LanDhcpMin ipv6LanDhcpMax ipv6LanIpAddr ipv6PdEnable ipv6DnsAuto ipv6Dns1 ipv6Dns2 wl2g_idx")
    val wan = json.primaryWan() ?: return root
    return root + wan.pick("id ifIndex type dhcp mac dnsMode dns1 dns2 ipAddr subMask defGw ipoeMtu pppMtu l2tpMtu pptpMtu connType servDomain servName acName mppe " +
        "ver ipv6Type ipv6Dhcp ipv6WanIpAddr ipv6WanDefGw ipv6PppSession ipv6ConnType ipv6ServName ipv6AcName ipv6MtuSize ipv6IdleTime")
}

internal fun modeFields(json: JsonObject) = json.pick("opMode dhcpEnabled wl2g_idx lanIpAddr lanSubMask lanDefGw dns1 dns2 dnsMode wispWanId wlanAlias wl_idx wlanEnabled ssid encrypt wpaPskType wpaPskFormat")

internal fun reservations(json: JsonObject): Reservations {
    val list = json["dhcpRsvdIpList"]?.takeIf { it.isJsonArray }?.asJsonArray
    val rows = list?.toList().orEmpty().mapNotNull { entry ->
        val obj = entry.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
        val ip = obj.text("ipAddr") ?: return@mapNotNull null
        val mac = obj.text("macAddr") ?: return@mapNotNull null
        val name = obj.text("comment").orEmpty()
        val decoded = if (name.isEmpty()) "" else Base64Codec.decodeUtf8(name) ?: return@mapNotNull null
        Binding((obj.text("id") ?: obj.text("index"))?.toIntOrNull(), decoded, ip, mac)
    }
    return Reservations(json.text("lanIpAddr").orEmpty(), json.text("lanSubMask").orEmpty(),
        json.text("dhcpClientStart").orEmpty(), json.text("dhcpClientEnd").orEmpty(),
        when (json.text("dhcpRsvdIpEnabled")) { "1" -> true; "0" -> false; else -> null },
        json.text("dhcpRsvdIpNum")?.toIntOrNull()?.takeIf { list == null && it == 0 || list?.size() == it }, rows)
}

internal enum class NetworkResult { LOCKED, STALE, BUSY, UNVERIFIED, VERIFIED, RECONNECT }

internal class NetworkGateway(
    private val gate: RouterWriteGate,
    private val read: suspend () -> NetworkSnapshot?,
    private val post: suspend (String, Fields) -> String?,
) {
    suspend fun apply(before: NetworkSnapshot, plan: NetworkPlan): NetworkResult {
        if (!gate.enabled) return NetworkResult.LOCKED
        if (read() != before || before.host.isBlank()) return NetworkResult.STALE
        val fields = plan.fields
        if (fields["wan"] == "mod" && (before.config["id"] != "1" || before.config["ifIndex"] != "1")) {
            return NetworkResult.STALE
        }
        // Do not report an unchanged public snapshot as verification of a secret-only update.
        val includesCredential = listOf("pppPassword", "ipv6Password", "wpaPsk").any { !fields[it].isNullOrEmpty() }
        val alreadyMatched = includesCredential && plan.matches(before)
        var token = post(NetisPaths.SKK_SET, plan.fields)
        for (step in 1..60) {
            if (token != "SETTING") break
            delay(1000)
            token = post(NetisPaths.RESULT, emptyMap())
        }
        if (token == "LOCK") return NetworkResult.BUSY
        if (token != "SUCCESS") return NetworkResult.UNVERIFIED
        if (plan.reboot) return NetworkResult.RECONNECT
        val after = read() ?: return NetworkResult.UNVERIFIED
        if (alreadyMatched || after.host != before.host || !plan.matches(after)) return NetworkResult.UNVERIFIED
        return NetworkResult.VERIFIED
    }
}

/** No automatic survey, no authorization retry around a write, no shared write capability with QoS. */
@Singleton
internal class NetworkEditorStore @Inject constructor(
    private val session: SessionManager,
    private val api: NetisRouterApi,
    private val repo: RouterRepository,
    private val transport: NetisCgiClient,
    private val executor: OperationExecutor,
    @NetworkWrites private val gate: RouterWriteGate,
    private val macGate: RouterWriteGate,
) {
    private val lock = Mutex()
    val canWrite get() = gate.enabled
    val canBlock get() = macGate.enabled
    private val gateway = NetworkGateway(gate, ::read) { path, fields ->
        (transport.postForm(path, fields) as? CgiOutcome.Http)?.takeIf { it.code in 200..299 }
            ?.body?.let(LenientJson::parseArray)?.firstOrNull()?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString
    }

    suspend fun read(): NetworkSnapshot? {
        val active = session.authState.value as? AuthState.LoggedIn ?: return null
        if (repo.state.value.connection != ConnectionStatus.CONNECTED) return null
        val config = (session.authorized { api.networkConfiguration() } as? ApiResult.Success)?.value ?: return null
        if (config["lanIpAddr"].isNullOrBlank()) return null
        val book = (session.authorized { api.addressReservations() } as? ApiResult.Success)?.value
        val mode = (session.authorized { api.operationMode() } as? ApiResult.Success)?.value.orEmpty().toMutableMap()
        if (mode.isNotEmpty() && mode["wl2g_idx"] == null) {
            (config["wl2g_idx"] ?: repo.state.value.wlan?.wl2gIdx?.toString())?.let { mode["wl2g_idx"] = it }
        }
        if (session.authState.value != active) return null
        return NetworkSnapshot(active.host, config, book, mode)
    }

    suspend fun save(before: NetworkSnapshot, plan: NetworkPlan): NetworkResult {
        if (!lock.tryLock()) return NetworkResult.BUSY
        return try { gateway.apply(before, plan) } finally { lock.unlock() }
    }

    // A reservation is not a deny rule. Revalidate the row and the requested direction independently.
    suspend fun block(before: NetworkSnapshot, row: Binding, deny: Boolean): NetworkResult {
        if (!canBlock) return NetworkResult.LOCKED
        if (!lock.tryLock()) return NetworkResult.BUSY
        try {
            if (read() != before || before.book?.rows?.contains(row) != true) return NetworkResult.STALE
            val filter = (repo.refreshFilter() as? ApiResult.Success)?.value ?: return NetworkResult.STALE
            if (MacFilterInspector.mode(filter) != MacFilterMode.BLACKLIST || MacFilterInspector.isBlocked(row.mac, filter) == deny)
                return NetworkResult.STALE
            val target = runCatching { normalizedMac(row.mac) }.getOrNull() ?: return NetworkResult.STALE
            val plan = if (deny) {
                val self = before.config["macClone"]?.let { runCatching { normalizedMac(it) }.getOrNull() }
                if (self == null || self == target) return NetworkResult.STALE
                MacFilterPlanner.planBlock(target, Base64Codec.encodeUtf8(row.name), filter, repo.protectedDevices(), row.ip, row.name)
            } else {
                val entry = filter.list.singleOrNull { it.rule == 0 && it.mac.replace('-', ':').equals(target, true) }
                    ?: return NetworkResult.STALE
                MacFilterPlanner.planUnblock(entry, filter)
            }
            if (plan !is BlockPlanResult.Ready || (session.authState.value as? AuthState.LoggedIn)?.host != before.host)
                return NetworkResult.STALE
            if (executor.run(plan.request) !is OperationResult.Success) return NetworkResult.UNVERIFIED
            val updated = (repo.refreshFilter() as? ApiResult.Success)?.value ?: return NetworkResult.UNVERIFIED
            return if (MacFilterInspector.mode(updated) == MacFilterMode.BLACKLIST && MacFilterInspector.isBlocked(target, updated) == deny)
                NetworkResult.VERIFIED else NetworkResult.UNVERIFIED
        } finally { lock.unlock() }
    }
}
