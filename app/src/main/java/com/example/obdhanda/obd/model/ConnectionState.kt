package com.example.obdhanda.obd.model

sealed interface ConnectionState {
    data object Disconnected : ConnectionState
    data class Connecting(val deviceName: String, val isDemo: Boolean = false) : ConnectionState
    data class Connected(val deviceName: String, val isDemo: Boolean = false) : ConnectionState
    data class Error(val message: String) : ConnectionState
}
