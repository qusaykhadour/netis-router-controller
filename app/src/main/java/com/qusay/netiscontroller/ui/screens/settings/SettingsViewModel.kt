package com.qusay.netiscontroller.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qusay.netiscontroller.data.repository.RouterRepository
import com.qusay.netiscontroller.domain.model.RouterRepositoryState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val routerRepository: RouterRepository,
) : ViewModel() {
    val state: StateFlow<RouterRepositoryState> = routerRepository.state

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
