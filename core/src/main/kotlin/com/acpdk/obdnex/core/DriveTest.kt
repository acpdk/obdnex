package com.acpdk.obdnex.core

import kotlin.math.abs
import kotlinx.serialization.Serializable

enum class DriveTestKind { FuelTrim, Oxygen, Thermostat, AirFlow, Charging, Misfire }

enum class Prompt { WarmUp, Idle, Hold2500, DriveSteady, FullThrottle, EngineOff, StartEngine, LoadsOn, DriveNormally }

enum class FindingCode {
    EngineNotWarm, NotMeasured,
    TrimsNormal, VacuumLeak, RunsLean, RunsRich,
    FrontSensorOk, FrontSensorSlow, FrontSensorDead, CatalystOk, CatalystWeak, CatalystWorn,
    WarmUpOk, WarmUpSlow, NeverWarm, NotColdStart, CoolantSteady, CoolantDrops, Overheating,
    AirFlowOk, AirFlowLow, AirFlowHigh,
    RestOk, RestLow, RestFlat, CrankOk, CrankWeak, ChargingOk, ChargingLow, ChargingHigh, LoadedOk, LoadedLow,
    MisfireNone, MisfireCylinder, MisfireNotReported,
}

@Serializable
data class Finding(val code: FindingCode, val verdict: Verdict, val values: List<Float> = emptyList())

@Serializable
data class DriveTestResult(val kind: DriveTestKind, val findings: List<Finding>, val recording: LiveRecording) {
    val verdict get() = findings.maxOfOrNull { it.verdict } ?: Verdict.Good
}

data class TestSample(val seconds: Double, val values: Map<String, Float>) {
    operator fun get(id: String) = values[id]
}

class Step(
    val prompt: Prompt,
    val seconds: Double,
    val manual: Boolean = false,
    val until: ((TestSample) -> Boolean)? = null,
    val holds: (TestSample) -> Boolean = { true },
)

class TestInput(val steps: List<List<TestSample>>, val misfiresBefore: Map<Int, Int>? = null, val misfiresAfter: Map<Int, Int>? = null, val liters: Float? = null)

class DriveTest(val kind: DriveTestKind, val sensors: Set<String>, val steps: List<Step>, private val analysis: (TestInput) -> List<Finding>) {
    fun analyze(input: TestInput) = analysis(input).ifEmpty { listOf(Finding(FindingCode.NotMeasured, Verdict.Attention)) }
}

const val BATTERY = "BATTERY"
private const val RPM = "RPM"
private const val SPEED = "VSS"
private const val COOLANT = "ECT"

class DriveTestRun(private val test: DriveTest) {

    val recorded = test.steps.map { mutableListOf<TestSample>() }
    var step = 0
        private set
    var confirmed = false
        private set
    private var since: Double? = null
    private var good: Double? = null
    private var started: Double? = null

    val done get() = step >= test.steps.size
    val current get() = test.steps.getOrNull(step)

    val progress: Float?
        get() {
            val current = current ?: return 1f
            if (current.until != null) return null
            val elapsed = since?.let { (recorded[step].lastOrNull()?.seconds ?: it) - it } ?: 0.0
            return (elapsed / current.seconds).toFloat().coerceIn(0f, 1f)
        }

    fun confirm() {
        confirmed = true
    }

    fun feed(sample: TestSample) {
        val current = current ?: return
        if (current.manual && !confirmed) return
        val samples = recorded[step]
        val until = current.until
        if (until != null) {
            val begin = started ?: sample.seconds.also { started = it }
            samples += sample
            if (until(sample) || sample.seconds - begin >= current.seconds) next()
            return
        }
        if (!current.holds(sample)) {
            if (good?.let { sample.seconds - it <= GRACE } == true) return
            since = null
            good = null
            samples.clear()
            return
        }
        val begin = since ?: sample.seconds.also { since = it }
        good = sample.seconds
        samples += sample
        if (sample.seconds - begin >= current.seconds) next()
    }

