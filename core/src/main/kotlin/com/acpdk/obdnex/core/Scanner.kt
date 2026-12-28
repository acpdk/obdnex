package com.acpdk.obdnex.core

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

enum class Verdict { Good, Attention, Fault }

fun verdict(status: EngineStatus?, codes: List<TroubleCode>, battery: Float?) = when {
    status?.engineLight == true || codes.any { it.kind != CodeKind.Pending } -> Verdict.Fault
    codes.isNotEmpty() || status?.monitors.orEmpty().any { !it.complete } -> Verdict.Attention
    battery != null && battery < LOW_BATTERY -> Verdict.Attention
    else -> Verdict.Good
}

private const val LOW_BATTERY = 12f

@Serializable
data class QuickScan(val status: EngineStatus?, val codes: List<TroubleCode>, val battery: Float?) {
    val verdict get() = verdict(status, codes, battery)
}

@Serializable
data class FullScan(
    val status: EngineStatus?,
    val codes: List<TroubleCode>,
    val tests: List<MonitorTest>,
    val battery: Float?,
    val info: VehicleInfo,
) {
    val verdict get() = verdict(status, codes, battery)
}

@Serializable
data class VehicleInfo(
    val vin: String?,
    val calibration: String?,
    val calibrationCheck: String?,
    val controlModule: String?,
    val fuel: FuelType?,
    val protocol: String,
    val adapter: String,
    val modules: List<Module>,
)

@Serializable
data class FreezeFrame(val code: String, val readings: List<Reading>)

class Scanner(transport: ObdTransport, private val catalog: List<Pid> = emptyList()) {

    private val elm = Elm327(transport)
    private val mutex = Mutex()
    private var batch = CAN_BATCH
    private var frameBatch = FRAME_BATCH
    private var direct: Boolean? = null
    /** The header requests go out with between reads, or null while a change is under way and it is not known. */
    private var header: String? = FUNCTIONAL
    private var counted = false

    val protocol get() = elm.protocol
    val chip get() = elm.chip

    suspend fun connect(lastProtocol: Char? = null): Boolean = mutex.withLock {
        batch = CAN_BATCH
        frameBatch = FRAME_BATCH
        direct = null
        header = FUNCTIONAL
        counted = false
        elm.init(lastProtocol)
        val found = answers() || elm.search(::answers)
        if (found) elm.detectProtocol()
        found
    }

    suspend fun quickScan(onProgress: OnProgress = {}) = mutex.withLock {
        functional()
        onProgress(Progress(ScanStep.Status, 0f))
        val status = status()
        val codes = codes(onProgress.within(ScanStep.Codes, QUICK_CODES))
        onProgress(Progress(ScanStep.Vehicle, QUICK_CODES.endInclusive))
        QuickScan(status, codes, voltage()).also { onProgress(Progress(ScanStep.Vehicle, 1f)) }
    }

    suspend fun fullScan(known: List<String> = emptyList(), onProgress: OnProgress = {}) = mutex.withLock {
        functional()
        onProgress(Progress(ScanStep.Status, 0f))
        val status = status()
        val obd = codes(onProgress.within(ScanStep.Codes, FULL_CODES))
        val codes = (obd + moduleCodes(known, onProgress.within(ScanStep.Modules, FULL_MODULES))).distinctBy { it.code to it.module?.id }
        val tests = monitorTests(onProgress.within(ScanStep.Tests, FULL_TESTS))
        onProgress(Progress(ScanStep.Vehicle, FULL_TESTS.endInclusive))
        FullScan(status, codes, tests, voltage(), info()).also { onProgress(Progress(ScanStep.Vehicle, 1f)) }
    }

    suspend fun vehicleInfo() = mutex.withLock {
        functional()
        info()
    }

    suspend fun vin() = mutex.withLock {
        functional()
        text("02")
    }

    suspend fun battery() = mutex.withLock { voltage() }

