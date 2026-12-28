package com.example.obdhanda.data

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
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

    private val _discoveredDevices = MutableStateFlow<List<PairedDevice>>(emptyList())
    val discoveredDevices: StateFlow<List<PairedDevice>> = _discoveredDevices.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _bondingEvent = MutableStateFlow<String?>(null)
    val bondingEvent: StateFlow<String?> = _bondingEvent.asStateFlow()

    private var discoveryReceiverRegistered = false
    private val discoveryReceiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                BluetoothDevice.ACTION_FOUND -> {
                    val device = extractBluetoothDevice(intent) ?: return
                    val address = device.address ?: return
                    val rawName = runCatching { device.name }.getOrNull()
                    val displayName = rawName?.takeIf { it.isNotBlank() } ?: "Dispositivo sin nombre"
                    val bonded = runCatching { device.bondState == BluetoothDevice.BOND_BONDED }
                        .getOrDefault(false)
                    val found = PairedDevice(
                        name = displayName,
                        address = address,
                        isSuggested = isSuggestedDevice(displayName),
                        isBonded = bonded,
                    )
                    val current = _discoveredDevices.value
                    val updated = if (current.any { it.address == address }) {
                        current.map { existing ->
                            if (existing.address == address) {
                                // Keep a known name if a later broadcast comes without one.
                                val bestName = if (rawName.isNullOrBlank()) existing.name else displayName
                                found.copy(
                                    name = bestName,
                                    isSuggested = isSuggestedDevice(bestName),
                                )
                            } else {
                                existing
                            }
                        }
                    } else {
                        current + found
                    }
                    _discoveredDevices.value = sortDevices(updated)
                }

                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    _isScanning.value = false
                }

                BluetoothDevice.ACTION_BOND_STATE_CHANGED -> {
                    val device = extractBluetoothDevice(intent) ?: return
                    val bondState = intent.getIntExtra(
                        BluetoothDevice.EXTRA_BOND_STATE,
                        BluetoothDevice.ERROR,
                    )
                    val name = runCatching { device.name }.getOrNull()
                        ?.takeIf { it.isNotBlank() } ?: device.address ?: "dispositivo"
                    when (bondState) {
                        BluetoothDevice.BOND_BONDED -> {
                            _discoveredDevices.value = _discoveredDevices.value.filterNot {
                                it.address == device.address
                            }
                            _bondingEvent.value = "Emparejado con $name."
                        }
                        BluetoothDevice.BOND_NONE -> {
                            val prevState = intent.getIntExtra(
                                BluetoothDevice.EXTRA_PREVIOUS_BOND_STATE,
                                BluetoothDevice.ERROR,
                            )
                            if (prevState == BluetoothDevice.BOND_BONDING) {
                                _bondingEvent.value = "No se pudo emparejar con $name (probá PIN 1234 o 0000)."
                            }
                        }
                    }
                }
            }
        }
    }

    fun isBluetoothAvailable(): Boolean = bluetoothManager?.adapter != null

    fun isBluetoothEnabled(): Boolean = bluetoothManager?.adapter?.isEnabled == true

    @SuppressLint("MissingPermission")
    fun getPairedDevices(): Result<List<PairedDevice>> = runCatching {
        val adapter = bluetoothManager?.adapter
            ?: throw IllegalStateException("Este dispositivo no tiene adaptador Bluetooth.")
        if (!adapter.isEnabled) {
            throw IllegalStateException("Bluetooth está apagado.")
        }
        val mapped = adapter.bondedDevices
            .orEmpty()
            .map { device ->
                val displayName = device.name?.takeIf { it.isNotBlank() } ?: "Dispositivo sin nombre"
                PairedDevice(
                    name = displayName,
                    address = device.address,
                    isSuggested = isSuggestedDevice(displayName),
                    isBonded = true,
                )
            }
        sortDevices(mapped)
    }

    @SuppressLint("MissingPermission")
    fun startDiscovery(): Result<Unit> = runCatching {
        val adapter = bluetoothManager?.adapter
            ?: throw IllegalStateException("Este dispositivo no tiene adaptador Bluetooth.")
        if (!adapter.isEnabled) {
            throw IllegalStateException("Activá Bluetooth antes de buscar dispositivos.")
        }
        ensureDiscoveryReceiverRegistered()
        _discoveredDevices.value = emptyList()
        if (adapter.isDiscovering) {
            adapter.cancelDiscovery()
        }
        val started = adapter.startDiscovery()
        if (!started) {
            throw IllegalStateException("No se pudo iniciar la búsqueda Bluetooth en este dispositivo.")
        }
        _isScanning.value = true
    }

    @SuppressLint("MissingPermission")
    fun stopDiscovery() {
        runCatching {
            val adapter = bluetoothManager?.adapter
            if (adapter?.isDiscovering == true) {
                adapter.cancelDiscovery()
            }
        }
        _isScanning.value = false
    }

    @SuppressLint("MissingPermission")
    fun pairDevice(device: PairedDevice): Result<Boolean> = runCatching {
        val adapter = bluetoothManager?.adapter
            ?: throw IllegalStateException("Este dispositivo no tiene adaptador Bluetooth.")
        if (!adapter.isEnabled) {
            throw IllegalStateException("Activá Bluetooth antes de emparejar.")
        }
        ensureDiscoveryReceiverRegistered()
        stopDiscovery()
        val remote = adapter.getRemoteDevice(device.address)
        if (remote.bondState == BluetoothDevice.BOND_BONDED) {
            return@runCatching true
        }
        remote.createBond()
    }

    fun clearBondingEvent() {
        _bondingEvent.value = null
    }

    fun releaseDiscoveryReceiver() {
        stopDiscovery()
        if (discoveryReceiverRegistered) {
            runCatching { appContext.unregisterReceiver(discoveryReceiver) }
            discoveryReceiverRegistered = false
        }
    }

    private fun ensureDiscoveryReceiverRegistered() {
        if (discoveryReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            appContext.registerReceiver(discoveryReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            appContext.registerReceiver(discoveryReceiver, filter)
        }
        discoveryReceiverRegistered = true
    }

    private fun extractBluetoothDevice(intent: Intent): BluetoothDevice? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }
    }

    private fun isSuggestedDevice(displayName: String): Boolean {
        return displayName.contains("handa", ignoreCase = true) ||
            displayName.contains("obd", ignoreCase = true) ||
            displayName.contains("elm", ignoreCase = true) ||
            displayName.contains("vlink", ignoreCase = true) ||
            displayName.contains("vgate", ignoreCase = true) ||
            displayName.contains("konnwei", ignoreCase = true)
    }

    private fun sortDevices(devices: List<PairedDevice>): List<PairedDevice> {
        return devices.sortedWith(compareByDescending<PairedDevice> { it.isSuggested }.thenBy { it.name })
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
