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
data class Adapter(val transport: String, val chip: String? = null)

@Serializable
data class Report(
    val id: String,
    val kind: String,
    val vehicle: VehicleGroup,
    val body: JsonObject,
    val source: String? = null,
    val adapter: Adapter? = null,
    val protocol: String? = null,
) {
    fun describedBy(adapter: Adapter?, protocol: Char?) =
        if (kind in DESCRIBED) copy(adapter = adapter?.let { it.copy(chip = it.chip?.let(::chipName)) }, protocol = protocol?.takeIf { it in PROTOCOLS }?.toString()) else this
}

/** Who sent a batch: the app version, the consent text the user accepted and the knowledge bundle in use. */
@Serializable
data class Client(val app: String? = null, val consent: Int? = null, val knowledge: Long? = null)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class Batch(@EncodeDefault val schema: Int = SHARE_SCHEMA, val client: Client? = null, val reports: List<Report>)

val SHARE_JSON = Json { explicitNulls = false }

const val SHARE_SCHEMA = 2

/** Version of the sharing consent text. 2 names its purposes: better diagnosis, training models and statistics. */
const val CONSENT_VERSION = 2
const val MAX_BATCH = 50
private const val MAX_READINGS = 256
private const val MAX_RPM = 10_000f
private const val MAX_LOAD = 100f
private const val RPM = "RPM"
private const val LOAD = "LOAD_PCT"
private const val MAX_TRACKS = 32
private const val MAX_SAMPLES = 600
private const val TRACE_STEP = 1.0
private const val MAX_CHIP = 24
private const val PROTOCOLS = "123456789ABC"
private val DESCRIBED = setOf("scan", "test", "trace")
private val CHIP = Regex("[A-Za-z0-9.+ -]+")

private fun chipName(chip: String) = chip.trim().take(MAX_CHIP).trim().takeIf { it.isNotEmpty() && CHIP.matches(it) }

enum class Outcome(val id: String) { Fixed("fixed"), Returned("returned"), Unknown("unknown") }

private fun report(kind: String, vehicle: VehicleGroup, body: JsonObject, source: String? = null) =
    Report(UUID.randomUUID().toString(), kind, vehicle, body, source)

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
        source = if (frames.any { it.readings.isNotEmpty() }) "freeze_frame" else "scan",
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
        source = "live",
    )
}

/**
 * A live recording as a time series: standard sensors only, sampled once a second from the start, at most 10 minutes.
 * Each sample is the last value read in that second, or null. No clock time and no location.
 */
fun traceReport(vehicle: VehicleGroup, recording: LiveRecording): Report? {
    val tracks = recording.tracks
        .filter { it.sensor.id != BATTERY && !it.sensor.id.startsWith(DERIVED_PREFIX) && !it.sensor.id.startsWith(MANUFACTURER_PREFIX) && it.values.isNotEmpty() }
        .distinctBy { it.sensor.id }
        .take(MAX_TRACKS)
    val start = tracks.minOfOrNull { it.seconds.first() } ?: return null
    val end = tracks.maxOf { it.seconds.last() }
    val samples = (((end - start) / TRACE_STEP).toInt() + 1).coerceAtMost(MAX_SAMPLES)
    if (samples < 2) return null
    return report(
        "trace",
        vehicle,
        buildJsonObject {
            put("step", TRACE_STEP)
            put(
                "tracks",
                buildJsonArray {
                    tracks.forEach { track ->
                        val values = arrayOfNulls<Float>(samples)
                        track.seconds.zip(track.values).forEach { (second, value) ->
                            val index = ((second - start) / TRACE_STEP).toInt()
                            if (index in 0 until samples && value.isFinite()) values[index] = value
                        }
                        add(
                            buildJsonObject {
                                put("sensor", track.sensor.id)
                                put("values", buildJsonArray { values.forEach { add(JsonPrimitive(it)) } })
                            },
                        )
                    }
                },
            )
        },
        source = "live",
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

fun batch(reports: List<Report>, client: Client? = null) = SHARE_JSON.encodeToString(Batch.serializer(), Batch(client = client, reports = reports))
