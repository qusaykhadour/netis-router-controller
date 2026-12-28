package com.qusay.netiscontroller.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.data.operations.OperationExecutor
import com.qusay.netiscontroller.data.operations.OperationFailure
import com.qusay.netiscontroller.data.operations.OperationRequest
import com.qusay.netiscontroller.data.operations.OperationResult
import com.qusay.netiscontroller.data.operations.OperationType
import com.qusay.netiscontroller.data.operations.RouterWriteGate
import com.qusay.netiscontroller.data.repository.RouterRepository
import com.qusay.netiscontroller.di.WifiWrites
import com.qusay.netiscontroller.domain.model.ConnectionStatus
import com.qusay.netiscontroller.domain.model.RouterRepositoryState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val routerRepository: RouterRepository,
    private val operationExecutor: OperationExecutor,
    @WifiWrites private val wifiWriteGate: RouterWriteGate,
) : ViewModel() {
    val state: StateFlow<RouterRepositoryState> = routerRepository.state
    val wifiWritesEnabled: Boolean get() = wifiWriteGate.enabled
    private val _wifiSaving = MutableStateFlow(false)
    val wifiSaving = _wifiSaving.asStateFlow()
    private val _wifiStatus = MutableStateFlow<Int?>(null)
    val wifiStatus = _wifiStatus.asStateFlow()

    fun applyWifi(request: OperationRequest) {
        if (request.type != OperationType.Wifi || !wifiWritesEnabled || state.value.connection != ConnectionStatus.CONNECTED ||
            !_wifiSaving.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                _wifiStatus.value = when (val result = operationExecutor.run(request)) {
                    is OperationResult.Success -> R.string.wifi_saved_verified
                    is OperationResult.Failure -> when (result.failure) {
                        OperationFailure.NotEnabled -> R.string.wifi_write_unavailable
                        OperationFailure.Busy -> R.string.wifi_router_busy
                        else -> R.string.wifi_save_unconfirmed
                    }
                }
                if (_wifiStatus.value == R.string.wifi_saved_verified) refreshAll()
            } finally {
                _wifiSaving.value = false
            }
        }
    }

    fun refreshAll() {
        viewModelScope.launch { routerRepository.refreshTick(force = true) }
    }

    fun refreshQos() {
        viewModelScope.launch { routerRepository.refreshQos() }
    }

    fun refreshSysLog() {
        viewModelScope.launch { routerRepository.refreshSysLog() }
    }
}
