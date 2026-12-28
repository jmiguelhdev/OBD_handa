package com.example.obdhanda.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.obdhanda.data.ObdRepository
import com.example.obdhanda.obd.model.ConnectionState
import com.example.obdhanda.obd.model.DtcCode
import com.example.obdhanda.obd.model.ObdDashboardState
import com.example.obdhanda.obd.model.PairedDevice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MainUiState(
    val pairedDevices: List<PairedDevice> = emptyList(),
    val bluetoothAvailable: Boolean = true,
    val bluetoothEnabled: Boolean = false,
    val hasBluetoothPermission: Boolean = false,
    val statusMessage: String? = null,
    val isReadingDtcs: Boolean = false,
    val isClearingDtcs: Boolean = false,
    val dtcMessage: String? = null,
)

class MainViewModel(
    private val repository: ObdRepository,
) : ViewModel() {

    val connectionState: StateFlow<ConnectionState> = repository.connectionState
    val dashboardState: StateFlow<ObdDashboardState> = repository.dashboardState
    val dtcs: StateFlow<List<DtcCode>> = repository.dtcs
    val hasReadDtcs: StateFlow<Boolean> = repository.hasReadDtcs
    val discoveredDevices: StateFlow<List<PairedDevice>> = repository.discoveredDevices
    val isScanning: StateFlow<Boolean> = repository.isScanning

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.bondingEvent.collect { event ->
                if (event != null) {
                    _uiState.update { current ->
                        val refreshed = if (current.hasBluetoothPermission && current.bluetoothEnabled) {
                            repository.getPairedDevices().getOrDefault(current.pairedDevices)
                        } else {
                            current.pairedDevices
                        }
                        current.copy(
                            pairedDevices = refreshed,
                            statusMessage = event,
                        )
                    }
                    repository.clearBondingEvent()
                }
            }
        }
    }

    fun refreshBluetoothState(
        hasPermission: Boolean,
        isManualRefresh: Boolean = false,
    ) {
        val available = repository.isBluetoothAvailable()
        val enabled = if (available) repository.isBluetoothEnabled() else false
        val devicesResult = if (hasPermission && enabled) {
            repository.getPairedDevices()
        } else {
            Result.success(emptyList())
        }
        val devices = devicesResult.getOrDefault(emptyList())
        val message = when {
            devicesResult.isFailure -> devicesResult.exceptionOrNull()?.message
            isManualRefresh && available && hasPermission && enabled -> {
                if (devices.isEmpty()) {
                    "Lista actualizada: no se encontraron dispositivos emparejados."
                } else {
                    "Lista actualizada: ${devices.size} dispositivo(s) emparejado(s)."
                }
            }
            else -> null
        }

        _uiState.update { current ->
            current.copy(
                bluetoothAvailable = available,
                bluetoothEnabled = enabled,
                hasBluetoothPermission = hasPermission,
                pairedDevices = devices,
                statusMessage = message,
            )
        }
    }

    fun connectToDevice(device: PairedDevice, onConnected: () -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(statusMessage = null, dtcMessage = null) }
            val ok = repository.connectToDevice(device)
            if (ok) {
                onConnected()
            }
        }
    }

    fun startDemoMode(onConnected: () -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(statusMessage = null, dtcMessage = null) }
            val ok = repository.connectDemo()
            if (ok) {
                onConnected()
            }
        }
    }

    fun disconnect() {
        viewModelScope.launch {
            repository.disconnect()
            _uiState.update { it.copy(dtcMessage = null) }
        }
    }

    fun readDtcs() {
        viewModelScope.launch {
            _uiState.update { it.copy(isReadingDtcs = true, dtcMessage = null) }
            val result = repository.readDtcs()
            result.onSuccess { list ->
                val msg = if (list.isEmpty()) {
                    "No se encontraron códigos de falla almacenados."
                } else {
                    "Se encontraron ${list.size} código(s) de falla."
                }
                _uiState.update { it.copy(isReadingDtcs = false, dtcMessage = msg) }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isReadingDtcs = false,
                        dtcMessage = err.message ?: "Error al leer códigos de falla.",
                    )
                }
            }
        }
    }

    fun clearDtcs() {
        viewModelScope.launch {
            _uiState.update { it.copy(isClearingDtcs = true, dtcMessage = null) }
            val result = repository.clearDtcs()
            result.onSuccess { cleared ->
                val msg = if (cleared) {
                    "Códigos de falla borrados correctamente."
                } else {
                    "El vehículo no confirmó el borrado de códigos."
                }
                _uiState.update { it.copy(isClearingDtcs = false, dtcMessage = msg) }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isClearingDtcs = false,
                        dtcMessage = err.message ?: "Error al borrar códigos de falla.",
                    )
                }
            }
        }
    }

    fun startDiscovery() {
        val result = repository.startDiscovery()
        result.onSuccess {
            _uiState.update {
                it.copy(statusMessage = "Buscando dispositivos Bluetooth cercanos...")
            }
        }.onFailure { err ->
            _uiState.update {
                it.copy(statusMessage = err.message ?: "No se pudo iniciar la búsqueda Bluetooth.")
            }
        }
    }

    fun stopDiscovery() {
        repository.stopDiscovery()
        _uiState.update { current ->
            if (current.statusMessage == "Buscando dispositivos Bluetooth cercanos...") {
                current.copy(statusMessage = null)
            } else {
                current
            }
        }
    }

    fun pairDevice(device: PairedDevice) {
        val result = repository.pairDevice(device)
        result.onSuccess { started ->
            val msg = if (started) {
                "Solicitando emparejamiento con ${device.name} (PIN habitual: 1234 o 0000)..."
            } else {
                "No se pudo iniciar el emparejamiento con ${device.name}."
            }
            _uiState.update { it.copy(statusMessage = msg) }
        }.onFailure { err ->
            _uiState.update {
                it.copy(statusMessage = err.message ?: "Error al emparejar con ${device.name}.")
            }
        }
    }

    fun showStatusMessage(message: String) {
        _uiState.update { it.copy(statusMessage = message) }
    }

    fun clearDtcMessage() {
        _uiState.update { it.copy(dtcMessage = null) }
    }

    override fun onCleared() {
        super.onCleared()
        repository.releaseDiscoveryReceiver()
        viewModelScope.launch {
            repository.disconnect()
        }
    }

    class Factory(private val repository: ObdRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(repository) as T
        }
    }
}
