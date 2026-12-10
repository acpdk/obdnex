package com.acpdk.obdnex.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SensorPeriodTest {

    private fun sensor(unit: String, id: String = "X") = Sensor("0C", 2, id, "X", unit)

    @Test
    fun fastSensorsAreReadEveryCycle() {
        assertEquals(1, sensor("rpm").period)
        assertEquals(1, sensor("km/h").period)
        assertEquals(1, sensor("%").period)
        assertEquals(1, sensor("", "LAMBDA11").period)
        assertEquals(1, sensor("", "EQ_RAT").period)
    }

    @Test
    fun slowerQuantitiesWaitLonger() {
        assertTrue(sensor("°C").period > 1)
        assertTrue(sensor("", "DTC_CNT").period > 1)
        assertTrue(sensor("km").period > sensor("°C").period)
        assertTrue(sensor("min").period > sensor("°C").period)
    }
}
