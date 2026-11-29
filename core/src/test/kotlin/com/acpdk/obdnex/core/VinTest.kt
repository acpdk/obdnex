package com.acpdk.obdnex.core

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

    private val europe = VinDecoder(
        VinTable(makers = mapOf("WVW" to "Volkswagen car", "WDD" to "Mercedes-Benz car", "W0L" to "Adam Opel AG/Vauxhall & Holden")),
        vinPatterns(
            "WVW,WVG\t3\tZZZAU\tVolkswagen\tGolf VII\t2012\t2020\nWVW,WVG\t3\tZZZ1K\tVolkswagen\tGolf V / VI\t2003\t2014",
            "1HG\t2016\t\t[EF]C[12]*7\tHonda\tCivic\n1HG\t2016\t\t*C\tHonda\tOther",
        ),
    )

    @Test
    fun usesTheTypeToPickYearAndModel() {
        val golf = europe.decode("WVWZZZAUZHW123456", 2026)!!
        assertEquals(2017, golf.year)
        assertEquals("Golf VII", golf.model)
        assertEquals("Volkswagen", golf.make)
        assertEquals(2011, europe.decode("WVWZZZ1KZBW123456", 2026)!!.year)
    }

    @Test
    fun usesCatalogPatternsWithTheMostSpecificFirst() {
        val honda = europe.decode("1HGFC2F70HA123456", 2026)!!
        assertEquals("Civic", honda.model)
        assertEquals("Honda", honda.make)
        assertEquals(2017, honda.year)
    }

    @Test
    fun trustsNoYearWhereTheMakerDoesNotCodeIt() {
        val mercedes = europe.decode("WDD2050421F123456", 2026)!!
        assertEquals(null, mercedes.year)
        assertEquals("Mercedes-Benz", mercedes.make)
        assertEquals("Opel", europe.decode("W0LGT6E30B1234567", 2026)!!.make)
    }

    @Test
    fun listsModelsOfAMake() {
        val keys = listOf("Volkswagen", "Volkswagen-Golf", "Audi-e-tron-GT", "Audi-RS-3", "Mercedes-Benz-C-Class", "Skoda-Octavia")
        assertEquals(listOf("Golf"), models(keys, "Volkswagen"))
        assertEquals(listOf("RS 3", "e-tron GT"), models(keys, "Audi"))
        assertEquals(listOf("C-Class"), models(keys, "Mercedes-Benz"))
        assertEquals(listOf("Octavia"), models(keys, "Škoda"))
    }
}
