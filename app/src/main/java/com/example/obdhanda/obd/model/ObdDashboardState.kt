package com.example.obdhanda.obd.model

data class ObdDashboardState(
    val rpm: Double? = null,
    val speedKmh: Int? = null,
    val coolantTempC: Int? = null,
    val engineLoadPct: Int? = null,
    val throttlePct: Int? = null,
    val batteryVoltage: Double? = null,
    val intakeAirTempC: Int? = null,
    val mapKpa: Int? = null,
    val lastUpdatedMillis: Long = 0L,
)
