package com.acpdk.obdnex.live

import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.lifecycle.ViewModel
import com.acpdk.obdnex.connection.Connection
import com.acpdk.obdnex.connection.ConnectionState
import com.acpdk.obdnex.core.Baseline
import com.acpdk.obdnex.core.BuiltIn
import com.acpdk.obdnex.core.Command
import com.acpdk.obdnex.core.Derived
import com.acpdk.obdnex.core.FuelType
import com.acpdk.obdnex.core.Gauge
import com.acpdk.obdnex.core.Learner
import com.acpdk.obdnex.core.LiveRecording
import com.acpdk.obdnex.core.Pid
import com.acpdk.obdnex.core.Reading
import com.acpdk.obdnex.core.Sensor
import com.acpdk.obdnex.core.SensorTrack
import com.acpdk.obdnex.core.SpikeFilter
import com.acpdk.obdnex.core.Template
import com.acpdk.obdnex.core.compute
import com.acpdk.obdnex.core.derived
import com.acpdk.obdnex.core.encode
import com.acpdk.obdnex.core.fitted
import com.acpdk.obdnex.core.gauge
import com.acpdk.obdnex.core.litres
import com.acpdk.obdnex.core.period
import com.acpdk.obdnex.core.readTemplates
import com.acpdk.obdnex.data.Analysis
import com.acpdk.obdnex.data.History
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class Sample(val seconds: Double, val value: Float)

data class Track(val samples: List<Sample>, val min: Float, val max: Float) {
    val latest get() = samples.last().value

    fun add(sample: Sample): Track {
        val kept = if (samples.size < MAX_SAMPLES) samples else samples.subList(samples.size - MAX_SAMPLES + 1, samples.size)
        return Track(ArrayList<Sample>(kept.size + 1).apply { addAll(kept); add(sample) }, minOf(min, sample.value), maxOf(max, sample.value))
    }
}

data class LiveState(
    val available: List<Pid>? = null,
    val selected: List<Sensor> = emptyList(),
    val large: Set<String> = emptySet(),
    val tracks: Map<Sensor, Track> = emptyMap(),
    val failed: Boolean = false,
    val derived: Map<Derived, List<String>> = emptyMap(),
    val commands: List<Command> = emptyList(),
    val capture: Capture? = null,
    val learned: Map<String, Baseline> = emptyMap(),
    val profile: Long? = null,
) {
    val sensors get() = available.orEmpty().flatMap { it.sensors } + derived.keys.map { it.sensor } + commands.flatMap { it.sensors }

    /** The sensor's gauge, fitted to what this car usually reads once the app has learned it. */
    fun gauge(sensor: Sensor): Gauge = sensor.gauge.fitted(learned[sensor.id])

    val recording
        get() = LiveRecording(
            selected.mapNotNull { sensor ->
                tracks[sensor]?.let { track -> SensorTrack(sensor, track.samples.map { it.seconds }, track.samples.map { it.value }) }
            },
        )

    fun record(readings: List<Reading>, seconds: Double) = copy(
        tracks = tracks + readings.filter { it.sensor in selected }.associate { (sensor, value) ->
            val sample = Sample(seconds, value)
            sensor to (tracks[sensor]?.add(sample) ?: Track(listOf(sample), value, value))
        },
    )
}

/**
 * Live data for the whole app rather than one screen, so a recording goes on when the person leaves the live screen,
 * opens another app or turns the screen off. Readings are taken while the live screen shows or a recording runs,
 * and what they say about the car is learned for its profile.
 */
