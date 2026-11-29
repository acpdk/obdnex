package com.acpdk.obdnex.core

import java.util.UUID
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Serializable
data class VehicleGroup(
    val make: String? = null,
    val model: String? = null,
    val year: Int? = null,
    val fuel: String? = null,
    val displacement: Float? = null,
)

@Serializable
data class Report(val id: String, val kind: String, val vehicle: VehicleGroup, val body: JsonObject)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class Batch(@EncodeDefault val schema: Int = SHARE_SCHEMA, val reports: List<Report>)

val SHARE_JSON = Json { explicitNulls = false }

const val SHARE_SCHEMA = 1
const val MAX_BATCH = 50
private const val MAX_READINGS = 256
private const val MAX_RPM = 10_000f
private const val MAX_LOAD = 100f
private const val RPM = "RPM"
private const val LOAD = "LOAD_PCT"

enum class Outcome(val id: String) { Fixed("fixed"), Returned("returned"), Unknown("unknown") }

private fun report(kind: String, vehicle: VehicleGroup, body: JsonObject) = Report(UUID.randomUUID().toString(), kind, vehicle, body)

private fun codes(codes: Collection<String>) = buildJsonArray { codes.distinct().forEach { add(JsonPrimitive(it)) } }

fun scanReport(vehicle: VehicleGroup, codes: List<TroubleCode>, frames: List<FreezeFrame> = emptyList(), status: EngineStatus? = null) =
    report(
        "scan",
        vehicle,
        buildJsonObject {
            put("codes", codes(codes.map { it.code }))
            status?.let { put("readiness", buildJsonObject { it.monitors.forEach { (monitor, complete) -> put(monitor.name, complete) } }) }
            val readings = frames.flatMap { frame -> readings(frame.readings.associate { it.sensor.id to it.value }) }
            if (readings.isNotEmpty()) put("readings", buildJsonArray { readings.take(MAX_READINGS).forEach(::add) })
        },
    )

fun liveReport(vehicle: VehicleGroup, recording: LiveRecording): Report? {
    val bySecond = recording.tracks.flatMap { track -> track.seconds.zip(track.values).map { (second, value) -> Triple(second, track.sensor.id, value) } }
        .groupBy({ it.first }, { it.second to it.third })
        .values
        .map { it.toMap() }
    val readings = bySecond.flatMap(::readings)
    if (readings.isEmpty()) return null
    val step = ((readings.size + MAX_READINGS - 1) / MAX_READINGS).coerceAtLeast(1)
    return report(
        "scan",
        vehicle,
        buildJsonObject {
            put("codes", buildJsonArray {})
            put("readings", buildJsonArray { readings.filterIndexed { index, _ -> index % step == 0 }.take(MAX_READINGS).forEach(::add) })
        },
    )
}

fun testReport(vehicle: VehicleGroup, result: DriveTestResult) = report(
    "test",
    vehicle,
    buildJsonObject {
        put("test", result.kind.name)
        put("verdict", result.verdict.name)
        put(
            "findings",
            buildJsonArray {
                result.findings.forEach { finding ->
                    add(
                        buildJsonObject {
                            put("code", finding.code.name)
                            put("verdict", finding.verdict.name)
                            put("values", buildJsonArray { finding.values.forEach { add(JsonPrimitive(it)) } })
                        },
                    )
                }
            },
        )
    },
)

fun typeReport(vehicle: VehicleGroup, vin: String): Report? {
    if (vehicle.make == null || vehicle.model == null || !VIN_SHAPE.matches(vin)) return null
    return report("type", vehicle.copy(fuel = null, displacement = null), buildJsonObject { put("prefix", vin.take(TYPE_PREFIX)) })
}

private val VIN_SHAPE = Regex("[A-HJ-NPR-Z0-9]{17}")
private const val TYPE_PREFIX = 8

fun caseReport(vehicle: VehicleGroup, code: String, repair: String, outcome: Outcome) = report(
    "case",
    vehicle,
    buildJsonObject {
        put("codes", codes(listOf(code)))
        put("repair", repair)
        put("outcome", outcome.id)
    },
)

private fun readings(values: Map<String, Float>): List<JsonElement> {
    val rpm = values[RPM]?.takeIf { it in 0f..MAX_RPM } ?: return emptyList()
    val load = values[LOAD]?.takeIf { it in 0f..MAX_LOAD } ?: return emptyList()
    return values.filterKeys { it != RPM && it != LOAD && it != BATTERY && !it.startsWith(DERIVED_PREFIX) && !it.startsWith(MANUFACTURER_PREFIX) }.filterValues { it.isFinite() }.map { (sensor, value) ->
        buildJsonObject {
            put("sensor", sensor)
            put("value", value)
            put("rpm", rpm)
            put("load", load)
        }
    }
}

fun batch(reports: List<Report>) = SHARE_JSON.encodeToString(Batch.serializer(), Batch(reports = reports))
