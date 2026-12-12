package com.acpdk.obdnex.transport

import com.acpdk.obdnex.core.Pid
import com.acpdk.obdnex.core.Scanner
import com.acpdk.obdnex.core.Sensor
import java.io.IOException
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

/** The stream link against adapters that split, pad, repeat, delay or drop their answers. */
class StreamTransportTest {

    private val catalog = listOf(
        Pid("05", 1, listOf(Sensor("05", 1, "ECT", "Engine coolant temperature", "°C", add = -40f))),
        Pid("0C", 2, listOf(Sensor("0C", 2, "RPM", "Engine speed", "rpm", bits = 16, div = 4f))),
    )

    @Test
    fun joinsAnAnswerSplitIntoSingleBytes() {
        assertEquals("410C1AF8", send(CloneAdapter.Quirks(packet = 1), "010C"))
    }

    @Test
    fun dropsNulBytes() {
        assertEquals("410C1AF8", send(CloneAdapter.Quirks(nul = true), "010C"))
    }

    @Test
    fun doesNotTakeALateAnswerForTheNextOne() {
        val clone = CloneAdapter(CAR, CloneAdapter.Quirks(late = "0105", packet = 4))
        runBlocking {
            assertEquals("41057B", clone.send("0105").trim())
            assertEquals("410C1AF8", clone.send("010C").trim())
        }
    }

    @Test
    fun givesUpOnASilentAdapter() {
        val clone = CloneAdapter(CAR, CloneAdapter.Quirks(silent = "010C"), timeout = 200.milliseconds)
        runBlocking {
            withTimeout(5.seconds) { assertFailsWith<IOException> { clone.send("010C") } }
        }
    }

    @Test
    fun cancellingASendStopsWaitingForASilentAdapter() {
        val clone = CloneAdapter(CAR, CloneAdapter.Quirks(silent = "010C"), timeout = 1.minutes)
        val took = measureTime {
            runBlocking {
                assertFailsWith<TimeoutCancellationException> { withTimeout(200.milliseconds) { clone.send("010C") } }
            }
        }
        assertTrue(took < 5.seconds, "took $took")
    }

    @Test
    fun failsWhenTheLinkDropsMidAnswer() {
        val clone = CloneAdapter(CAR, CloneAdapter.Quirks(hangUp = "0902"))
        runBlocking {
            assertFailsWith<IOException> { clone.send("0902") }
        }
    }

    @Test
    fun quirkyClonesScanLikeAWellBehavedOne() {
        val expected = scan(CloneAdapter.Quirks())
        QUIRKY.forEach { quirks -> assertEquals(expected, scan(quirks), "$quirks") }
    }

    /** Property test over a fixed table of 50 seeds: any mix of quirks gives the same scan. */
    @Test
    fun randomQuirksScanLikeAWellBehavedOne() {
        val expected = scan(CloneAdapter.Quirks())
        repeat(CASES) { seed ->
            val random = Random(seed)
            val quirks = CloneAdapter.Quirks(
                packet = random.nextInt(1, 40),
                nul = random.nextBoolean(),
                echo = random.nextBoolean(),
                searching = random.nextBoolean(),
                late = CAR.keys.filterNot { it.startsWith("H") }.random(random).takeIf { random.nextBoolean() },
            )
            assertEquals(expected, scan(quirks), "Seed $seed: $quirks")
        }
    }

    private fun send(quirks: CloneAdapter.Quirks, command: String) =
        runBlocking { CloneAdapter(CAR, quirks).send(command).trim() }

    private fun scan(quirks: CloneAdapter.Quirks) = runBlocking {
        withTimeout(10.seconds) {
            val scanner = Scanner(CloneAdapter(CAR, quirks), catalog)
            assertTrue(scanner.connect(), "$quirks")
            Triple(scanner.protocol, scanner.quickScan(), scanner.vehicleInfo())
        }
    }

    private companion object {
        const val CASES = 50

        val QUIRKY = listOf(
            CloneAdapter.Quirks(packet = 1),
            CloneAdapter.Quirks(packet = 20, nul = true),
            CloneAdapter.Quirks(echo = true),
            CloneAdapter.Quirks(searching = true),
            CloneAdapter.Quirks(late = "0100"),
            CloneAdapter.Quirks(packet = 3, nul = true, echo = true, searching = true, late = "0101"),
        )

        /** A CAN car with one stored code and a VIN spread over three frames. */
        val CAR = mapOf(
            "ATWS" to "ELM327 v1.5",
            "STI" to "?",
            "ATI" to "ELM327 v1.5",
            "ATDPN" to "A6",
            "ATDP" to "AUTO, ISO 15765-4 (CAN 11/500)",
            "ATRV" to "12.4V",
            "0100" to "4100BE3FA813",
            "H0100" to "7E8064100BE3FA813",
            "0101" to "410181076504",
            "H03" to "7E80443010301",
            "0105" to "41057B",
            "010C" to "410C1AF8",
            "0902" to "014\n0:490201575657\n1:5A5A5A314B5A41\n2:4D363930313131",
        )
    }
}