    private fun next() {
        step++
        since = null
        good = null
        started = null
        confirmed = false
    }
}

fun recording(samples: List<TestSample>, sensors: Map<String, Sensor>) = LiveRecording(
    samples.flatMap { it.values.keys }.distinct().mapNotNull { id ->
        val sensor = sensors[id] ?: return@mapNotNull null
        val points = samples.mapNotNull { sample -> sample[id]?.let { sample.seconds to it } }
        SensorTrack(sensor, points.map { it.first }, points.map { it.second })
    },
)

val BATTERY_SENSOR = Sensor(pid = "", bytes = 0, id = BATTERY, name = "Battery voltage", unit = "V", div = 10f)

private val warm = { sample: TestSample -> (sample[COOLANT] ?: 0f) >= WARM }
private val stopped = { sample: TestSample -> (sample[SPEED] ?: 0f) < STOPPED }
private val running = { sample: TestSample -> (sample[RPM] ?: 0f) > RUNNING }

private fun warmUp() = Step(Prompt.WarmUp, WARM_UP_LIMIT, until = warm)

private fun idle() = Step(Prompt.Idle, IDLE_SECONDS) { it[RPM]?.let { rpm -> rpm in RUNNING..IDLE_MAX } == true && stopped(it) }

private fun hold2500(seconds: Double) = Step(Prompt.Hold2500, seconds) { it[RPM]?.let { rpm -> rpm in HOLD_LOW..HOLD_HIGH } == true && stopped(it) }

private fun List<TestSample>.average(id: String) = mapNotNull { it[id] }.takeIf { it.isNotEmpty() }?.average()?.toFloat()

private fun notWarm(input: TestInput) = listOfNotNull(
    Finding(FindingCode.EngineNotWarm, Verdict.Attention).takeIf { input.steps.first().lastOrNull()?.let(warm) != true },
)

val DRIVE_TESTS = listOf(
    DriveTest(DriveTestKind.FuelTrim, setOf(RPM, SPEED, COOLANT, "SHRTFT1", "LONGFT1"), listOf(warmUp(), idle(), hold2500(TRIM_SECONDS))) { input ->
        notWarm(input) + (1..2).mapNotNull { bank ->
            fun total(samples: List<TestSample>) = samples.mapNotNull { sample ->
                val short = sample["SHRTFT$bank"] ?: return@mapNotNull null
                short + (sample["LONGFT$bank"] ?: 0f)
            }.takeIf { it.isNotEmpty() }?.average()?.toFloat()
            val idle = total(input.steps[1]) ?: return@mapNotNull null
            val high = total(input.steps[2]) ?: return@mapNotNull null
            trims(bank, idle, high)
        }
    },
    DriveTest(DriveTestKind.Oxygen, setOf(RPM, SPEED, COOLANT, "O2S11", "O2S12"), listOf(warmUp(), hold2500(OXYGEN_SECONDS))) { input ->
        notWarm(input) + oxygen(input.steps[1])
    },
    DriveTest(
        DriveTestKind.Thermostat,
        setOf(COOLANT, SPEED),
        listOf(Step(Prompt.WarmUp, WARM_UP_LIMIT, until = { (it[COOLANT] ?: 0f) >= HOT }), Step(Prompt.DriveSteady, STEADY_SECONDS) { (it[SPEED] ?: 0f) >= STEADY_SPEED }),
    ) { input -> thermostat(input.steps[0], input.steps[1]) },
    DriveTest(
        DriveTestKind.AirFlow,
        setOf(RPM, COOLANT, "MAF", "MAP", "IAT", "TP"),
        listOf(warmUp(), idle(), Step(Prompt.FullThrottle, FULL_SECONDS) { (it["TP"] ?: 0f) >= FULL_THROTTLE && (it[RPM] ?: 0f) >= FULL_RPM }),
    ) { input -> notWarm(input) + listOfNotNull(airFlow(input.steps[1], input.steps[2], input.liters)) },
    DriveTest(
        DriveTestKind.Charging,
        setOf(BATTERY, RPM),
        listOf(
            Step(Prompt.EngineOff, REST_SECONDS) { !running(it) },
            Step(Prompt.StartEngine, START_LIMIT, until = { running(it) }),
            Step(Prompt.Idle, IDLE_SECONDS, holds = running),
            Step(Prompt.LoadsOn, IDLE_SECONDS, manual = true, holds = running),
        ),
    ) { input -> charging(input.steps) },
    DriveTest(DriveTestKind.Misfire, setOf(RPM), listOf(Step(Prompt.DriveNormally, MISFIRE_SECONDS, holds = running))) { input ->
        misfires(input.misfiresBefore, input.misfiresAfter)
    },
)

