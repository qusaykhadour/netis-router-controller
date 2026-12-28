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
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
        deviceRepo.devices.stateIn(viewModelScope, SharingStarted.Eagerly, deviceRepo.devices.value)

    val routerState: StateFlow<RouterRepositoryState> = routerRepo.state

    val todayUsage: StateFlow<UsageSummary?> = usageRepo
        .observeSummary(BillingCycle.lastDaysRange(clock.now(), 1, zone))
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val lastSampleAt: StateFlow<Long?> = usageRepo.lastSample
        .map { it?.at }
        .stateIn(viewModelScope, SharingStarted.Eagerly, usageRepo.lastSample.value?.at)

    private val _macFilterActionRunning = MutableStateFlow(false)
    val macFilterActionRunning: StateFlow<Boolean> = _macFilterActionRunning.asStateFlow()

    fun updateMetadata(mac: String, customName: String?, category: String?, icon: String?) {
        viewModelScope.launch { deviceRepo.updateMetadata(mac, customName, category, icon) }
    }

    fun toggleMacFilter(device: KnownDeviceView) {
        if (_macFilterActionRunning.value) return
        viewModelScope.launch {
            _macFilterActionRunning.value = true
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
                        routerRepo.refreshFilter()
                    }
                }
            } finally {
                _macFilterActionRunning.value = false
            }
        }
    }
}
