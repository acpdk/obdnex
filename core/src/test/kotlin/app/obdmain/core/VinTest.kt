package app.obdmain.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class VinTest {

    private val decoder = VinDecoder(VinTable(listOf(listOf("1A", "10", "United States")), mapOf("1M8" to "Motor Coach Industries")))

    @Test
    fun decodesMakerCountryAndYear() {
        assertEquals(
            Vin("1M8GDM9AXKP042788", "Motor Coach Industries", "United States", 1989, misread = false),
            decoder.decode("1m8gdm9axkp042788", today = 2026),
        )
    }

    @Test
    fun rejectsMalformedVin() {
        assertNull(decoder.decode("NOT A VIN", today = 2026))
    }
}
