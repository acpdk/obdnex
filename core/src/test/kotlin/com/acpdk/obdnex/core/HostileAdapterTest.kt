package com.acpdk.obdnex.core

import java.io.IOException
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

/**
 * Property tests: an adapter that answers with random, truncated or malformed data
 * must never crash or hang the scanner. Each case is reproducible from its seed.
 */
class HostileAdapterTest {

    private val catalog = listOf(
        Pid("05", 1, listOf(Sensor("05", 1, "ECT", "Engine coolant temperature", "°C", add = -40f))),
        Pid("0C", 2, listOf(Sensor("0C", 2, "RPM", "Engine speed", "rpm", bits = 16, div = 4f))),
    )

    private val command = Command(
        header = "7E0", reply = "7E8", request = "221234", seconds = 1, flow = false, years = 2000..2030,
        sensors = listOf(Sensor("221234", 2, "X", "Manufacturer value", "", bits = 16)),
    )

    @Test
    fun scannerSurvivesAHostileAdapter() {
        repeat(CASES) { seed ->
            try {
                runBlocking { withTimeout(CASE_MILLIS) { exercise(Scanner(HostileAdapter(Random(seed)), catalog)) } }
            } catch (expected: IOException) {
            } catch (error: Throwable) {
                fail("Seed $seed: ${error.stackTraceToString()}")
            }
        }
    }

    @Test
    fun isoTpNeverExceedsTheDeclaredLength() {
        repeat(CASES) { seed ->
            val random = Random(seed)
            val lines = List(random.nextInt(1, 8)) { "7E8" + random.hex(random.nextInt(0, 24)) }
            val frames = try {
                isoTp(lines, idLength = 3)
            } catch (error: Throwable) {
                fail("Seed $seed, lines $lines: ${error.stackTraceToString()}")
            }
            frames.forEach { (id, data) ->
                assertTrue(data.all { it in 0..0xFF }, "Seed $seed: byte out of range for $id in $data")
                assertTrue(data.size <= MAX_ISO_TP, "Seed $seed: ${data.size} bytes for $id")
            }
        }
    }

    private suspend fun exercise(scanner: Scanner) {
        if (!scanner.connect()) return
        scanner.quickScan()
        scanner.fullScan(known = listOf("7E0", "7E1"))
        scanner.vehicleInfo()
        scanner.vin()
        scanner.battery()
        scanner.fuel()
        scanner.misfires()
        scanner.liveSensors()
        scanner.read(catalog)
        scanner.freezeFrames()
        scanner.readCommands(listOf(command))
        scanner.clearCodes(listOf(Module("7E8", ModuleRole.Engine, "7E0")))
    }

    private class HostileAdapter(private val random: Random) : ObdTransport {

        override suspend fun open() = Unit

        override suspend fun send(command: String): String = when {
            command in RESETS && random.nextInt(4) > 0 -> "ELM327 v1.5"
            command == "ATDPN" -> "A" + PROTOCOL_DIGITS.random(random)
            command.startsWith("AT") && random.nextInt(4) > 0 -> "OK"
            else -> reply(positive(command))
        }

        override fun close() = Unit

        private fun positive(command: String) =
            command.take(2).toIntOrNull(16)?.takeIf { random.nextBoolean() }?.let { "%02X".format((it + Elm327.POSITIVE) and 0xFF) }.orEmpty()

        private fun reply(prefix: String): String = when (random.nextInt(7)) {
            0 -> WORDS.random(random)
            1 -> random.lines { prefix + random.hex(random.nextInt(0, 20)) }
            2 -> random.lines { "7E" + random.nextInt(8, 16).toString(16).uppercase() + random.hex(2) + prefix + random.hex(random.nextInt(0, 18)) }
            3 -> multiFrame()
            4 -> random.lines { (prefix + random.hex(random.nextInt(0, 20))).chunked(2).joinToString(" ") }
            5 -> String(CharArray(random.nextInt(0, 40)) { (random.nextInt(0x20, 0x7F)).toChar() })
            else -> "7E8" + random.hex(random.nextInt(2, 18)) + "\n" + WORDS.random(random)
        }

        private fun multiFrame(): String {
            val length = "%03X".format(random.nextInt(0, 0x1000))
            val parts = List(random.nextInt(0, 6)) { "${random.nextInt(-1, 18).toString(16).uppercase()}:${random.hex(random.nextInt(0, 16))}" }
            return (listOf(length) + parts).shuffled(random).joinToString("\n")
        }
    }

    private companion object {
        const val CASES = 500
        const val CASE_MILLIS = 5_000L
        const val MAX_ISO_TP = 0xFFF
        const val PROTOCOL_DIGITS = "0123456789ABC?"
        val RESETS = setOf("ATWS", "ATZ", "ATI")
        val WORDS = listOf("NO DATA", "?", "", "OK", "SEARCHING...", "STOPPED", "BUFFER FULL", "CAN ERROR", "UNABLE TO CONNECT", "7F0112", ">")

        fun Random.hex(digits: Int) = String(CharArray(digits) { "0123456789ABCDEF"[nextInt(16)] })

        fun Random.lines(line: () -> String) = List(nextInt(1, 5)) { line() }.joinToString("\n")
    }
}
