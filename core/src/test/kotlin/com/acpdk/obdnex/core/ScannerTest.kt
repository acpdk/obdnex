package com.acpdk.obdnex.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class ScannerTest {

    private val catalog = listOf(
        Pid("05", 1, listOf(Sensor("05", 1, "ECT", "Engine coolant temperature", "°C", add = -40f))),
        Pid("0C", 2, listOf(Sensor("0C", 2, "RPM", "Engine speed", "rpm", bits = 16, div = 4f))),
    )

    private fun connected(replies: Map<String, String> = CAN_CAR) = Scanner(FakeAdapter(replies), catalog).also {
        assertTrue(runBlocking { it.connect() })
    }

    @Test
    fun detectsProtocol() {
        assertEquals('6', connected().protocol)
    }

    @Test
    fun noAnswerMeansNoVehicle() {
        val scanner = Scanner(FakeAdapter(CAN_CAR - "0100"))
        assertEquals(false, runBlocking { scanner.connect() })
    }

    @Test
    fun quickScanReadsLightCodesAndBattery() {
        val scan = runBlocking { connected().quickScan() }
        assertEquals(true, scan.status?.engineLight)
        assertEquals(listOf(TroubleCode("P0301", CodeKind.Stored, Module("7E8", ModuleRole.Engine))), scan.codes)
        assertEquals(12.4f, scan.battery)
        assertEquals(Verdict.Fault, scan.verdict)
    }

    @Test
    fun aLostFrameDoesNotInventCodes() {
        val lines = listOf("7E81010430703010420", "7E82101710113029904", "7E822420128AAAAAAAA")
        fun codes(reply: List<String>) = runBlocking { connected(CAN_CAR + ("H03" to reply.joinToString("\n"))).quickScan() }.codes.map { it.code }
        val all = codes(lines)
        assertEquals(listOf("P0301", "P0420", "P0171", "P0113", "P0299", "P0442", "P0128"), all)
        assertEquals(all.take(2), codes(lines - lines[1]))
        assertEquals(all.take(5), codes(lines - lines[2]))
        val damaged = listOf(
            listOf("7E810104307030104", lines[1], lines[2]),
            listOf(lines[0], "7E821017101130299", lines[2]),
            listOf(lines[0], "7E8210171011302990", lines[2]),
            listOf(lines[0], lines[1] + lines[2]),
        )
        damaged.forEach { reply -> assertEquals(emptyList(), codes(reply) - all.toSet(), "$reply") }
    }

    @Test
    fun ignoresACloneThatKeepsEchoing() {
        val adapter = FakeAdapter(CAN_CAR)
        val scanner = Scanner(object : ObdTransport by adapter {
            override suspend fun send(command: String) = "$command\r" + adapter.send(command)
        }, catalog)
        assertTrue(runBlocking { scanner.connect() })
        assertEquals('6', scanner.protocol)
        assertEquals(runBlocking { connected().quickScan() }, runBlocking { scanner.quickScan() })
    }

    @Test
    fun vehicleInfoJoinsMultiFrameVin() {
        val info = runBlocking { connected().vehicleInfo() }
        assertEquals("WVWZZZ1KZAM690111", info.vin)
        assertEquals(FuelType.Petrol, info.fuel)
        assertEquals("ISO 15765-4 (CAN 11/500)", info.protocol)
        assertEquals(listOf(Module("7E8", ModuleRole.Engine)), info.modules)
    }

    @Test
    fun fullScanAddsModuleCodesAndMonitorTests() {
        val scan = runBlocking { connected().fullScan() }
        assertEquals(listOf("P0301", "P0420"), scan.codes.map { it.code })
        assertEquals(0x0D, scan.codes.last().failure)
        val test = scan.tests.first { it.target.kind == TestKind.OxygenSensor }
        assertEquals(TestTarget(TestKind.OxygenSensor, 1, 2), test.target)
        assertEquals("mV", test.unit)
        assertEquals(true, test.passed)
    }

    @Test
    fun scanProgressOnlyMovesForwardAndEndsComplete() {
        val seen = mutableListOf<Progress>()
        runBlocking { connected().fullScan { seen += it } }
        assertEquals(seen.map { it.fraction }.sorted(), seen.map { it.fraction })
        assertEquals(Progress(ScanStep.Vehicle, 1f), seen.last())
        assertTrue(ScanStep.Modules in seen.map { it.step })
    }

    @Test
    fun findsModulesThatAnswerOnTheirOwnIdAndAsksOnlyKnownOnes() {
        val replies = CAN_CAR + mapOf("H3E00" to "77A027E00", "H19020D" to "77A075902FF04200D08")
        val sent = mutableListOf<String>()
        val adapter = FakeAdapter(replies)
        val scanner = Scanner(object : ObdTransport by adapter {
            override suspend fun send(command: String) = adapter.send(command).also { sent += command }
        }, catalog)
        val scan = runBlocking {
            scanner.connect()
            scanner.fullScan(listOf("710"))
        }
        assertTrue("77A" in scan.codes.mapNotNull { it.module?.id })
        assertTrue("ATFCSH710" in sent)
        assertTrue(sent.count { it.startsWith("ATSH7") } < 20)
    }

    @Test
    fun freezeFrameDecodesSensors() {
        val frames = runBlocking { connected().freezeFrames() }
        val frame = frames.single()
        assertEquals("P0301", frame.code)
        assertEquals(listOf(83f), frame.readings.filter { it.sensor.id == "ECT" }.map { it.value })
    }

    private fun recorded(replies: Map<String, String>, sent: MutableList<String>): Scanner {
        val adapter = FakeAdapter(replies)
        return Scanner(object : ObdTransport by adapter {
            override suspend fun send(command: String) = adapter.send(command).also { sent += command }
        }, catalog).also { assertTrue(runBlocking { it.connect() }) }
    }

    @Test
    fun freezeFrameAsksStoredPidsTogether() {
        val sent = mutableListOf<String>()
        val replies = CAN_CAR + mapOf("020000" to "42000008100000", "0205000C00" to "4205007B0C001AF8")
        val frame = runBlocking { recorded(replies, sent).freezeFrames() }.single()
        assertEquals(mapOf("ECT" to 83f, "RPM" to 1726f), frame.readings.associate { it.sensor.id to it.value })
        assertTrue("020500" !in sent && "020C00" !in sent)
    }

    @Test
    fun freezeFrameSkipsPidsTheFrameDoesNotStore() {
        val sent = mutableListOf<String>()
        val replies = CAN_CAR + mapOf("020000" to "42000008000000")
        val frame = runBlocking { recorded(replies, sent).freezeFrames() }.single()
        assertEquals(listOf("ECT"), frame.readings.map { it.sensor.id })
        assertTrue(sent.none { it.startsWith("02") && "0C" in it.drop(2).chunked(2) })
    }

    @Test
    fun freezeFrameRejectsReadingsOfAnotherFrame() {
        val replies = CAN_CAR + mapOf("020000" to "42000008100000", "0205000C00" to "4205037B0C051AF8", "020500" to "4205037B", "020C00" to "420C051AF8")
        val frame = runBlocking { recorded(replies, mutableListOf()).freezeFrames() }.single()
        assertEquals(emptyList(), frame.readings)
    }

    @Test
    fun freezeFrameFallsBackToOnePidWhenTheCarAnswersOnlyTheFirst() {
        val sent = mutableListOf<String>()
        val replies = CAN_CAR + mapOf("0205000C00" to "4205007B")
        val scanner = recorded(replies, sent)
        val frame = runBlocking { scanner.freezeFrames() }.single()
        assertEquals(setOf("ECT", "RPM"), frame.readings.map { it.sensor.id }.toSet())
        sent.clear()
        runBlocking { scanner.freezeFrames() }
        assertTrue("0205000C00" !in sent)
    }

    @Test
    fun clearsCodes() {
        val replies = runBlocking { connected().clearCodes() }
        assertEquals(listOf(ClearReply(Module("7E8", ModuleRole.Engine), ClearOutcome.Cleared)), replies)
    }

    @Test
    fun rejectedClearKeepsTheReason() {
        val replies = runBlocking { connected(CAN_CAR + ("H04" to "7E8037F0422")).clearCodes() }
        assertEquals(listOf(ClearReply(Module("7E8", ModuleRole.Engine), ClearOutcome.Rejected, 0x22)), replies)
        assertEquals(ClearReason.Conditions, clearReason(replies.single().reason))
    }

    @Test
    fun clearWithoutAnswerIsReported() {
        val replies = runBlocking { connected(CAN_CAR - "H04").clearCodes() }
        assertEquals(listOf(ClearReply(null, ClearOutcome.Silent)), replies)
    }

    @Test
    fun clearReadsNegativeRepliesWithoutHeaders() {
        val replies = mapOf("ATWS" to "ELM327 v1.5", "STI" to "?", "ATDPN" to "A3", "0100" to "4100BE3FA813", "04" to "7F0422")
        assertEquals(listOf(ClearReply(null, ClearOutcome.Rejected, 0x22)), runBlocking { connected(replies).clearCodes() })
    }

    @Test
    fun clearsModulesFoundInTheFullScan() {
        val replies = CAN_CAR + mapOf(
            "H3E00" to "77A027E00",
            "H19020D" to "77A075902FF04200D08",
            "H14FFFFFF" to "77A037F1478\n77A0154",
        )
        val sent = mutableListOf<String>()
        val adapter = FakeAdapter(replies)
        val scanner = Scanner(object : ObdTransport by adapter {
            override suspend fun send(command: String) = adapter.send(command).also { sent += command }
        }, catalog)
        val result = runBlocking {
            scanner.connect()
            val scan = scanner.fullScan(listOf("710"))
            scanner.clearCodes(scan.codes.mapNotNull { it.module })
        }
        val module = Module("77A", ModuleRole.Other, "710")
        assertTrue(ClearReply(module, ClearOutcome.Cleared) in result)
        assertEquals(1, result.count { it.module?.id == "7E8" })
        assertTrue("ATSTFF" in sent)
        assertEquals("ATFCSH710", sent[sent.indexOf("14FFFFFF") - 3])
    }

    @Test
    fun moduleRefusalNamesTheModule() {
        val replies = CAN_CAR + mapOf("H3E00" to "77A027E00", "H19020D" to "77A075902FF04200D08", "H14FFFFFF" to "77A037F1433")
        val result = runBlocking {
            val scanner = connected(replies)
            scanner.clearCodes(scanner.fullScan(listOf("710")).codes.mapNotNull { it.module })
        }
        assertEquals(ClearReply(Module("77A", ModuleRole.Other, "710"), ClearOutcome.Rejected, 0x33), result.last())
        assertEquals(ClearReason.Tool, clearReason(0x33))
    }

    @Test
    fun readsSeveralSensorsInOneRequest() {
        val readings = runBlocking { connected().read(catalog) }
        assertEquals(mapOf("ECT" to 83f, "RPM" to 1726f), readings.associate { it.sensor.id to it.value })
    }

    @Test
    fun asksTheEngineOnlyAndStopsAfterOneAnswer() {
        val replies = CAN_CAR - "01050C" + mapOf("01001" to "4100BE3FA813", "01050C1" to "41057B0C1AF8")
        val readings = runBlocking { connected(replies).read(catalog) }
        assertEquals(mapOf("ECT" to 83f, "RPM" to 1726f), readings.associate { it.sensor.id to it.value })
    }

    @Test
    fun fallsBackToOneSensorPerRequest() {
        val replies = CAN_CAR - "01050C" + mapOf("0105" to "41057B", "010C" to "410C1AF8")
        val readings = runBlocking { connected(replies).read(catalog) }
        assertEquals(2, readings.size)
    }

    @Test
    fun readsMisfireCountsPerCylinder() {
        assertEquals(mapOf(1 to 5), runBlocking { connected().misfires() })
    }

    @Test
    fun picksOneVinWhenSeveralModulesAnswer() {
        val replies = CAN_CAR + ("0902" to "014\n0:490201575657\n1:5A5A5A314B5A41\n2:4D363930313131\n014\n0:490201575657\n1:5A5A5A314B5A41\n2:4D363930313131")
        assertEquals("WVWZZZ1KZAM690111", runBlocking { connected(replies).vin() })
    }

    @Test
    fun joinsMessagesLongerThanSixteenFrames() {
        val payload = (0 until 130).joinToString("") { "%02X".format(if (it == 0) 0x46 else 0x01) }
        val frames = listOf(payload.take(12)) + payload.drop(12).chunked(14)
        val lines = listOf("082") + frames.mapIndexed { index, frame -> "%X:%s".format(index % 16, frame) }
        val replies = CAN_CAR + ("0601" to lines.joinToString("\n"))
        val reply = runBlocking { connected(replies).let { Elm327(FakeAdapter(replies)).request("0601") } }
        assertEquals(129, reply.single().size)
    }

    @Test
    fun keepsBatchingAfterASilentReply() {
        val replies = (CAN_CAR - "01050C").toMutableMap()
        val scanner = connected(replies)
        assertEquals(0, runBlocking { scanner.read(catalog) }.size)
        replies["01050C"] = CAN_CAR.getValue("01050C")
        assertEquals(2, runBlocking { scanner.read(catalog) }.size)
    }

    @Test
    fun readsMissingSensorsWhenABatchReplyIsPartial() {
        val replies = CAN_CAR + mapOf("01050C" to "41057B", "010C" to "410C1AF8")
        assertEquals(2, runBlocking { connected(replies).read(catalog) }.size)
    }
}
