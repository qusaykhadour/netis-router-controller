package com.qusay.netiscontroller.data.operations

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import com.qusay.netiscontroller.data.repository.RouterRepository
import com.qusay.netiscontroller.data.router.*
import com.qusay.netiscontroller.di.NetworkWrites
import com.qusay.netiscontroller.domain.blocking.*
import com.qusay.netiscontroller.domain.model.ConnectionStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import javax.inject.Inject
import javax.inject.Singleton

private fun JsonObject.text(key: String) = (get(key) as? JsonPrimitive)?.takeUnless { it is JsonNull }?.content
private fun JsonObject.pick(keys: String): Fields = keys.split(' ').mapNotNull { key -> text(key)?.let { key to it } }.toMap()

internal fun JsonObject.primaryWan(): JsonObject? {
    val rows = (get("wan") as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
    val wan = rows.singleOrNull { it.text("id") == "1" }
        ?: rows.singleOrNull()?.takeIf { it.text("id") == null } ?: return null
    return wan.takeIf { it.text("ifIndex")?.let { index -> index == "1" } != false }
}

internal fun networkFields(json: JsonObject): Fields {
    val root = json.pick("lanIpAddr lanSubMask lanDefGw dhcpEnabled dhcpClientStart dhcpClientEnd dhcpLeaseTime lanAutoDns lanDns1 lanDns2 " +
        "nic0Addr nic1Addr macClone st_wanMacAddr dnsMode dns1 dns2 ipv6LanDhcp ipv6LanDhcpMin ipv6LanDhcpMax ipv6LanIpAddr ipv6PdEnable ipv6DnsAuto ipv6Dns1 ipv6Dns2 wl2g_idx")
    val wan = json.primaryWan() ?: return root
    return root + wan.pick("id ifIndex type dhcp mac dnsMode dns1 dns2 ipAddr subMask defGw ipoeMtu pppMtu l2tpMtu pptpMtu connType servDomain servName acName mppe " +
        "ver ipv6Type ipv6Dhcp ipv6WanIpAddr ipv6WanDefGw ipv6PppSession ipv6ConnType ipv6ServName ipv6AcName ipv6MtuSize ipv6IdleTime")
}

private fun JsonObject.uplinkIndex(): Int? = text("wl2g_idx")?.toIntOrNull()?.takeIf { it in 0..1 }?.plus(5)

internal fun modeFields(json: JsonObject): Fields {
    val root = json.pick("opMode dhcpEnabled wl2g_idx lanIpAddr lanSubMask lanDefGw dns1 dns2 dnsMode")
    val index = json.uplinkIndex() ?: return root
    val radio = json.wlanObjectAt(index) ?: return root
    return root + ("wl_idx" to index.toString()) + radio.pick("wlanEnabled ssid encrypt wpaPskType wpaPskFormat")
}

private val wanCredentials = setOf("pppUsername", "pppPassword", "ipv6Username", "ipv6Password")

/** Compare in-place; never return the credentials in a snapshot or in the UI result. */
internal fun networkCredentialsMatch(json: JsonObject, fields: Fields, mode: Boolean): Boolean {
    if (mode) {
        val index = json.uplinkIndex()?.takeIf { it.toString() == fields["wl_idx"] } ?: return false
        return json.wlanObjectAt(index)?.text("wpaPsk") == fields["wpaPsk"]
    }
    val wan = json.primaryWan()?.takeIf { it.text("id") == "1" && it.text("ifIndex") == "1" } ?: return false
    return fields.filterKeys { it in wanCredentials }.all { (key, expected) -> wan.text(key) == expected }
}

internal fun reservations(json: JsonObject): Reservations {
    val list = json["dhcpRsvdIpList"] as? JsonArray
    val rows = list.orEmpty().mapNotNull { entry ->
        val obj = entry as? JsonObject ?: return@mapNotNull null
        val ip = obj.text("ipAddr") ?: return@mapNotNull null
        val mac = obj.text("macAddr") ?: return@mapNotNull null
        val name = obj.text("comment").orEmpty()
        val decoded = if (name.isEmpty()) "" else Base64Codec.decodeUtf8(name) ?: return@mapNotNull null
        Binding((obj.text("id") ?: obj.text("index"))?.toIntOrNull(), decoded, ip, mac)
    }
    return Reservations(json.text("lanIpAddr").orEmpty(), json.text("lanSubMask").orEmpty(),
        json.text("dhcpClientStart").orEmpty(), json.text("dhcpClientEnd").orEmpty(),
        when (json.text("dhcpRsvdIpEnabled")) { "1" -> true; "0" -> false; else -> null },
        json.text("dhcpRsvdIpNum")?.toIntOrNull()?.takeIf { list?.size == it && rows.size == it }, rows)
}

internal enum class NetworkResult { LOCKED, STALE, BUSY, UNVERIFIED, VERIFIED, RECONNECT }

internal class NetworkGateway(
    private val gate: RouterWriteGate,
    private val read: suspend () -> NetworkSnapshot?,
    private val verifyCredentials: suspend (Fields) -> Boolean = { false },
    private val post: suspend (String, Fields) -> String?,
) {
    suspend fun apply(before: NetworkSnapshot, plan: NetworkPlan): NetworkResult {
        if (!gate.enabled) return NetworkResult.LOCKED
        if (read() != before || before.host.isBlank()) return NetworkResult.STALE
        val fields = plan.fields
        if (fields["wan"] == "mod" && (before.config["id"] != "1" || before.config["ifIndex"] != "1")) {
            return NetworkResult.STALE
        }
        val includesCredential = fields.keys.any { it in wanCredentials } || !fields["wpaPsk"].isNullOrEmpty()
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
        if (after.host != before.host || !plan.matches(after)) return NetworkResult.UNVERIFIED
        if (includesCredential && !verifyCredentials(fields)) return NetworkResult.UNVERIFIED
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
    private val gateway = NetworkGateway(gate, { read(allowReauthentication = false) }, { fields ->
        (api.verifyNetworkCredentials(fields) as? ApiResult.Success)?.value == true
    }) { path, fields ->
        (transport.postForm(path, fields) as? CgiOutcome.Http)?.takeIf { it.code in 200..299 }
            ?.body?.let(LenientJson::parseArray)?.firstOrNull()
            ?.let { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
    }

    suspend fun read(allowReauthentication: Boolean = true): NetworkSnapshot? {
        val active = session.authState.value as? AuthState.LoggedIn ?: return null
        if (repo.state.value.connection != ConnectionStatus.CONNECTED) return null
        suspend fun <T> fetch(call: suspend () -> ApiResult<T>) = if (allowReauthentication) session.authorized(call) else call()
        val config = (fetch { api.networkConfiguration() } as? ApiResult.Success)?.value ?: return null
        if (config["lanIpAddr"].isNullOrBlank()) return null
        val book = (fetch { api.addressReservations() } as? ApiResult.Success)?.value
        val mode = (fetch { api.operationMode() } as? ApiResult.Success)?.value.orEmpty()
        if (session.authState.value !== active) return null
        return NetworkSnapshot(active.host, config, book, mode, active)
    }

    suspend fun save(before: NetworkSnapshot, plan: NetworkPlan): NetworkResult {
        if (!lock.tryLock()) return NetworkResult.BUSY
        return try {
            executor.exclusive {
                session.withVerifiedWriteSession(before.session, { it.supportsNetworkWrite }) {
                    gateway.apply(before, plan)
                } ?: NetworkResult.STALE
            } ?: NetworkResult.BUSY
        } finally { lock.unlock() }
    }

    // A reservation is not a deny rule. Revalidate the row and the requested direction independently.
    suspend fun block(before: NetworkSnapshot, row: Binding, deny: Boolean): NetworkResult {
        if (!canBlock) return NetworkResult.LOCKED
        if (!lock.tryLock()) return NetworkResult.BUSY
        try {
            val active = repo.activeSession ?: return NetworkResult.STALE
            if (active !== before.session || read() != before || before.book?.rows?.contains(row) != true) return NetworkResult.STALE
            suspend fun filterForSession() = (repo.forActiveSession(active) { repo.refreshFilter() } as? ApiResult.Success)?.value
            val filter = filterForSession() ?: return NetworkResult.STALE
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
            if (plan !is BlockPlanResult.Ready || repo.activeSession !== active || active.host != before.host)
                return NetworkResult.STALE
            if (executor.run(plan.request) !is OperationResult.Success) return NetworkResult.UNVERIFIED
            val updated = filterForSession() ?: return NetworkResult.UNVERIFIED
            return if (MacFilterInspector.mode(updated) == MacFilterMode.BLACKLIST && MacFilterInspector.isBlocked(target, updated) == deny)
                NetworkResult.VERIFIED else NetworkResult.UNVERIFIED
        } finally { lock.unlock() }
    }
}
