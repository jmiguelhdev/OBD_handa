package com.example.obdhanda

import com.example.obdhanda.obd.model.DtcCategory
import com.example.obdhanda.obd.protocol.ObdConnectionException
import com.example.obdhanda.obd.protocol.ObdParser
import com.example.obdhanda.obd.protocol.ObdPid
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ObdParserTest {

    @Test
    fun parseRpmWithSpacesAndEcho() {
        val raw = "010C\rSEARCHING...\r41 0C 1A F8\r>"
        val rpm = ObdParser.parsePidValue(ObdPid.RPM, raw)
        // (0x1A * 256 + 0xF8) / 4 = 6904 / 4 = 1726.0
        assertEquals(1726.0, rpm!!, 0.01)
    }

    @Test
    fun parseSpeedCompact() {
        val speed = ObdParser.parsePidValue(ObdPid.SPEED, "410D64\r>")
        assertEquals(100.0, speed!!, 0.01)
    }

    @Test
    fun parseCoolantTempAndIntakeTemp() {
        val coolant = ObdParser.parsePidValue(ObdPid.COOLANT_TEMP, "410582\r>")
        assertEquals(90.0, coolant!!, 0.01) // 0x82 = 130 -> 130 - 40 = 90°C

        val intake = ObdParser.parsePidValue(ObdPid.INTAKE_AIR_TEMP, "410F46\r>")
        assertEquals(30.0, intake!!, 0.01) // 0x46 = 70 -> 70 - 40 = 30°C
    }

    @Test
    fun parseLoadThrottleAndMap() {
        val load = ObdParser.parsePidValue(ObdPid.ENGINE_LOAD, "41047F\r>")
        assertEquals(49.8, load!!, 0.1)

        val throttle = ObdParser.parsePidValue(ObdPid.THROTTLE, "4111FF\r>")
        assertEquals(100.0, throttle!!, 0.01)

        val map = ObdParser.parsePidValue(ObdPid.MAP, "410B65\r>")
        assertEquals(101.0, map!!, 0.01)
    }

    @Test
    fun parseVoltage() {
        assertEquals(13.8, ObdParser.parseVoltage("ATRV\r13.8V\r>")!!, 0.01)
        assertEquals(12.4, ObdParser.parseVoltage("12.4V>")!!, 0.01)
        assertNull(ObdParser.parseVoltage("NO DATA>"))
    }

    @Test
    fun parseNoDataReturnsNull() {
        assertNull(ObdParser.parsePidValue(ObdPid.RPM, "NO DATA\r>"))
        assertNull(ObdParser.parsePidValue(ObdPid.SPEED, "STOPPED\r>"))
        assertNull(ObdParser.parsePidValue(ObdPid.COOLANT_TEMP, "?\r>"))
    }

    @Test(expected = ObdConnectionException::class)
    fun parseFatalErrorThrows() {
        ObdParser.parsePidValue(ObdPid.RPM, "UNABLE TO CONNECT\r>")
    }

    @Test
    fun parseDtcsAcrossCategoriesAndIgnorePadding() {
        // 0300 -> P0300, 4123 -> C0123, 8001 -> B0001, C100 -> U0100, 0000 -> ignored
        val raw = "43 03 00 41 23 80 01 C1 00 00 00\r>"
        val dtcs = ObdParser.parseDtcResponse(raw)
        assertEquals(listOf("P0300", "C0123", "B0001", "U0100"), dtcs.map { it.code })
        assertEquals(DtcCategory.POWERTRAIN, dtcs[0].category)
        assertEquals(DtcCategory.CHASSIS, dtcs[1].category)
        assertEquals(DtcCategory.BODY, dtcs[2].category)
        assertEquals(DtcCategory.NETWORK, dtcs[3].category)
    }

    @Test
    fun parseDtcsWithCanCountByte() {
        // 43 02 0300 0171 (odd byte count -> first byte 02 is count)
        val dtcs = ObdParser.parseDtcResponse("430203000171\r>")
        assertEquals(listOf("P0300", "P0171"), dtcs.map { it.code })
    }

    @Test
    fun parseEmptyDtcsWhenNoDataOrZeros() {
        assertTrue(ObdParser.parseDtcResponse("4300000000\r>").isEmpty())
        assertTrue(ObdParser.parseDtcResponse("NO DATA\r>").isEmpty())
    }

    @Test
    fun parseClearDtcSuccess() {
        assertTrue(ObdParser.isClearDtcSuccess("44\r>"))
        assertTrue(ObdParser.isClearDtcSuccess("OK\r>"))
        assertFalse(ObdParser.isClearDtcSuccess("?\r>"))
    }
}
