package com.acpdk.obdnex.core

import kotlin.math.pow

class Inputs(private val values: Map<String, Float>, val fuel: FuelType?, val litres: Float?) {
    operator fun get(id: String) = values[id]
}

class Derived(val sensor: Sensor, private val needs: (FuelType?) -> List<List<String>>, private val formula: Inputs.() -> Float?) {

    fun inputs(ids: Set<String>, fuel: FuelType?, litres: Float?): List<String>? =
        if (id == VE && litres == null) null else needs(fuel).firstOrNull { ids.containsAll(it) }

    fun compute(inputs: Inputs) = inputs.formula()?.takeIf { it.isFinite() }

    private val id get() = sensor.id
}

fun derived(ids: Set<String>, fuel: FuelType?, litres: Float?): Map<Derived, List<String>> {
    val known = ids.toMutableSet()
    return DERIVED.mapNotNull { derived ->
        derived.inputs(known, fuel, litres)?.let { inputs -> known += derived.sensor.id; derived to inputs }
    }.toMap()
}

fun Map<Derived, List<String>>.compute(values: Map<String, Float>, fuel: FuelType?, litres: Float?): List<Reading> {
    val known = values.toMutableMap()
    return keys.mapNotNull { derived ->
        derived.compute(Inputs(known, fuel, litres))?.let { value ->
            known[derived.sensor.id] = value
            Reading(derived.sensor, value)
        }
    }
}

fun Sensor.isDerived() = id.startsWith(PREFIX)

private fun sensor(id: String, name: String, unit: String, decimals: Int) =
    Sensor(pid = "", bytes = 0, id = PREFIX + id, name = name, unit = unit, div = TEN.pow(decimals))

private val Inputs.fuelRate: Float?
    get() = this["FUEL_RATE"]
        ?: (this["VFUEL_RATE"] ?: this["FUEL_RATE_ALT"])?.let { it * SECONDS / density }
        ?: this["MAF"]?.takeIf { fuel != FuelType.Diesel }?.let { it / (stoichiometric * (this["EQ_RAT"] ?: 1f)) * SECONDS / density }

private val Inputs.lambda get() = this["LAMBDA11_VOLT"] ?: this["LAMBDA11_CURRENT"] ?: this["EQ_RAT"]

private val Inputs.stoichiometric get() = STOICHIOMETRIC[fuel] ?: PETROL_AFR

private val Inputs.density get() = DENSITY[fuel] ?: PETROL_DENSITY

private fun fuelNeeds(fuel: FuelType?) = listOf(listOf("FUEL_RATE"), listOf("VFUEL_RATE"), listOf("FUEL_RATE_ALT")) +
    if (fuel == FuelType.Diesel) emptyList() else listOf(listOf("MAF", "EQ_RAT"), listOf("MAF"))

