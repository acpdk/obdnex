package com.acpdk.obdnex.core

import kotlin.test.Test
import kotlin.test.assertEquals

class UnitsTest {

    @Test
    fun convertsOnlyWhatTheUserChose() {
        val us = Units.forCountry("us")
        assertEquals(212f, us.shown("°C", 100f), 0.01f)
        assertEquals("°F", us.unit("°C"))
        assertEquals(62.1f, us.shown("km/h", 100f), 0.1f)
        assertEquals(29.0f, us.shown("kPa", 200f), 0.1f)
        assertEquals(36.8f, us.shown("L/100 km", 6.4f), 0.1f)
        assertEquals("V", us.unit("V"))
        assertEquals(44.1f, Units.forCountry("GB").shown("L/100 km", 6.4f), 0.1f)
        assertEquals(2f, Units(pressure = Pressure.Bar).shown("kPa", 200f))
        assertEquals(100f, Units.forCountry("ES").shown("°C", 100f))
    }
}
