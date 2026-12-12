package com.acpdk.obdnex.transport

import com.acpdk.obdnex.core.ObdTransport
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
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
        var answered = false
        // Closing is the only way to stop a blocked read, on a timeout and also when the caller cancels.
        val watchdog = launch {
            try {
                delay(timeout)
            } finally {
                if (!answered) close()
            }
        }
        try {
            read(command)
        } catch (error: IOException) {
            ensureActive() // closed because the caller cancelled: report the cancellation, not the closed link
            throw error
        }.also {
            answered = true
            watchdog.cancel()
        }
    }

    private suspend fun read(command: String) = withContext(Dispatchers.IO) {
        // A late answer to an earlier command would otherwise be read as this one's.
        // Only bytes already received are dropped; an answer still in flight can't be told apart.
        input.skip(input.available().toLong())
        output.write("$command\r".toByteArray())
        val response = StringBuilder()
        while ('>' !in response) {
            val count = input.read(buffer)
            if (count < 0) throw IOException("Adapter closed the connection")
            response.append(String(buffer, 0, count, Charsets.ISO_8859_1))
        }
        response.substring(0, response.indexOf('>')).replace("\u0000", "")
    }
}
