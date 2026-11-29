package com.acpdk.obdnex.core

interface ObdTransport {
    suspend fun open()
    suspend fun send(command: String): String
    fun close()
}
