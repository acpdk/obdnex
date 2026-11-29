package com.acpdk.obdnex.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class KnowledgeTest {

    private val knowledge = Knowledge.parse(
        """
        {"schema":1,"min_reports":10,"faults":[],"baselines":[],"pairs":[{"x":1}],
         "causes":[
           {"level":"all","key":"","code":"P0301","repair":"spark_plug.replace","cases":40,"probability":0.5,"success":0.8},
           {"level":"all","key":"","code":"P0301","repair":"ignition_coil.replace","cases":40,"probability":0.3,"success":0.9},
           {"level":"make","key":"Seat","code":"P0301","repair":"ignition_coil.replace","cases":12,"probability":0.7,"success":0.9}],
         "components":[{"id":"ignition_coil","name":"Ignition coil","system":"ignition"}],
         "repairs":[{"code":"P0301","repairs":[{"repair":"ignition_coil.replace","cause":"Coil","likelihood":"high"},{"repair":"spark_plug.replace","cause":"Plug","likelihood":"high"}]}]}
        """.trimIndent(),
    )!!

    @Test
    fun usesTheMostSpecificGroupItHas() {
        assertEquals(listOf("ignition_coil.replace"), knowledge.causes("P0301", VehicleGroup(make = "seat", model = "Ibiza")).map { it.repair })
        assertEquals(listOf("spark_plug.replace", "ignition_coil.replace"), knowledge.causes("P0301", VehicleGroup(make = "Ford")).map { it.repair })
    }

    @Test
    fun readsTheClosedRepairList() {
        assertEquals(listOf("ignition_coil.replace", "spark_plug.replace"), knowledge.repairs("P0301"))
        assertEquals("Ignition coil", knowledge.component("ignition_coil.replace")?.name)
    }

    @Test
    fun rejectsOtherSchemas() {
        assertNull(Knowledge.parse("""{"schema":2}"""))
        assertNull(Knowledge.parse("not json"))
    }
}