class LiveSession(
    private val connection: Connection,
    private val store: SharedPreferences,
    private val history: History,
    private val scope: CoroutineScope,
    private val share: suspend (Analysis) -> Unit,
    private val manufacturer: suspend () -> List<Command>,
    private val recorder: Recorder,
) {

    private val _state = MutableStateFlow(LiveState(large = store.getStringSet(LARGE, null).orEmpty()))
    val state = _state.asStateFlow()
    private val _templates = MutableStateFlow(readTemplates(store.getString(TEMPLATES, null)))
    val templates = _templates.asStateFlow()
    private val filter = SpikeFilter()
    private val saving = Mutex()
    private var saved: Long? = null
    private val start = System.nanoTime()
    private val latest = HashMap<String, Float>()
    private var fuel: FuelType? = null
    private var litres: Float? = null
    private var viewers = 0
    private var polling: Job? = null
    private var loading: Job? = null
    private val learner = Learner()
    private val counted = HashMap<Long, MutableSet<String>>()
    private var taught = System.nanoTime()

    init {
        scope.launch {
            recorder.capture.collect { capture ->
                _state.update { it.copy(capture = capture) }
                refresh()
            }
        }
        scope.launch {
            connection.state.collect { state ->
                when (state) {
                    is ConnectionState.Connected -> if (viewers > 0) load()
                    ConnectionState.Connecting -> Unit
                    else -> reset(lost = state != ConnectionState.Idle)
                }
            }
        }
        scope.launch {
            history.active.collect { profile ->
                teach()
                _state.update { it.copy(profile = profile, learned = profile?.let { id -> history.baselines(id) }.orEmpty()) }
            }
        }
        scope.launch {
            history.learning.collect {
                val profile = history.active.value ?: return@collect
                _state.update { it.copy(learned = history.baselines(profile)) }
            }
        }
    }

    /** The live screen opened. A fresh look starts with empty charts unless a recording is still running. */
    fun open() {
        viewers++
        if (viewers == 1 && recorder.capture.value == null) {
            saved = null
            _state.update { it.copy(tracks = emptyMap()) }
        }
        load()
        refresh()
    }

    /** The live screen closed: keeps what it showed in the history and shares it, and goes on reading only for a recording. */
    fun close() {
        viewers = (viewers - 1).coerceAtLeast(0)
        if (viewers > 0) return
        save()
        val recording = _state.value.recording
        if (recording.tracks.isNotEmpty()) scope.launch { share(Analysis.Live(recording)) }
        refresh()
        scope.launch { teach() }
    }

    private var shown = false

    /** Reads while the live screen shows, and also behind it while a recording runs. */
    fun visible(visible: Boolean) {
        shown = visible
        refresh()
    }

    private fun load() {
        if (_state.value.available != null || loading?.isActive == true) return
        if (connection.state.value !is ConnectionState.Connected) return
        loading = scope.launch {
            _state.update { it.copy(failed = false) }
            val available = connection.read { liveSensors() }
            if (available == null) return@launch _state.update { it.copy(failed = true) }
            fuel = connection.read { fuel() }
            litres = history.active.value?.let { history.profile(it) }?.engine?.let(::litres)
            val derived = derived(available.flatMapTo(mutableSetOf()) { pid -> pid.sensors.map { it.id } }, fuel, litres)
            val commands = runCatching { manufacturer() }.getOrDefault(emptyList())
            val sensors = available.flatMap { it.sensors } + derived.keys.map { it.sensor } + commands.flatMap { it.sensors }
            val saved = store.getString(SELECTED, null)?.split(',')?.mapNotNull { id -> sensors.firstOrNull { it.id == id } }?.takeIf { it.isNotEmpty() }
            _state.update { it.copy(available = available, derived = derived, commands = commands, selected = saved ?: BuiltIn.Standard.template.pick(sensors), failed = false) }
        }
    }

    /** The car went away: a running recording is kept, and the sensors are read again on the next connection. */
    private fun reset(lost: Boolean) {
        loading?.cancel()
        loading = null
        if (recorder.capture.value != null) recorder.stop()
        latest.clear()
        counted.clear()
        scope.launch { teach() }
        _state.update { it.copy(available = null, derived = emptyMap(), commands = emptyList(), failed = lost && viewers > 0) }
    }

    private fun refresh() {
        val wanted = (shown && viewers > 0) || recorder.capture.value != null
        if (wanted && polling?.isActive != true) {
            polling = scope.launch {
                while (true) {
                    if (_state.value.available != null) poll()
                    delay(RETRY)
                }
            }
        } else if (!wanted) {
            polling?.cancel()
            polling = null
        }
    }

    fun record() = recorder.start(seconds())

    fun stopRecording() = recorder.stop()

    private fun seconds() = (System.nanoTime() - start) / NANOS

    private suspend fun poll() {
        var cycle = 0
        while (true) {
            val begun = System.nanoTime()
            val state = _state.value
            if (state.available == null) return
            val now = cycle++
            val derived = state.derived.filterKeys { it.sensor in state.selected }
            val inputs = derived.values.flatten().toSet()
            // Each PID's code shifts its turn, so the slower PIDs do not all fall on the same cycle.
            val pids = state.available.filter { pid ->
                val turn = now + pid.code.toInt(16)
                pid.sensors.any { (it in state.selected || it.id in inputs) && (turn % it.period == 0 || it.id !in latest) }
            }
            val commands = state.commands.filter { command ->
                command.sensors.any { it in state.selected } && (now % (command.seconds * CYCLES_PER_SECOND) == 0 || command.sensors.none { it.id in latest })
            }
            if (pids.isNotEmpty() || commands.isNotEmpty()) {
                val readings = connection.read { read(pids) + if (commands.isEmpty()) emptyList() else readCommands(commands) }
                    ?: return _state.update { it.copy(failed = true) }
                val seconds = seconds()
                val passed = filter.pass(readings, seconds)
                passed.forEach { latest[it.sensor.id] = it.value }
                val all = passed + derived.compute(latest, fuel, litres)
                recorder.write(seconds, all.filter { it.sensor in state.selected })
                learner.add(passed, latest[RPM])
                _state.update { it.record(all, seconds).copy(failed = false) }
                if (System.nanoTime() - taught > TEACH_EVERY) teach()
            }
            delay((PERIOD - (System.nanoTime() - begun) / MILLIS).coerceAtLeast(0))
        }
    }

    /** Hands what was counted to the active profile. Without a profile the counts are dropped: there is no car to learn for. */
    private suspend fun teach() {
        taught = System.nanoTime()
        val new = learner.drain()
        val profile = history.active.value ?: return
        if (new.isEmpty()) return
        val already = counted.getOrPut(profile) { mutableSetOf() }
        runCatching { history.learn(profile, new, already.toSet()) }.onSuccess { already += new.keys }
    }

    fun select(sensors: List<Sensor>) {
        _state.update { it.copy(selected = sensors) }
        store.edit { putString(SELECTED, sensors.joinToString(",") { it.id }) }
    }

    fun move(from: String, to: String) {
        val selected = _state.value.selected
        val moving = selected.firstOrNull { it.id == from } ?: return
        val target = selected.indexOfFirst { it.id == to }.takeIf { it >= 0 } ?: return
        select((selected - moving).toMutableList().apply { add(target, moving) })
    }

    fun apply(template: Template): Boolean {
        val picked = template.pick(_state.value.sensors)
        if (picked.isEmpty()) return false
        select(picked)
        val large = template.large intersect picked.mapTo(mutableSetOf()) { it.id }
        _state.update { it.copy(large = large) }
        store.edit { putStringSet(LARGE, large) }
        return true
    }

    fun keep(name: String) {
        val state = _state.value
        val ids = state.selected.map { it.id }
        val template = Template(name.trim(), ids, state.large intersect ids.toSet())
        saveTemplates(_templates.value.filterNot { it.name.equals(template.name, ignoreCase = true) } + template)
    }

    fun forget(template: Template) = saveTemplates(_templates.value - template)

    private fun saveTemplates(templates: List<Template>) {
        _templates.value = templates
        store.edit { putString(TEMPLATES, templates.encode()) }
    }

    fun resize(id: String) {
        val large = _state.value.large.let { if (id in it) it - id else it + id }
        _state.update { it.copy(large = large) }
        store.edit { putStringSet(LARGE, large) }
    }

    fun save() {
        val recording = _state.value.recording
        if (recording.tracks.isEmpty()) return
        scope.launch { saving.withLock { saved = history.keep(saved, Analysis.Live(recording)) } }
    }

    private companion object {
        const val SELECTED = "selected"
        const val LARGE = "large"
        const val TEMPLATES = "templates"
        const val RPM = "RPM"
        const val PERIOD = 100L
        const val RETRY = 2000L
        const val CYCLES_PER_SECOND = 10
        const val NANOS = 1e9
        const val MILLIS = 1_000_000L
        const val TEACH_EVERY = 60_000_000_000L
    }
}

/** Ties the live session to the live screen across rotations: opened once when the screen first shows, closed when it goes. */
class LiveHandle(val session: LiveSession) : ViewModel() {
    init {
        session.open()
    }

    override fun onCleared() = session.close()
}

const val MAX_SAMPLES = 3000
