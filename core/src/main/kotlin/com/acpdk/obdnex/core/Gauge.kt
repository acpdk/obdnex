package com.acpdk.obdnex.core

import kotlin.math.abs

enum class GaugeKind { Dial, Bar, Center, Value }

data class Gauge(
    val kind: GaugeKind,
    val min: Float,
    val max: Float,
    val warn: Float? = null,
    val danger: Float? = null,
    val low: Float? = null,
    val usual: ClosedFloatingPointRange<Float>? = null,
    val above: Float? = null,
    val below: Float? = null,
) {
    fun fraction(value: Float) = ((value - min) / (max - min)).coerceIn(0f, 1f)

    fun level(value: Float) = when {
        danger != null && (if (kind == GaugeKind.Center) abs(value) else value) >= danger -> Level.Danger
        warn != null && (if (kind == GaugeKind.Center) abs(value) else value) >= warn -> Level.Warn
        low != null && value <= low -> Level.Warn
        unusual(value) != null -> Level.Warn
        else -> Level.Normal
    }

    /** Whether a reading is past what this car usually reads, once the app has learned it. */
    fun unusual(value: Float) = when {
        above != null && value > above -> Unusual.High
        below != null && value < below -> Unusual.Low
        else -> null
    }
}

enum class Unusual { High, Low }

enum class Level { Normal, Warn, Danger }

val Sensor.gauge: Gauge
    get() = GAUGES[id] ?: PATTERNS.firstOrNull { (pattern, _) -> pattern.matches(id) }?.second ?: byUnit()

private fun Sensor.byUnit(): Gauge {
    val (low, high) = natural()
    return when (unit) {
        "rpm", "km/h", "kPa", "g/s", "kg/h", "L/h", "Nm", "kW" -> Gauge(GaugeKind.Dial, minOf(low, 0f), high)
        "%" -> if (low < 0f) Gauge(GaugeKind.Center, -SYMMETRIC_PERCENT, SYMMETRIC_PERCENT) else Gauge(GaugeKind.Bar, 0f, PERCENT)
        "°C" -> Gauge(GaugeKind.Bar, maxOf(low, COLDEST), minOf(high, HOTTEST))
        "V", "A", "mA", "°", "g/L" -> if (low < 0f) Gauge(GaugeKind.Center, -maxOf(-low, high), maxOf(-low, high)) else Gauge(GaugeKind.Bar, low, high)
        else -> Gauge(GaugeKind.Value, low, high)
    }
}

private fun Sensor.natural(): Pair<Float, Float> {
    val top = (1L shl bits) - 1
    val (first, last) = if (signed) -(1L shl (bits - 1)) to (1L shl (bits - 1)) - 1 else 0L to top
    val a = (first.toDouble() * mul / div + add).toFloat()
    val b = (last.toDouble() * mul / div + add).toFloat()
    return minOf(a, b) to maxOf(a, b)
}

private val TRIM = Gauge(GaugeKind.Center, -25f, 25f, warn = 10f, danger = 20f)
private val O2 = Gauge(GaugeKind.Bar, 0f, 1.1f)
private val EXHAUST = Gauge(GaugeKind.Bar, 0f, 1000f, warn = 800f, danger = 900f)

private val GAUGES = mapOf(
    "RPM" to Gauge(GaugeKind.Dial, 0f, 8000f, warn = 5500f, danger = 6500f),
    "VSS" to Gauge(GaugeKind.Dial, 0f, 240f),
    "LOAD_PCT" to Gauge(GaugeKind.Dial, 0f, 100f, warn = 90f),
    "ECT" to Gauge(GaugeKind.Bar, -40f, 130f, warn = 105f, danger = 115f),
    "EOT" to Gauge(GaugeKind.Bar, -40f, 160f, warn = 130f, danger = 145f),
    "IAT" to Gauge(GaugeKind.Bar, -40f, 90f, warn = 60f),
    "AAT" to Gauge(GaugeKind.Bar, -40f, 60f),
    "MAP" to Gauge(GaugeKind.Dial, 0f, 255f),
    "BARO" to Gauge(GaugeKind.Bar, 70f, 110f),
    "MAF" to Gauge(GaugeKind.Dial, 0f, 250f),
    "TP" to Gauge(GaugeKind.Bar, 0f, 100f),
    "SPARKADV" to Gauge(GaugeKind.Center, -64f, 64f),
    "VPWR" to Gauge(GaugeKind.Bar, 10f, 16f, warn = 14.8f, danger = 15.5f, low = 12f),
    BATTERY to Gauge(GaugeKind.Bar, 10f, 16f, warn = 14.8f, danger = 15.5f, low = 12f),
    "FLI" to Gauge(GaugeKind.Bar, 0f, 100f, low = 15f),
    "FUEL_RATE" to Gauge(GaugeKind.Dial, 0f, 30f),
    "C_FUEL" to Gauge(GaugeKind.Dial, 0f, 30f),
    "C_ECONOMY" to Gauge(GaugeKind.Bar, 0f, 30f, warn = 15f),
    "C_BOOST" to Gauge(GaugeKind.Bar, -100f, 200f),
    "C_BOOST_DEV" to Gauge(GaugeKind.Center, -50f, 50f, warn = 20f, danger = 40f),
    "C_RAIL_DEV" to Gauge(GaugeKind.Center, -10000f, 10000f, warn = 3000f, danger = 6000f),
    "C_TRIM1" to TRIM,
    "C_TRIM2" to TRIM,
    "C_AFR" to Gauge(GaugeKind.Bar, 10f, 20f),
    "C_VE" to Gauge(GaugeKind.Bar, 0f, 120f, low = 70f),
    "C_TORQUE" to Gauge(GaugeKind.Dial, 0f, 500f),
    "C_POWER" to Gauge(GaugeKind.Dial, 0f, 200f),
    "C_IAT_RISE" to Gauge(GaugeKind.Bar, 0f, 60f, warn = 30f),
)

private val PATTERNS = listOf(
    Regex("(SHRT|LONG)FT\\d+") to TRIM,
    Regex("O2S\\d\\d") to O2,
    Regex("CATEMP\\d+") to Gauge(GaugeKind.Bar, 0f, 1000f, warn = 850f, danger = 950f),
    Regex("EGT\\d+") to EXHAUST,
)

private const val PERCENT = 100f
private const val SYMMETRIC_PERCENT = 100f
private const val COLDEST = -40f
private const val HOTTEST = 150f
