package com.qusay.netiscontroller.domain.blocking

import com.qusay.netiscontroller.data.operations.OperationRequest
import com.qusay.netiscontroller.data.operations.OperationType
import com.qusay.netiscontroller.data.operations.OperationValidator
import com.qusay.netiscontroller.data.operations.OperationContext
import com.qusay.netiscontroller.data.router.FilterData
import com.qusay.netiscontroller.data.router.MacFilterEntry
import com.qusay.netiscontroller.domain.devices.DeviceMerger

enum class MacFilterMode { DISABLED, BLACKLIST, WHITELIST, UNKNOWN }

object MacFilterInspector {
    fun mode(filter: FilterData?): MacFilterMode = when {
        filter == null -> MacFilterMode.UNKNOWN
        filter.enabled == false -> MacFilterMode.DISABLED
        filter.enabled == true && filter.mode == 1 -> MacFilterMode.BLACKLIST
        filter.enabled == true && filter.mode == 0 -> MacFilterMode.WHITELIST
        else -> MacFilterMode.UNKNOWN
    }

    fun denyEntries(filter: FilterData?): List<MacFilterEntry> = filter?.list.orEmpty().filter { it.rule == 0 }
        .mapNotNull { entry -> DeviceMerger.normalizeMac(entry.mac)?.let { entry.copy(mac = it) } }

    fun isBlocked(mac: String, filter: FilterData?): Boolean {
        val normalized = DeviceMerger.normalizeMac(mac) ?: return false
        return denyEntries(filter).any { it.mac == normalized }
    }
}

sealed interface BlockRefusal {
    data object WhitelistMode : BlockRefusal
    data object FilterDisabled : BlockRefusal
    data object ModeUnknown : BlockRefusal
    data object ProtectedDevice : BlockRefusal
    data object InvalidMac : BlockRefusal
    data object AlreadyBlocked : BlockRefusal
    data object NotBlocked : BlockRefusal
}

sealed interface BlockPlanResult {
    data class Ready(val request: OperationRequest) : BlockPlanResult
    data class Refused(val reason: BlockRefusal) : BlockPlanResult
}

data class ProtectedDevices(
    val localIps: Set<String> = emptySet(),
    val routerMacs: Set<String> = emptySet(),
    val routerIps: Set<String> = emptySet(),
    val gatewayIps: Set<String> = emptySet(),
)

object MacFilterPlanner {
    const val RULE_DENY = 0
    const val RULE_PERMIT = 1
    const val DAY_ALL = 127
    const val TIME_ALL = "all"

    fun planBlock(
        mac: String,
        commentB64: String,
        filter: FilterData?,
        protected: ProtectedDevices,
        targetIp: String?,
        @Suppress("UNUSED_PARAMETER") targetHostname: String?,
    ): BlockPlanResult {
        val normalized = DeviceMerger.normalizeMac(mac) ?: return BlockPlanResult.Refused(BlockRefusal.InvalidMac)
        if (protected.routerMacs.any { DeviceMerger.normalizeMac(it) == normalized }) return BlockPlanResult.Refused(BlockRefusal.ProtectedDevice)
        if (targetIp != null && (targetIp in protected.localIps || targetIp in protected.routerIps || targetIp in protected.gatewayIps)) {
            return BlockPlanResult.Refused(BlockRefusal.ProtectedDevice)
        }
        when (MacFilterInspector.mode(filter)) {
            MacFilterMode.DISABLED -> return BlockPlanResult.Refused(BlockRefusal.FilterDisabled)
            MacFilterMode.WHITELIST -> return BlockPlanResult.Refused(BlockRefusal.WhitelistMode)
            MacFilterMode.UNKNOWN -> return BlockPlanResult.Refused(BlockRefusal.ModeUnknown)
            MacFilterMode.BLACKLIST -> Unit
        }
        if (MacFilterInspector.isBlocked(normalized, filter)) return BlockPlanResult.Refused(BlockRefusal.AlreadyBlocked)
        // Netis expects the live `macFilterNum` counter as the id for a new rule;
        // do not derive an id from the list because deleted/sparse ids are valid.
        val nextId = filter?.macFilterNum ?: filter?.list?.size ?: 0
        return BlockPlanResult.Ready(OperationRequest.blockMac(normalized, nextId, commentB64))
    }

    fun planUnblock(entry: MacFilterEntry, filter: FilterData?): BlockPlanResult {
        val normalized = DeviceMerger.normalizeMac(entry.mac) ?: return BlockPlanResult.Refused(BlockRefusal.InvalidMac)
        if (!MacFilterInspector.isBlocked(normalized, filter)) return BlockPlanResult.Refused(BlockRefusal.NotBlocked)
        val id = entry.id ?: return BlockPlanResult.Refused(BlockRefusal.NotBlocked)
        return BlockPlanResult.Ready(OperationRequest.unblockMac(id, normalized, entry.commentRawB64.orEmpty()))
    }
}
