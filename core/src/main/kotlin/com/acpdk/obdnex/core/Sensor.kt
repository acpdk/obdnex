package com.acpdk.obdnex.core

import kotlin.math.roundToLong
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class Sensor(
    val pid: String,
    val bytes: Int,
    val id: String,
    val name: String,
    val unit: String = "",
    val bit: Int = 0,
    val bits: Int = 8,
    val mul: Float = 1f,
    val div: Float = 1f,
    val add: Float = 0f,
    val signed: Boolean = false,
) {
    val decimals
        get() = when {
            mul / div >= 1f || unit == "rpm" -> 0
            mul / div >= 0.1f -> 1
            else -> 2
        }

    fun decode(data: List<Int>): Float {
        var raw = 0L
        for (index in bit until bit + bits) raw = (raw shl 1) or ((data[index / 8] shr (7 - index % 8)) and 1).toLong()
        if (signed && raw shr (bits - 1) == 1L) raw -= 1L shl bits
        return (raw.toDouble() * mul / div + add).toFloat()
    }
}

@Serializable
data class Reading(val sensor: Sensor, val value: Float)

data class Pid(val code: String, val bytes: Int, val sensors: List<Sensor>) {
    fun decode(data: List<Int>) = if (data.size < bytes) emptyList() else sensors.map { Reading(it, it.decode(data)) }
}

fun pids(json: String) = Json.decodeFromString<List<Sensor>>(json)
    .groupBy { it.pid }
    .map { (code, sensors) -> Pid(code, sensors.maxOf { it.bytes }, sensors) }

@Serializable
data class SensorTrack(val sensor: Sensor, val seconds: List<Double>, val values: List<Float>)

@Serializable
data class LiveRecording(val tracks: List<SensorTrack>) {
    fun compact(limit: Int = STORED_POINTS) = LiveRecording(
        tracks.map { track ->
            val step = ((track.values.size + limit - 1) / limit).coerceAtLeast(1)
            val kept = track.values.indices.filter { it % step == 0 }
            SensorTrack(track.sensor, kept.map { (track.seconds[it] * HUNDRED).roundToLong() / HUNDRED }, kept.map { track.values[it] })
        },
    )

    private companion object {
        const val STORED_POINTS = 1200
        const val HUNDRED = 100.0
    }
}

/**
 * How many live cycles pass between two reads of this sensor. Temperatures, counts and modes change over seconds, and
 * distances, times and energy over minutes, so reading them less often leaves more of the adapter for the rest.
 */
val Sensor.period get() = when {
    unit in GRADUAL_UNITS -> GRADUAL_PERIOD
    unit == "°C" || id in COUNTS -> SLOW_PERIOD
    else -> 1
}

private const val SLOW_PERIOD = 10
private const val GRADUAL_PERIOD = 30
private val COUNTS = setOf("DTC_CNT", "WARM_UPS", "NUMPSATRIPSFLTMEMCLR", "EXH_PM_OCC_CNT", "DEFA_MODE", "DEFB_MODE")
private val GRADUAL_UNITS = setOf("km", "h", "min", "s", "kWh")
