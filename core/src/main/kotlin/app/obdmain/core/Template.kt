package app.obdmain.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

@Serializable
data class Template(val name: String, val sensors: List<String>, val large: Set<String> = emptySet()) {
    fun pick(available: List<Sensor>) = sensors.mapNotNull { id -> available.firstOrNull { it.id == id } }
}

enum class BuiltIn(val sensors: List<String>) {
    Standard(listOf("RPM", "VSS", "ECT", "LOAD_PCT", "SHRTFT1", "LONGFT1", "MAF", "IAT", "TP", "VPWR")),
    Mixture(listOf("SHRTFT1", "LONGFT1", "SHRTFT2", "LONGFT2", "O2S11", "O2S12", "O2S21", "O2S22", "MAF", "RPM")),
    Temperatures(listOf("ECT", "EOT", "IAT", "AAT", "CATEMP11", "CATEMP21", "EGT11", "FRT_A")),
    Driving(listOf("VSS", "RPM", "LOAD_PCT", "TP", "APP_D", "MAP", "SPARKADV", "FUEL_RATE")),
    Diesel(listOf("RPM", "BP_A_ACT", "BP_A_CMD", "FRP_A", "FRP_A_CMD", "EGR_A_ACT", "VGT_A_ACT", "DPF1_DP", "EGT11", "ECT")),
    Electrical(listOf("VPWR", "RPM", "ECT", "LOAD_PCT")),
    ;

    val template get() = Template(name, sensors)
}

private val TEMPLATES = ListSerializer(Template.serializer())
private val json = Json { ignoreUnknownKeys = true }

fun readTemplates(text: String?): List<Template> = text?.let { runCatching { json.decodeFromString(TEMPLATES, it) }.getOrNull() }.orEmpty()

fun List<Template>.encode(): String = json.encodeToString(TEMPLATES, this)
