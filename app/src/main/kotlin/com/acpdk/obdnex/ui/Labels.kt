package com.acpdk.obdnex.ui

import android.content.res.Resources
import com.acpdk.obdnex.R
import com.acpdk.obdnex.live.number
import com.acpdk.obdnex.core.CodeKind
import com.acpdk.obdnex.core.Difficulty
import com.acpdk.obdnex.core.FuelType
import com.acpdk.obdnex.core.Likelihood
import com.acpdk.obdnex.core.ModuleRole
import com.acpdk.obdnex.core.Monitor
import com.acpdk.obdnex.core.MonitorTest
import com.acpdk.obdnex.core.Reading
import com.acpdk.obdnex.core.TestKind
import com.acpdk.obdnex.core.TestTarget
import com.acpdk.obdnex.core.TroubleCode
import com.acpdk.obdnex.core.Verdict

val Monitor.label
    get() = when (this) {
        Monitor.Misfire -> R.string.monitor_misfire
        Monitor.FuelSystem -> R.string.monitor_fuel_system
        Monitor.Components -> R.string.monitor_components
        Monitor.Catalyst -> R.string.monitor_catalyst
        Monitor.HeatedCatalyst -> R.string.monitor_heated_catalyst
        Monitor.EvaporativeSystem -> R.string.monitor_evaporative_system
        Monitor.SecondaryAir -> R.string.monitor_secondary_air
        Monitor.AcRefrigerant -> R.string.monitor_ac_refrigerant
        Monitor.OxygenSensor -> R.string.monitor_oxygen_sensor
        Monitor.OxygenSensorHeater -> R.string.monitor_oxygen_sensor_heater
        Monitor.EgrVvt -> R.string.monitor_egr_vvt
        Monitor.NmhcCatalyst -> R.string.monitor_nmhc_catalyst
        Monitor.NoxAftertreatment -> R.string.monitor_nox_aftertreatment
        Monitor.BoostPressure -> R.string.monitor_boost_pressure
        Monitor.ExhaustGasSensor -> R.string.monitor_exhaust_gas_sensor
        Monitor.ParticulateFilter -> R.string.monitor_particulate_filter
    }

val CodeKind.label
    get() = when (this) {
        CodeKind.Stored -> R.string.code_stored
        CodeKind.Pending -> R.string.code_pending
        CodeKind.Permanent -> R.string.code_permanent
    }

val FuelType.label
    get() = when (this) {
        FuelType.Petrol -> R.string.fuel_petrol
        FuelType.Methanol -> R.string.fuel_methanol
        FuelType.Ethanol -> R.string.fuel_ethanol
        FuelType.Diesel -> R.string.fuel_diesel
        FuelType.Lpg -> R.string.fuel_lpg
        FuelType.Cng -> R.string.fuel_cng
        FuelType.Propane -> R.string.fuel_propane
        FuelType.Electric -> R.string.fuel_electric
        FuelType.Hybrid -> R.string.fuel_hybrid
        FuelType.Other -> R.string.fuel_other
    }

val ModuleRole.label
    get() = when (this) {
        ModuleRole.Engine -> R.string.module_engine
        ModuleRole.Transmission -> R.string.module_transmission
        ModuleRole.Other -> R.string.module_other
    }

val Verdict.title
    get() = when (this) {
        Verdict.Good -> R.string.verdict_good
        Verdict.Attention -> R.string.verdict_attention
        Verdict.Fault -> R.string.verdict_fault
    }

val Verdict.summary
    get() = when (this) {
        Verdict.Good -> R.string.verdict_good_summary
        Verdict.Attention -> R.string.verdict_attention_summary
        Verdict.Fault -> R.string.verdict_fault_summary
    }

val Likelihood.label
    get() = when (this) {
        Likelihood.High -> R.string.likelihood_high
        Likelihood.Medium -> R.string.likelihood_medium
        Likelihood.Low -> R.string.likelihood_low
    }

val Difficulty.label
    get() = when (this) {
        Difficulty.Easy -> R.string.difficulty_easy
        Difficulty.Medium -> R.string.difficulty_medium
        Difficulty.Hard -> R.string.difficulty_hard
        Difficulty.Workshop -> R.string.difficulty_workshop
    }