    suspend fun fuel() = mutex.withLock {
        functional()
        elm.request("0151").firstOrNull()?.getOrNull(1)?.let(::fuelType)
    }

    suspend fun misfires(): Map<Int, Int>? = mutex.withLock {
        if (!elm.can) return null
        functional()
        val cylinders = supported("06").filter { it in MISFIRE_CYLINDERS }
        if (cylinders.isEmpty()) return null
        cylinders.associate { monitor ->
            val tests = elm.request("06%02X".format(monitor)).flatMap { it.chunked(TEST_RECORD) }.filter { it.size == TEST_RECORD }.map(::monitorTest)
            monitor - FIRST_CYLINDER to (tests.firstOrNull { it.test == CURRENT_CYCLE }?.value?.toInt() ?: 0)
        }
    }

    suspend fun liveSensors() = mutex.withLock {
        functional()
        supportedPids()
    }

    suspend fun read(pids: List<Pid>): List<Reading> = mutex.withLock {
        engineOnly()
        pids.chunked(if (elm.can) batch else 1).flatMap { chunk ->
            val readings = query(chunk)
            val missing = chunk.filter { pid -> readings.none { it.sensor in pid.sensors } }
            if (chunk.size == 1 || missing.isEmpty()) return@flatMap readings
            readings + missing.flatMap { query(listOf(it)) }.also { if (it.isNotEmpty()) batch = 1 }
        }
    }

    suspend fun freezeFrames(): List<FreezeFrame> = mutex.withLock {
        functional()
        val pids = supportedPids()
        buildList {
            for (frame in 0 until MAX_FRAMES) {
                val number = "%02X".format(frame)
                val code = elm.request("0202$number").firstOrNull()?.drop(2)?.takeIf { it.size >= 2 }?.let { troubleCode(it[0], it[1]) } ?: break
                if (any { it.code == code }) break
                val stored = supported("02", number).takeIf { it.isNotEmpty() }
                add(FreezeFrame(code, frameReadings(pids.filter { stored == null || it.code.toInt(16) in stored }, number)))
            }
        }
    }

    /** A frame's readings, asked [FRAME_BATCH] PIDs at a time on CAN, and one by one once the car answers only the first. */
    private suspend fun frameReadings(pids: List<Pid>, number: String): List<Reading> =
        pids.chunked(if (elm.can) frameBatch else 1).flatMap { chunk ->
            val readings = frameQuery(chunk, number)
            val missing = chunk.filter { pid -> readings.none { it.sensor in pid.sensors } }
            if (chunk.size == 1 || missing.isEmpty()) return@flatMap readings
            readings + missing.flatMap { frameQuery(listOf(it), number) }.also { if (it.isNotEmpty()) frameBatch = 1 }
        }

    private suspend fun frameQuery(pids: List<Pid>, number: String): List<Reading> =
        elm.request("02" + pids.joinToString("") { it.code + number })
            .map { readings(it, pids, number.toInt(16)) }
            .maxByOrNull { it.size }
            .orEmpty()
            .distinctBy { it.sensor }

    suspend fun clearCodes(modules: List<Module> = emptyList()): List<ClearReply> = mutex.withLock {
        functional()
        val obd = if (elm.can) {
            headed { elm.frames("04") }.mapNotNull { (id, data) -> clearReply(module(id), data, OBD_CLEAR) }
        } else {
            elm.replies("04").mapNotNull { clearReply(null, it, OBD_CLEAR) }
        }
        val answered = obd.mapNotNull { it.module?.id }.toSet()
        obd.ifEmpty { listOf(ClearReply(null, ClearOutcome.Silent)) } + clearModules(modules.filter { it.id !in answered }.distinctBy { it.id })
    }

