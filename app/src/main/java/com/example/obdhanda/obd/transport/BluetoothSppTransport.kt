package com.example.obdhanda.obd.transport

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothSocket
import com.example.obdhanda.obd.protocol.ObdTransport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import kotlin.coroutines.coroutineContext

class BluetoothSppTransport(
    private val bluetoothAdapter: BluetoothAdapter,
    private val deviceAddress: String,
) : ObdTransport {
    private var socket: BluetoothSocket? = null
    private var inputStream: InputStream? = null
    private var outputStream: OutputStream? = null

    override val isConnected: Boolean
        get() = socket?.isConnected == true

    @SuppressLint("MissingPermission")
    override suspend fun connect() = withContext(Dispatchers.IO) {
        closeInternal()
        val device = try {
            bluetoothAdapter.getRemoteDevice(deviceAddress)
        } catch (e: IllegalArgumentException) {
            throw IOException("Dirección Bluetooth inválida: $deviceAddress", e)
        }

        val rfcommSocket = device.createRfcommSocketToServiceRecord(SPP_UUID)
        try {
            rfcommSocket.connect()
            socket = rfcommSocket
            inputStream = rfcommSocket.inputStream
            outputStream = rfcommSocket.outputStream
        } catch (e: SecurityException) {
            runCatching { rfcommSocket.close() }
            throw IOException("Permiso Bluetooth denegado para conectar con ${device.name ?: deviceAddress}", e)
        } catch (e: IOException) {
            runCatching { rfcommSocket.close() }
            throw IOException("No se pudo conectar al escáner Bluetooth. Verificá que esté encendido y emparejado.", e)
        }
    }

    override suspend fun sendAndRead(command: String, timeoutMs: Long): String = withContext(Dispatchers.IO) {
        val input = inputStream ?: throw IOException("No hay conexión activa con el escáner OBD")
        val output = outputStream ?: throw IOException("No hay conexión activa con el escáner OBD")

        // Drain any leftover bytes from previous timed-out response.
        while (input.available() > 0) {
            input.read()
        }

        output.write("$command\r".toByteArray(Charsets.US_ASCII))
        output.flush()

        val buffer = StringBuilder()
        val deadline = System.currentTimeMillis() + timeoutMs
        val temp = ByteArray(128)

        while (System.currentTimeMillis() < deadline) {
            coroutineContext.ensureActive()
            val available = input.available()
            if (available > 0) {
                val toRead = minOf(available, temp.size)
                val read = input.read(temp, 0, toRead)
                if (read == -1) {
                    throw IOException("El escáner cerró la conexión Bluetooth")
                }
                if (read > 0) {
                    val chunk = String(temp, 0, read, Charsets.US_ASCII)
                    buffer.append(chunk)
                    if (buffer.indexOf('>') >= 0) {
                        break
                    }
                }
            } else {
                delay(15L)
            }
        }

        if (buffer.isEmpty()) {
            throw IOException("Tiempo de espera agotado para el comando $command")
        }

        buffer.toString()
    }

    override suspend fun close() = withContext(Dispatchers.IO) {
        closeInternal()
    }

    private fun closeInternal() {
        runCatching { inputStream?.close() }
        runCatching { outputStream?.close() }
        runCatching { socket?.close() }
        inputStream = null
        outputStream = null
        socket = null
    }

    companion object {
        val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    }
}
