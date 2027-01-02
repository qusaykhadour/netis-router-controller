package com.qusay.netiscontroller.data.operations

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import com.qusay.netiscontroller.data.router.Base64Codec
import com.qusay.netiscontroller.data.router.CgiOutcome
import com.qusay.netiscontroller.data.router.LenientJson
import com.qusay.netiscontroller.data.router.NetisPaths
import com.qusay.netiscontroller.data.router.RouterCapabilityRegistry
import com.qusay.netiscontroller.data.router.RouterWriteTransport
import com.qusay.netiscontroller.data.router.toWlanData
import kotlinx.coroutines.delay
import java.util.UUID

/** One write at most. Transport errors after submission never cause an automatic retry. */
internal class WifiOperationGateway(
    private val transport: RouterWriteTransport,
    private val history: OperationHistoryWriter,
    private val writeGate: RouterWriteGate,
    private val pollDelayMs: Long = 1_000L,
    private val guestWriteVerified: Boolean = false,
    private val capabilities: RouterCapabilityRegistry = RouterCapabilityRegistry.Default,
) : RouterOperationGateway {
    override suspend fun execute(request: OperationRequest): OperationResult {
        val safeRecord = OperationRequest(OperationType.Wifi, emptyMap())
        suspend fun fail(failure: OperationFailure, code: String): OperationResult {
            history.record(safeRecord, "FAILED", code)
            return OperationResult.Failure(failure)
        }
        val baseline = request.wifiBaseline
        if (!writeGate.enabled || (baseline?.isGuest == true && !guestWriteVerified)) {
            return fail(OperationFailure.NotEnabled, "WIFI_WRITE_GATE_DISABLED")
        }
        if (request.type != OperationType.Wifi || baseline == null) {
            return fail(OperationFailure.Rejected(), "INVALID_WIFI_REQUEST")
        }
        val fields = request.fields
        val ssid = Base64Codec.decodeUtf8(fields["ssid"])
        val enabled = when (fields["wlanEnabled"]) { "1" -> true; "0" -> false; else -> null }
        val password = Base64Codec.decodeUtf8(fields["wpaPsk"]).orEmpty()
        val hidden = when (fields["broadSSID"]) { "1" -> true; "0" -> false; else -> null }
        val edit = if (ssid != null && enabled != null && hidden != null) WifiEdit(
            ssid, enabled, fields["channel"]?.toIntOrNull(), password, hidden,
            fields["encrypt"]?.toIntOrNull(), fields["wlanBand"]?.toIntOrNull(), fields["channelWidth"]?.toIntOrNull(),
        ) else null
        val planned = edit?.let(baseline::plan)
        if (edit == null || planned == null || planned.fields != fields) {
            return fail(OperationFailure.Rejected(), "INVALID_WIFI_REQUEST")
        }

        val current = readWlan()?.toWlanData()?.let { WifiSettings.from(it, baseline.slotIndex, capabilities) }
        if (current != baseline) return fail(OperationFailure.VerificationFailed, "WIFI_BASELINE_UNCONFIRMED")

        var status = transport.postForm(NetisPaths.SKK_SET, planned.fields).token()
        for (attempt in 0 until 60) {
            if (status != "SETTING") break
            delay(pollDelayMs)
            status = transport.postForm(NetisPaths.RESULT, emptyMap()).token()
        }
        if (status == "LOCK") return fail(OperationFailure.Busy, "ROUTER_BUSY")
        if (status != "SUCCESS") return fail(OperationFailure.VerificationFailed, "WIFI_ACK_UNCONFIRMED")

        val readback = readWlan()
        val actual = readback?.toWlanData()?.let { WifiSettings.from(it, baseline.slotIndex, capabilities) }
        val expected = baseline.editedSettings(edit)
        // Compare only the expected PSK, in-place; do not decode, return, or cache the router's secret.
        if (actual != expected || (expected.secured && readback?.pskAt(baseline.slotIndex) != fields["wpaPsk"])) {
            return fail(OperationFailure.VerificationFailed, "WIFI_READBACK_UNCONFIRMED")
        }
        history.record(safeRecord, "SUCCESS")
        return OperationResult.Success(OperationReceipt(UUID.randomUUID().toString()))
    }

    private suspend fun readWlan(): JsonObject? =
        transport.postForm(NetisPaths.SKK_GET, mapOf("mode_name" to "skk_get", "wl_link" to "0", "app" to "wlan"))
            .successfulBody()?.let(LenientJson::parseObject)

    private fun JsonObject.pskAt(index: Int): String? =
        ((get("wlan") as? JsonArray)?.getOrNull(index) as? JsonObject)
            ?.get("wpaPsk")?.let { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }

    private fun CgiOutcome.successfulBody(): String? = (this as? CgiOutcome.Http)?.takeIf { it.code in 200..299 }?.body

    private fun CgiOutcome.token(): String? = successfulBody()?.let(LenientJson::parseArray)?.firstOrNull()
        ?.let { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
}