    suspend fun readCommands(commands: List<Command>): List<Reading> = mutex.withLock {
        if (elm.protocol?.let { it in ELEVEN_BIT } != true) return emptyList()
        var flowing = false
        try {
            commands.groupBy { Triple(it.header, it.reply, it.flow) }.flatMap { (route, group) ->
                val (request, reply, flow) = route
                address(request)
                elm.send("ATCRA$reply")
                if (flow) {
                    flowing = true
                    listOf("ATFCSH$request", "ATFCSD300000", "ATFCSM1").forEach { elm.send(it) }
                }
                group.flatMap { command -> elm.request(command.request).firstOrNull()?.let(command::decode).orEmpty() }
                    .also {
                        if (flow) elm.send("ATFCSM0")
                        flowing = false
                    }
            }
        } finally {
            withContext(NonCancellable) {
                runCatching {
                    set("ATAR")
                    if (flowing) elm.send("ATFCSM0")
                }
            }
        }
    }

    private suspend fun engineOnly() {
        if (elm.protocol?.let { it in ELEVEN_BIT } != true) return
        if (direct == null) {
            address(ENGINE)
            direct = elm.request("0100").isNotEmpty()
            counted = direct == true && elm.request("01001").isNotEmpty()
        }
        address(if (direct == true) ENGINE else FUNCTIONAL)
    }

    private suspend fun functional() = address(FUNCTIONAL)

    /** Points the adapter's requests at [target], whatever the last read left it at. */
    private suspend fun address(target: String) {
        if (header == target) return
        header = null
        set("ATSH$target")
        header = target
    }

    /** Sends a setting, again when it only interrupted a request that was left unfinished: the adapter answers STOPPED and drops it. */
    private suspend fun set(command: String) {
        if ("STOPPED" in elm.send(command)) elm.send(command)
    }

    private suspend fun supportedPids() = supported("01").let { codes -> catalog.filter { it.code.toInt(16) in codes && it.code !in STATUS_PIDS } }

    private suspend fun query(pids: List<Pid>): List<Reading> = elm.request("01" + pids.joinToString("") { it.code } + if (header == ENGINE && counted) "1" else "")
        .map { readings(it, pids) }
        .sortedByDescending { it.size }
        .flatten()
        .distinctBy { it.sensor }

    /** Splits a reply into readings; in a freeze frame reply each PID is followed by its [frame] number. */
    private fun readings(data: List<Int>, pids: List<Pid>, frame: Int? = null): List<Reading> {
        val readings = mutableListOf<Reading>()
        val header = if (frame == null) 1 else 2
        var index = 0
        while (index < data.size) {
            val pid = pids.firstOrNull { it.code.toInt(16) == data[index] }
            if (pid == null && data.drop(index).all { it in PADDING }) break
            val end = index + header + (pid?.bytes ?: 0)
            if (pid == null || end > data.size || (frame != null && data[index + 1] != frame)) return emptyList()
            readings += pid.decode(data.subList(index + header, end))
            index = end
        }
        return readings
    }

    private suspend fun answers() = elm.request("0100").isNotEmpty()

    private suspend fun status() = elm.request("0101").firstOrNull { it.size >= 5 }?.drop(1)?.let(::engineStatus)

    private suspend fun voltage() = elm.send("ATRV").removeSuffix("V").toFloatOrNull()

    private suspend fun codes(onStep: (Float) -> Unit = {}) = CodeKind.entries.flatMapIndexed { index, kind ->
        onStep(index.toFloat() / CodeKind.entries.size)
        if (elm.can) {
            val reply = kind.mode.toInt(16) + Elm327.POSITIVE
            headed { elm.frames(kind.mode) }
                .filterValues { it.firstOrNull() == reply }
                .flatMap { (id, data) -> troubleCodes(data.drop(1)).map { TroubleCode(it, kind, module(id)) } }
        } else {
            elm.request(kind.mode).flatMap(::troubleCodes).map { TroubleCode(it, kind) }
        }
    }.distinct()

