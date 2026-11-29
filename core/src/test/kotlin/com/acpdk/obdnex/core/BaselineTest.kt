package com.acpdk.obdnex.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BaselineTest {

    private val ect = Sensor("05", 1, "ECT", "Coolant", "°C", add = -40f)
    private val rpm = Sensor("0C", 2, "RPM", "Engine speed", "rpm", bits = 16, div = 4f)
    private val runtime = Sensor("1F", 2, "RUNTM", "Run time", "s", bits = 16)

    private fun learned(sensor: Sensor, values: List<Float>, rpm: Float? = 800f): Baseline =
        Learner().apply { values.forEach { add(listOf(Reading(sensor, it)), rpm) } }.drain().getValue(sensor.id)

    @Test
    fun theUsualBandHoldsMostReadings() {
        val baseline = learned(ect, List(1000) { 85f + it % 10 })
        val usual = baseline.usual
        assertTrue(usual.start in 84f..87f, "from ${usual.start}")
        assertTrue(usual.endInclusive in 92f..96f, "to ${usual.endInclusive}")
    }

    @Test
    fun skipsAStoppedEngineACoolEngineAndCounters() {
        val learner = Learner()
        learner.add(listOf(Reading(ect, 90f)), rpm = 0f)
        learner.add(listOf(Reading(ect, 30f), Reading(runtime, 100f)), rpm = 900f)
        assertTrue(learner.drain().isEmpty())
    }

    @Test
    fun aDriveCountsOnceHoweverOftenItIsSaved() {
        val first = mapOf("ECT" to learned(ect, List(400) { 90f }))
        val kept = emptyMap<String, Baseline>().learn(first, emptySet())
        val again = kept.learn(first, setOf("ECT"))
        assertEquals(1, again.getValue("ECT").sessions)
        assertEquals(800L, again.getValue("ECT").samples)
        assertEquals(2, again.learn(first, emptySet()).getValue("ECT").sessions)
    }

    @Test
    fun warnsOnlyOnceTrustedAndOnlyPastTheUsual() {
        val one = learned(ect, List(700) { 88f + it % 6 })
        assertNull(ect.gauge.fitted(one).above)
        val two = one.copy(sessions = 1) + one.copy(sessions = 1)
        val gauge = ect.gauge.fitted(two)
        val above = gauge.above!!
        assertTrue(above in 94f..102f, "above $above")
        assertNull(gauge.below)
        assertEquals(Level.Normal, gauge.level(91f))
        assertEquals(Unusual.High, gauge.unusual(above + 1f))
        assertEquals(Level.Warn, gauge.level(above + 1f))
    }

    @Test
    fun aDialShrinksToWhatTheCarUses() {
        val baseline = learned(rpm, List(1000) { 800f + it % 30 * 100f })
        val gauge = rpm.gauge.fitted(baseline)
        assertEquals(5000f, gauge.max)
        assertNull(gauge.above)
    }

    @Test
    fun roundsScalesToFriendlyNumbers() {
        assertEquals(5000f, nice(4300f))
        assertEquals(200f, nice(169f))
        assertEquals(100f, nice(100f))
        assertEquals(20f, nice(11f))
    }
}
