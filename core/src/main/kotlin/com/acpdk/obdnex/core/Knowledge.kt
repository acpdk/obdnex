package com.acpdk.obdnex.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class Knowledge(
    val schema: Int = 1,
    @SerialName("min_reports") val minReports: Int = 0,
    val faults: List<FaultShare> = emptyList(),
    val baselines: List<Baseline> = emptyList(),
    val causes: List<KnownCause> = emptyList(),
    val components: List<Component> = emptyList(),
    val repairs: List<CodeRepairs> = emptyList(),
    val types: List<KnownType> = emptyList(),
) {
    @Serializable
    data class KnownType(val prefix: String, val make: String, val model: String, val reports: Int, val first: Int? = null, val last: Int? = null)

    fun type(vin: String) = types.filter { vin.startsWith(it.prefix) }.maxByOrNull { it.prefix.length }

    @Serializable
    data class FaultShare(val level: String, val key: String, val code: String, val reports: Int, val share: Double)

    @Serializable
    data class Baseline(
        val level: String,
        val key: String,
        val sensor: String,
        val rpm: Int,
        val load: Int,
        val reports: Int,
        val p05: Double,
        val p50: Double,
        val p95: Double,
    )

    @Serializable
    data class KnownCause(val level: String, val key: String, val code: String, val repair: String, val cases: Int, val probability: Double, val success: Double)

    @Serializable
    data class Component(val id: String, val name: String, val system: String)

    @Serializable
    data class CodeRepairs(val code: String, val repairs: List<RepairLink> = emptyList())

    @Serializable
    data class RepairLink(val repair: String, val cause: String = "")

    fun causes(code: String, vehicle: VehicleGroup): List<KnownCause> =
        mostSpecific(causes.filter { it.code == code }, vehicle, { it.level }, { it.key }).sortedByDescending { it.probability }

    fun share(code: String, vehicle: VehicleGroup): FaultShare? =
        mostSpecific(faults.filter { it.code == code }, vehicle, { it.level }, { it.key }).firstOrNull()

    fun repairs(code: String): List<String> = repairs.firstOrNull { it.code == code }?.repairs.orEmpty().map { it.repair }.distinct()

    fun component(repair: String): Component? = components.firstOrNull { it.id == repair.substringBefore('.') }

    companion object {
        private val JSON = Json { ignoreUnknownKeys = true }

        fun parse(text: String): Knowledge? = runCatching { JSON.decodeFromString(serializer(), text) }.getOrNull()?.takeIf { it.schema == SCHEMA }

        private const val SCHEMA = 1
    }
}

private fun <T> mostSpecific(rows: List<T>, vehicle: VehicleGroup, level: (T) -> String, key: (T) -> String): List<T> {
    val groups = listOfNotNull(
        vehicle.make?.let { make -> vehicle.model?.let { "model" to "$make/$it" } },
        vehicle.make?.let { "make" to it },
        vehicle.fuel?.let { "fuel" to it },
        "all" to "",
    )
    return groups.firstNotNullOfOrNull { (wanted, value) ->
        rows.filter { level(it) == wanted && key(it).equals(value, ignoreCase = true) }.takeIf { it.isNotEmpty() }
    }.orEmpty()
}
