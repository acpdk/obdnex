package com.acpdk.obdnex.drive

import android.content.res.Resources
import com.acpdk.obdnex.R
import com.acpdk.obdnex.core.DriveTestKind
import com.acpdk.obdnex.core.Finding
import com.acpdk.obdnex.core.FindingCode
import com.acpdk.obdnex.core.Prompt
import com.acpdk.obdnex.core.Verdict
import com.acpdk.obdnex.ui.temperature

val DriveTestKind.title
    get() = when (this) {
        DriveTestKind.FuelTrim -> R.string.test_fuel_trim
        DriveTestKind.Oxygen -> R.string.test_oxygen
        DriveTestKind.Thermostat -> R.string.test_thermostat
        DriveTestKind.AirFlow -> R.string.test_air_flow
        DriveTestKind.Charging -> R.string.test_charging
        DriveTestKind.Misfire -> R.string.test_misfire
    }

val DriveTestKind.summary
    get() = when (this) {
        DriveTestKind.FuelTrim -> R.string.test_fuel_trim_summary
        DriveTestKind.Oxygen -> R.string.test_oxygen_summary
        DriveTestKind.Thermostat -> R.string.test_thermostat_summary
        DriveTestKind.AirFlow -> R.string.test_air_flow_summary
        DriveTestKind.Charging -> R.string.test_charging_summary
        DriveTestKind.Misfire -> R.string.test_misfire_summary
    }

val DriveTestKind.driving get() = this == DriveTestKind.Thermostat || this == DriveTestKind.AirFlow || this == DriveTestKind.Misfire

val Prompt.text
    get() = when (this) {
        Prompt.WarmUp -> R.string.prompt_warm_up
        Prompt.Idle -> R.string.prompt_idle
        Prompt.Hold2500 -> R.string.prompt_hold_2500
        Prompt.DriveSteady -> R.string.prompt_drive_steady
        Prompt.FullThrottle -> R.string.prompt_full_throttle
        Prompt.EngineOff -> R.string.prompt_engine_off
        Prompt.StartEngine -> R.string.prompt_start_engine
        Prompt.LoadsOn -> R.string.prompt_loads_on
        Prompt.DriveNormally -> R.string.prompt_drive_normally
    }

val Verdict.result
    get() = when (this) {
        Verdict.Good -> R.string.result_good
        Verdict.Attention -> R.string.result_check
        Verdict.Fault -> R.string.result_fault
    }

fun Finding.text(resources: Resources): String = when (code) {
    FindingCode.WarmUpOk, FindingCode.WarmUpSlow -> resources.getString(code.text, values.first(), temperature(WARM))
    in TEMPERATURES -> resources.getString(code.text, *values.map(::temperature).toTypedArray())
    else -> resources.getString(code.text, *values.toTypedArray())
}

private val TEMPERATURES = setOf(FindingCode.NeverWarm, FindingCode.NotColdStart, FindingCode.CoolantSteady, FindingCode.CoolantDrops, FindingCode.Overheating)
private const val WARM = 80f

private val FindingCode.text
    get() = when (this) {
        FindingCode.EngineNotWarm -> R.string.finding_engine_not_warm
        FindingCode.NotMeasured -> R.string.finding_not_measured
        FindingCode.TrimsNormal -> R.string.finding_trims_normal
        FindingCode.VacuumLeak -> R.string.finding_vacuum_leak
        FindingCode.RunsLean -> R.string.finding_runs_lean
        FindingCode.RunsRich -> R.string.finding_runs_rich
        FindingCode.FrontSensorOk -> R.string.finding_front_sensor_ok
        FindingCode.FrontSensorSlow -> R.string.finding_front_sensor_slow
        FindingCode.FrontSensorDead -> R.string.finding_front_sensor_dead
        FindingCode.CatalystOk -> R.string.finding_catalyst_ok
        FindingCode.CatalystWeak -> R.string.finding_catalyst_weak
        FindingCode.CatalystWorn -> R.string.finding_catalyst_worn
        FindingCode.WarmUpOk -> R.string.finding_warm_up_ok
        FindingCode.WarmUpSlow -> R.string.finding_warm_up_slow
        FindingCode.NeverWarm -> R.string.finding_never_warm
        FindingCode.NotColdStart -> R.string.finding_not_cold_start
        FindingCode.CoolantSteady -> R.string.finding_coolant_steady
        FindingCode.CoolantDrops -> R.string.finding_coolant_drops
        FindingCode.Overheating -> R.string.finding_overheating
        FindingCode.AirFlowOk -> R.string.finding_air_flow_ok
        FindingCode.AirFlowLow -> R.string.finding_air_flow_low
        FindingCode.AirFlowHigh -> R.string.finding_air_flow_high
        FindingCode.RestOk -> R.string.finding_rest_ok
        FindingCode.RestLow -> R.string.finding_rest_low
        FindingCode.RestFlat -> R.string.finding_rest_flat
        FindingCode.CrankOk -> R.string.finding_crank_ok
        FindingCode.CrankWeak -> R.string.finding_crank_weak
        FindingCode.ChargingOk -> R.string.finding_charging_ok
        FindingCode.ChargingLow -> R.string.finding_charging_low
        FindingCode.ChargingHigh -> R.string.finding_charging_high
        FindingCode.LoadedOk -> R.string.finding_loaded_ok
        FindingCode.LoadedLow -> R.string.finding_loaded_low
        FindingCode.MisfireNone -> R.string.finding_misfire_none
        FindingCode.MisfireCylinder -> R.string.finding_misfire_cylinder
        FindingCode.MisfireNotReported -> R.string.finding_misfire_not_reported
    }
