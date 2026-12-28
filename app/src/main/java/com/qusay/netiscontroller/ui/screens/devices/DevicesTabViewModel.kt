package com.qusay.netiscontroller.ui.screens.devices

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qusay.netiscontroller.data.repository.DeviceRepository
import com.qusay.netiscontroller.data.repository.RouterRepository
import com.qusay.netiscontroller.domain.devices.KnownDeviceView
import com.qusay.netiscontroller.domain.model.RouterRepositoryState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class DevicesTabViewModel @Inject constructor(
    private val deviceRepo: DeviceRepository,
    routerRepo: RouterRepository,
) : ViewModel() {
    val devices: StateFlow<List<KnownDeviceView>> =
        deviceRepo.devices.stateIn(viewModelScope, SharingStarted.Eagerly, deviceRepo.devices.value)

    val routerState: StateFlow<RouterRepositoryState> = routerRepo.state

    fun updateMetadata(mac: String, customName: String?, category: String?, icon: String?) {
        viewModelScope.launch { deviceRepo.updateMetadata(mac, customName, category, icon) }
    }
}
