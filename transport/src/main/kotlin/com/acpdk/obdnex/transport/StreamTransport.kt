package com.acpdk.obdnex.transport

import com.acpdk.obdnex.core.ObdTransport
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

val RESPONSE_TIMEOUT = 10.seconds

abstract class StreamTransport : ObdTransport {

    protected abstract val input: InputStream
    protected abstract val output: OutputStream
    private val buffer = ByteArray(512)

    override suspend fun send(command: String) = coroutineScope {
        val watchdog = launch {
            delay(RESPONSE_TIMEOUT)
            close()
        }
        withContext(Dispatchers.IO) {
            output.write("$command\r".toByteArray())
            val response = StringBuilder()
            while ('>' !in response) {
                val count = input.read(buffer)
                if (count < 0) throw IOException("Adapter closed the connection")
                response.append(String(buffer, 0, count, Charsets.ISO_8859_1))
            }
            response.substring(0, response.indexOf('>')).replace("\u0000", "")
        }.also { watchdog.cancel() }
    }
}
