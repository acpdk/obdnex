package com.acpdk.obdnex.core

import kotlin.test.Test
import kotlin.test.assertEquals

class MonitorTestTest {

    private fun value(unit: Int, high: Int, low: Int) =
        monitorTest(listOf(0x21, 0x80, unit, high, low, 0, 0, 0, 0)).let { it.value to it.unit }

    @Test
    fun scalesUnsignedValues() {
        assertEquals(150f to "kPa", value(0x1B, 0x00, 0x0F))
        assertEquals(2f to "g/s", value(0x27, 0x00, 0xC8))
        assertEquals(40000f to "km/h", value(0x09, 0x9C, 0x40))
    }

    @Test
    fun scalesSignedValues() {
        assertEquals(-10f to "kPa", value(0x99, 0xFF, 0x9C))
        assertEquals(-2f to "g/s", value(0xA8, 0xFF, 0xFE))
    }

    @Test
    fun percentWithAnOffsetIsZeroInTheMiddleOfTheRange() {
        val (value, unit) = value(0x39, 0x80, 0x00)
        assertEquals(0f, value, 0.001f)
        assertEquals("%", unit)
    }

    @Test
    fun unknownUnitsKeepTheRawValue() {
        assertEquals(300f to "", value(0x7F, 0x01, 0x2C))
    }
}
