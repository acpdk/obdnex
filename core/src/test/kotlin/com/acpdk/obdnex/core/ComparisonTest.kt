package com.acpdk.obdnex.core

import kotlin.test.Test
import kotlin.test.assertEquals

class ComparisonTest {

    @Test
    fun findsNewClearedAndKeptCodesAndMonitorChanges() {
        val before = listOf(TroubleCode("P0301", CodeKind.Stored), TroubleCode("P0420", CodeKind.Stored))
        val after = listOf(TroubleCode("P0420", CodeKind.Stored), TroubleCode("P0171", CodeKind.Pending))
        val ready = EngineStatus(false, 0, false, listOf(MonitorStatus(Monitor.Catalyst, true)))
        val reset = EngineStatus(false, 0, false, listOf(MonitorStatus(Monitor.Catalyst, false)))
        assertEquals(
            Comparison(listOf("P0171"), listOf("P0301"), listOf("P0420"), listOf(MonitorChange(Monitor.Catalyst, true, false))),
            compare(before, ready, after, reset),
        )
    }
}
