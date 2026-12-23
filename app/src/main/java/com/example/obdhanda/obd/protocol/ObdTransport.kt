package com.example.obdhanda.obd.protocol

interface ObdTransport {
    val isConnected: Boolean
    suspend fun connect()
    suspend fun sendAndRead(command: String, timeoutMs: Long = 3_000L): String
    suspend fun close()
}