private val DERIVED = listOf(
    Derived(sensor("FUEL", "Fuel consumption", "L/h", 1), { fuel -> fuelNeeds(fuel).filter { it != listOf("FUEL_RATE") } }) { fuelRate },
    Derived(sensor("ECONOMY", "Fuel economy", "L/100 km", 1), { fuel -> fuelNeeds(fuel).map { it + "VSS" } }) {
        val speed = this["VSS"]?.takeIf { it >= MOVING } ?: return@Derived null
        fuelRate?.let { it / speed * HUNDRED }
    },
    Derived(sensor("BOOST", "Boost pressure", "kPa", 0), { listOf(listOf("MAP", "BARO"), listOf("MAP")) }) {
        this["MAP"]?.let { it - (this["BARO"] ?: SEA_LEVEL) }
    },
    Derived(sensor("BOOST_DEV", "Boost deviation from target", "kPa", 0), { listOf(listOf("BP_A_ACT", "BP_A_CMD")) }) {
        val actual = this["BP_A_ACT"] ?: return@Derived null
        this["BP_A_CMD"]?.let { actual - it }
    },
    Derived(sensor("RAIL_DEV", "Rail pressure deviation from target", "kPa", 0), { listOf(listOf("FRP_A", "FRP_A_CMD")) }) {
        val actual = this["FRP_A"] ?: return@Derived null
        this["FRP_A_CMD"]?.let { actual - it }
    },
    Derived(sensor("TRIM1", "Total fuel trim (bank 1)", "%", 1), { listOf(listOf("SHRTFT1", "LONGFT1")) }) {
        val short = this["SHRTFT1"] ?: return@Derived null
        this["LONGFT1"]?.let { short + it }
    },
    Derived(sensor("TRIM2", "Total fuel trim (bank 2)", "%", 1), { listOf(listOf("SHRTFT2", "LONGFT2")) }) {
        val short = this["SHRTFT2"] ?: return@Derived null
        this["LONGFT2"]?.let { short + it }
    },
    Derived(sensor("AFR", "Air-fuel ratio", "", 1), { listOf(listOf("LAMBDA11_VOLT"), listOf("LAMBDA11_CURRENT"), listOf("EQ_RAT")) }) {
        lambda?.let { it * stoichiometric }
    },
    Derived(sensor(VE.removePrefix(PREFIX), "Volumetric efficiency", "%", 0), { listOf(listOf("MAF", "RPM", "MAP", "IAT")) }) {
        val rpm = this["RPM"]?.takeIf { it >= RUNNING } ?: return@Derived null
        val pressure = this["MAP"] ?: return@Derived null
        val kelvin = (this["IAT"] ?: return@Derived null) + ABSOLUTE_ZERO
        val litres = litres ?: return@Derived null
        val theoretical = pressure * litres * (rpm / STROKES) / (AIR_CONSTANT * kelvin)
        this["MAF"]?.let { it / theoretical * HUNDRED }
    },
    Derived(sensor("TORQUE", "Engine torque", "Nm", 0), { listOf(listOf("TQ_ACT", "TQ_REF")) }) {
        val percent = this["TQ_ACT"] ?: return@Derived null
        this["TQ_REF"]?.let { percent / HUNDRED * it }
    },
    Derived(sensor("POWER", "Engine power", "kW", 0), { listOf(listOf("TQ_ACT", "TQ_REF", "RPM")) }) {
        val torque = (this["TQ_ACT"] ?: return@Derived null) / HUNDRED * (this["TQ_REF"] ?: return@Derived null)
        this["RPM"]?.let { torque * it / POWER_CONSTANT }
    },
    Derived(sensor("GEARING", "Speed per 1000 rpm", "km/h", 1), { listOf(listOf("VSS", "RPM")) }) {
        val rpm = this["RPM"]?.takeIf { it >= RUNNING } ?: return@Derived null
        this["VSS"]?.takeIf { it >= MOVING }?.let { it / rpm * THOUSAND }
    },
    Derived(sensor("IAT_RISE", "Intake air above ambient", "°C", 0), { listOf(listOf("IAT", "AAT")) }) {
        val intake = this["IAT"] ?: return@Derived null
        this["AAT"]?.let { intake - it }
    },
)

const val DERIVED_PREFIX = "C_"
private const val PREFIX = DERIVED_PREFIX
private const val VE = "C_VE"
private val STOICHIOMETRIC = mapOf(
    FuelType.Diesel to 14.5f, FuelType.Lpg to 15.5f, FuelType.Propane to 15.7f, FuelType.Cng to 17.2f,
    FuelType.Ethanol to 9f, FuelType.Methanol to 6.4f,
)
private val DENSITY = mapOf(FuelType.Diesel to 832f, FuelType.Lpg to 540f, FuelType.Propane to 510f, FuelType.Ethanol to 789f, FuelType.Methanol to 792f)
private const val PETROL_AFR = 14.7f
private const val PETROL_DENSITY = 745f
private const val SECONDS = 3600f
private const val HUNDRED = 100f
private const val TEN = 10f
private const val THOUSAND = 1000f
private const val MOVING = 5f
private const val RUNNING = 400f
private const val SEA_LEVEL = 101.3f
private const val ABSOLUTE_ZERO = 273.15f
private const val STROKES = 120f
private const val AIR_CONSTANT = 0.287f
private const val POWER_CONSTANT = 9549f

fun litres(engine: String?) = engine?.let { LITRES.find(it)?.value?.replace(',', '.')?.toFloatOrNull() }

private val LITRES = Regex("\\d[.,]\\d")
