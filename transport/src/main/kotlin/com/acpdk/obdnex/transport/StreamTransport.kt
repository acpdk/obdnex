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

    /** How long an answer may take before the link is closed. */
    protected open val timeout = RESPONSE_TIMEOUT
    private val buffer = ByteArray(512)

    override suspend fun send(command: String) = coroutineScope {
        val watchdog = launch {
            delay(timeout)
            close()
        }
        withContext(Dispatchers.IO) {
            // A late answer to an earlier command would otherwise be read as this one's.
            input.skip(input.available().toLong())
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
