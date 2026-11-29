package com.acpdk.obdnex.core

import kotlinx.serialization.Serializable

enum class Monitor {
    Misfire, FuelSystem, Components,
    Catalyst, HeatedCatalyst, EvaporativeSystem, SecondaryAir, AcRefrigerant, OxygenSensor, OxygenSensorHeater, EgrVvt,
    NmhcCatalyst, NoxAftertreatment, BoostPressure, ExhaustGasSensor, ParticulateFilter,
}

@Serializable
data class MonitorStatus(val monitor: Monitor, val complete: Boolean)

@Serializable
data class EngineStatus(val engineLight: Boolean, val codeCount: Int, val diesel: Boolean, val monitors: List<MonitorStatus>)

private val CONTINUOUS = listOf(Monitor.Misfire, Monitor.FuelSystem, Monitor.Components)

private val SPARK = listOf(
    Monitor.Catalyst, Monitor.HeatedCatalyst, Monitor.EvaporativeSystem, Monitor.SecondaryAir,
    Monitor.AcRefrigerant, Monitor.OxygenSensor, Monitor.OxygenSensorHeater, Monitor.EgrVvt,
)

private val COMPRESSION = listOf(
    Monitor.NmhcCatalyst, Monitor.NoxAftertreatment, null, Monitor.BoostPressure,
    null, Monitor.ExhaustGasSensor, Monitor.ParticulateFilter, Monitor.EgrVvt,
)

fun engineStatus(data: List<Int>): EngineStatus {
    val (lightAndCount, continuous, available, incomplete) = data
    fun bit(byte: Int, index: Int) = (byte shr index) and 1 == 1
    val diesel = bit(continuous, 3)
    val always = CONTINUOUS.mapIndexedNotNull { index, monitor ->
        if (bit(continuous, index)) MonitorStatus(monitor, !bit(continuous, index + 4)) else null
    }
    val specific = (if (diesel) COMPRESSION else SPARK).mapIndexedNotNull { index, monitor ->
        if (monitor != null && bit(available, index)) MonitorStatus(monitor, !bit(incomplete, index)) else null
    }
    return EngineStatus(bit(lightAndCount, 7), lightAndCount and 0x7F, diesel, always + specific)
}
