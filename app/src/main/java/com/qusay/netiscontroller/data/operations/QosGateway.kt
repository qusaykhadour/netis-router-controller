package com.qusay.netiscontroller.data.operations

import com.qusay.netiscontroller.data.router.*
import com.qusay.netiscontroller.domain.devices.DeviceMerger
import kotlinx.coroutines.delay
import java.util.UUID

internal fun bandwidth(raw: String, maximum: Int, digits: Int): Long? = raw
    .takeIf { it.length in 1..digits && it.all { ch -> ch in '0'..'9' } }
    ?.toLongOrNull()?.takeIf { it <= maximum }

/** Transient authenticated baseline. Neither the client list nor the command goes in logs. */
data class QosSnapshot(val qos: QosData, val clients: List<ArpClient>, val router: String) {
    override fun toString() = "QosSnapshot(redacted)"
    val maximum get() = (qos.wireRateMbps ?: 1000).coerceIn(0, 9999)

    fun line(enabled: Boolean, up: String, down: String, confirmed: Boolean): OperationRequest? {
        if (qos.enabled == null || qos.speedUp == null || qos.speedDown == null || qos.ruleCount != qos.rules.size) return null
        if (qos.enabled && !enabled && !confirmed) return null
        val upload = bandwidth(up, maximum, 4) ?: return null
        val download = bandwidth(down, maximum, 4) ?: return null
        return OperationRequest(OperationType.QosLimit, mapOf(
            "mode_name" to "skk_set", "app" to "qos", "qos_arg_set" to "save", "wl_link" to "0",
            "qosEnabled" to if (enabled) "1" else "0", "qosSpeed_up" to upload.toString(),
            "qosSpeed_down" to download.toString(),
        ), qosBaseline = this, disableConfirmed = confirmed)
    }

    fun device(mac: String, up: String, down: String, remove: Boolean = false): OperationRequest? {
        val address = DeviceMerger.normalizeMac(mac) ?: return null
        val client = clients.singleOrNull { DeviceMerger.normalizeMac(it.mac) == address } ?: return null
        val index = client.qosIndex ?: return null
        val count = qos.ruleCount ?: return null
        if (qos.enabled != true || index < 0 || count != qos.rules.size || address == DeviceMerger.normalizeMac(router)) return null
        val matches = qos.rules.filter { it.macAddr?.let(DeviceMerger::normalizeMac) == address }
        if (index == 0 && (remove || matches.isNotEmpty())) return null
        if (index != 0 && matches.singleOrNull()?.id != index) return null
        val upload = bandwidth(up, 65535, 5) ?: return null
        val download = bandwidth(down, 65535, 5) ?: return null
        if (remove && (upload != 0L || download != 0L)) return null
        val plan = OperationRequest.qosLimit(client.mac, if (index == 0) count else index, index != 0,
            upload, download, client.hostNameRawB64.orEmpty())
        return plan.copy(qosBaseline = this, fields = if (remove) plan.fields + ("qosList" to "del") else plan.fields)
    }

    internal fun rebuild(request: OperationRequest): OperationRequest? {
        val f = request.fields
        return if (request.targetMac == null) line(f["qosEnabled"] == "1", f["qosSpeed_up"].orEmpty(),
            f["qosSpeed_down"].orEmpty(), request.disableConfirmed)
        else device(request.targetMac, f["ceil_up"].orEmpty(), f["ceil_down"].orEmpty(), f["qosList"] == "del")
    }

    internal fun verified(request: OperationRequest): Boolean {
        val before = request.qosBaseline ?: return false
        if (router != before.router || qos.ruleCount != qos.rules.size) return false
        val f = request.fields
        if (request.targetMac == null) return qos.enabled == (f["qosEnabled"] == "1") &&
            qos.speedUp?.toString() == f["qosSpeed_up"] && qos.speedDown?.toString() == f["qosSpeed_down"] &&
            qos.rules == before.qos.rules
        val target = DeviceMerger.normalizeMac(request.targetMac) ?: return false
        fun isTarget(r: QosRule) = r.macAddr?.let(DeviceMerger::normalizeMac) == target
        if (qos.enabled != true || qos.rules.filterNot(::isTarget) != before.qos.rules.filterNot(::isTarget)) return false
        val rows = qos.rules.filter(::isTarget)
        if (f["qosList"] == "del") return rows.isEmpty()
        val row = rows.singleOrNull() ?: return false
        return row.ceilUp?.toString() == f["ceil_up"] && row.ceilDown?.toString() == f["ceil_down"] &&
            row.rateUp == 0L && row.rateDown == 0L
    }
}

internal class QosGateway(
    private val gate: RouterWriteGate,
    private val read: suspend () -> QosSnapshot?,
    private val submit: suspend (String, Map<String,String>) -> String?,
) : RouterOperationGateway {
    override suspend fun execute(request: OperationRequest): OperationResult {
        if (!gate.enabled) return OperationResult.Failure(OperationFailure.NotEnabled)
        val failed = OperationResult.Failure(OperationFailure.VerificationFailed)
        val baseline = request.qosBaseline ?: return failed
        if (request.type != OperationType.QosLimit || baseline.rebuild(request) != request || read() != baseline) return failed
        var token = submit(NetisPaths.SKK_SET, request.fields)
        for (attempt in 1..60) {
            if (token != "SETTING") break
            delay(1000)
            token = submit(NetisPaths.RESULT, emptyMap())
        }
        if (token == "LOCK") return OperationResult.Failure(OperationFailure.Busy)
        if (token != "SUCCESS" || read()?.verified(request) != true) return failed
        return OperationResult.Success(OperationReceipt(UUID.randomUUID().toString()))
    }
}
