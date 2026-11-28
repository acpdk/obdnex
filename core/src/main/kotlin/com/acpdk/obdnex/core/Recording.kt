package com.acpdk.obdnex.core

import java.io.Closeable
import java.io.Writer
import kotlin.math.roundToLong
import kotlinx.serialization.json.Json

/**
 * Streams readings to a text file as they arrive, so a long session is kept in full and survives the app being killed.
 * A sensor is described once, the first time it shows up: `s,<index>,<sensor json>`. Every reading after that is
 * `<seconds>,<index>,<value>`, with seconds counted from the start of the recording.
 */
class RecordingWriter(private val out: Writer) : Closeable {
    private val indices = HashMap<String, Int>()
    private var unflushed = 0

    fun write(seconds: Double, readings: List<Reading>) {
        val time = ((seconds * HUNDRED).roundToLong() / HUNDRED).toString()
        readings.forEach { (sensor, value) ->
            val index = indices.getOrPut(sensor.id) {
                indices.size.also { out.write("$SENSOR,$it,${Json.encodeToString(Sensor.serializer(), sensor)}\n") }
            }
            out.write("$time,$index,$value\n")
        }
        if (++unflushed >= FLUSH_EVERY) flush()
    }

    fun flush() {
        out.flush()
        unflushed = 0
    }

    override fun close() = out.close()

    private companion object {
        const val FLUSH_EVERY = 20
    }
}

/** Reads what [RecordingWriter] wrote, leaving out a last line cut short when the app was killed mid write. */
fun readRecording(text: String) = readRecording(text.substringBeforeLast('\n', "").lineSequence())

fun readRecording(lines: Sequence<String>): LiveRecording {
    val sensors = ArrayList<Sensor>()
    val seconds = ArrayList<ArrayList<Double>>()
    val values = ArrayList<ArrayList<Float>>()
    lines.forEach { line ->
        if (line.startsWith("$SENSOR,")) {
            val parts = line.split(',', limit = 3)
            val sensor = parts.getOrNull(2)?.let { runCatching { Json.decodeFromString(Sensor.serializer(), it) }.getOrNull() } ?: return@forEach
            if (parts[1].toIntOrNull() != sensors.size) return@forEach
            sensors.add(sensor)
            seconds.add(ArrayList())
            values.add(ArrayList())
        } else {
            val parts = line.split(',')
            if (parts.size != 3) return@forEach
            val time = parts[0].toDoubleOrNull() ?: return@forEach
            val index = parts[1].toIntOrNull()?.takeIf { it in sensors.indices } ?: return@forEach
            val value = parts[2].toFloatOrNull() ?: return@forEach
            seconds[index].add(time)
            values[index].add(value)
        }
    }
    return LiveRecording(sensors.indices.filter { values[it].isNotEmpty() }.map { SensorTrack(sensors[it], seconds[it], values[it]) })
}

val LiveRecording.start get() = tracks.minOfOrNull { it.seconds.first() } ?: 0.0

val LiveRecording.end get() = tracks.maxOfOrNull { it.seconds.last() } ?: 0.0

val LiveRecording.duration get() = end - start

private const val SENSOR = "s"
private const val HUNDRED = 100.0
