package com.example.obdhanda.obd.protocol

import com.example.obdhanda.obd.model.DtcCategory
import com.example.obdhanda.obd.model.DtcCode

object DtcCatalog {
    private val descriptions: Map<String, String> = mapOf(
        "P0101" to "Rango o rendimiento del sensor MAF (flujo de aire)",
        "P0102" to "Señal baja del sensor MAF (flujo de aire)",
        "P0106" to "Rango o rendimiento del sensor MAP (presión del múltiple)",
        "P0113" to "Señal alta en sensor de temperatura de aire de admisión (IAT)",
        "P0117" to "Señal baja en sensor de temperatura del refrigerante (ECT)",
        "P0118" to "Señal alta en sensor de temperatura del refrigerante (ECT)",
        "P0120" to "Mal funcionamiento del sensor de posición del acelerador (TPS)",
        "P0128" to "Temperatura del refrigerante por debajo del rango del termostato",
        "P0130" to "Mal funcionamiento en sensor de oxígeno (Banco 1, Sensor 1)",
        "P0135" to "Falla en calentador del sensor de oxígeno (Banco 1, Sensor 1)",
        "P0171" to "Mezcla demasiado pobre (Banco 1)",
        "P0172" to "Mezcla demasiado rica (Banco 1)",
        "P0174" to "Mezcla demasiado pobre (Banco 2)",
        "P0175" to "Mezcla demasiado rica (Banco 2)",
        "P0200" to "Mal funcionamiento en circuito de inyectores",
        "P0300" to "Fallos de encendido aleatorios o múltiples cilindros",
        "P0301" to "Fallo de encendido detectado en cilindro 1",
        "P0302" to "Fallo de encendido detectado en cilindro 2",
        "P0303" to "Fallo de encendido detectado en cilindro 3",
        "P0304" to "Fallo de encendido detectado en cilindro 4",
        "P0325" to "Falla en circuito del sensor de detonación (Knock)",
        "P0335" to "Mal funcionamiento en sensor de posición del cigüeñal (CKP)",
        "P0340" to "Mal funcionamiento en sensor de posición del árbol de levas (CMP)",
        "P0401" to "Flujo insuficiente en sistema EGR",
        "P0420" to "Eficiencia del catalizador por debajo del umbral (Banco 1)",
        "P0440" to "Mal funcionamiento en sistema de control de emisiones evaporativas (EVAP)",
        "P0442" to "Fuga pequeña detectada en sistema EVAP",
        "P0455" to "Fuga grande detectada en sistema EVAP",
        "P0500" to "Mal funcionamiento en sensor de velocidad del vehículo (VSS)",
        "P0505" to "Falla en sistema de control de ralentí",
        "P0562" to "Voltaje del sistema eléctrico demasiado bajo",
        "P0600" to "Falla en enlace de comunicación serial de la ECU",
        "P0700" to "Falla en sistema de control de transmisión",
        "C0035" to "Falla en circuito de sensor de velocidad rueda delantera izquierda",
        "C0040" to "Falla en circuito de sensor de velocidad rueda delantera derecha",
        "B0001" to "Falla en circuito de airbag frontal conductor",
        "U0100" to "Pérdida de comunicación con módulo de control de motor (ECM/PCM)",
        "U0121" to "Pérdida de comunicación con módulo de control ABS",
    )

    fun lookup(rawCode: String): DtcCode {
        val code = rawCode.uppercase()
        val category = when (code.firstOrNull()) {
            'C' -> DtcCategory.CHASSIS
            'B' -> DtcCategory.BODY
            'U' -> DtcCategory.NETWORK
            else -> DtcCategory.POWERTRAIN
        }
        val description = descriptions[code] ?: "Código de falla genérico (${category.label})"
        return DtcCode(
            code = code,
            description = description,
            category = category,
        )
    }
}
