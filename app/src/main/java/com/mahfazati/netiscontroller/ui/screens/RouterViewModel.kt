package com.mahfazati.netiscontroller.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mahfazati.netiscontroller.data.api.ConnectedDevice
import com.mahfazati.netiscontroller.data.api.MacFilterEntry
import com.mahfazati.netiscontroller.data.api.RouterInfoResponse
import com.mahfazati.netiscontroller.data.api.WanInfoResponse
import com.mahfazati.netiscontroller.data.api.WifiSettings
import com.mahfazati.netiscontroller.data.local.BlockHistoryDao
import com.mahfazati.netiscontroller.data.local.BlockHistoryEntity
import com.mahfazati.netiscontroller.data.local.DeviceDao
import com.mahfazati.netiscontroller.data.local.DeviceEntity
import com.mahfazati.netiscontroller.data.repository.RouterRepository
import com.mahfazati.netiscontroller.data.security.SecurityManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class UiState(
    val isLoading: Boolean = false,
    val isLoggedIn: Boolean = false,
    val routerInfo: RouterInfoResponse? = null,
    val connectedDevices: List<ConnectedDevice> = emptyList(),
    val blockedDevices: List<MacFilterEntry> = emptyList(),
    val wifiSettings: List<WifiSettings> = emptyList(),
    val wanInfo: WanInfoResponse? = null,
    val error: String? = null,
    val successMessage: String? = null
)

@HiltViewModel
class RouterViewModel @Inject constructor(
    private val repository: RouterRepository,
    private val securityManager: SecurityManager,
    private val deviceDao: DeviceDao,
    private val blockHistoryDao: BlockHistoryDao
) : ViewModel() {

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    val savedDevices: Flow<List<DeviceEntity>> = deviceDao.getAllDevices()
    val blockHistory: Flow<List<BlockHistoryEntity>> = blockHistoryDao.getRecentHistory()

    init {
        viewModelScope.launch {
            val hasSession = repository.restoreSession()
            _uiState.update { it.copy(isLoggedIn = hasSession) }
            if (hasSession) refreshAllData()
        }
    }

    fun login(username: String, password: String, routerIp: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            repository.login(username, password, routerIp)
                .onSuccess {
                    _uiState.update { it.copy(isLoading = false, isLoggedIn = true) }
                    refreshAllData()
                }
                .onFailure { e ->
                    _uiState.update { it.copy(isLoading = false, error = e.message) }
                }
        }
    }

    fun logout() {
        viewModelScope.launch {
            repository.logout()
            _uiState.update { UiState() }
        }
    }

    fun refreshAllData() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val routerInfo = repository.getRouterInfo()
            val devices = repository.getConnectedDevices()
            val blocked = repository.getBlockedDevices()
            val wifi = repository.getWifiSettings()
            val wan = repository.getWanInfo()

            _uiState.update {
                it.copy(
                    isLoading = false,
                    routerInfo = routerInfo.getOrNull(),
                    connectedDevices = devices.getOrDefault(emptyList()),
                    blockedDevices = blocked.getOrDefault(emptyList()),
                    wifiSettings = wifi.getOrDefault(emptyList()),
                    wanInfo = wan.getOrNull()
                )
            }

            devices.getOrNull()?.forEach { device ->
                deviceDao.insertDevice(
                    DeviceEntity(
                        mac = device.mac,
                        customName = null,
                        category = null,
                        firstSeen = System.currentTimeMillis(),
                        lastSeen = System.currentTimeMillis(),
                        isBlocked = blocked.getOrNull()?.any { it.mac.equals(device.mac, ignoreCase = true) } ?: false
                    )
                )
            }
        }
    }

    fun blockDevice(mac: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            repository.blockDevice(mac)
                .onSuccess {
                    blockHistoryDao.insertHistory(BlockHistoryEntity(mac = mac, action = "block", timestamp = System.currentTimeMillis(), success = true))
                    deviceDao.updateBlockStatus(mac, true, System.currentTimeMillis())
                    _uiState.update { it.copy(isLoading = false, successMessage = "Device blocked successfully") }
                    refreshAllData()
                }
                .onFailure { e ->
                    blockHistoryDao.insertHistory(BlockHistoryEntity(mac = mac, action = "block", timestamp = System.currentTimeMillis(), success = false))
                    _uiState.update { it.copy(isLoading = false, error = e.message) }
                }
        }
    }

    fun unblockDevice(mac: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            repository.unblockDevice(mac)
                .onSuccess {
                    blockHistoryDao.insertHistory(BlockHistoryEntity(mac = mac, action = "unblock", timestamp = System.currentTimeMillis(), success = true))
                    deviceDao.updateBlockStatus(mac, false, System.currentTimeMillis())
                    _uiState.update { it.copy(isLoading = false, successMessage = "Device unblocked successfully") }
                    refreshAllData()
                }
                .onFailure { e ->
                    blockHistoryDao.insertHistory(BlockHistoryEntity(mac = mac, action = "unblock", timestamp = System.currentTimeMillis(), success = false))
                    _uiState.update { it.copy(isLoading = false, error = e.message) }
                }
        }
    }

    fun updateDeviceMetadata(mac: String, name: String?, category: String?) {
        viewModelScope.launch { deviceDao.updateDeviceMetadata(mac, name, category) }
    }

    fun clearError() { _uiState.update { it.copy(error = null) } }
    fun clearSuccessMessage() { _uiState.update { it.copy(successMessage = null) } }
}
