package com.acpdk.obdnex.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DerivedTest {

    private fun values(ids: Map<String, Float>, fuel: FuelType? = FuelType.Petrol, litres: Float? = null) =
        derived(ids.keys, fuel, litres).compute(ids, fuel, litres).associate { it.sensor.id to it.value }

    @Test
    fun petrolEconomyComesFromAirFlow() {
        val result = values(mapOf("MAF" to 10f, "VSS" to 100f))
        assertEquals(3.29f, result.getValue("C_FUEL"), 0.01f)
        assertEquals(3.29f, result.getValue("C_ECONOMY"), 0.01f)
    }

    @Test
    fun dieselNeedsAFuelRateSensor() {
        assertNull(values(mapOf("MAF" to 10f, "VSS" to 100f), FuelType.Diesel)["C_ECONOMY"])
        assertEquals(5f, values(mapOf("FUEL_RATE" to 5f, "VSS" to 100f), FuelType.Diesel).getValue("C_ECONOMY"), 0.01f)
    }

    @Test
    fun workshopValues() {
        val result = values(
            mapOf("MAF" to 20f, "RPM" to 3000f, "MAP" to 180f, "BARO" to 100f, "IAT" to 20f, "SHRTFT1" to 4f, "LONGFT1" to 8f, "TQ_ACT" to 50f, "TQ_REF" to 300f),
            litres = 2f,
        )
        assertEquals(80f, result.getValue("C_BOOST"))
        assertEquals(12f, result.getValue("C_TRIM1"))
        assertEquals(18.7f, result.getValue("C_VE"), 0.1f)
        assertEquals(150f, result.getValue("C_TORQUE"))
        assertEquals(47.1f, result.getValue("C_POWER"), 0.1f)
    }

    @Test
    fun skipsWhatCannotBeComputed() {
        val result = values(mapOf("RPM" to 800f, "VSS" to 0f, "MAF" to 3f, "MAP" to 30f, "IAT" to 20f))
        assertNull(result["C_ECONOMY"])
        assertNull(result["C_GEARING"])
        assertNull(result["C_VE"])
        assertTrue("C_FUEL" in result)
        assertEquals(1.6f, litres("Golf 1,6 TDI"))
    }
}
