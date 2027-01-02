package com.qusay.netiscontroller.data.operations

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import com.qusay.netiscontroller.data.router.CgiOutcome
import com.qusay.netiscontroller.data.router.LenientJson
import com.qusay.netiscontroller.data.router.NetisPaths
import com.qusay.netiscontroller.data.router.RouterCapabilityRegistry
import com.qusay.netiscontroller.data.router.RouterWriteTransport
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import java.util.UUID

enum class DiagnosticMode(val wireValue: Int) { Ping(1), Tracert(2) }
enum class LatencyBand { Good, Fair, High }

data class DiagnosticLine(val text: String, val latencyMs: Double?) {
    val band: LatencyBand? get() = latencyMs?.let {
        when {
            it < 50 -> LatencyBand.Good
            it < 150 -> LatencyBand.Fair
            else -> LatencyBand.High
        }
    }
}

internal data class DiagnosticSample(val idle: Boolean, val lines: List<DiagnosticLine> = emptyList())

private val dnsLabel = Regex("[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?")
private val latency = Regex("(?<![0-9A-Za-z.,<>-])([0-9]{1,6}(?:[.,][0-9]{1,3})?)\\s*ms\\b", RegexOption.IGNORE_CASE)

/** No DNS resolution, shell metacharacters, URLs or flags; match the page's 31-character limit. */
internal fun validDiagnosticTarget(raw: String): String? {
    val target = raw.trim()
    if (target.isEmpty() || target.length > 31) return null
    val labels = target.split('.')
    return target.takeIf {
        if (target.all { it in '0'..'9' || it == '.' }) {
            labels.size == 4 && labels.all { (it.length == 1 || !it.startsWith('0')) && it.toIntOrNull()?.let { n -> n in 0..255 } == true }
        } else labels.all(dnsLabel::matches)
    }
}

internal class RouterToolsGateway(
    private val transport: RouterWriteTransport,
    private val gate: RouterWriteGate,
    private val workGate: com.qusay.netiscontroller.platform.LiveWorkGate = com.qusay.netiscontroller.platform.LiveWorkGate(),
    private val rebootSecondsProvider: () -> Int = { RouterCapabilityRegistry.Wf2409eV4014296.rebootSeconds },
) : RouterOperationGateway {
    val canWrite: Boolean get() = gate.enabled

    override suspend fun execute(request: OperationRequest) = execute(request) {}

    override suspend fun execute(request: OperationRequest, onRebootTick: (Int) -> Unit): OperationResult {
        if (!canWrite) return OperationResult.Failure(OperationFailure.NotEnabled)
        val reboot = request.type == OperationType.Reboot
        val expected = when (request.type) {
            OperationType.Reboot -> OperationRequest.reboot()
            OperationType.Diagnostic -> validatedDiagnostic(request.fields)
            else -> null
        }
        if (expected == null || request.fields != expected.fields) return OperationResult.Failure(OperationFailure.Rejected())
        val baseline = if (reboot) readUptime() ?: return unverified() else null
        if (!canWrite) return OperationResult.Failure(OperationFailure.NotEnabled)

        // The set form is submitted once. A missing reply is not permission to retry.
        var status = transport.postForm(NetisPaths.SKK_SET, expected.fields).token()
        for (attempt in 0 until 60) {
            if (status != "SETTING") break
            delay(POLL_MS)
            status = transport.postForm(NetisPaths.RESULT, emptyMap()).token()
        }
        if (status == "LOCK") return OperationResult.Failure(OperationFailure.Busy)
        if (status != "SUCCESS") return unverified()

        // For diagnostics this receipt only acknowledges the form; display poll output separately.
        if (baseline != null) {
            val rebootSeconds = rebootSecondsProvider()
            for (remaining in rebootSeconds downTo 0) {
                onRebootTick(remaining)
                if (remaining > 0) delay(POLL_MS)
            }
            for (elapsed in 0..30) {
                if (elapsed > 0) delay(POLL_MS)
                val uptime = readUptime()
                if (uptime != null && uptime < baseline && uptime <= rebootSeconds + elapsed) return accepted()
            }
            return unverified()
        }
        return accepted()
    }

    /** The only confirmed idle marker is not output and is not proof of a run on its own. */
    fun observeDiagnostic(maxPolls: Int = 180, awaitIdle: Boolean = false) = flow {
        var sawOutput = false
        repeat(maxPolls) {
            if (!canWrite) return@flow
            delay(POLL_MS)
            val sample = workGate.whileLive<DiagnosticSample?>(null) {
                if (canWrite) readDiagnostic() else null
            }
            if (!canWrite) return@flow
            emit(sample)
            if (sample?.idle == true && (sawOutput || awaitIdle)) return@flow
            if (!sample?.lines.isNullOrEmpty()) sawOutput = true
        }
    }

    private fun validatedDiagnostic(fields: Map<String, String>): OperationRequest? {
        val target = fields["IpAddr"]?.let(::validDiagnosticTarget) ?: return null
        val mode = DiagnosticMode.entries.find { it.wireValue.toString() == fields["type"] } ?: return null
        val start = when (fields["tools_set"]) { "1" -> true; "0" -> false; else -> return null }
        return OperationRequest.diagnostic(target, mode.wireValue, start)
    }

    private suspend fun readDiagnostic(): DiagnosticSample? {
        val result = read("diagnostic")?.get("result").stringOrNull() ?: return null
        if (result.trim() == "The Router is ready.") return DiagnosticSample(idle = true)
        val lines = result.take(MAX_OUTPUT_CHARS).splitToSequence(';')
            .map { line -> line.filterNot { it.isISOControl() && it != '\t' }.trim() }
            .filter { it.isNotEmpty() }.take(100)
            .map { line ->
                val time = latency.find(line)?.groupValues?.get(1)?.replace(',', '.')?.toDoubleOrNull()
                DiagnosticLine(line, time)
            }.toList()
        return lines.takeIf { it.isNotEmpty() }?.let { DiagnosticSample(idle = false, lines = it) }
    }

    // WF2409E exposes uptime in routerState, not in the routerInfo page response.
    private suspend fun readUptime(): Long? = read("routerState")?.get("uptime").stringOrNull()
        ?.toLongOrNull()?.takeIf { it >= 0 }

    private suspend fun read(app: String) = transport.postForm(
        NetisPaths.SKK_GET, mapOf("mode_name" to "skk_get", "wl_link" to "0", "app" to app),
    ).bodyOrNull()?.let(LenientJson::parseObject)

    private fun CgiOutcome.bodyOrNull() = (this as? CgiOutcome.Http)?.takeIf { it.code in 200..299 }?.body
    private fun CgiOutcome.token() = bodyOrNull()?.let(LenientJson::parseArray)?.firstOrNull().stringOrNull()
    private fun JsonElement?.stringOrNull() = (this as? JsonPrimitive)?.takeIf { it.isString }?.content
    private fun accepted() = OperationResult.Success(OperationReceipt(UUID.randomUUID().toString()))
    private fun unverified() = OperationResult.Failure(OperationFailure.VerificationFailed)

    private companion object {
        const val POLL_MS = 1_000L
        const val MAX_OUTPUT_CHARS = 16_384
    }
}
