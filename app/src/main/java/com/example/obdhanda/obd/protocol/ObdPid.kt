package com.example.obdhanda.obd.protocol

enum class ObdPid(
    val command: String,
    val modeByte: String,
    val pidByte: String,
    val label: String,
    val unit: String,
) {
    RPM("010C", "41", "0C", "RPM", "RPM"),
    SPEED("010D", "41", "0D", "Velocidad", "km/h"),
    COOLANT_TEMP("0105", "41", "05", "Temp. refrigerante", "°C"),
    ENGINE_LOAD("0104", "41", "04", "Carga motor", "%"),
    THROTTLE("0111", "41", "11", "Acelerador", "%"),
    INTAKE_AIR_TEMP("010F", "41", "0F", "Temp. admisión", "°C"),
    MAP("010B", "41", "0B", "Presión MAP", "kPa"),
}
