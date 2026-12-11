package com.acpdk.obdnex.core

import java.io.FileNotFoundException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking

class FaultCatalogTest {

    private val files = mapOf(
        FaultCatalog.TITLES to "P0300\tRandom Misfire Detected\nP0301\tCylinder 1 Misfire Detected\nP0420\tCatalyst System Efficiency Below Threshold\n",
        "faults/P03.jsonl" to """
            {"code":"P0300","title":"Random Misfire Detected","flags":{"engineLight":true}}
            {"code":"P0301","title":"Cylinder 1 Misfire Detected","causes":[{"label":"Worn spark plug","likelihood":"high"}],"repair":{"difficulty":"easy","diy":true,"cost":"20–80 €","hours":"0.5 h"}}
        """.trimIndent(),
        "faults/P04.jsonl" to """{"code":"P0420","title":"Catalyst System Efficiency Below Threshold"}""",
    )
    private val opened = mutableListOf<String>()
    private val catalog = FaultCatalog { name -> opened += name; (files[name] ?: throw FileNotFoundException(name)).byteInputStream() }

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

    @Test
    fun findReadsOnlyTheCodesShard() = runBlocking {
        assertEquals("Catalyst system efficiency below threshold", catalog.find("P0420")?.title)
        assertEquals(listOf("faults/P04.jsonl"), opened)
    }

    @Test
    fun unknownOrOddCodesFindNothing() = runBlocking {
        assertNull(catalog.find("P0999"))
        assertNull(catalog.find("B1234"))
        assertNull(catalog.find("../x"))
        assertNull(catalog.find("P0"))
        assertEquals(listOf("faults/P09.jsonl", "faults/B12.jsonl"), opened)
    }
}
