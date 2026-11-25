package app.obdmain.core

interface ObdTransport {
    suspend fun open()
    suspend fun send(command: String): String
    fun close()
}
