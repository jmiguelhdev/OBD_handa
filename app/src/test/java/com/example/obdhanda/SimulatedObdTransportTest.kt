package com.example.obdhanda

import com.example.obdhanda.obd.model.ObdDashboardState
import com.example.obdhanda.obd.protocol.Elm327Client
import com.example.obdhanda.obd.transport.SimulatedObdTransport
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SimulatedObdTransportTest {

    @Test
    fun simulatedTransportProducesValidDashboardReadingsAndClearsDtcs() = runBlocking {
        val client = Elm327Client(SimulatedObdTransport(stepDelayMs = 0L))
        assertTrue(client.initialize().isSuccess)

        val state = client.pollDashboard(ObdDashboardState()).getOrThrow()
        assertNotNull(state.rpm)
        assertTrue(state.rpm!! in 750.0..6200.0)
        assertNotNull(state.speedKmh)
        assertTrue(state.speedKmh!! in 0..115)
        assertNotNull(state.coolantTempC)
        assertNotNull(state.batteryVoltage)
        assertTrue(state.batteryVoltage!! in 13.0..14.5)

        val initialDtcs = client.readDtcs().getOrThrow()
        assertEquals(listOf("P0300", "P0171"), initialDtcs.map { it.code })

        assertTrue(client.clearDtcs().getOrThrow())
        assertTrue(client.readDtcs().getOrThrow().isEmpty())

        client.close()
    }
}
