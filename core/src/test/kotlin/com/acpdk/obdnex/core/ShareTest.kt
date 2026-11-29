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
        assertTrue(json.startsWith("{\"schema\":1,"))
        assertFalse("WVW" in json)
        assertTrue("\"outcome\":\"fixed\"" in json)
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
