package com.example.obdhanda.obd.transport

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothSocket
import android.util.Log
import com.example.obdhanda.obd.protocol.ObdTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.coroutineContext

class BluetoothSppTransport(
    private val bluetoothAdapter: BluetoothAdapter,
    private val deviceAddress: String,
) : ObdTransport {
    private val readerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var socket: BluetoothSocket? = null

    @Volatile
    private var pendingSocket: BluetoothSocket? = null

    @Volatile
    private var inputStream: InputStream? = null

    @Volatile
    private var outputStream: OutputStream? = null

    @Volatile
    private var incomingBytes: Channel<ByteArray>? = null

    @Volatile
    private var readerJob: Job? = null

    @Volatile
    private var isClosing: Boolean = false

    override val isConnected: Boolean
        get() = socket?.isConnected == true

    @SuppressLint("MissingPermission")
    override suspend fun connect() = withContext(Dispatchers.IO) {
        closeInternal()
        isClosing = false

        val device = try {
            bluetoothAdapter.getRemoteDevice(deviceAddress)
        } catch (e: IllegalArgumentException) {
            throw IOException("Dirección Bluetooth inválida: $deviceAddress", e)
        }

        // Ongoing discovery interferes with RFCOMM connects on Android.
        runCatching { bluetoothAdapter.cancelDiscovery() }

        val socketFactories: List<Pair<String, () -> BluetoothSocket>> = listOf(
            "SPP secure" to { device.createRfcommSocketToServiceRecord(SPP_UUID) },
            "SPP insecure" to { device.createInsecureRfcommSocketToServiceRecord(SPP_UUID) },
            "RFCOMM ch1" to {
                val method = device.javaClass.getMethod(
                    "createRfcommSocket",
                    Int::class.javaPrimitiveType,
                )
                method.invoke(device, 1) as BluetoothSocket
            },
        )

        var lastError: Throwable? = null
        for ((strategy, factory) in socketFactories) {
            coroutineContext.ensureActive()
            if (isClosing) {
                throw CancellationException("Conexión Bluetooth cancelada.")
            }

            val rfcommSocket = try {
                factory()
            } catch (e: SecurityException) {
                throw IOException(
                    "Permiso Bluetooth denegado para conectar con ${device.name ?: deviceAddress}.",
                    e,
                )
            } catch (e: Throwable) {
                lastError = e
                continue
            }

            pendingSocket = rfcommSocket
            try {
                Log.d(TAG, "Conectando a $deviceAddress via $strategy...")
                rfcommSocket.connect()
                if (isClosing) {
                    runCatching { rfcommSocket.close() }
                    throw CancellationException("Conexión Bluetooth cancelada.")
                }
                val input = rfcommSocket.inputStream
                val output = rfcommSocket.outputStream
                socket = rfcommSocket
                pendingSocket = null
                inputStream = input
                outputStream = output
                startReader(input)
                Log.d(TAG, "Conectado a $deviceAddress via $strategy")
                return@withContext
            } catch (e: SecurityException) {
                pendingSocket = null
                runCatching { rfcommSocket.close() }
                throw IOException(
                    "Permiso Bluetooth denegado para conectar con ${device.name ?: deviceAddress}.",
                    e,
                )
            } catch (e: IOException) {
                Log.w(TAG, "Falló $strategy para $deviceAddress: ${e.message}")
                pendingSocket = null
                runCatching { rfcommSocket.close() }
                if (isClosing) {
                    throw CancellationException("Conexión Bluetooth cancelada.")
                }
                lastError = e
            }
        }

        val detail = lastError?.message?.takeIf { it.isNotBlank() }
        val suffix = if (detail != null) " ($detail)" else ""
        throw IOException(
            "No se pudo conectar al escáner Bluetooth. Verificá que esté encendido y emparejado.$suffix",
            lastError,
        )
    }

    private fun startReader(input: InputStream) {
        val channel = Channel<ByteArray>(Channel.UNLIMITED)
        incomingBytes = channel
        readerJob = readerScope.launch {
            val readBuffer = ByteArray(128)
            try {
                while (isActive && !isClosing) {
                    // Use blocking read() instead of input.available(), which can always return 0
                    // on some Android Bluetooth RFCOMM stacks.
                    val read = input.read(readBuffer)
                    if (read == -1) {
                        channel.close(IOException("El escáner cerró la conexión Bluetooth"))
                        break
                    }
                    if (read > 0) {
                        channel.trySend(readBuffer.copyOf(read))
                    }
                }
            } catch (e: IOException) {
                if (!isClosing) {
                    channel.close(e)
                } else {
                    channel.close()
                }
            } finally {
                channel.close()
            }
        }
    }

    override suspend fun sendAndRead(command: String, timeoutMs: Long): String = withContext(Dispatchers.IO) {
        val output = outputStream ?: throw IOException("No hay conexión activa con el escáner OBD")
        val channel = incomingBytes ?: throw IOException("No hay conexión activa con el escáner OBD")

        // Drain any leftover bytes from a previous timed-out response.
        while (channel.tryReceive().isSuccess) {
            // discard
        }

        Log.d(TAG, "TX: $command")
        output.write("$command\r".toByteArray(Charsets.US_ASCII))
        output.flush()

        val buffer = StringBuilder()
        val deadline = System.currentTimeMillis() + timeoutMs

        while (true) {
            coroutineContext.ensureActive()
            val remaining = deadline - System.currentTimeMillis()
            if (remaining <= 0L) {
                break
            }

            val chunkResult = withTimeoutOrNull(remaining) {
                channel.receiveCatching()
            } ?: break

            if (chunkResult.isClosed) {
                val cause = chunkResult.exceptionOrNull()
                if (buffer.isEmpty()) {
                    throw cause ?: IOException("El escáner cerró la conexión Bluetooth")
                }
                break
            }

            val bytes = chunkResult.getOrNull() ?: continue
            val chunk = String(bytes, Charsets.US_ASCII).replace("\u0000", "")
            buffer.append(chunk)
            if (buffer.indexOf('>') >= 0) {
                break
            }
        }

        if (buffer.isEmpty()) {
            Log.w(TAG, "Timeout esperando respuesta para $command (${timeoutMs}ms)")
            throw IOException("Tiempo de espera agotado para el comando $command")
        }

        val response = buffer.toString()
        Log.d(TAG, "RX ($command): ${response.replace("\r", "\\r").replace("\n", "\\n")}")
        response
    }

    override suspend fun close() = withContext(Dispatchers.IO) {
        closeInternal()
    }

    private fun closeInternal() {
        isClosing = true
        readerJob?.cancel()
        readerJob = null
        incomingBytes?.close()
        incomingBytes = null
        runCatching { pendingSocket?.close() }
        runCatching { inputStream?.close() }
        runCatching { outputStream?.close() }
        runCatching { socket?.close() }
        pendingSocket = null
        inputStream = null
        outputStream = null
        socket = null
    }

    companion object {
        private const val TAG = "BluetoothSppTransport"
        val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    }
}
