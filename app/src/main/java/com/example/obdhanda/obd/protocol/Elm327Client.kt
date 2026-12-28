package com.example.obdhanda.obd.protocol

import com.example.obdhanda.obd.model.DtcCode
import com.example.obdhanda.obd.model.ObdDashboardState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.roundToInt

class Elm327Client(
    private val transport: ObdTransport,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val resetSettleDelayMs: Long = 250L,
    private val interCommandDelayMs: Long = 40L,
    private val pidTimeoutMs: Long = 5_000L,
    private val maxConsecutiveTimeouts: Int = 5,
) {
    private val commandMutex = Mutex()
    private var consecutiveTimeouts = 0

    suspend fun initialize(): Result<Unit> = runCatching {
        commandMutex.withLock {
            transport.connect()
            try {
                transport.sendAndRead("ATZ", timeoutMs = 5_000L)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Cheap ELM327 clones and slow head-unit SPP stacks occasionally miss the first ATZ.
                if (resetSettleDelayMs > 0L) {
                    delay(resetSettleDelayMs)
                }
                try {
                    transport.sendAndRead("ATZ", timeoutMs = 6_000L)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Fallback probe without resetting the chip in case ATZ reply was dropped.
                    if (resetSettleDelayMs > 0L) {
                        delay(resetSettleDelayMs)
                    }
                    transport.sendAndRead("ATI", timeoutMs = 3_000L)
                }
            }
            if (resetSettleDelayMs > 0L) {
                delay(resetSettleDelayMs)
            }
            transport.sendAndRead("ATE0", timeoutMs = 3_000L)
            transport.sendAndRead("ATL0", timeoutMs = 3_000L)
            transport.sendAndRead("ATS0", timeoutMs = 3_000L)
            transport.sendAndRead("ATH0", timeoutMs = 3_000L)
            transport.sendAndRead("ATSP0", timeoutMs = 5_000L)
            consecutiveTimeouts = 0
        }
    }

    suspend fun pollDashboard(previous: ObdDashboardState): Result<ObdDashboardState> = runCatching {
        commandMutex.withLock {
            val rpm = readPidSafely(ObdPid.RPM) ?: previous.rpm
            val speed = readPidSafely(ObdPid.SPEED)?.roundToInt() ?: previous.speedKmh
            val coolant = readPidSafely(ObdPid.COOLANT_TEMP)?.roundToInt() ?: previous.coolantTempC
            val load = readPidSafely(ObdPid.ENGINE_LOAD)?.roundToInt() ?: previous.engineLoadPct
            val throttle = readPidSafely(ObdPid.THROTTLE)?.roundToInt() ?: previous.throttlePct
            val intakeAir = readPidSafely(ObdPid.INTAKE_AIR_TEMP)?.roundToInt() ?: previous.intakeAirTempC
            val map = readPidSafely(ObdPid.MAP)?.roundToInt() ?: previous.mapKpa
            val voltage = readCommandSafely("ATRV", timeoutMs = 3_000L)
                ?.let { ObdParser.parseVoltage(it) }
                ?: previous.batteryVoltage

            ObdDashboardState(
                rpm = rpm,
                speedKmh = speed,
                coolantTempC = coolant,
                engineLoadPct = load,
                throttlePct = throttle,
                batteryVoltage = voltage,
                intakeAirTempC = intakeAir,
                mapKpa = map,
                lastUpdatedMillis = clockMillis(),
            )
        }
    }

    suspend fun readDtcs(): Result<List<DtcCode>> = runCatching {
        commandMutex.withLock {
            val raw = transport.sendAndRead("03", timeoutMs = 5_000L)
            ObdParser.parseDtcResponse(raw)
        }
    }

    suspend fun clearDtcs(): Result<Boolean> = runCatching {
        commandMutex.withLock {
            val raw = transport.sendAndRead("04", timeoutMs = 5_000L)
            ObdParser.isClearDtcSuccess(raw)
        }
    }

    suspend fun close() {
        commandMutex.withLock {
            transport.close()
        }
    }

    private suspend fun readPidSafely(pid: ObdPid): Double? {
        val raw = readCommandSafely(pid.command, timeoutMs = pidTimeoutMs) ?: return null
        return ObdParser.parsePidValue(pid, raw)
    }

    private suspend fun readCommandSafely(command: String, timeoutMs: Long): String? {
        if (interCommandDelayMs > 0L) {
            delay(interCommandDelayMs)
        }
        return try {
            val raw = transport.sendAndRead(command, timeoutMs = timeoutMs)
            consecutiveTimeouts = 0
            raw
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val isTimeout = e.message?.contains("Tiempo de espera agotado", ignoreCase = true) == true
            if (!isTimeout || !transport.isConnected) {
                throw e
            }
            consecutiveTimeouts++
            if (consecutiveTimeouts >= maxConsecutiveTimeouts) {
                throw e
            }
            null
        }
    }
}
