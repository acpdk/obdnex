package com.acpdk.obdnex.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking

class FaultCatalogTest {

    private val catalog = FaultCatalog {
        """
        {"code":"P0300","title":"Random Misfire Detected","flags":{"engineLight":true}}
        {"code":"P0301","title":"Cylinder 1 Misfire Detected","causes":[{"label":"Worn spark plug","likelihood":"high"}],"repair":{"difficulty":"easy","diy":true,"cost":"20–80 €","hours":"0.5 h"}}
        {"code":"P0420","title":"Catalyst System Efficiency Below Threshold"}
        """.trimIndent().byteInputStream()
    }

    @Test
    fun searchesByCodeOrWords() = runBlocking {
        assertEquals(listOf("P0300", "P0301"), catalog.search("p030").map { it.code })
        assertEquals(listOf("P0301"), catalog.search("cylinder misfire").map { it.code })
        assertEquals(listOf(FaultTitle("P0420", "Catalyst system efficiency below threshold")), catalog.search("catalyst"))
    }

    @Test
    fun findsDetails() = runBlocking {
        val fault = catalog.find("P0301")!!
        assertEquals("Cylinder 1 misfire detected", fault.title)
        assertEquals(Likelihood.High, fault.causes.single().likelihood)
        assertEquals(Difficulty.Easy, fault.repair?.difficulty)
    }
}
