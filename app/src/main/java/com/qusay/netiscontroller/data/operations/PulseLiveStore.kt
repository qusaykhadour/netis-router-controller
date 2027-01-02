package com.qusay.netiscontroller.data.operations

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import com.qusay.netiscontroller.data.operations.Feature.*
import com.qusay.netiscontroller.data.repository.RouterRepository
import com.qusay.netiscontroller.data.router.*
import com.qusay.netiscontroller.di.NetworkWrites
import com.qusay.netiscontroller.domain.model.ConnectionStatus
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Singleton

internal enum class PulseResult { VERIFIED, STALE, BUSY, UNVERIFIED, PARTIAL, PASSWORD_VERIFIED, PROTECTED }

internal class PulseBaseline(val session: AuthState.LoggedIn, val state: PulseSnapshot) {
    override fun toString() = "PulseBaseline(redacted)"
}

@Singleton
internal class PulseLiveStore @Inject constructor(
    private val session: SessionManager,
    private val api: NetisRouterApi,
    private val transport: NetisCgiClient,
    private val executor: OperationExecutor,
    private val repository: RouterRepository,
    @NetworkWrites private val gate: RouterWriteGate,
) {
    val canApply get() = gate.enabled && repository.state.value.connection == ConnectionStatus.CONNECTED

    suspend fun load(page: Feature): PulseBaseline? {
        val active = session.authState.value as? AuthState.LoggedIn ?: return null
        if (repository.state.value.connection != ConnectionStatus.CONNECTED) return null
        val state = if (page.readApp == null) PulseSnapshot(emptyMap()) else {
            (session.authorized { api.readPulse(page) { snapshot(page, it, editorSecrets = gate.enabled) } }
                as? ApiResult.Success)?.value ?: return null
        }
        if (active !== session.authState.value) return null
        if (page.readApp != null && state.values.isEmpty() && !state.hasRows) return null
        return PulseBaseline(active, state)
    }

    suspend fun apply(page: Feature, action: String, draft: Fields, baseline: PulseBaseline): PulseResult =
        executor.exclusive {
            if (!canApply) return@exclusive PulseResult.STALE
            session.withVerifiedWriteSession(baseline.session, { it.supportsNetworkWrite }) {
                save(page, action, draft, baseline.state)
            } ?: PulseResult.STALE
        } ?: PulseResult.BUSY

    private suspend fun save(page: Feature, action: String, draft: Fields, before: PulseSnapshot): PulseResult {
        val steps = try { liveSteps(page, draft, action) } catch (_: IllegalArgumentException) { return PulseResult.STALE }
        if (page.readApp != null) {
            val current = (api.readPulse(page) { snapshot(page, it, editorSecrets = true) } as? ApiResult.Success)?.value
                ?: return PulseResult.STALE
            if (!current.sameSettings(before, page)) return PulseResult.STALE
            if ((action != "save" || page in filterPrefixes) && !current.hasRows) return PulseResult.STALE
            if (action in setOf("mod", "del") && current.rows.none { it["id"] == draft["id"] }) return PulseResult.STALE
            if (action == "del_all" && current.rows.isEmpty()) return PulseResult.STALE
            if (page == MAC && !safeMacChange(action, steps.single(), current)) return PulseResult.PROTECTED
        }
        var completed = 0
        for (fields in steps) {
            if (!gate.enabled) return if (completed == 0) PulseResult.STALE else PulseResult.PARTIAL
            var status = post(NetisPaths.SKK_SET, fields)
            repeat(60) {
                if (status == "SETTING") {
                    delay(1_000)
                    status = post(NetisPaths.RESULT, emptyMap())
                }
            }
            if (status != "SUCCESS") return when {
                completed > 0 -> PulseResult.PARTIAL
                status == "LOCK" -> PulseResult.BUSY
                else -> PulseResult.UNVERIFIED
            }
            if (page == PASSWORD) return if (session.verifyChangedPassword(draft.getValue("password"))) {
                PulseResult.PASSWORD_VERIFIED
            } else PulseResult.UNVERIFIED
            val readback = api.readPulse(page) { json ->
                pulseMatches(page, fields, json, before.rows.size)
            }
            if ((readback as? ApiResult.Success)?.value != true) {
                return if (completed == 0) PulseResult.UNVERIFIED else PulseResult.PARTIAL
            }
            completed++
        }
        return PulseResult.VERIFIED
    }

    private suspend fun safeMacChange(action: String, fields: Fields, snapshot: PulseSnapshot): Boolean {
        if (action == "save" && fields["macFilterEnabled"] == "0") return true
        val protected = repository.protectedDevices()
        val localIps = repository.managingIpv4Addresses()
        if (localIps.isEmpty()) return false
        val state = (api.readRouterState() as? ApiResult.Success)?.value ?: return false
        val ownMac = state.arpList.filter { it.ip in localIps }.mapNotNull {
            runCatching { normalizedMac(it.mac) }.getOrNull()
        }.distinct().singleOrNull() ?: return false
        val blocked = (protected.routerMacs + ownMac).mapNotNull { runCatching { normalizedMac(it) }.getOrNull() }.toSet()
        val rows = snapshot.rows
        val selected = rows.singleOrNull { it["id"] == fields["id"] }
        fun mac(row: Fields) = row["macAddr"]?.let { runCatching { normalizedMac(it) }.getOrNull() }
        // Never enable a default-deny policy without an existing full-day allow rule for the managing phone.
        val mode = fields["macFilterMode"] ?: snapshot.values["mode"] ?: return false
        if (action == "save") return when (mode) {
            "0" -> rows.any { mac(it) == ownMac && it["rule"] == "1" && it["day"] == "127" && it["from"] == null } &&
                rows.none { mac(it) == ownMac && it["rule"] == "0" }
            "1" -> rows.none { mac(it) in blocked && it["rule"] == "0" }
            else -> false
        }
        if (action == "del_all") return snapshot.values["enabled"] == "0" || mode == "1"
        if (mode == "0" && snapshot.values["enabled"] != "0" && selected != null && mac(selected) in blocked) return false
        return fields["rule"] != "0" || mac(fields)?.let { it !in blocked } == true
    }

    private suspend fun post(path: String, fields: Fields): String? =
        (transport.postForm(path, fields) as? CgiOutcome.Http)?.takeIf { it.code in 200..299 }
            ?.body?.let(LenientJson::parseArray)?.firstOrNull()
            ?.let { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
}

private val commands = setOf("app", "wl_link", "mode_name", "multiple_sele", "access", "opmode_set", "wl_idx", "remote_set")
private fun matchesValue(key: String, actual: String?, expected: String): Boolean = when {
    actual == null -> false
    key in setOf("macAddr", "wlanMacAddr") -> actual.replace('-', ':').equals(expected, ignoreCase = true)
    key.endsWith("Enabled") || key == "pingWdogEnable" || key in advancedFlags ->
        actual == expected || actual.equals(if (expected == "1") "true" else "false", true)
    else -> actual == expected
}

internal fun pulseMatches(page: Feature, fields: Fields, json: JsonObject, priorCount: Int = 0): Boolean {
    val listKey = when (page) {
        PORT -> "portFwList"; SCHEDULE -> "scheduleList"; LOG -> "sys_log_list"
        else -> filterPrefixes[page]?.let { "${it}FilterList" }
    }
    val expected = fields.filterKeys { it !in commands && !it.endsWith("_set") && it != "time_set" }
    val action = listKey?.let(fields::get)
    if (listKey != null && action != null) {
        val state = snapshot(page, json)
        if (!state.hasRows) return false
        val rows = json.objects(listKey)
        val id = fields["id"]
        return when (action) {
            "del_all" -> rows.isEmpty()
            "del" -> id != null && rows.size == priorCount - 1 && rows.none { it.value("id") == id }
            "add", "mod" -> rows.size == priorCount + (if (action == "add") 1 else 0) && rows.count { row ->
                expected.filterKeys { it != listKey }.all { (key, value) -> matchesValue(key, row.value(key), value) }
            } == 1
            else -> false
        }
    }
    if (page == TIME && fields["ntpEnabled"] == "0") {
        val keys = listOf("date", "date2", "date3", "time", "time2", "time3")
        fun date(values: List<String?>): LocalDateTime? = runCatching {
            val (year, month, day, hour, minute) = values.map { requireNotNull(it?.toIntOrNull()) }
            LocalDateTime.of(year, month, day, hour, minute, values[5]!!.toInt())
        }.getOrNull()
        val requested = date(keys.map(fields::get)) ?: return false
        val actual = date(keys.map { json.value("sys_$it") }) ?: return false
        return json.bool01("ntpEnabled") == false && ChronoUnit.SECONDS.between(requested, actual) in 0..120
    }
    val radio = json.value("wl2g_idx")?.toIntOrNull()
    val slot = when (page) {
        POWER, WPS -> radio?.let { json.wlanObjectAt(it) }
        ADVANCED -> if (fields["app"] == "advance") radio?.let { json.wlanObjectAt(it) } else json
        GUEST -> radio?.let(::webGuestIndex)?.takeIf { it.toString() == fields["wl_idx"] }?.let { json.wlanObjectAt(it) }
        else -> json
    } ?: return false
    if (page == EXTENDER) {
        val index = fields["wl_idx"]?.toIntOrNull() ?: return false
        if (radio?.plus(5) != index) return false
        val wlan = json.wlanObjectAt(index) ?: return false
        return listOf("opMode", "dhcpEnabled").all { json.value(it) == fields[it] } &&
            listOf("ssid", "encrypt", "wlanEnabled", "wpaPsk", "wpaPskType", "wpaPskFormat").all { key ->
                fields[key]?.let { matchesValue(key, wlan.value(key), it) } ?: true
            }
    }
    return expected.isNotEmpty() && expected.all { (key, value) -> matchesValue(key, slot.value(key), value) }
}
