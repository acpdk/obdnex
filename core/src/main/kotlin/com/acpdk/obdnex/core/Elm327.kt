package com.acpdk.obdnex.core

import java.io.IOException

class Elm327(private val transport: ObdTransport) {

    var protocol: Char? = null
        private set
    var chip: String? = null
        private set

    val can get() = protocol in '6'..'9'
    private val idLength get() = if (protocol == '6' || protocol == '8') 3 else 8

    suspend fun init(lastProtocol: Char? = null) {
        val known = RESETS.any { ADAPTER.containsMatchIn(send(it)) }
        if (!known && "OK" !in send("ATE0")) throw IOException("Not an ELM327 adapter")
        val search = lastProtocol?.let { "ATSPA$it" } ?: "ATSP0"
        listOf("ATE0", "ATL0", "ATS0", "ATH0", "ATAT2", search).forEach { send(it) }
        chip = send("STI").takeIf { "STN" in it }
    }

    suspend fun search(works: suspend () -> Boolean): Boolean {
        for (candidate in PROTOCOLS) {
            if ('?' !in send("ATTP$candidate") && works()) return true
        }
        send("ATSP0")
        return false
    }

    suspend fun detectProtocol() {
        protocol = send("ATDPN").trimStart('A').firstOrNull()
    }

    /** The adapter's answer, without the command when a clone keeps echoing it after `ATE0`; no real answer starts with its command. */
    suspend fun send(command: String): String {
        val reply = transport.send(command).trim()
        val lines = reply.lines()
        return if (lines.first().trim() == command) lines.drop(1).joinToString("\n").trim() else reply
    }

    suspend fun request(command: String): List<List<Int>> {
        val reply = "%02X".format(command.take(2).toInt(16) + POSITIVE)
        return replies(command).filter { it.firstOrNull() == reply.toInt(16) }.map { it.drop(1) }
    }

    suspend fun replies(command: String): List<List<Int>> = messages(lines(command)).mapNotNull { message ->
        message.chunked(2).map { it.toIntOrNull(16) ?: return@mapNotNull null }.takeIf { it.isNotEmpty() }
    }

    suspend fun frames(command: String) = isoTp(lines(command), idLength)

    private suspend fun lines(command: String): List<String> {
        var reply = send(command)
        repeat(RETRIES) { if (TRANSIENT.any(reply::contains)) reply = send(command) }
        return reply.lines().map { it.replace(" ", "") }.filter(String::isNotEmpty)
    }

    private fun messages(lines: List<String>): List<String> {
        if (lines.none { ':' in it }) return lines
        val (parts, plain) = lines.partition { ':' in it }
        val lengths = plain.filter { it.length <= LENGTH_DIGITS }.mapNotNull { it.toIntOrNull(16) }
        val groups = mutableListOf<MutableList<String>>()
        var whole = true
        parts.forEach { part ->
            val index = part.substringBefore(':').toIntOrNull(16)
            val expected = lengths.getOrNull(groups.lastIndex)
            val open = expected != null && groups.last().sumOf { it.length } < expected * 2
            if (index == 0 && !open) groups += mutableListOf<String>()
            if (index == null || groups.isEmpty() || groups.last().size % SEQUENCE != index) whole = false
            else groups.last() += part.substringAfter(':')
        }
        val joined = groups.mapIndexedNotNull { index, group ->
            val length = lengths.getOrNull(index) ?: return@mapIndexedNotNull null
            group.joinToString("").takeIf { it.length >= length * 2 }?.take(length * 2)
        }
        val complete = whole && joined.size == groups.size
        return plain.filter { it.length > LENGTH_DIGITS } + if (complete) joined else emptyList()
    }

    companion object {
        const val POSITIVE = 0x40
        private const val RETRIES = 2
        private const val LENGTH_DIGITS = 3
        private const val SEQUENCE = 16
        private const val PROTOCOLS = "678954321"
        private val RESETS = listOf("ATWS", "ATZ", "ATI")
        private val ADAPTER = Regex("ELM|STN|OBD|LINK", RegexOption.IGNORE_CASE)
        private val TRANSIENT = listOf("STOPPED", "BUFFER FULL", "BUS BUSY", "CAN ERROR", "FB ERROR", "DATA ERROR", "LV RESET")
    }
}

private val HEX = Regex("[0-9A-F]+")

fun isoTp(lines: List<String>, idLength: Int): Map<String, List<Int>> {
    val payloads = linkedMapOf<String, List<Int>>()
    val lengths = mutableMapOf<String, Int>()
    for (line in lines) {
        if (line.length < idLength + 4 || !HEX.matches(line)) continue
        val id = line.take(idLength)
        val bytes = line.drop(idLength).chunked(2).map { it.toInt(16) }
        when (bytes[0] shr 4) {
            0 -> {
                lengths[id] = bytes[0]
                payloads[id] = bytes.drop(1)
            }
            1 -> {
                lengths[id] = ((bytes[0] and 0x0F) shl 8) or bytes[1]
                payloads[id] = bytes.drop(2)
            }
            2 -> payloads[id] = payloads[id].orEmpty() + bytes.drop(1)
        }
    }
    return payloads.filterKeys(lengths::containsKey).mapValues { (id, data) -> data.take(lengths.getValue(id)) }
}
