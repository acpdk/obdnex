package com.acpdk.obdnex.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

@Serializable
data class Template(val name: String, val sensors: List<String>, val large: Set<String> = emptySet()) {
    fun pick(available: List<Sensor>) = sensors.mapNotNull { id -> available.firstOrNull { it.id == id } }
}

enum class BuiltIn(val sensors: List<String>) {
    Standard(listOf("RPM", "VSS", "ECT", "LOAD_PCT", "SHRTFT1", "LONGFT1", "MAF", "IAT", "TP", "VPWR")),
    Mixture(listOf("C_TRIM1", "C_TRIM2", "SHRTFT1", "LONGFT1", "C_AFR", "O2S11", "O2S12", "MAF", "C_VE", "RPM")),
    Economy(listOf("C_ECONOMY", "C_FUEL", "VSS", "RPM", "C_GEARING", "LOAD_PCT", "TP", "ECT")),
    Workshop(listOf("C_TRIM1", "C_TRIM2", "C_VE", "MAF", "C_BOOST", "C_IAT_RISE", "SPARKADV", "ECT", "VPWR", "RPM")),
    Temperatures(listOf("ECT", "EOT", "IAT", "AAT", "CATEMP11", "CATEMP21", "EGT11", "FRT_A")),
    Driving(listOf("VSS", "RPM", "LOAD_PCT", "TP", "APP_D", "C_BOOST", "C_POWER", "C_ECONOMY")),
    Diesel(listOf("RPM", "BP_A_ACT", "C_BOOST_DEV", "FRP_A", "C_RAIL_DEV", "EGR_A_ACT", "VGT_A_ACT", "DPF1_DP", "EGT11", "C_TORQUE")),
    Electrical(listOf("VPWR", "RPM", "ECT", "LOAD_PCT")),
    ;

    val template get() = Template(name, sensors)
}

private val TEMPLATES = ListSerializer(Template.serializer())
private val json = Json { ignoreUnknownKeys = true }

fun readTemplates(text: String?): List<Template> = text?.let { runCatching { json.decodeFromString(TEMPLATES, it) }.getOrNull() }.orEmpty()

fun List<Template>.encode(): String = json.encodeToString(TEMPLATES, this)
