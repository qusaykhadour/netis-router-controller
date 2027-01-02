package com.qusay.netiscontroller.ui.screens.devices

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qusay.netiscontroller.data.operations.OperationExecutor
import com.qusay.netiscontroller.data.operations.OperationResult
import com.qusay.netiscontroller.data.repository.DeviceRepository
import com.qusay.netiscontroller.data.repository.RouterRepository
import com.qusay.netiscontroller.data.repository.UsageRepository
import com.qusay.netiscontroller.domain.blocking.BlockPlanResult
import com.qusay.netiscontroller.domain.blocking.MacFilterInspector
import com.qusay.netiscontroller.domain.blocking.MacFilterPlanner
import com.qusay.netiscontroller.domain.devices.KnownDeviceView
import com.qusay.netiscontroller.domain.devices.DeviceMerger
import com.qusay.netiscontroller.domain.model.RouterRepositoryState
import com.qusay.netiscontroller.domain.usage.BillingCycle
import com.qusay.netiscontroller.domain.usage.UsageSummary
import com.qusay.netiscontroller.util.Clock
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.ZoneId
import javax.inject.Inject

@HiltViewModel
class DevicesTabViewModel @Inject constructor(
    private val deviceRepo: DeviceRepository,
    private val routerRepo: RouterRepository,
    usageRepo: UsageRepository,
    clock: Clock,
    zone: ZoneId,
    private val operationExecutor: OperationExecutor,
) : ViewModel() {
    val devices: StateFlow<List<KnownDeviceView>> =
        deviceRepo.devices.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), deviceRepo.devices.value)

    val routerState: StateFlow<RouterRepositoryState> = routerRepo.state

    // One timer and query for all live consumers. Re-read wall time on restart and wake.
    @OptIn(ExperimentalCoroutinesApi::class)
    val todayUsage: StateFlow<UsageSummary?> = flow {
        while (true) {
            val today = BillingCycle.lastDaysRange(clock.now(), 1, zone)
            emit(today)
            delay((today.endExclusive - clock.now()).coerceAtLeast(1L))
        }
    }.distinctUntilChanged().flatMapLatest { today ->
        flow<UsageSummary?> {
            emit(null) // Never label the previous day's total as today's while Room loads.
            emitAll(usageRepo.observeSummary(today))
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(replayExpirationMillis = 0), null)

    val lastSampleAt: StateFlow<Long?> = usageRepo.lastSample
        .map { it?.at }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), usageRepo.lastSample.value?.at)

    private val _macFilterActionRunning = MutableStateFlow(false)
    val macFilterActionRunning: StateFlow<Boolean> = _macFilterActionRunning.asStateFlow()

    fun updateMetadata(mac: String, customName: String?, category: String?, icon: String?) {
        val active = routerRepo.activeSession ?: return
        viewModelScope.launch {
            routerRepo.forActiveSession(active) { deviceRepo.updateMetadata(mac, customName, category, icon) }
        }
    }

    fun toggleMacFilter(device: KnownDeviceView) {
        val active = routerRepo.activeSession ?: return
        viewModelScope.launch {
            if (routerRepo.activeSession !== active || !_macFilterActionRunning.compareAndSet(false, true)) return@launch
            try {
                val filter = routerRepo.state.value.filter
                val normalized = DeviceMerger.normalizeMac(device.mac) ?: return@launch
                val plan = if (MacFilterInspector.isBlocked(normalized, filter)) {
                    val entry = MacFilterInspector.denyEntries(filter).firstOrNull { it.mac == normalized }
                        ?: return@launch
                    MacFilterPlanner.planUnblock(entry, filter)
                } else {
                    MacFilterPlanner.planBlock(
                        mac = device.mac,
                        commentB64 = "Kg==",
                        filter = filter,
                        protected = routerRepo.protectedDevices(),
                        targetIp = device.ip,
                        targetHostname = device.routerHostname,
                    )
                }
                if (plan is BlockPlanResult.Ready) {
                    if (operationExecutor.run(plan.request) is OperationResult.Success) {
                        routerRepo.forActiveSession(active) { routerRepo.refreshFilter() }
                    }
                }
            } finally {
                _macFilterActionRunning.value = false
            }
        }
    }
}