fun driveTest(kind: DriveTestKind) = DRIVE_TESTS.first { it.kind == kind }

fun trims(bank: Int, idle: Float, high: Float): Finding {
    val values = listOf(bank.toFloat(), idle, high)
    return when {
        abs(idle) <= TRIM_OK && abs(high) <= TRIM_OK -> Finding(FindingCode.TrimsNormal, Verdict.Good, values)
        idle < -TRIM_OK || high < -TRIM_OK -> Finding(FindingCode.RunsRich, if (minOf(idle, high) < -TRIM_FAULT) Verdict.Fault else Verdict.Attention, values)
        idle - high >= LEAK_GAP -> Finding(FindingCode.VacuumLeak, if (idle > TRIM_FAULT) Verdict.Fault else Verdict.Attention, values)
        else -> Finding(FindingCode.RunsLean, if (maxOf(idle, high) > TRIM_FAULT) Verdict.Fault else Verdict.Attention, values)
    }
}

fun oxygen(samples: List<TestSample>): List<Finding> {
    val front = samples.mapNotNull { it["O2S11"] }
    val rear = samples.mapNotNull { it["O2S12"] }
    val seconds = (samples.lastOrNull()?.seconds ?: 0.0) - (samples.firstOrNull()?.seconds ?: 0.0)
    if (front.size < 2 || seconds <= 0) return emptyList()
    val switches = (front.zipWithNext().count { (a, b) -> (a - SWITCH_POINT) * (b - SWITCH_POINT) < 0 } * PER_TEN_SECONDS / seconds).toFloat()
    val frontFinding = when {
        switches >= SWITCHES_OK -> Finding(FindingCode.FrontSensorOk, Verdict.Good, listOf(switches))
        switches >= SWITCHES_DEAD -> Finding(FindingCode.FrontSensorSlow, Verdict.Attention, listOf(switches))
        else -> Finding(FindingCode.FrontSensorDead, Verdict.Fault, listOf(switches))
    }
    val swing = (rear.maxOrNull() ?: 0f) - (rear.minOrNull() ?: 0f)
    val rearFinding = when {
        rear.isEmpty() -> null
        swing <= CATALYST_OK -> Finding(FindingCode.CatalystOk, Verdict.Good, listOf(swing))
        swing <= CATALYST_WORN -> Finding(FindingCode.CatalystWeak, Verdict.Attention, listOf(swing))
        else -> Finding(FindingCode.CatalystWorn, Verdict.Fault, listOf(swing))
    }
    return listOfNotNull(frontFinding, rearFinding)
}

