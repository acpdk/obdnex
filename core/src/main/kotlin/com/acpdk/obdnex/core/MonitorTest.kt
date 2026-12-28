package com.acpdk.obdnex.core

import kotlinx.serialization.Serializable

enum class TestKind {
    OxygenSensor, Catalyst, Egr, Vvt, Evaporative, PurgeFlow, OxygenSensorHeater, HeatedCatalyst, SecondaryAir,
    FuelSystem, BoostPressure, NoxAdsorber, NoxCatalyst, MisfireAll, MisfireCylinder, ParticulateFilter, Other,
}

@Serializable
data class TestTarget(val kind: TestKind, val first: Int = 0, val second: Int = 0)

@Serializable
data class MonitorTest(val target: TestTarget, val test: Int, val value: Float, val min: Float, val max: Float, val unit: String) {
    val passed get() = value in min..max
}

private class Scale(val factor: Float, val unit: String = "", val offset: Float = 0f)

private val SCALES = mapOf(
    0x01 to Scale(1f), 0x02 to Scale(0.1f), 0x03 to Scale(0.01f), 0x04 to Scale(0.001f),
    0x05 to Scale(0.0000305f), 0x06 to Scale(0.000305f), 0x07 to Scale(0.25f, "rpm"),
    0x08 to Scale(0.01f, "km/h"), 0x09 to Scale(1f, "km/h"),
    0x0A to Scale(0.122f, "mV"), 0x0B to Scale(0.001f, "V"), 0x0C to Scale(0.01f, "V"),
    0x0D to Scale(0.00390625f, "mA"), 0x0E to Scale(0.001f, "A"), 0x0F to Scale(0.01f, "A"), 0x10 to Scale(1f, "ms"),
    0x11 to Scale(0.1f, "s"), 0x12 to Scale(1f, "s"), 0x13 to Scale(0.001f, "Ω"), 0x14 to Scale(1f, "Ω"), 0x15 to Scale(1f, "kΩ"),
    0x16 to Scale(0.1f, "°C", -40f), 0x17 to Scale(0.01f, "kPa"), 0x18 to Scale(0.0117f, "kPa"),
    0x19 to Scale(0.079f, "kPa"), 0x1A to Scale(1f, "kPa"), 0x1B to Scale(10f, "kPa"), 0x1C to Scale(0.01f, "°"),
    0x1D to Scale(0.5f, "°"), 0x1E to Scale(0.0000305f, "λ"), 0x1F to Scale(0.05f), 0x20 to Scale(0.0039062f),
    0x21 to Scale(0.001f, "Hz"), 0x22 to Scale(1f, "Hz"), 0x23 to Scale(1f, "kHz"), 0x24 to Scale(1f, "counts"),
    0x25 to Scale(1f, "km"), 0x27 to Scale(0.01f, "g/s"), 0x28 to Scale(1f, "g/s"), 0x29 to Scale(0.25f, "Pa/s"),
    0x2F to Scale(0.01f, "%"), 0x30 to Scale(0.001526f, "%"), 0x31 to Scale(0.001f, "L"),
    0x34 to Scale(1f, "min"), 0x35 to Scale(10f, "ms"),
    0x36 to Scale(0.01f, "g"), 0x37 to Scale(0.1f, "g"), 0x38 to Scale(1f, "g"), 0x39 to Scale(0.01f, "%", -327.68f),
    0x81 to Scale(1f), 0x82 to Scale(0.1f), 0x83 to Scale(0.01f),
    0x84 to Scale(0.001f), 0x85 to Scale(0.0000305f), 0x86 to Scale(0.000305f),
    0x8A to Scale(0.122f, "mV"), 0x8B to Scale(0.001f, "V"), 0x8C to Scale(0.01f, "V"),
    0x8D to Scale(0.00390625f, "mA"), 0x8E to Scale(0.001f, "A"), 0x90 to Scale(1f, "ms"),
    0x96 to Scale(0.1f, "°C"), 0x99 to Scale(0.1f, "kPa"), 0x9C to Scale(0.01f, "°"), 0x9D to Scale(0.5f, "°"),
    0xA8 to Scale(1f, "g/s"), 0xA9 to Scale(0.25f, "Pa/s"), 0xAF to Scale(0.01f, "%"),
    0xB0 to Scale(0.003052f, "%"), 0xFC to Scale(0.01f, "kPa"), 0xFD to Scale(0.001f, "kPa"),
    0xFE to Scale(0.25f, "Pa"),
)

fun monitorTest(record: List<Int>): MonitorTest {
    val (monitor, test, unit) = record
    val scale = SCALES[unit] ?: Scale(1f)
    fun value(index: Int): Float {
        val raw = record[index] * 256 + record[index + 1]
        val signed = if (unit >= 0x80 && raw > 0x7FFF) raw - 0x10000 else raw
        return signed * scale.factor + scale.offset
    }
    return MonitorTest(testTarget(monitor), test, value(3), value(5), value(7), scale.unit)
}

fun testTarget(id: Int) = when (id) {
    in 0x01..0x10 -> TestTarget(TestKind.OxygenSensor, (id - 1) / 4 + 1, (id - 1) % 4 + 1)
    in 0x21..0x24 -> TestTarget(TestKind.Catalyst, id - 0x20)
    in 0x31..0x34 -> TestTarget(TestKind.Egr, id - 0x30)
    in 0x35..0x38 -> TestTarget(TestKind.Vvt, id - 0x34)
    in 0x39..0x3C -> TestTarget(TestKind.Evaporative)
    0x3D -> TestTarget(TestKind.PurgeFlow)
    in 0x41..0x50 -> TestTarget(TestKind.OxygenSensorHeater, (id - 0x41) / 4 + 1, (id - 0x41) % 4 + 1)
    in 0x61..0x64 -> TestTarget(TestKind.HeatedCatalyst, id - 0x60)
    in 0x71..0x74 -> TestTarget(TestKind.SecondaryAir, id - 0x70)
    in 0x81..0x84 -> TestTarget(TestKind.FuelSystem, id - 0x80)
    in 0x85..0x86 -> TestTarget(TestKind.BoostPressure, id - 0x84)
    in 0x90..0x91 -> TestTarget(TestKind.NoxAdsorber, id - 0x8F)
    in 0x98..0x99 -> TestTarget(TestKind.NoxCatalyst, id - 0x97)
    0xA1 -> TestTarget(TestKind.MisfireAll)
    in 0xA2..0xAD -> TestTarget(TestKind.MisfireCylinder, id - 0xA1)
    in 0xB0..0xB3 -> TestTarget(TestKind.ParticulateFilter, id - 0xAF)
    else -> TestTarget(TestKind.Other, id)
}
