package com.example.obdhanda.data

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import com.example.obdhanda.obd.model.ConnectionState
import com.example.obdhanda.obd.model.DtcCode
import com.example.obdhanda.obd.model.ObdDashboardState
import com.example.obdhanda.obd.model.PairedDevice
import com.example.obdhanda.obd.protocol.Elm327Client
import com.example.obdhanda.obd.protocol.ObdTransport
import com.example.obdhanda.obd.transport.BluetoothSppTransport
import com.example.obdhanda.obd.transport.SimulatedObdTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class ObdRepository(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val bluetoothManager =
        appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var activeClient: Elm327Client? = null
    private var connectingTransport: ObdTransport? = null
    private var pollingJob: Job? = null

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _dashboardState = MutableStateFlow(ObdDashboardState())
    val dashboardState: StateFlow<ObdDashboardState> = _dashboardState.asStateFlow()

    private val _dtcs = MutableStateFlow<List<DtcCode>>(emptyList())
    val dtcs: StateFlow<List<DtcCode>> = _dtcs.asStateFlow()

    private val _hasReadDtcs = MutableStateFlow(false)
    val hasReadDtcs: StateFlow<Boolean> = _hasReadDtcs.asStateFlow()

    fun isBluetoothAvailable(): Boolean = bluetoothManager?.adapter != null

    fun isBluetoothEnabled(): Boolean = bluetoothManager?.adapter?.isEnabled == true

    @SuppressLint("MissingPermission")
    fun getPairedDevices(): Result<List<PairedDevice>> = runCatching {
        val adapter = bluetoothManager?.adapter
            ?: throw IllegalStateException("Este dispositivo no tiene adaptador Bluetooth.")
        if (!adapter.isEnabled) {
            throw IllegalStateException("Bluetooth está apagado.")
        }
        adapter.bondedDevices
            .orEmpty()
            .map { device ->
                val displayName = device.name?.takeIf { it.isNotBlank() } ?: "Dispositivo sin nombre"
                val suggested = displayName.contains("handa", ignoreCase = true) ||
                    displayName.contains("obd", ignoreCase = true) ||
                    displayName.contains("elm", ignoreCase = true)
                PairedDevice(
                    name = displayName,
                    address = device.address,
                    isSuggested = suggested,
                )
            }
            .sortedWith(compareByDescending<PairedDevice> { it.isSuggested }.thenBy { it.name })
    }

    suspend fun connectToDevice(device: PairedDevice): Boolean {
        val adapter = bluetoothManager?.adapter
        if (adapter == null) {
            _connectionState.value = ConnectionState.Error("Este dispositivo no tiene Bluetooth.")
            return false
        }
        if (!adapter.isEnabled) {
            _connectionState.value = ConnectionState.Error("Activá Bluetooth antes de conectar.")
            return false
        }
        return connectWithTransport(
            transport = BluetoothSppTransport(adapter, device.address),
            deviceName = device.name,
            isDemo = false,
        )
    }

    suspend fun connectDemo(): Boolean = connectWithTransport(
        transport = SimulatedObdTransport(),
        deviceName = "Modo Demo",
        isDemo = true,
    )

    private suspend fun connectWithTransport(
        transport: ObdTransport,
        deviceName: String,
        isDemo: Boolean,
    ): Boolean {
        disconnectInternal()
        connectingTransport = transport
        _connectionState.value = ConnectionState.Connecting(deviceName = deviceName, isDemo = isDemo)
        _dashboardState.value = ObdDashboardState()
        _dtcs.value = emptyList()
        _hasReadDtcs.value = false

        val client = Elm327Client(transport)
        val initResult = client.initialize()
        if (connectingTransport !== transport) {
            // Cancelled or superseded while connecting.
            runCatching { client.close() }
            return false
        }
        connectingTransport = null

        if (initResult.isFailure) {
            runCatching { client.close() }
            val message = initResult.exceptionOrNull()?.message
                ?: "No se pudo inicializar el adaptador ELM327."
            _connectionState.value = ConnectionState.Error(message)
            return false
        }

        activeClient = client
        _connectionState.value = ConnectionState.Connected(deviceName = deviceName, isDemo = isDemo)
        startPolling(client)
        return true
    }

    private fun startPolling(client: Elm327Client) {
        pollingJob?.cancel()
        pollingJob = scope.launch {
            while (isActive && activeClient === client) {
                val result = client.pollDashboard(_dashboardState.value)
                result.onSuccess { updated ->
                    _dashboardState.value = updated
                }.onFailure { error ->
                    if (isActive && activeClient === client) {
                        _connectionState.value = ConnectionState.Error(
                            error.message ?: "Se perdió la conexión con el escáner OBD."
                        )
                        runCatching { client.close() }
                        activeClient = null
                    }
                    return@launch
                }
                delay(200L)
            }
        }
    }

    suspend fun readDtcs(): Result<List<DtcCode>> {
        val client = activeClient
            ?: return Result.failure(IllegalStateException("No hay conexión activa con el escáner."))
        return client.readDtcs().onSuccess { found ->
            _dtcs.value = found
            _hasReadDtcs.value = true
        }
    }

    suspend fun clearDtcs(): Result<Boolean> {
        val client = activeClient
            ?: return Result.failure(IllegalStateException("No hay conexión activa con el escáner."))
        return client.clearDtcs().onSuccess { cleared ->
            if (cleared) {
                _dtcs.value = emptyList()
                _hasReadDtcs.value = true
            }
        }
    }

    suspend fun disconnect() {
        disconnectInternal()
        _connectionState.value = ConnectionState.Disconnected
        _dashboardState.value = ObdDashboardState()
        _dtcs.value = emptyList()
        _hasReadDtcs.value = false
    }

    private suspend fun disconnectInternal() {
        pollingJob?.cancel()
        pollingJob = null
        val pending = connectingTransport
        connectingTransport = null
        if (pending != null) {
            runCatching { pending.close() }
        }
        val client = activeClient
        activeClient = null
        if (client != null) {
            runCatching { client.close() }
        }
    }
}
