package com.acpdk.obdnex.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DriveTestTest {

    private fun samples(seconds: IntRange, values: (Int) -> Map<String, Float>) = seconds.map { TestSample(it.toDouble(), values(it)) }

    @Test
    fun runnerWaitsForAConditionHeldLongEnough() {
        val run = DriveTestRun(driveTest(DriveTestKind.FuelTrim))
        run.feed(TestSample(0.0, mapOf("ECT" to 85f)))
        assertEquals(1, run.step)
        samples(1..10) { mapOf("RPM" to 800f, "VSS" to 0f) }.forEach(run::feed)
        run.feed(TestSample(11.0, mapOf("RPM" to 1500f, "VSS" to 0f)))
        assertEquals(10, run.recorded[1].size)
        samples(12..16) { mapOf("RPM" to 1500f, "VSS" to 0f) }.forEach(run::feed)
        assertEquals(1, run.step)
        assertTrue(run.recorded[1].isEmpty())
        samples(17..32) { mapOf("RPM" to 800f, "VSS" to 0f) }.forEach(run::feed)
        assertEquals(2, run.step)
    }

    @Test
    fun manualStepWaitsForConfirmation() {
        val run = DriveTestRun(driveTest(DriveTestKind.Charging))
        samples(0..10) { mapOf("RPM" to 0f, BATTERY to 12.6f) }.forEach(run::feed)
        samples(11..12) { mapOf("RPM" to 900f, BATTERY to 14.2f) }.forEach(run::feed)
        samples(13..30) { mapOf("RPM" to 800f, BATTERY to 14.2f) }.forEach(run::feed)
        assertEquals(3, run.step)
        run.feed(TestSample(31.0, mapOf("RPM" to 800f)))
        assertTrue(run.recorded[3].isEmpty())
        run.confirm()
        samples(32..48) { mapOf("RPM" to 800f, BATTERY to 13.8f) }.forEach(run::feed)
        assertTrue(run.done)
    }

    @Test
    fun leanAtIdleOnlyMeansVacuumLeak() {
        assertEquals(FindingCode.VacuumLeak, trims(1, 22f, 6f).code)
        assertEquals(Verdict.Fault, trims(1, 22f, 6f).verdict)
        assertEquals(FindingCode.RunsLean, trims(1, 14f, 13f).code)
        assertEquals(FindingCode.RunsRich, trims(1, -15f, -12f).code)
        assertEquals(FindingCode.TrimsNormal, trims(1, 3f, -2f).code)
    }

    @Test
    fun rearSensorFollowingFrontMeansWornCatalyst() {
        val findings = oxygen(samples(0..30) { mapOf("O2S11" to if (it % 2 == 0) 0.1f else 0.8f, "O2S12" to if (it % 2 == 0) 0.15f else 0.85f) })
        assertEquals(listOf(FindingCode.FrontSensorOk, FindingCode.CatalystWorn), findings.map { it.code })
    }

    @Test
    fun thermostatStuckOpenNeverWarmsUp() {
        val warming = samples(0..1500) { mapOf("ECT" to 20f + it / 30f) }
        assertEquals(FindingCode.NeverWarm, thermostat(warming, emptyList()).first().code)
    }

    @Test
    fun thermostatHealthyWarmsAndHolds() {
        val warming = samples(0..480) { mapOf("ECT" to 20f + it / 8f) }
        val driving = samples(481..700) { mapOf("ECT" to 89f, "VSS" to 90f) }
        assertEquals(listOf(FindingCode.WarmUpOk, FindingCode.CoolantSteady), thermostat(warming, driving).map { it.code })
    }

    @Test
    fun airFlowMatchesSpeedDensityEstimate() {
        val sample = TestSample(0.0, mapOf("MAP" to 35f, "RPM" to 800f, "IAT" to 25f))
        val expected = expectedAirFlow(sample, 1.6f)!!
        val idle = listOf(TestSample(0.0, sample.values + ("MAF" to expected)))
        assertEquals(FindingCode.AirFlowOk, airFlow(idle, idle, 1.6f)?.code)
        val dirty = listOf(TestSample(0.0, sample.values + ("MAF" to expected * 0.5f)))
        assertEquals(Verdict.Fault, airFlow(dirty, dirty, 1.6f)?.verdict)
    }

    @Test
    fun chargingJudgesEachPhase() {
        val steps = listOf(
            samples(0..10) { mapOf(BATTERY to 12.1f) },
            samples(11..12) { mapOf(BATTERY to 9.1f) },
            samples(13..28) { mapOf(BATTERY to 12.9f) },
            samples(29..44) { mapOf(BATTERY to 12.5f) },
        )
        assertEquals(
            listOf(FindingCode.RestLow, FindingCode.CrankWeak, FindingCode.ChargingLow, FindingCode.LoadedLow),
            charging(steps).map { it.code },
        )
    }

    @Test
    fun misfiresCountedPerCylinder() {
        assertEquals(listOf(FindingCode.MisfireNotReported), misfires(null, null).map { it.code })
        val found = misfires(mapOf(1 to 0, 2 to 3), mapOf(1 to 80, 2 to 5))
        assertEquals(listOf(Finding(FindingCode.MisfireCylinder, Verdict.Fault, listOf(1f, 80f))), found)
    }

    @Test
    fun counterResetStillCountsMisfires() {
        assertEquals(listOf(Finding(FindingCode.MisfireCylinder, Verdict.Attention, listOf(1f, 12f))), misfires(mapOf(1 to 30), mapOf(1 to 12)))
    }

    @Test
    fun noDataIsNotReportedAsHealthy() {
        val result = driveTest(DriveTestKind.Oxygen).analyze(TestInput(listOf(emptyList(), emptyList())))
        assertEquals(Verdict.Attention, result.maxOf { it.verdict })
    }
}