fun thermostat(warming: List<TestSample>, driving: List<TestSample>): List<Finding> {
    val start = warming.firstOrNull()?.get(COOLANT) ?: return emptyList()
    val reached = warming.lastOrNull()?.let { (it[COOLANT] ?: 0f) >= HOT } == true
    val minutes = ((warming.last().seconds - warming.first().seconds) / SECONDS_PER_MINUTE).toFloat()
    val hottest = (warming + driving).mapNotNull { it[COOLANT] }.max()
    val warmUp = when {
        !reached -> Finding(FindingCode.NeverWarm, Verdict.Fault, listOf(hottest))
        start >= COLD -> Finding(FindingCode.NotColdStart, Verdict.Good, listOf(start))
        minutes > SLOW_WARM_UP -> Finding(FindingCode.WarmUpSlow, Verdict.Attention, listOf(minutes))
        else -> Finding(FindingCode.WarmUpOk, Verdict.Good, listOf(minutes))
    }
    val coolant = driving.mapNotNull { it[COOLANT] }
    val steady = when {
        coolant.isEmpty() -> null
        hottest > OVERHEAT -> Finding(FindingCode.Overheating, Verdict.Fault, listOf(hottest))
        coolant.min() < DRIVE_COOL -> Finding(FindingCode.CoolantDrops, Verdict.Fault, listOf(coolant.min()))
        else -> Finding(FindingCode.CoolantSteady, Verdict.Good, listOf(coolant.min(), coolant.max()))
    }
    return listOfNotNull(warmUp, steady)
}

fun expectedAirFlow(sample: TestSample, liters: Float): Float? {
    val pressure = sample["MAP"] ?: return null
    val rpm = sample[RPM] ?: return null
    val kelvin = (sample["IAT"] ?: STANDARD_AIR) + KELVIN
    val density = pressure * PASCALS / (GAS_CONSTANT * kelvin)
    return density * liters / LITERS_PER_CUBIC_METER * rpm / REVOLUTIONS_PER_INTAKE / SECONDS_PER_MINUTE.toFloat() * VOLUMETRIC_EFFICIENCY * GRAMS
}

fun airFlow(idle: List<TestSample>, load: List<TestSample>, liters: Float?): Finding? {
    if (liters == null || liters <= 0f) return null
    fun ratio(samples: List<TestSample>) = samples.mapNotNull { sample ->
        val measured = sample["MAF"] ?: return@mapNotNull null
        expectedAirFlow(sample, liters)?.takeIf { it > 0f }?.let { measured / it }
    }.takeIf { it.isNotEmpty() }?.average()?.toFloat()
    val atIdle = ratio(idle) ?: return null
    val atLoad = ratio(load) ?: atIdle
    val values = listOf(atIdle * PERCENT, atLoad * PERCENT)
    val worst = listOf(atIdle, atLoad).maxBy { abs(it - 1f) }
    return when {
        worst in AIR_OK_LOW..AIR_OK_HIGH -> Finding(FindingCode.AirFlowOk, Verdict.Good, values)
        worst < AIR_OK_LOW -> Finding(FindingCode.AirFlowLow, if (worst < AIR_FAULT_LOW) Verdict.Fault else Verdict.Attention, values)
        else -> Finding(FindingCode.AirFlowHigh, if (worst > AIR_FAULT_HIGH) Verdict.Fault else Verdict.Attention, values)
    }
}

fun charging(steps: List<List<TestSample>>): List<Finding> {
    fun volts(index: Int) = steps.getOrNull(index).orEmpty().mapNotNull { it[BATTERY] }
    val rest = volts(0).takeIf { it.isNotEmpty() }?.sorted()?.let { it[it.size / 2] }
    val crank = volts(1).minOrNull()
    val idle = volts(2).takeIf { it.isNotEmpty() }?.average()?.toFloat()
    val loaded = volts(3).takeIf { it.isNotEmpty() }?.average()?.toFloat()
    return listOfNotNull(
        rest?.let {
            when {
                it >= REST_OK -> Finding(FindingCode.RestOk, Verdict.Good, listOf(it))
                it >= REST_LOW -> Finding(FindingCode.RestLow, Verdict.Attention, listOf(it))
                else -> Finding(FindingCode.RestFlat, Verdict.Fault, listOf(it))
            }
        },
        crank?.let { Finding(if (it >= CRANK_OK) FindingCode.CrankOk else FindingCode.CrankWeak, if (it >= CRANK_OK) Verdict.Good else if (it >= CRANK_FAULT) Verdict.Attention else Verdict.Fault, listOf(it)) },
        idle?.let {
            when {
                it > CHARGE_HIGH -> Finding(FindingCode.ChargingHigh, Verdict.Fault, listOf(it))
                it >= CHARGE_OK -> Finding(FindingCode.ChargingOk, Verdict.Good, listOf(it))
                else -> Finding(FindingCode.ChargingLow, if (it < CHARGE_FAULT) Verdict.Fault else Verdict.Attention, listOf(it))
            }
        },
        loaded?.let { Finding(if (it >= LOADED_OK) FindingCode.LoadedOk else FindingCode.LoadedLow, if (it >= LOADED_OK) Verdict.Good else if (it >= LOADED_FAULT) Verdict.Attention else Verdict.Fault, listOf(it)) },
    )
}

