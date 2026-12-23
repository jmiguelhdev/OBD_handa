package com.example.obdhanda.obd.protocol

import com.example.obdhanda.obd.model.DtcCode

class ObdConnectionException(message: String) : Exception(message)

object ObdParser {
    private val fatalErrors = listOf(
        "UNABLE TO CONNECT",
        "CAN ERROR",
        "BUS INIT: ...ERROR",
        "BUS INIT: ERROR",
        "BUS ERROR",
        "FB ERROR",
    )

    private val noDataMarkers = listOf(
        "NO DATA",
        "STOPPED",
        "ERROR",
        "?",
    )

    private val voltageRegex = Regex("""(\d+(?:\.\d+)?)\s*V?""", RegexOption.IGNORE_CASE)

    fun cleanResponse(raw: String, sentCommand: String? = null): String {
        var text = raw
            .replace(">", " ")
            .replace("\r", "\n")

        val lines = text.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .filterNot { it.equals("SEARCHING...", ignoreCase = true) }
            .filterNot { it.startsWith("SEARCHING", ignoreCase = true) }
            .filterNot { line ->
                sentCommand != null && line.replace(" ", "").equals(
                    sentCommand.replace(" ", ""),
                    ignoreCase = true,
                )
            }

        return lines.joinToString(" ").uppercase().trim()
    }

    fun checkFatalError(cleaned: String) {
        if (fatalErrors.any { cleaned.contains(it) }) {
            throw ObdConnectionException("Error de comunicación OBD: $cleaned")
        }
    }

    fun isNoData(cleaned: String): Boolean {
        if (cleaned.isBlank()) return true
        return noDataMarkers.any { marker ->
            if (marker == "?") cleaned == "?" else cleaned.contains(marker)
        }
    }

    fun extractHexBytes(cleaned: String, header: String): List<Int>? {
        val compact = cleaned.replace(" ", "")
        val headerUpper = header.uppercase()
        val index = compact.indexOf(headerUpper)
        if (index < 0) return null

        val payload = compact.substring(index + headerUpper.length)
        if (payload.length < 2) return null

        val bytes = mutableListOf<Int>()
        var i = 0
        while (i + 1 < payload.length) {
            val pair = payload.substring(i, i + 2)
            val value = pair.toIntOrNull(16) ?: break
            bytes.add(value)
            i += 2
        }
        return bytes.takeIf { it.isNotEmpty() }
    }

    fun parsePidValue(pid: ObdPid, rawResponse: String): Double? {
        val cleaned = cleanResponse(rawResponse, pid.command)
        checkFatalError(cleaned)
        if (isNoData(cleaned)) return null

        val bytes = extractHexBytes(cleaned, "${pid.modeByte}${pid.pidByte}") ?: return null
        return when (pid) {
            ObdPid.RPM -> {
                if (bytes.size < 2) return null
                ((bytes[0] * 256) + bytes[1]) / 4.0
            }
            ObdPid.SPEED -> bytes[0].toDouble()
            ObdPid.COOLANT_TEMP -> (bytes[0] - 40).toDouble()
            ObdPid.ENGINE_LOAD -> (bytes[0] * 100.0) / 255.0
            ObdPid.THROTTLE -> (bytes[0] * 100.0) / 255.0
            ObdPid.INTAKE_AIR_TEMP -> (bytes[0] - 40).toDouble()
            ObdPid.MAP -> bytes[0].toDouble()
        }
    }

    fun parseVoltage(rawResponse: String): Double? {
        val cleaned = cleanResponse(rawResponse, "ATRV")
        if (cleaned.isBlank() || cleaned == "?" || cleaned.contains("NO DATA")) return null
        val match = voltageRegex.find(cleaned) ?: return null
        return match.groupValues[1].toDoubleOrNull()
    }

    fun parseDtcResponse(rawResponse: String): List<DtcCode> {
        val cleaned = cleanResponse(rawResponse, "03")
        checkFatalError(cleaned)
        if (isNoData(cleaned)) return emptyList()

        val compact = cleaned.replace(" ", "")
        val codes = linkedSetOf<String>()

        var searchFrom = 0
        while (searchFrom < compact.length) {
            val headerIndex = compact.indexOf("43", startIndex = searchFrom)
            if (headerIndex < 0) break

            val afterHeader = compact.substring(headerIndex + 2)
            // Some CAN ECUs include a 1-byte DTC count after 43 when payload length is odd pairs + 1 byte.
            val hexChars = afterHeader.takeWhile { it in '0'..'9' || it in 'A'..'F' }
            val dtcPayload = when {
                hexChars.length >= 2 && (hexChars.length / 2) % 2 == 1 -> hexChars.drop(2)
                else -> hexChars
            }

            var i = 0
            while (i + 3 < dtcPayload.length) {
                val word = dtcPayload.substring(i, i + 4)
                if (word != "0000") {
                    decodeDtcWord(word)?.let { codes.add(it) }
                }
                i += 4
            }

            searchFrom = headerIndex + 2 + hexChars.length.coerceAtLeast(2)
        }

        return codes.map { DtcCatalog.lookup(it) }
    }

    fun isClearDtcSuccess(rawResponse: String): Boolean {
        val cleaned = cleanResponse(rawResponse, "04")
        checkFatalError(cleaned)
        val compact = cleaned.replace(" ", "")
        return compact.contains("44") || compact.contains("OK")
    }

    private fun decodeDtcWord(word: String): String? {
        if (word.length != 4) return null
        val firstNibble = word[0].digitToIntOrNull(16) ?: return null
        val prefix = when ((firstNibble shr 2) and 0x03) {
            0 -> 'P'
            1 -> 'C'
            2 -> 'B'
            else -> 'U'
        }
        val secondDigit = firstNibble and 0x03
        return "$prefix$secondDigit${word.substring(1)}"
    }
}
