package com.qusay.netiscontroller.ui.screens.devices

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qusay.netiscontroller.data.repository.DeviceRepository
import com.qusay.netiscontroller.data.repository.RouterRepository
import com.qusay.netiscontroller.data.repository.UsageRepository
import com.qusay.netiscontroller.domain.devices.KnownDeviceView
import com.qusay.netiscontroller.domain.model.RouterRepositoryState
import com.qusay.netiscontroller.domain.usage.BillingCycle
import com.qusay.netiscontroller.domain.usage.UsageSummary
import com.qusay.netiscontroller.util.Clock
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.ZoneId
import javax.inject.Inject

@HiltViewModel
class DevicesTabViewModel @Inject constructor(
    private val deviceRepo: DeviceRepository,
    routerRepo: RouterRepository,
    usageRepo: UsageRepository,
    clock: Clock,
    zone: ZoneId,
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

    fun updateMetadata(mac: String, customName: String?, category: String?, icon: String?) {
        viewModelScope.launch { deviceRepo.updateMetadata(mac, customName, category, icon) }
    }
}
