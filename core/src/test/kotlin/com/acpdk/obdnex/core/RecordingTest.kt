package com.acpdk.obdnex.core

import java.io.StringWriter
import kotlin.test.Test
import kotlin.test.assertEquals

class RecordingTest {
    private val rpm = Sensor("0C", 2, "RPM", "Engine speed", "rpm", bits = 16, div = 4f)
    private val ect = Sensor("05", 1, "ECT", "Coolant, temperature", "°C", add = -40f)

    @Test
    fun keepsEveryReadingInOrder() {
        val text = StringWriter()
        RecordingWriter(text).use { writer ->
            writer.write(0.0, listOf(Reading(rpm, 800f)))
            writer.write(0.104, listOf(Reading(rpm, 850.5f), Reading(ect, 88f)))
            writer.write(0.2, listOf(Reading(ect, 89f)))
        }
        val recording = readRecording(text.toString())
        assertEquals(listOf(rpm, ect), recording.tracks.map { it.sensor })
        assertEquals(listOf(0.0, 0.1), recording.tracks[0].seconds)
        assertEquals(listOf(800f, 850.5f), recording.tracks[0].values)
        assertEquals(listOf(88f, 89f), recording.tracks[1].values)
        assertEquals(0.2, recording.duration, 1e-9)
    }

    @Test
    fun skipsALineCutShort() {
        val text = StringWriter()
        RecordingWriter(text).use { writer ->
            writer.write(0.0, listOf(Reading(rpm, 800f)))
            writer.write(1.0, listOf(Reading(rpm, 900f)))
        }
        val cut = text.toString().dropLast(3)
        assertEquals(listOf(800f), readRecording(cut).tracks.single().values)
    }

    @Test
    fun emptyFileHasNoTracks() {
        assertEquals(0, readRecording("").tracks.size)
        assertEquals(0.0, readRecording("").duration)
    }
}
