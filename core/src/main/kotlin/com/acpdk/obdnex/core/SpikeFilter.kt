package com.acpdk.obdnex.core

import kotlin.math.abs

private class Jump(private val pace: Float, private val slack: Float) {

    private var kept: Float? = null
    private var doubt: Float? = null
    private var at = 0.0

    fun pass(value: Float, seconds: Double): Boolean {
        val last = kept
        val reach = slack + pace * (seconds - at).coerceAtLeast(0.0).toFloat()
        val sure = last == null || abs(value - last) <= reach || doubt?.let { abs(value - it) <= reach } == true
        if (sure) {
            kept = value
            at = seconds
        }
        doubt = value.takeIf { !sure }
        return sure
    }
}

class SpikeFilter {

    private val jumps = HashMap<Sensor, Jump?>()

    fun pass(readings: List<Reading>, seconds: Double) = readings.filter { (sensor, value) ->
        if (sensor !in jumps) jumps[sensor] = jump(sensor)
        value.isFinite() && jumps[sensor]?.pass(value, seconds) != false
    }

    private fun jump(sensor: Sensor): Jump? {
        val span = abs(((1L shl sensor.bits) - 1) * sensor.mul / sensor.div)
        return when {
            span <= 0f -> null
            sensor.unit == "km/h" -> Jump(SPEED_PACE, SPEED_SLACK)
            sensor.unit == "°C" -> Jump(span * HEAT_PACE, span * HEAT_SLACK)
            sensor.unit == "rpm" -> Jump(REV_PACE, REV_SLACK)
            else -> null
        }
    }

    private companion object {
        const val SPEED_PACE = 50f
        const val SPEED_SLACK = 10f
        const val HEAT_PACE = 0.05f
        const val HEAT_SLACK = 0.1f
        const val REV_PACE = 10000f
        const val REV_SLACK = 1500f
    }
}
