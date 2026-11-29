package com.acpdk.obdnex.core

import kotlin.test.Test
import kotlin.test.assertEquals

class GaugeTest {

    private fun sensor(id: String, unit: String, bits: Int = 8, mul: Float = 1f, div: Float = 1f, add: Float = 0f) =
        Sensor(pid = "00", bytes = bits / 8, id = id, name = id, unit = unit, bits = bits, mul = mul, div = div, add = add)

    @Test
    fun knownSensorsGetTheirOwnGauge() {
        assertEquals(GaugeKind.Dial, sensor("RPM", "rpm", 16, div = 4f).gauge.kind)
        assertEquals(GaugeKind.Center, sensor("SHRTFT2", "%", mul = 100f, div = 128f, add = -100f).gauge.kind)
        assertEquals(GaugeKind.Bar, sensor("O2S12", "V", div = 200f).gauge.kind)
    }

    @Test
    fun otherSensorsFollowTheirUnitAndRange() {
        assertEquals(Gauge(GaugeKind.Bar, -40f, 150f), sensor("FRT_X", "°C", add = -40f).gauge)
        assertEquals(GaugeKind.Value, sensor("RUNTM", "s", 16).gauge.kind)
        assertEquals(Gauge(GaugeKind.Bar, 0f, 8f), sensor("O2S11_VOLT", "V", 16, mul = 8f, div = 65535f).gauge)
    }

    @Test
    fun levelsWarnAboveLimitsAndBelowLow() {
        val battery = sensor(BATTERY, "V").gauge
        assertEquals(Level.Warn, battery.level(11.5f))
        assertEquals(Level.Normal, battery.level(13.8f))
        assertEquals(Level.Danger, battery.level(16f))
        assertEquals(Level.Danger, sensor("LONGFT1", "%").gauge.level(-22f))
    }

    @Test
    fun templatesRoundTripAndSkipMissingSensors() {
        val saved = listOf(Template("Mine", listOf("RPM", "NOPE"))).encode()
        val rpm = sensor("RPM", "rpm", 16, div = 4f)
        assertEquals(listOf(rpm), readTemplates(saved).single().pick(listOf(rpm)))
        assertEquals(emptyList(), readTemplates("not json"))
    }
}
