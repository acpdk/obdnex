package com.acpdk.obdnex.transport

import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.LinkedBlockingQueue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * An ELM327 clone behind a stream link (Bluetooth Classic or Wi-Fi), with the quirks cheap adapters show.
 * It answers from [replies] like the core tests' FakeAdapter, keyed `H<command>` while headers are on.
 */
class CloneAdapter(
    private val replies: Map<String, String>,
    private val quirks: Quirks = Quirks(),
    override val timeout: Duration = 5.seconds,
) : StreamTransport() {

    data class Quirks(
        /** Most bytes one read returns, as the small packets of Bluetooth and USB links. */
        val packet: Int = 64,
        /** NUL bytes between characters, as some clones send. */
        val nul: Boolean = false,
        /** Echoes every command even after `ATE0`. */
        val echo: Boolean = false,
        /** Says `SEARCHING...` before the first answer from the car. */
        val searching: Boolean = false,
        /** The answer to this command arrives a second time, late, after the prompt. */
        val late: String? = null,
        /** Never answers this command. */
        val silent: String? = null,
        /** Drops the link halfway through the answer to this command. */
        val hangUp: String? = null,
    )

    /** Every command received, in order. */
    val received = mutableListOf<String>()

    private val bytes = LinkedBlockingQueue<Int>()
    private var headers = false
    private var searched = false
    private val command = StringBuilder()

    override val input = object : InputStream() {
        override fun read(): Int = bytes.take().also { if (it == EOF) bytes.put(EOF) }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            val first = bytes.take()
            if (first == EOF) {
                bytes.put(EOF)
                return -1
            }
            buffer[offset] = first.toByte()
            var count = 1
            while (count < minOf(length, quirks.packet)) {
                val next = bytes.peek() ?: break
                if (next == EOF) break
                buffer[offset + count++] = bytes.poll().toByte()
            }
            return count
        }

        override fun available() = bytes.count { it != EOF }

        override fun skip(n: Long): Long {
            var skipped = 0L
            while (skipped < n && bytes.peek().let { it != null && it != EOF }) {
                bytes.poll()
                skipped++
            }
            return skipped
        }
    }

    override val output = object : OutputStream() {
        override fun write(byte: Int) {
            if (byte.toChar() == '\r') {
                answer(command.toString())
                command.clear()
            } else {
                command.append(byte.toChar())
            }
        }
    }

    override suspend fun open() = Unit

    override fun close() {
        bytes.put(EOF)
    }

    private fun answer(command: String) {
        received += command
        if (command == "ATH1" || command == "ATH0") headers = command == "ATH1"
        if (command == quirks.silent) return
        val reply = replies[if (headers) "H$command" else command] ?: if (command.startsWith("AT")) "OK" else "NO DATA"
        val obd = !command.startsWith("AT") && !command.startsWith("ST")
        val text = buildString {
            if (quirks.echo) append(command).append('\r')
            if (quirks.searching && obd && !searched) append("SEARCHING...\r")
            append(reply.replace('\n', '\r')).append("\r\r>")
        }
        if (obd) searched = true
        if (command == quirks.hangUp) {
            enqueue(text.take(text.length / 2))
            bytes.put(EOF)
            return
        }
        enqueue(text)
        if (command == quirks.late) enqueue(text)
    }

    private fun enqueue(text: String) = text.forEach { char ->
        bytes.put(char.code)
        if (quirks.nul) bytes.put(0)
    }

    private companion object {
        const val EOF = -1
    }
}
