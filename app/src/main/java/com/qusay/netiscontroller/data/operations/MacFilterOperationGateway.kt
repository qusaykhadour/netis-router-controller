package com.qusay.netiscontroller.data.operations

import com.qusay.netiscontroller.data.local.OperationDao
import com.qusay.netiscontroller.data.local.OperationHistoryEntity
import com.qusay.netiscontroller.data.router.ApiResult
import com.qusay.netiscontroller.data.router.CgiOutcome
import com.qusay.netiscontroller.data.router.LenientJson
import com.qusay.netiscontroller.data.router.NetisPaths
import com.qusay.netiscontroller.data.router.RouterApi
import com.qusay.netiscontroller.data.router.RouterWriteTransport
import com.qusay.netiscontroller.domain.devices.DeviceMerger
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import java.util.UUID

interface RouterWriteGate { val enabled: Boolean }
class DisabledRouterWriteGate : RouterWriteGate { override val enabled: Boolean = false }

interface OperationHistoryWriter {
    suspend fun record(request: OperationRequest, result: String, error: String? = null)
}

object NoopOperationHistoryWriter : OperationHistoryWriter {
    override suspend fun record(request: OperationRequest, result: String, error: String?) = Unit
}

class RoomOperationHistoryWriter(
    private val dao: OperationDao,
    private val clock: com.qusay.netiscontroller.util.Clock,
) : OperationHistoryWriter {
    override suspend fun record(request: OperationRequest, result: String, error: String?) {
        dao.upsert(
            OperationHistoryEntity(
                type = request.type.toString(),
                target = request.targetMac?.let(DeviceMerger::normalizeMac),
                requestedAt = clock.now(),
                finishedAt = clock.now(),
                result = result,
                error = error,
            ),
        )
    }
}

/** MAC filter writer. The write gate is deliberately disabled until the documented live gate passes. */
class MacFilterOperationGateway(
    private val transport: RouterWriteTransport,
    private val api: RouterApi,
    private val history: OperationHistoryWriter,
    private val writeGate: RouterWriteGate,
    private val pollDelayMs: Long = 1_000L,
) : RouterOperationGateway {
    override suspend fun execute(request: OperationRequest): OperationResult {
        if (!writeGate.enabled) {
            history.record(request, "FAILED", "WRITE_GATE_DISABLED")
            return OperationResult.Failure(OperationFailure.NotEnabled)
        }
        if (request.type != OperationType.BlockMac && request.type != OperationType.UnblockMac) {
            return OperationResult.Failure(OperationFailure.Rejected("UNSUPPORTED_OPERATION"))
        }
        val response = transport.postForm(NetisPaths.SKK_SET, request.fields)
        when (response) {
            is CgiOutcome.NetworkError -> return failed(request, OperationFailure.Rejected(response.cause.message))
            is CgiOutcome.RejectedHost -> return failed(request, OperationFailure.Rejected("REJECTED_HOST"))
            is CgiOutcome.Http -> {
                if (response.code !in 200..299) return failed(request, OperationFailure.Rejected("HTTP_${response.code}"))
                when (firstToken(response.body)) {
                    "SUCCESS" -> Unit
                    "SETTING" -> {
                        var completed = false
                        var pollFailure: OperationFailure? = null
                        for (attempt in 0 until 60) {
                            delay(pollDelayMs)
                            when (val poll = transport.postForm(NetisPaths.RESULT, emptyMap())) {
                                is CgiOutcome.Http -> when (firstToken(poll.body)) {
                                    "SUCCESS" -> {
                                        completed = true
                                        break
                                    }
                                    "SETTING" -> Unit
                                    "LOCK" -> {
                                        pollFailure = OperationFailure.Busy
                                        break
                                    }
                                    else -> {
                                        pollFailure = OperationFailure.Rejected("INVALID_RESULT_RESPONSE")
                                        break
                                    }
                                }
                                is CgiOutcome.NetworkError -> {
                                    pollFailure = OperationFailure.Rejected(poll.cause.message)
                                    break
                                }
                                is CgiOutcome.RejectedHost -> {
                                    pollFailure = OperationFailure.Rejected("REJECTED_HOST")
                                    break
                                }
                            }
                        }
                        if (!completed) return failed(request, pollFailure ?: OperationFailure.Rejected("RESULT_POLL_FAILED"))
                    }
                    "LOCK" -> return failed(request, OperationFailure.Busy)
                    else -> return failed(request, OperationFailure.Rejected("INVALID_SET_RESPONSE"))
                }
            }
        }
        val verified = verify(request)
        if (!verified) return failed(request, OperationFailure.VerificationFailed)
        history.record(request, "SUCCESS")
        return OperationResult.Success(OperationReceipt(UUID.randomUUID().toString()))
    }

    private suspend fun verify(request: OperationRequest): Boolean {
        val result = api.readFilter()
        if (result !is ApiResult.Success) return false
        val mac = request.targetMac?.let(DeviceMerger::normalizeMac) ?: return false
        val denied = result.value.list.any {
            it.rule == 0 && DeviceMerger.normalizeMac(it.mac) == mac
        }
        return if (request.type == OperationType.BlockMac) denied else !denied
    }

    private suspend fun failed(request: OperationRequest, failure: OperationFailure): OperationResult.Failure {
        history.record(request, "FAILED", failure.toString())
        return OperationResult.Failure(failure)
    }

    private fun firstToken(body: String): String? = LenientJson.parseArray(body)
        ?.firstOrNull()
        ?.let { (it as? JsonPrimitive)?.takeUnless { p -> p is JsonNull }?.content }
}
