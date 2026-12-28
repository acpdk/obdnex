package com.acpdk.obdnex.core

import java.io.IOException
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.fail
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield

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
        for (seed in SEEDS) {
            try {
                runBlocking { withTimeout(CASE_MILLIS) { exercise(Scanner(HostileAdapter(Random(seed)), catalog)) } }
            } catch (expected: IOException) {
            } catch (error: Throwable) {
                fail("Seed $seed: ${error.stackTraceToString()}")
            }
        }
    }

    @Test
    fun isoTpReassemblesFramesAmongNoise() {
        for (seed in SEEDS) {
            val random = Random(seed)
            val payloads = List(random.nextInt(1, 4)) { "7E%X".format(8 + it) to List(random.nextInt(1, 60)) { random.nextInt(256) } }.toMap()
            val frames = payloads.flatMap { (id, data) -> isoTpFrames(id, data) }
            val lines = frames.withNoise(random, List(random.nextInt(0, 4)) { NOISE.random(random) })
            val decoded = try {
                isoTp(lines, idLength = 3)
            } catch (error: Throwable) {
                fail("Seed $seed, lines $lines: ${error.stackTraceToString()}")
            }
            assertEquals(payloads, decoded, "Seed $seed, lines $lines")
        }
    }

    @Test
    fun isoTpKeepsOnlyWhatCameBeforeALostFrame() {
        for (seed in SEEDS) {
            val random = Random(seed)
            val data = List(random.nextInt(14, 200)) { random.nextInt(256) }
            val frames = isoTpFrames("7E8", data)
            val lost = random.nextInt(1, frames.size)
            val decoded = isoTp(frames.filterIndexed { index, _ -> index != lost }, idLength = 3)
            val before = FIRST_FRAME + CONSECUTIVE_FRAME * (lost - 1)
            assertEquals(mapOf("7E8" to data.take(before - (data.size - before) % 2)), decoded, "Seed $seed, lost $lost")
        }
    }

    @Test
    fun isoTpSurvivesRandomLines() {
        for (seed in SEEDS) {
            val random = Random(seed)
            val lines = List(random.nextInt(1, 8)) { "7E8" + random.hex(random.nextInt(0, 24)) }
            try {
                isoTp(lines, idLength = 3)
            } catch (error: Throwable) {
                fail("Seed $seed, lines $lines: ${error.stackTraceToString()}")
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

        private var sent = 0

        override suspend fun open() = Unit

        override suspend fun send(command: String): String {
            yield()
            if (++sent > MAX_COMMANDS) error("More than $MAX_COMMANDS commands")
            return when {
                command in RESETS && random.nextInt(4) > 0 -> "ELM327 v1.5"
                command == "ATDPN" -> "A" + (if (random.nextBoolean()) CAN_PROTOCOLS else PROTOCOLS).random(random)
                command.startsWith("AT") && random.nextInt(4) > 0 -> "OK"
                else -> reply(command)
            }
        }

        override fun close() = Unit

        private fun positive(command: String): String {
            val service = command.take(2).toIntOrNull(16)?.takeIf { random.nextBoolean() } ?: return ""
            val echo = if (random.nextBoolean()) command.drop(2).take(2) else ""
            return "%02X".format((service + Elm327.POSITIVE) and 0xFF) + echo
        }

        private fun reply(command: String): String {
            val prefix = positive(command)
            val body = when (random.nextInt(8)) {
                0 -> WORDS.random(random)
                1 -> random.lines { prefix + random.hex(random.nextInt(0, 20)) }
                2 -> random.lines { (prefix + random.hex(random.nextInt(0, 20))).chunked(2).joinToString(" ") }
                3 -> multiFrame(prefix)
                4 -> headed(prefix)
                5 -> "${canId()}037F${command.take(2)}${NEGATIVE.random(random)}"
                6 -> String(CharArray(random.nextInt(0, 40)) { random.nextInt(0x20, 0x7F).toChar() })
                else -> prefix + random.hex(random.nextInt(2, 18)) + "\n" + WORDS.random(random)
            }
            val before = listOf("$command\n", "SEARCHING...\n", "BUS INIT: ...OK\n", "", "", "").random(random)
            return (before + body).let { if (random.nextBoolean()) it.replace('\n', '\r') else it }
        }

        private fun multiFrame(prefix: String): String {
            val payload = prefix + random.hex(2 * random.nextInt(0, 40))
            val parts = payload.chunked(FRAME_DIGITS).mapIndexed { index, part -> "${(index % 16).toString(16).uppercase()}:$part" }
            val length = "%03X".format((payload.length / 2 + random.nextInt(-2, 3)).coerceAtLeast(0))
            return (listOf(length) + parts).maybeShuffled().joinToString("\n")
        }

        private fun headed(prefix: String): String {
            val data = (prefix + random.hex(2 * random.nextInt(0, 12))).chunked(2).map { it.toInt(16) }
            return isoTpFrames(canId(), data).maybeShuffled().joinToString("\n")
        }

        private fun canId() = "7E" + random.nextInt(8, 16).toString(16).uppercase()

        private fun List<String>.maybeShuffled() = if (random.nextInt(4) == 0) shuffled(random) else this
    }

    private companion object {
        /** 500 seeds from 0 in every build; the nightly fuzz run passes `obdnex.fuzz.from` and `obdnex.fuzz.cases`. */
        private val FROM = System.getProperty("obdnex.fuzz.from")?.toInt() ?: 0
        private val CASES = System.getProperty("obdnex.fuzz.cases")?.toInt() ?: 500
        val SEEDS = FROM until FROM + CASES
        const val CASE_MILLIS = 5_000L
        const val MAX_COMMANDS = 5_000
        const val FRAME_DIGITS = 14
        const val SINGLE_FRAME = 7
        const val FIRST_FRAME = 6
        const val CONSECUTIVE_FRAME = 7
        const val PROTOCOLS = "0123456789ABC?"
        const val CAN_PROTOCOLS = "6789"
        val RESETS = setOf("ATWS", "ATZ", "ATI")
        val NEGATIVE = listOf("11", "12", "22", "31", "78")
        val WORDS = listOf("NO DATA", "?", "", "OK", "SEARCHING...", "STOPPED", "BUFFER FULL", "CAN ERROR", "UNABLE TO CONNECT", "7F0112", ">")
        val NOISE = listOf("", "7E8", "7E80", "NO DATA", "7E8XYZ123", "7E8123", "SEARCHING...")

        /** Encodes [data] from [id] as one single frame, or as a first frame and its consecutive frames. */
        fun isoTpFrames(id: String, data: List<Int>): List<String> {
            fun hex(bytes: List<Int>) = bytes.joinToString("") { "%02X".format(it) }
            if (data.size <= SINGLE_FRAME) return listOf(id + "%02X".format(data.size) + hex(data))
            val first = id + "1%03X".format(data.size) + hex(data.take(FIRST_FRAME))
            val rest = data.drop(FIRST_FRAME).chunked(CONSECUTIVE_FRAME).mapIndexed { index, chunk ->
                id + "2%X".format((index + 1) % 16) + hex(chunk)
            }
            return listOf(first) + rest
        }

        /** Inserts [noise] at random places without reordering the frames. */
        fun List<String>.withNoise(random: Random, noise: List<String>) =
            noise.fold(toMutableList()) { lines, line -> lines.apply { add(random.nextInt(size + 1), line) } }

        fun Random.hex(digits: Int) = String(CharArray(digits) { "0123456789ABCDEF"[nextInt(16)] })

        fun Random.lines(line: () -> String) = List(nextInt(1, 5)) { line() }.joinToString("\n")
    }
}
