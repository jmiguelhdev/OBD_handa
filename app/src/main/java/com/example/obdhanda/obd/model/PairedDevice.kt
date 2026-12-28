package com.example.obdhanda.obd.model

data class PairedDevice(
    val name: String,
    val address: String,
    val isSuggested: Boolean = false,
    val isBonded: Boolean = true,
)