fun TestTarget.text(resources: Resources): String = when (kind) {
    TestKind.OxygenSensor -> resources.getString(R.string.test_oxygen_sensor, first, second)
    TestKind.OxygenSensorHeater -> resources.getString(R.string.test_oxygen_sensor_heater, first, second)
    TestKind.Catalyst -> resources.getString(R.string.test_catalyst, first)
    TestKind.Egr -> resources.getString(R.string.test_egr, first)
    TestKind.Vvt -> resources.getString(R.string.test_vvt, first)
    TestKind.Evaporative -> resources.getString(R.string.test_evaporative)
    TestKind.PurgeFlow -> resources.getString(R.string.test_purge_flow)
    TestKind.HeatedCatalyst -> resources.getString(R.string.test_heated_catalyst, first)
    TestKind.SecondaryAir -> resources.getString(R.string.test_secondary_air, first)
    TestKind.FuelSystem -> resources.getString(R.string.test_fuel_system, first)
    TestKind.BoostPressure -> resources.getString(R.string.test_boost_pressure, first)
    TestKind.NoxAdsorber -> resources.getString(R.string.test_nox_adsorber, first)
    TestKind.NoxCatalyst -> resources.getString(R.string.test_nox_catalyst, first)
    TestKind.MisfireAll -> resources.getString(R.string.test_misfire_all)
    TestKind.MisfireCylinder -> resources.getString(R.string.test_misfire_cylinder, first)
    TestKind.ParticulateFilter -> resources.getString(R.string.test_particulate_filter, first)
    TestKind.Other -> resources.getString(R.string.test_other_monitor, first)
}

fun MonitorTest.name(resources: Resources): String = when (test) {
    MISFIRE_AVERAGE -> resources.getString(R.string.test_misfire_average)
    MISFIRE_CURRENT -> resources.getString(R.string.test_misfire_current)
    else -> resources.getString(R.string.test_number, test)
}

fun MonitorTest.result(resources: Resources): String =
    resources.getString(R.string.test_result, number(value), number(min), number(max), unit).trim()

fun Reading.text() = "${sensor.number(value)} ${sensor.shownUnit}".trim()

fun failureText(resources: Resources, failure: Int): String =
    FAILURES[failure]?.let(resources::getString) ?: resources.getString(R.string.failure_other, failure)

fun TroubleCode.where(resources: Resources) = listOfNotNull(
    module?.let { resources.getString(it.role.label, it.id) },
    failure?.let { failureText(resources, it) },
).joinToString(" · ").ifEmpty { null }

fun TroubleCode.origin(resources: Resources) = listOfNotNull(
    resources.getString(kind.label),
    module?.let { resources.getString(it.role.label, it.id) },
    failure?.let { failureText(resources, it) },
).joinToString(" · ")

private fun number(value: Float) = "%.2f".format(value).trimEnd('0').trimEnd('.', ',')

private const val MISFIRE_AVERAGE = 0x0B
private const val MISFIRE_CURRENT = 0x0C

private val FAILURES = mapOf(
    0x01 to R.string.failure_electrical,
    0x11 to R.string.failure_short_ground,
    0x12 to R.string.failure_short_battery,
    0x13 to R.string.failure_open,
    0x14 to R.string.failure_short_ground_open,
    0x15 to R.string.failure_short_battery_open,
    0x16 to R.string.failure_voltage_low,
    0x17 to R.string.failure_voltage_high,
    0x1C to R.string.failure_voltage_range,
    0x1F to R.string.failure_intermittent,
    0x29 to R.string.failure_signal_invalid,
    0x31 to R.string.failure_no_signal,
    0x49 to R.string.failure_internal_electronic,
    0x4B to R.string.failure_over_temperature,
    0x62 to R.string.failure_signal_compare,
    0x64 to R.string.failure_signal_plausibility,
    0x81 to R.string.failure_invalid_data,
    0x86 to R.string.failure_signal_invalid,
    0x87 to R.string.failure_missing_message,
    0x88 to R.string.failure_bus_off,
    0x92 to R.string.failure_performance,
    0x96 to R.string.failure_component_internal,
)
