package com.acpdk.obdnex.core

import kotlin.test.Test
import kotlin.test.assertEquals

class ReadinessTest {

    @Test
    fun readsSparkMonitors() {
        val status = engineStatus(listOf(0x81, 0x07, 0x65, 0x04))
        assertEquals(true, status.engineLight)
        assertEquals(1, status.codeCount)
        assertEquals(false, status.diesel)
        assertEquals(
            listOf(
                MonitorStatus(Monitor.Misfire, true),
                MonitorStatus(Monitor.FuelSystem, true),
                MonitorStatus(Monitor.Components, true),
                MonitorStatus(Monitor.Catalyst, true),
                MonitorStatus(Monitor.EvaporativeSystem, false),
                MonitorStatus(Monitor.OxygenSensor, true),
                MonitorStatus(Monitor.OxygenSensorHeater, true),
            ),
            status.monitors,
        )
    }

    @Test
    fun readsCompressionMonitors() {
        val status = engineStatus(listOf(0x00, 0x08, 0x40, 0x40))
        assertEquals(true, status.diesel)
        assertEquals(listOf(MonitorStatus(Monitor.ParticulateFilter, false)), status.monitors)
    }

    @Test
    fun verdictFollowsTheWorstFinding() {
        val ready = engineStatus(listOf(0x00, 0x07, 0x00, 0x00))
        assertEquals(Verdict.Good, QuickScan(ready, emptyList(), 12.6f).verdict)
        assertEquals(Verdict.Attention, QuickScan(ready, listOf(TroubleCode("P0420", CodeKind.Pending)), 12.6f).verdict)
        assertEquals(Verdict.Attention, QuickScan(ready, emptyList(), 11.2f).verdict)
        assertEquals(Verdict.Fault, QuickScan(ready, listOf(TroubleCode("P0420", CodeKind.Stored)), 12.6f).verdict)
    }
}
