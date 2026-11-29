package com.acpdk.obdnex.core

import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlinx.serialization.Serializable

/**
 * What one sensor of one vehicle usually reads, learned from its live data: a histogram over the sensor's gauge range,
 * so drives add up cheaply and the usual band, the extremes and the scale come out of the same counts.
 */
@Serializable
data class Baseline(val sensor: Sensor, val from: Float, val to: Float, val bins: List<Long>, val sessions: Int = 1) {
    val samples get() = bins.sum()

    /** Enough readings to draw the usual band. */
    val known get() = samples >= KNOWN

    /** Enough readings, over more than one drive, to warn when a reading leaves the usual. */
    val trusted get() = samples >= TRUSTED && sessions >= TRUSTED_SESSIONS

    fun quantile(q: Double): Float {
        val total = samples
        if (total == 0L) return from
        val wanted = q.coerceIn(0.0, 1.0) * total
        val width = (to - from) / bins.size
        var seen = 0.0
        bins.forEachIndexed { index, count ->
            if (count > 0 && seen + count >= wanted) return from + width * (index + ((wanted - seen) / count).toFloat())
            seen += count
        }
        return to
    }

    /** Most readings, the middle ninety percent, fall in here. */
    val usual get() = quantile(LOW_USUAL)..quantile(HIGH_USUAL)

    /** Adds another stretch of the same sensor, halving the old counts once there are many so the car's present wins. */
    operator fun plus(other: Baseline): Baseline {
        if (other.from != from || other.to != to || other.bins.size != bins.size) return other.copy(sessions = sessions + other.sessions)
        val old = if (samples > CAP) bins.map { it / 2 } else bins
        return copy(sensor = other.sensor, bins = old.zip(other.bins, Long::plus), sessions = sessions + other.sessions)
    }

    companion object {
        const val BINS = 120
        const val KNOWN = 300L
        const val TRUSTED = 600L
        const val TRUSTED_SESSIONS = 2
        const val CAP = 500_000L
        const val LOW_USUAL = 0.05
        const val HIGH_USUAL = 0.95
    }
}

/** Counts readings while the engine runs, for the sensors whose values say something about the car. */
class Learner {
    private val counts = LinkedHashMap<String, Pair<Sensor, LongArray>>()

    fun add(readings: List<Reading>, rpm: Float?) {
        if (rpm != null && rpm < RUNNING) return
        readings.forEach { (sensor, value) ->
            if (!value.isFinite() || !sensor.learnable) return@forEach
            if (sensor.id in WARM_ONLY && value < WARM) return@forEach
            val gauge = sensor.gauge
            val bins = counts.getOrPut(sensor.id) { sensor to LongArray(Baseline.BINS) }.second
            val at = ((value - gauge.min) / (gauge.max - gauge.min) * Baseline.BINS).toInt().coerceIn(0, Baseline.BINS - 1)
            bins[at]++
        }
    }

    /** What was counted since the last call, ready to add to what is kept. */
    fun drain(): Map<String, Baseline> {
        val drained = counts.mapValues { (_, entry) ->
            val (sensor, bins) = entry
            Baseline(sensor, sensor.gauge.min, sensor.gauge.max, bins.toList(), sessions = 0)
        }
        counts.clear()
        return drained.filterValues { it.samples > 0 }
    }
}

/** Adds new counts to kept ones. [counted] lists the sensors this drive was already counted for, so a drive counts once. */
fun Map<String, Baseline>.learn(new: Map<String, Baseline>, counted: Set<String>): Map<String, Baseline> = toMutableMap().apply {
    new.forEach { (id, baseline) ->
        val fresh = baseline.copy(sessions = if (id in counted) 0 else 1)
        this[id] = this[id]?.plus(fresh) ?: fresh.copy(sessions = maxOf(fresh.sessions, 1))
    }
}

val Sensor.learnable get() = gauge.kind != GaugeKind.Value

/** The gauge fitted to this car: its usual band, a dial scale that its readings fill, and limits past what it usually reads. */
fun Gauge.fitted(baseline: Baseline?): Gauge {
    if (baseline == null || !baseline.known) return this
    val usual = baseline.usual
    val top = baseline.quantile(SCALE_QUANTILE)
    val max = if (kind == GaugeKind.Dial && top > min && top < max * SHRINK_BELOW) nice(top * HEADROOM).coerceAtMost(max) else max
    val sides = baseline.sensor.watched
    val bottom = baseline.quantile(EDGE)
    val high = baseline.quantile(1 - EDGE)
    val margin = maxOf((high - bottom) * MARGIN, (this.max - this.min) * MIN_MARGIN)
    return copy(
        max = max,
        usual = usual,
        above = (high + margin).takeIf { baseline.trusted && sides != Sides.None },
        below = (bottom - margin).takeIf { baseline.trusted && sides == Sides.Both },
    )
}

enum class Sides { None, High, Both }

/** Which way a reading can leave the usual and mean something: a hotter engine, a lower charge, a wider fuel trim. */
val Sensor.watched: Sides
    get() = when {
        id in HIGH_ONLY || HIGH_PATTERNS.any { it.matches(id) } -> Sides.High
        id in BOTH || BOTH_PATTERNS.any { it.matches(id) } -> Sides.Both
        else -> Sides.None
    }

/** Rounds up to 1, 2 or 5 times a power of ten. */
fun nice(value: Float): Float {
    if (value <= 0f) return value
    val power = 10.0.pow(floor(log10(value.toDouble())))
    val step = listOf(1.0, 2.0, 5.0, 10.0).first { it * power >= value - 1e-6 }
    return (step * power).toFloat()
}

private const val RUNNING = 300f
private const val WARM = 60f
private val WARM_ONLY = setOf("ECT", "EOT")
private val HIGH_ONLY = setOf("ECT", "EOT", "IAT", "C_IAT_RISE")
private val HIGH_PATTERNS = listOf(Regex("CATEMP\\d+"), Regex("EGT\\d+"))
private val BOTH = setOf("VPWR", BATTERY, "C_TRIM1", "C_TRIM2", "C_BOOST_DEV", "C_RAIL_DEV")
private val BOTH_PATTERNS = listOf(Regex("(SHRT|LONG)FT\\d+"))
private const val SCALE_QUANTILE = 0.995
private const val SHRINK_BELOW = 0.6f
private const val HEADROOM = 1.3f
private const val EDGE = 0.01
private const val MARGIN = 0.25f
private const val MIN_MARGIN = 0.03f