    private suspend fun moduleCodes(known: List<String>, onStep: (Float) -> Unit): List<TroubleCode> {
        val extended = elm.protocol == '7' || elm.protocol == '9'
        if (!extended && elm.protocol != '6' && elm.protocol != '8') return emptyList()
        try {
            (if (extended) EXTENDED_SETUP else STANDARD_SETUP).forEach { elm.send(it) }
            val requests = when {
                extended -> EXTENDED_REQUESTS
                known.isEmpty() -> MODULE_REQUESTS
                else -> (known + ENGINE_REQUESTS).distinct()
            }
            val found = requests.mapIndexedNotNull { index, request ->
                onStep(index.toFloat() / requests.size)
                elm.send("ATSH$request")
                elm.frames("3E00").entries.firstOrNull { it.value.firstOrNull() in PRESENT }?.let { request to it.key }
            }.distinctBy { it.second }
            return found.flatMap { (request, response) ->
                elm.send("ATSH$request")
                val paired = extended || response == "%03X".format(request.toInt(16) + RESPONSE_OFFSET)
                if (!paired) listOf("ATFCSH$request", "ATFCSD300000", "ATFCSM1").forEach { elm.send(it) }
                val reply = elm.frames("19020D")[response].orEmpty()
                if (!paired) elm.send("ATFCSM0")
                if (reply.take(2) == listOf(0x59, 0x02)) moduleCodes(reply, module(response).copy(request = request)) else emptyList()
            }
        } finally {
            withContext(NonCancellable) { runCatching { elm.init(elm.protocol) } }
        }
    }

    private suspend fun clearModules(modules: List<Module>): List<ClearReply> {
        val extended = elm.protocol == '7' || elm.protocol == '9'
        val targets = modules.filter { it.request != null && it.id.length == (if (extended) EXTENDED_ID else STANDARD_ID) }
        if (targets.isEmpty() || !elm.can) return emptyList()
        try {
            (if (extended) EXTENDED_SETUP else STANDARD_SETUP).forEach { elm.send(it) }
            elm.send(CLEAR_TIMEOUT)
            return targets.mapNotNull { module ->
                val request = module.request ?: return@mapNotNull null
                elm.send("ATSH$request")
                val paired = extended || module.id == "%03X".format(request.toInt(16) + RESPONSE_OFFSET)
                if (!paired) listOf("ATFCSH$request", "ATFCSD300000", "ATFCSM1").forEach { elm.send(it) }
                val reply = elm.frames("14FFFFFF")[module.id].orEmpty()
                if (!paired) elm.send("ATFCSM0")
                clearReply(module, reply, UDS_CLEAR) ?: ClearReply(module, ClearOutcome.Silent)
            }
        } finally {
            withContext(NonCancellable) { runCatching { elm.init(elm.protocol) } }
        }
    }

    private suspend fun monitorTests(onStep: (Float) -> Unit): List<MonitorTest> {
        if (!elm.can) return emptyList()
        val monitors = supported("06").toList()
        return monitors.flatMapIndexed { index, monitor ->
            onStep(index.toFloat() / monitors.size)
            elm.request("06%02X".format(monitor)).flatMap { reply ->
                reply.chunked(TEST_RECORD).filter { it.size == TEST_RECORD }.map(::monitorTest)
            }
        }
    }

    private suspend fun info() = VehicleInfo(
        vin = text("02"),
        calibration = text("04"),
        calibrationCheck = elm.request("0906").firstOrNull()?.drop(2)?.takeIf { it.isNotEmpty() }?.joinToString("") { "%02X".format(it) },
        controlModule = text("0A"),
        fuel = elm.request("0151").firstOrNull()?.getOrNull(1)?.let(::fuelType),
        protocol = elm.send("ATDP").removePrefix("AUTO, "),
        adapter = elm.chip ?: elm.send("ATI"),
        modules = if (elm.can) headed { elm.frames("0100") }.keys.sorted().map(::module) else emptyList(),
    )

