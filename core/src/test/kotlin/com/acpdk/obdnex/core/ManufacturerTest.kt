package com.acpdk.obdnex.core

import kotlin.test.Test
import kotlin.test.assertEquals

class ManufacturerTest {

    private val lines = sequenceOf(
        """["Volkswagen",[["7E0","7E8","22F40C",5,0,[0,0],[["VW_OIL","Oil temperature",0,8,1,1,-40,0,"°C"]]]]]""",
        """["Volkswagen-Golf",[["710","77A","222A0B",5,1,[2013,2020],[["GOLF_BAT_T","Battery temperature",0,8,1,1,-40,0,"°C"],["GOLF_BAT_I","Battery current",8,16,1,1000,0,1,"A"]]]]]""",
        """["Seat-Leon",[["7E0","7E8","221111",1,0,[0,0],[["LEON","Other",0,8,1,1,0,0,""]]]]]""",
    )

    @Test
    fun picksMakeAndModelForTheYear() {
        assertEquals(listOf("222A0B", "22F40C"), manufacturerCommands(lines, "Volkswagen", "golf", 2015).map { it.request })
        assertEquals(listOf("22F40C"), manufacturerCommands(lines, "Volkswagen", "Golf", 2022).map { it.request })
        assertEquals(emptyList(), manufacturerCommands(lines, null, null, null))
    }

    @Test
    fun decodesTheReplyAfterThePid() {
        val command = manufacturerCommands(lines, "Volkswagen", "Golf", null).first()
        val readings = command.decode(listOf(0x2A, 0x0B, 0x5A, 0xFF, 0x38)).associate { it.sensor.id to it.value }
        assertEquals(50f, readings.getValue("M_GOLF_BAT_T"))
        assertEquals(-0.2f, readings.getValue("M_GOLF_BAT_I"), 0.001f)
    }

    @Test
    fun listsModuleHeadersOfTheMake() {
        assertEquals(listOf("710", "7E0"), moduleHeaders(lines, "Volkswagen"))
    }

    @Test
    fun makeLinesKeepEverythingBothNeed() {
        val kept = makeLines(lines, "Volkswagen").asSequence()
        assertEquals(2, kept.count())
        assertEquals(manufacturerCommands(lines, "Volkswagen", "Golf", 2015), manufacturerCommands(kept, "Volkswagen", "Golf", 2015))
        assertEquals(moduleHeaders(lines, "Volkswagen"), moduleHeaders(kept, "Volkswagen"))
        assertEquals(emptyList(), makeLines(lines, null))
    }
}
