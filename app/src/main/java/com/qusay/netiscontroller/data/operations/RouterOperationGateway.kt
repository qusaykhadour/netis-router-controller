package com.qusay.netiscontroller.data.operations

import com.qusay.netiscontroller.domain.devices.DeviceMerger
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface OperationFailure {
    data object NotEnabled : OperationFailure
    data object VerificationFailed : OperationFailure
    data object Busy : OperationFailure
    data class Rejected(val raw: String? = null) : OperationFailure
}

data class OperationReceipt(val operationId: String)

sealed interface OperationResult {
    data class Success(val receipt: OperationReceipt) : OperationResult
    data class Failure(val failure: OperationFailure) : OperationResult
}

sealed interface OperationType {
    data object BlockMac : OperationType
    data object UnblockMac : OperationType
    data object QosLimit : OperationType
    data object Wifi : OperationType
    data object Diagnostic : OperationType
    data object Reboot : OperationType
}

data class OperationRequest(
    val type: OperationType,
    val fields: Map<String, String>,
    val targetMac: String? = null,
    val wifiBaseline: WifiSettings? = null,
    val qosBaseline: QosSnapshot? = null,
    val disableConfirmed: Boolean = false,
) {
    // Form fields can contain reversible Wi-Fi credentials. Never include them in logs.
    override fun toString(): String = "OperationRequest(type=$type)"

    companion object {
        fun blockMac(mac: String, nextRuleId: Int, commentB64: String = "") = OperationRequest(
            OperationType.BlockMac,
            mapOf(
                "app" to "mac_filter",
                "macFilterList" to "add",
                "id" to nextRuleId.toString(),
                "comment" to commentB64,
                "rule" to "0",
                "day" to "127",
                "time" to "all",
                "macAddr" to mac,
                "wl_link" to "0",
            ),
            targetMac = mac,
        )

        fun unblockMac(id: Int, mac: String, commentB64: String = "") = OperationRequest(
            OperationType.UnblockMac,
            mapOf(
                "mode_name" to "skk_set",
                "app" to "mac_filter",
                "macFilterList" to "del",
                "id" to id.toString(),
                "comment" to commentB64,
                "macAddr" to mac,
                "rule" to "0",
                "day" to "127",
                "time" to "all",
                "wl_link" to "0",
            ),
            targetMac = mac,
        )

        fun qosLimit(
            mac: String,
            id: Int,
            modifying: Boolean,
            upKBps: Long,
            downKBps: Long,
            commentB64: String = "",
        ): OperationRequest {
            require(id >= 0 && upKBps in 0L..65535L && downKBps in 0L..65535L)
            return OperationRequest(
            OperationType.QosLimit,
            mapOf(
                "app" to "qos",
                "qosList" to if (modifying) "mod" else "add",
                "id" to id.toString(),
                "macAddr" to mac,
                "comment" to commentB64,
                "rate_up" to "0",
                "rate_down" to "0",
                "ceil_up" to upKBps.toString(),
                "ceil_down" to downKBps.toString(),
                "wl_link" to "0",
            ),
            targetMac = mac,
        )
        }

        fun wifi(
            enabled: Boolean,
            hidden: Boolean,
            ssidB64: String,
            encrypt: Int,
            passwordB64: String?,
            band: Int,
            width: Int,
            channel: Int,
            radioIndex: Int = 0,
        ) = OperationRequest(
            OperationType.Wifi,
            buildMap {
                put("mode_name", "skk_set")
                put("app", "base")
                put("wl_base_set", "save")
                put("wscConfigured", "1")
                put("wl_idx", radioIndex.toString())
                put("wlanEnabled", if (enabled) "1" else "0")
                put("broadSSID", if (hidden) "1" else "0")
                put("ssid", ssidB64)
                put("encrypt", encrypt.toString())
                if (encrypt != 0 && passwordB64 != null) put("wpaPsk", passwordB64)
                put("wlanBand", band.toString())
                put("channelWidth", width.toString())
                put("channel", channel.toString())
                put("wl_link", "0")
            },
        )

        fun diagnostic(target: String, type: Int, start: Boolean) = OperationRequest(
            OperationType.Diagnostic,
            mapOf(
                "IpAddr" to target,
                "type" to type.toString(),
                "tools_set" to if (start) "1" else "0",
                "app" to "diagnostic",
                "wl_link" to "0",
            ),
        )

        fun reboot() = OperationRequest(
            OperationType.Reboot,
            mapOf(
                "mode_name" to "skk_set",
                "reboot_set" to "1",
                "app" to "reboot",
                "wl_link" to "0",
            ),
        )
    }
}

data class OperationContext(
    val filterEnabled: Boolean? = null,
    val blacklistMode: Boolean? = null,
    val managingMac: String? = null,
    val knownMacs: Set<String> = emptySet(),
)

enum class ValidationFailure { ManagingDevice, UnknownDevice, UnknownManagingDevice, FilterNotReady, InvalidTarget }

object OperationValidator {
    fun validate(request: OperationRequest, context: OperationContext): ValidationFailure? {
        if (request.type != OperationType.BlockMac) return null
        val target = request.targetMac?.let(DeviceMerger::normalizeMac) ?: return ValidationFailure.InvalidTarget
        val managingMac = context.managingMac?.let(DeviceMerger::normalizeMac)
        if (target == managingMac) return ValidationFailure.ManagingDevice
        if (context.knownMacs.none { DeviceMerger.normalizeMac(it) == target }) {
            return ValidationFailure.UnknownDevice
        }
        if (managingMac == null) return ValidationFailure.UnknownManagingDevice
        if (context.filterEnabled != true || context.blacklistMode != true) return ValidationFailure.FilterNotReady
        return null
    }
}

interface RouterOperationGateway {
    suspend fun execute(request: OperationRequest): OperationResult
    suspend fun execute(request: OperationRequest, onRebootTick: (Int) -> Unit): OperationResult = execute(request)
}

class DisabledRouterOperationGateway : RouterOperationGateway {
    override suspend fun execute(request: OperationRequest): OperationResult =
        OperationResult.Failure(OperationFailure.NotEnabled)
}

class OperationExecutor(private val gateway: RouterOperationGateway) {
    private val mutex = Mutex()

    suspend fun run(request: OperationRequest): OperationResult = mutex.withLock {
        gateway.execute(request)
    }

    suspend fun run(request: OperationRequest, onRebootTick: (Int) -> Unit): OperationResult = mutex.withLock {
        gateway.execute(request, onRebootTick)
    }

    internal suspend fun <T> exclusive(block: suspend () -> T): T? {
        if (!mutex.tryLock()) return null
        return try { block() } finally { mutex.unlock() }
    }
}