    private suspend fun text(id: String): String? {
        val messages = elm.request("09$id").map { it.drop(2) }
        val parts = if (elm.can) messages else listOf(messages.flatten())
        val size = if (id == CALIBRATION_INFO) CALIBRATION_LENGTH else Int.MAX_VALUE
        return parts.map { bytes -> bytes.chunked(size).map(::printable).filter { it.isNotEmpty() }.joinToString(", ") }
            .filter { it.isNotEmpty() }
            .maxByOrNull { if (id == VIN_INFO) (if (it.length == VIN_LENGTH) 1 else 0) else 0 }
    }

    private fun printable(bytes: List<Int>) = bytes.filter { it in PRINTABLE }.joinToString("") { it.toChar().toString() }.trim()

    /** The PIDs a mode supports; [frame] names the freeze frame in mode 02. */
    private suspend fun supported(mode: String, frame: String = ""): Set<Int> {
        val codes = mutableSetOf<Int>()
        for (range in 0..LAST_RANGE step RANGE) {
            val mask = elm.request(mode + "%02X".format(range) + frame).fold(0L) { all, message ->
                all or message.drop(1 + frame.length / 2).take(4).fold(0L) { bits, byte -> (bits shl 8) or byte.toLong() }
            }
            (1..RANGE).filter { (mask shr (RANGE - it)) and 1L == 1L }.mapTo(codes) { range + it }
            if (range + RANGE !in codes) break
        }
        return codes.filterTo(mutableSetOf()) { it % RANGE != 0 }
    }

    private suspend fun <T> headed(block: suspend () -> T): T {
        elm.send("ATH1")
        try {
            return block()
        } finally {
            withContext(NonCancellable) { runCatching { elm.send("ATH0") } }
        }
    }

    private companion object {
        val QUICK_CODES = 0.1f..0.9f
        val FULL_CODES = 0.05f..0.2f
        val FULL_MODULES = 0.2f..0.8f
        val FULL_TESTS = 0.8f..0.9f
        const val MAX_FRAMES = 4
        const val RESPONSE_OFFSET = 8
        const val STANDARD_ID = 3
        const val EXTENDED_ID = 8
        const val CLEAR_TIMEOUT = "ATSTFF"
        const val VIN_INFO = "02"
        const val VIN_LENGTH = 17
        const val CALIBRATION_INFO = "04"
        const val CALIBRATION_LENGTH = 16
        const val CAN_BATCH = 6
        const val FRAME_BATCH = 3
        const val ENGINE = "7E0"
        const val FUNCTIONAL = "7DF"
        const val ELEVEN_BIT = "68"
        val PADDING = setOf(0x00, 0x55, 0xAA, 0xCC)
        const val RANGE = 0x20
        const val LAST_RANGE = 0xE0
        const val TEST_RECORD = 9
        const val FIRST_CYLINDER = 0xA1
        const val CURRENT_CYCLE = 0x0C
        val MISFIRE_CYLINDERS = 0xA2..0xAD
        val PRINTABLE = 32..126
        val STATUS_PIDS = setOf("01", "02")
        val PRESENT = setOf(0x7E, 0x7F)
        val STANDARD_SETUP = listOf("ATH1", "ATCF700", "ATCM700", "ATAT0", "ATST10")
        val EXTENDED_SETUP = listOf("ATH1", "ATCP18", "ATCF18DAF100", "ATCM1FFFFF00", "ATAT0", "ATST10")
        val ENGINE_REQUESTS = (0x7E0..0x7E7).map { "%03X".format(it) }
        val EXTENDED_REQUESTS = (0x00..0xFF).filter { it != TESTER }.map { "DA%02XF1".format(it) }
        const val TESTER = 0xF1
        val MODULE_REQUESTS = (0x700..0x7FF).filter { it != 0x7DF && it !in 0x7E8..0x7EF }.map { "%03X".format(it) }
    }
}
