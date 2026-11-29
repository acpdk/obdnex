package com.acpdk.obdnex.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class ShareTest {

    private val vehicle = VehicleGroup(make = "Seat", model = "Leon", year = 2016, fuel = "Diesel", displacement = 2.0f)
    private fun sensor(id: String) = Sensor("00", 1, id, id)

    @Test
    fun scanCarriesCodesAndFreezeFrameReadingsWithItsRegime() {
        val frame = FreezeFrame("P0301", listOf(Reading(sensor("RPM"), 2400f), Reading(sensor("LOAD_PCT"), 40f), Reading(sensor("ECT"), 88f)))
        val report = scanReport(vehicle, listOf(TroubleCode("P0301", CodeKind.Stored), TroubleCode("P0301", CodeKind.Pending)), listOf(frame))
        assertEquals("scan", report.kind)
        assertEquals(listOf("P0301"), report.body.getValue("codes").jsonArray.map { it.jsonPrimitive.content })
        val reading = report.body.getValue("readings").jsonArray.single().jsonObject
        assertEquals("ECT", reading.getValue("sensor").jsonPrimitive.content)
        assertEquals("2400.0", reading.getValue("rpm").jsonPrimitive.content)
    }

    @Test
    fun liveNeedsRpmAndLoadAndStaysWithinTheLimit() {
        val seconds = (0 until 1000).map { it.toDouble() }
        val track = { id: String, value: Float -> SensorTrack(sensor(id), seconds, seconds.map { value }) }
        val recording = LiveRecording(listOf(track("RPM", 800f), track("LOAD_PCT", 20f), track("ECT", 90f), track("MAF", 3f)))
        val readings = liveReport(vehicle, recording)!!.body.getValue("readings").jsonArray
        assertTrue(readings.size <= 256)
        assertNull(liveReport(vehicle, LiveRecording(listOf(track("ECT", 90f)))))
    }

    @Test
    fun batchNeverCarriesTheVin() {
        val json = batch(listOf(caseReport(vehicle, "P0301", "ignition_coil.replace", Outcome.Fixed)))
        assertTrue(json.startsWith("{\"schema\":2,"))
        assertFalse("WVW" in json)
        assertTrue("\"outcome\":\"fixed\"" in json)
    }

    @Test
    fun batchSaysWhoSentIt() {
        val json = batch(listOf(caseReport(vehicle, "P0301", "ignition_coil.replace", Outcome.Fixed)), Client("0.2.0", CONSENT_VERSION, 14))
        assertTrue(json.startsWith("{\"schema\":2,\"client\":{\"app\":\"0.2.0\",\"consent\":2,\"knowledge\":14},"))
    }

    @Test
    fun scansSayWhereTheirReadingsCameFrom() {
        val frame = FreezeFrame("P0301", listOf(Reading(sensor("RPM"), 2400f), Reading(sensor("LOAD_PCT"), 40f), Reading(sensor("ECT"), 88f)))
        assertEquals("scan", scanReport(vehicle, emptyList()).source)
        assertEquals("freeze_frame", scanReport(vehicle, emptyList(), listOf(frame)).source)
        val seconds = listOf(0.0, 1.0)
        val track = { id: String -> SensorTrack(sensor(id), seconds, listOf(1f, 2f)) }
        assertEquals("live", liveReport(vehicle, LiveRecording(listOf(track("RPM"), track("LOAD_PCT"), track("ECT"))))!!.source)
    }

    @Test
    fun onlyReadingsCarryTheAdapter() {
        val adapter = Adapter("ble", "STN2120 v5.6.19")
        val scan = scanReport(vehicle, emptyList()).describedBy(adapter, '6')
        assertEquals(adapter, scan.adapter)
        assertEquals("6", scan.protocol)
        val unsafe = scanReport(vehicle, emptyList()).describedBy(Adapter("ble", "Juan's <car>"), 'Z')
        assertEquals(null, unsafe.adapter?.chip)
        assertEquals(null, unsafe.protocol)
        val case = caseReport(vehicle, "P0301", "ignition_coil.replace", Outcome.Fixed).describedBy(adapter, '6')
        assertEquals(null, case.adapter)
    }

    @Test
    fun tracesAreResampledStandardSensorsWithinTheLimit() {
        val rpm = SensorTrack(sensor("RPM"), listOf(10.0, 10.4, 12.2), listOf(800f, 820f, 900f))
        val ect = SensorTrack(sensor("ECT"), listOf(10.0, 11.0, 12.0), listOf(80f, 81f, 82f))
        val derived = SensorTrack(sensor("C_VE"), listOf(10.0), listOf(1f))
        val trace = traceReport(vehicle, LiveRecording(listOf(rpm, ect, derived)))!!
        assertEquals("trace", trace.kind)
        assertEquals("live", trace.source)
        val tracks = trace.body.getValue("tracks").jsonArray.map { it.jsonObject }
        assertEquals(listOf("RPM", "ECT"), tracks.map { it.getValue("sensor").jsonPrimitive.content })
        assertEquals(listOf("820.0", "null", "900.0"), tracks[0].getValue("values").jsonArray.map { it.toString() })
        val long = (0 until 2000).map { it.toDouble() }
        val values = traceReport(vehicle, LiveRecording(listOf(SensorTrack(sensor("RPM"), long, long.map { 800f }))))!!
            .body.getValue("tracks").jsonArray.single().jsonObject.getValue("values").jsonArray
        assertEquals(600, values.size)
        assertNull(traceReport(vehicle, LiveRecording(listOf(SensorTrack(sensor("RPM"), listOf(0.0), listOf(800f))))))
    }

    @Test
    fun typeReportsSendOnlyTheVinPrefix() {
        val report = typeReport(VehicleGroup("Renault", "Clio", 2016, "Petrol", 1.2f), "VF1RJA00X56123456")!!
        assertEquals("""{"prefix":"VF1RJA00"}""", report.body.toString())
        assertEquals(null, report.vehicle.fuel)
        assertEquals(null, typeReport(VehicleGroup("Renault", null, 2016, null, null), "VF1RJA00X56123456"))
        assertEquals(null, typeReport(VehicleGroup("Renault", "Clio", 2016, null, null), "SHORT"))
    }
}
