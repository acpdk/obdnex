package com.acpdk.obdnex.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SensorPeriodTest {

    private fun sensor(unit: String) = Sensor("0C", 2, "X", "X", unit)

    @Test
    fun fastSensorsAreReadEveryCycle() {
        assertEquals(1, sensor("rpm").period)
        assertEquals(1, sensor("km/h").period)
        assertEquals(1, sensor("%").period)
    }

    @Test
    fun slowerQuantitiesWaitLonger() {
        assertTrue(sensor("°C").period > 1)
        assertTrue(sensor("km").period > sensor("°C").period)
        assertTrue(sensor("min").period > sensor("°C").period)
    }
}
