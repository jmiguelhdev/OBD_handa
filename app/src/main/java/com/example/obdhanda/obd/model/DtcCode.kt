package com.example.obdhanda.obd.model

enum class DtcCategory(val label: String) {
    POWERTRAIN("Tren motriz"),
    CHASSIS("Chasis"),
    BODY("Carrocería"),
    NETWORK("Red / Comunicación"),
}

data class DtcCode(
    val code: String,
    val description: String,
    val category: DtcCategory,
)
