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
) {
    private val commandMutex = Mutex()

    suspend fun initialize(): Result<Unit> = runCatching {
        commandMutex.withLock {
            transport.connect()
            try {
                transport.sendAndRead("ATZ", timeoutMs = 5_000L)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Cheap ELM327 clones occasionally miss the first ATZ right after RFCOMM connect.
                if (resetSettleDelayMs > 0L) {
                    delay(resetSettleDelayMs)
                }
                transport.sendAndRead("ATZ", timeoutMs = 5_000L)
            }
            if (resetSettleDelayMs > 0L) {
                delay(resetSettleDelayMs)
            }
            transport.sendAndRead("ATE0", timeoutMs = 3_000L)
            transport.sendAndRead("ATL0", timeoutMs = 3_000L)
            transport.sendAndRead("ATS0", timeoutMs = 3_000L)
            transport.sendAndRead("ATH0", timeoutMs = 3_000L)
            transport.sendAndRead("ATSP0", timeoutMs = 5_000L)
        }
    }

    suspend fun pollDashboard(previous: ObdDashboardState): Result<ObdDashboardState> = runCatching {
        commandMutex.withLock {
            val rpm = readPid(ObdPid.RPM) ?: previous.rpm
            val speed = readPid(ObdPid.SPEED)?.roundToInt() ?: previous.speedKmh
            val coolant = readPid(ObdPid.COOLANT_TEMP)?.roundToInt() ?: previous.coolantTempC
            val load = readPid(ObdPid.ENGINE_LOAD)?.roundToInt() ?: previous.engineLoadPct
            val throttle = readPid(ObdPid.THROTTLE)?.roundToInt() ?: previous.throttlePct
            val intakeAir = readPid(ObdPid.INTAKE_AIR_TEMP)?.roundToInt() ?: previous.intakeAirTempC
            val map = readPid(ObdPid.MAP)?.roundToInt() ?: previous.mapKpa
            val voltage = ObdParser.parseVoltage(transport.sendAndRead("ATRV", timeoutMs = 3_000L))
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

    private suspend fun readPid(pid: ObdPid): Double? {
        val raw = transport.sendAndRead(pid.command, timeoutMs = 3_000L)
        return ObdParser.parsePidValue(pid, raw)
    }
}
