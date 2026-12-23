package com.example.obdhanda.obd.transport

import com.example.obdhanda.obd.protocol.ObdTransport
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

class SimulatedObdTransport(
    private val stepDelayMs: Long = 45L,
) : ObdTransport {
    private var connected = false
    private var tick = 0
    private var hasSimulatedDtcs = true

    override val isConnected: Boolean
        get() = connected

    override suspend fun connect() {
        if (stepDelayMs > 0) delay(stepDelayMs * 4)
        connected = true
        tick = 0
        hasSimulatedDtcs = true
    }

    override suspend fun sendAndRead(command: String, timeoutMs: Long): String {
        if (!connected) throw IllegalStateException("Simulador desconectado")
        if (stepDelayMs > 0) delay(stepDelayMs)

        val cmd = command.trim().uppercase()
        return when {
            cmd == "ATZ" -> "ELM327 v1.5 (DEMO)\r>"
            cmd.startsWith("AT") && cmd != "ATRV" -> "OK\r>"
            cmd == "ATRV" -> {
                val voltage = 13.7 + 0.3 * sin(tick * 0.15)
                String.format(Locale.US, "%.1fV\r>", voltage)
            }
            cmd == "010C" -> {
                tick++
                val rpm = currentRpm()
                val raw = (rpm * 4).roundToInt().coerceIn(0, 65535)
                val a = (raw shr 8) and 0xFF
                val b = raw and 0xFF
                String.format(Locale.US, "410C%02X%02X\r>", a, b)
            }
            cmd == "010D" -> {
                val speed = currentSpeed().roundToInt().coerceIn(0, 255)
                String.format(Locale.US, "410D%02X\r>", speed)
            }
            cmd == "0105" -> {
                val coolantC = (68 + (tick * 0.6).coerceAtMost(24.0) + sin(tick * 0.1) * 1.5).roundToInt()
                val raw = (coolantC + 40).coerceIn(0, 255)
                String.format(Locale.US, "4105%02X\r>", raw)
            }
            cmd == "0104" -> {
                val loadPct = (28 + 32 * ((sin(tick * 0.22 - PI / 4) + 1) / 2)).roundToInt()
                val raw = (loadPct * 255 / 100).coerceIn(0, 255)
                String.format(Locale.US, "4104%02X\r>", raw)
            }
            cmd == "0111" -> {
                val throttlePct = (14 + 44 * ((sin(tick * 0.22) + 1) / 2)).roundToInt()
                val raw = (throttlePct * 255 / 100).coerceIn(0, 255)
                String.format(Locale.US, "4111%02X\r>", raw)
            }
            cmd == "010F" -> {
                val intakeC = (26 + 4 * ((sin(tick * 0.08) + 1) / 2)).roundToInt()
                val raw = (intakeC + 40).coerceIn(0, 255)
                String.format(Locale.US, "410F%02X\r>", raw)
            }
            cmd == "010B" -> {
                val mapKpa = (36 + 52 * ((sin(tick * 0.22) + 1) / 2)).roundToInt()
                String.format(Locale.US, "410B%02X\r>", mapKpa.coerceIn(0, 255))
            }
            cmd == "03" -> {
                if (hasSimulatedDtcs) {
                    // P0300 (0300), P0171 (0171), padding 0000
                    "43030001710000\r>"
                } else {
                    "43000000000000\r>"
                }
            }
            cmd == "04" -> {
                hasSimulatedDtcs = false
                "44\r>"
            }
            else -> "NO DATA\r>"
        }
    }

    override suspend fun close() {
        connected = false
    }

    private fun currentSpeed(): Double {
        val wave = (sin(tick * 0.16 - PI / 2) + 1.0) / 2.0
        return wave * 110.0
    }

    private fun currentRpm(): Double {
        val wave = (sin(tick * 0.16 - PI / 2) + 1.0) / 2.0
        val ripple = sin(tick * 0.65) * 180.0
        return (820.0 + wave * 3400.0 + ripple).coerceIn(750.0, 6200.0)
    }
}
