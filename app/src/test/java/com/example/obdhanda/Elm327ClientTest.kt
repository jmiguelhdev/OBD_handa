package com.example.obdhanda

import com.example.obdhanda.obd.model.ObdDashboardState
import com.example.obdhanda.obd.protocol.Elm327Client
import com.example.obdhanda.obd.protocol.ObdTransport
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Elm327ClientTest {

    private class FakeObdTransport(
        private val responses: Map<String, String>,
    ) : ObdTransport {
        val sentCommands = mutableListOf<String>()
        override var isConnected: Boolean = false
            private set

        override suspend fun connect() {
            isConnected = true
        }

        override suspend fun sendAndRead(command: String, timeoutMs: Long): String {
            sentCommands.add(command)
            return responses[command] ?: "OK\r>"
        }

        override suspend fun close() {
            isConnected = false
        }
    }

    @Test
    fun initializeSendsStandardElmSequence() = runBlocking {
        val transport = FakeObdTransport(mapOf("ATZ" to "ELM327 v1.5\r>"))
        val client = Elm327Client(transport)

        val result = client.initialize()

        assertTrue(result.isSuccess)
        assertTrue(transport.isConnected)
        assertEquals(
            listOf("ATZ", "ATE0", "ATL0", "ATS0", "ATH0", "ATSP0"),
            transport.sentCommands,
        )
    }

    @Test
    fun pollDashboardKeepsPreviousValueWhenPidReturnsNoData() = runBlocking {
        val transport = FakeObdTransport(
            mapOf(
                "010C" to "410C0FA0\r>", // 1000 RPM
                "010D" to "NO DATA\r>",
                "0105" to "410582\r>",   // 90°C
                "0104" to "410433\r>",   // ~20%
                "0111" to "411119\r>",   // ~10%
                "010F" to "NO DATA\r>",
                "010B" to "410B32\r>",   // 50 kPa
                "ATRV" to "13.9V\r>",
            )
        )
        val client = Elm327Client(transport, clockMillis = { 1234L })
        client.initialize()

        val previous = ObdDashboardState(speedKmh = 64, intakeAirTempC = null)
        val state = client.pollDashboard(previous).getOrThrow()

        assertEquals(1000.0, state.rpm!!, 0.01)
        assertEquals(64, state.speedKmh)
        assertEquals(90, state.coolantTempC)
        assertEquals(50, state.mapKpa)
        assertEquals(13.9, state.batteryVoltage!!, 0.01)
        assertNull(state.intakeAirTempC)
        assertEquals(1234L, state.lastUpdatedMillis)
    }

    @Test
    fun readAndClearDtcsWorkWithFakeTransport() = runBlocking {
        val transport = FakeObdTransport(
            mapOf(
                "03" to "4303000171\r>",
                "04" to "44\r>",
            )
        )
        val client = Elm327Client(transport)
        client.initialize()

        val dtcs = client.readDtcs().getOrThrow()
        assertEquals(listOf("P0300", "P0171"), dtcs.map { it.code })

        val cleared = client.clearDtcs().getOrThrow()
        assertTrue(cleared)
    }

    @Test
    fun initializeRetriesAtzOnceWhenFirstAttemptFails() = runBlocking {
        var atzAttempts = 0
        val transport = object : ObdTransport {
            val sentCommands = mutableListOf<String>()
            override var isConnected: Boolean = false
                private set

            override suspend fun connect() {
                isConnected = true
            }

            override suspend fun sendAndRead(command: String, timeoutMs: Long): String {
                sentCommands.add(command)
                if (command == "ATZ") {
                    atzAttempts++
                    if (atzAttempts == 1) {
                        throw java.io.IOException("Tiempo de espera agotado para el comando ATZ")
                    }
                    return "ELM327 v1.5\r>"
                }
                return "OK\r>"
            }

            override suspend fun close() {
                isConnected = false
            }
        }

        val client = Elm327Client(transport, resetSettleDelayMs = 0L)
        val result = client.initialize()

        assertTrue(result.isSuccess)
        assertEquals(2, atzAttempts)
        assertEquals(
            listOf("ATZ", "ATZ", "ATE0", "ATL0", "ATS0", "ATH0", "ATSP0"),
            transport.sentCommands,
        )
    }

    @Test
    fun initializeFallsBackToAtiWhenBothAtzAttemptsFail() = runBlocking {
        val transport = object : ObdTransport {
            val sentCommands = mutableListOf<String>()
            override var isConnected: Boolean = false
                private set

            override suspend fun connect() {
                isConnected = true
            }

            override suspend fun sendAndRead(command: String, timeoutMs: Long): String {
                sentCommands.add(command)
                if (command == "ATZ") {
                    throw java.io.IOException("Tiempo de espera agotado para el comando ATZ")
                }
                if (command == "ATI") {
                    return "ELM327 v1.5\r>"
                }
                return "OK\r>"
            }

            override suspend fun close() {
                isConnected = false
            }
        }

        val client = Elm327Client(transport, resetSettleDelayMs = 0L)
        val result = client.initialize()

        assertTrue(result.isSuccess)
        assertEquals(
            listOf("ATZ", "ATZ", "ATI", "ATE0", "ATL0", "ATS0", "ATH0", "ATSP0"),
            transport.sentCommands,
        )
    }

    @Test
    fun pollDashboardToleratesSinglePidTimeoutWithoutFailing() = runBlocking {
        val transport = object : ObdTransport {
            override var isConnected: Boolean = false
                private set

            override suspend fun connect() {
                isConnected = true
            }

            override suspend fun sendAndRead(command: String, timeoutMs: Long): String {
                return when (command) {
                    "ATZ" -> "ELM327 v1.5\r>"
                    "010C" -> "410C0FA0\r>" // 1000 RPM
                    "010D" -> throw java.io.IOException("Tiempo de espera agotado para el comando 010D")
                    "0105" -> "410582\r>"   // 90°C
                    "ATRV" -> "13.8V\r>"
                    else -> "NO DATA\r>"
                }
            }

            override suspend fun close() {
                isConnected = false
            }
        }

        val client = Elm327Client(
            transport = transport,
            resetSettleDelayMs = 0L,
            interCommandDelayMs = 0L,
        )
        client.initialize().getOrThrow()

        val previous = ObdDashboardState(speedKmh = 42)
        val result = client.pollDashboard(previous)

        assertTrue(result.isSuccess)
        val updated = result.getOrThrow()
        assertEquals(1000.0, updated.rpm!!, 0.01)
        assertEquals(42, updated.speedKmh)
        assertEquals(90, updated.coolantTempC)
        assertEquals(13.8, updated.batteryVoltage!!, 0.01)
    }
}