fun misfires(before: Map<Int, Int>?, after: Map<Int, Int>?): List<Finding> {
    if (before == null || after == null) return listOf(Finding(FindingCode.MisfireNotReported, Verdict.Attention))
    val counted = after.mapValues { (cylinder, count) ->
        val prior = before[cylinder] ?: 0
        if (count >= prior) count - prior else count
    }
        .filterValues { it >= MISFIRE_MIN }
        .toSortedMap()
    if (counted.isEmpty()) return listOf(Finding(FindingCode.MisfireNone, Verdict.Good))
    return counted.map { (cylinder, count) ->
        Finding(FindingCode.MisfireCylinder, if (count >= MISFIRE_FAULT) Verdict.Fault else Verdict.Attention, listOf(cylinder.toFloat(), count.toFloat()))
    }
}

private const val WARM = 70f
private const val GRACE = 3.0
private const val HOT = 80f
private const val COLD = 50f
private const val STOPPED = 3f
private const val RUNNING = 400f
private const val IDLE_MAX = 1100f
private const val HOLD_LOW = 2200f
private const val HOLD_HIGH = 2800f
private const val WARM_UP_LIMIT = 1500.0
private const val IDLE_SECONDS = 15.0
private const val TRIM_SECONDS = 20.0
private const val OXYGEN_SECONDS = 30.0
private const val STEADY_SECONDS = 180.0
private const val STEADY_SPEED = 50f
private const val FULL_SECONDS = 2.0
private const val FULL_THROTTLE = 60f
private const val FULL_RPM = 2500f
private const val REST_SECONDS = 10.0
private const val START_LIMIT = 120.0
private const val MISFIRE_SECONDS = 300.0
private const val TRIM_OK = 10f
private const val TRIM_FAULT = 20f
private const val LEAK_GAP = 5f
private const val SWITCH_POINT = 0.45f
private const val PER_TEN_SECONDS = 10.0
private const val SWITCHES_OK = 4f
private const val SWITCHES_DEAD = 1f
private const val CATALYST_OK = 0.3f
private const val CATALYST_WORN = 0.6f
private const val SECONDS_PER_MINUTE = 60.0
private const val SLOW_WARM_UP = 15f
private const val OVERHEAT = 110f
private const val DRIVE_COOL = 75f
private const val STANDARD_AIR = 20f
private const val KELVIN = 273.15f
private const val PASCALS = 1000f
private const val GAS_CONSTANT = 287.05f
private const val LITERS_PER_CUBIC_METER = 1000f
private const val REVOLUTIONS_PER_INTAKE = 2f
private const val VOLUMETRIC_EFFICIENCY = 0.85f
private const val GRAMS = 1000f
private const val PERCENT = 100f
private const val AIR_OK_LOW = 0.75f
private const val AIR_OK_HIGH = 1.3f
private const val AIR_FAULT_LOW = 0.6f
private const val AIR_FAULT_HIGH = 1.6f
private const val REST_OK = 12.4f
private const val REST_LOW = 12.0f
private const val CRANK_OK = 9.6f
private const val CRANK_FAULT = 8.5f
private const val CHARGE_OK = 13.4f
private const val CHARGE_FAULT = 13.2f
private const val CHARGE_HIGH = 14.9f
private const val LOADED_OK = 13.0f
private const val LOADED_FAULT = 12.6f
private const val MISFIRE_MIN = 10
private const val MISFIRE_FAULT = 50
