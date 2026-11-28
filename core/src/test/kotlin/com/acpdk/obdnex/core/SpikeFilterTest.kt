package com.acpdk.obdnex.core

import kotlin.test.Test
import kotlin.test.assertEquals

class SpikeFilterTest {

    private val speed = Sensor("0D", 1, "SPEED", "Vehicle speed", "km/h")

    @Test
    fun dropsASingleImpossibleJump() {
        val filter = SpikeFilter()
        assertEquals(1, filter.pass(listOf(Reading(speed, 50f)), 0.0).size)
        assertEquals(0, filter.pass(listOf(Reading(speed, 200f)), 0.1).size)
        assertEquals(1, filter.pass(listOf(Reading(speed, 52f)), 0.2).size)
    }

    @Test
    fun acceptsAJumpThatIsConfirmed() {
        val filter = SpikeFilter()
        filter.pass(listOf(Reading(speed, 50f)), 0.0)
        assertEquals(0, filter.pass(listOf(Reading(speed, 120f)), 0.1).size)
        assertEquals(1, filter.pass(listOf(Reading(speed, 121f)), 0.2).size)
    }
}
