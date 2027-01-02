package com.qusay.netiscontroller.ui.screens.devices

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qusay.netiscontroller.data.repository.DeviceRepository
import com.qusay.netiscontroller.data.repository.RouterRepository
import com.qusay.netiscontroller.domain.devices.KnownDeviceView
import com.qusay.netiscontroller.domain.model.RouterRepositoryState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class DeviceDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val deviceRepo: DeviceRepository,
    private val routerRepo: RouterRepository,
) : ViewModel() {
    private val mac: String = savedStateHandle.get<String>("mac").orEmpty()

    val device: StateFlow<KnownDeviceView?> = deviceRepo.observeDevice(mac)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    val routerState: StateFlow<RouterRepositoryState> = routerRepo.state

    fun updateMetadata(mac: String, customName: String?, category: String?, icon: String?) {
        val active = routerRepo.activeSession ?: return
        viewModelScope.launch {
            routerRepo.forActiveSession(active) { deviceRepo.updateMetadata(mac, customName, category, icon) }
        }
    }
}
