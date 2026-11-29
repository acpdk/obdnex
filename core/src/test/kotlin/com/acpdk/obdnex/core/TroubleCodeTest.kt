package com.acpdk.obdnex.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TroubleCodeTest {
    @Test
    fun decodesEachSystem() {
        assertEquals("P0301", troubleCode(0x03, 0x01))
        assertEquals("C1234", troubleCode(0x52, 0x34))
        assertEquals("B0001", troubleCode(0x80, 0x01))
        assertEquals("U0100", troubleCode(0xC1, 0x00))
    }

    @Test
    fun emptySlotIsNotACode() {
        assertNull(troubleCode(0x00, 0x00))
    }
}
