package com.acpdk.obdnex.live

import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.acpdk.obdnex.connection.Connection
import com.acpdk.obdnex.core.BuiltIn
import com.acpdk.obdnex.core.Command
import com.acpdk.obdnex.core.Derived
import com.acpdk.obdnex.core.FuelType
import com.acpdk.obdnex.core.compute
import com.acpdk.obdnex.core.derived
import com.acpdk.obdnex.core.litres
import com.acpdk.obdnex.core.LiveRecording
import com.acpdk.obdnex.core.Pid
import com.acpdk.obdnex.core.Reading
import com.acpdk.obdnex.core.Sensor
import com.acpdk.obdnex.core.SensorTrack
import com.acpdk.obdnex.core.SpikeFilter
import com.acpdk.obdnex.core.slow
import com.acpdk.obdnex.core.Template
import com.acpdk.obdnex.core.encode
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
) {
    val sensors get() = available.orEmpty().flatMap { it.sensors } + derived.keys.map { it.sensor } + commands.flatMap { it.sensors }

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

class LiveViewModel(
    private val connection: Connection,
    private val store: SharedPreferences,
    private val history: History,
    private val scope: CoroutineScope,
    private val share: suspend (Analysis) -> Unit,
    private val manufacturer: suspend () -> List<Command>,
    private val recorder: Recorder,
) : ViewModel() {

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
    private var visible = false
    private var polling: Job? = null

    init {
        viewModelScope.launch {
            recorder.capture.collect { capture ->
                _state.update { it.copy(capture = capture) }
                refresh()
            }
        }
        viewModelScope.launch {
            val available = connection.read { liveSensors() }
            if (available == null) return@launch _state.update { it.copy(failed = true) }
            fuel = connection.read { fuel() }
            litres = history.active.value?.let { history.profile(it) }?.engine?.let(::litres)
            val derived = derived(available.flatMapTo(mutableSetOf()) { pid -> pid.sensors.map { it.id } }, fuel, litres)
            val commands = runCatching { manufacturer() }.getOrDefault(emptyList())
            val sensors = available.flatMap { it.sensors } + derived.keys.map { it.sensor } + commands.flatMap { it.sensors }
            val saved = store.getString(SELECTED, null)?.split(',')?.mapNotNull { id -> sensors.firstOrNull { it.id == id } }?.takeIf { it.isNotEmpty() }
            _state.update { it.copy(available = available, derived = derived, commands = commands, selected = saved ?: BuiltIn.Standard.template.pick(sensors)) }
        }
    }

    /** Reads while the screen shows, and also behind it while a recording runs. */
    fun visible(shown: Boolean) {
        visible = shown
        refresh()
    }

    private fun refresh() {
        val wanted = visible || recorder.capture.value != null
        if (wanted && polling?.isActive != true) {
            polling = viewModelScope.launch {
                while (true) {
                    poll()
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
            val now = cycle++
            val everything = now % SLOW_EVERY == 0
            val derived = state.derived.filterKeys { it.sensor in state.selected }
            val inputs = derived.values.flatten().toSet()
            val pids = state.available.orEmpty().filter { pid ->
                pid.sensors.any { (it in state.selected || it.id in inputs) && (everything || !it.slow || it.id !in latest) }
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
                _state.update { it.record(all, seconds).copy(failed = false) }
            }
            delay((PERIOD - (System.nanoTime() - begun) / MILLIS).coerceAtLeast(0))
        }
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

    override fun onCleared() {
        recorder.stop()
        save()
        val recording = _state.value.recording
        if (recording.tracks.isNotEmpty()) scope.launch { share(Analysis.Live(recording)) }
    }

    private companion object {
        const val SELECTED = "selected"
        const val LARGE = "large"
        const val TEMPLATES = "templates"
        const val PERIOD = 100L
        const val RETRY = 2000L
        const val SLOW_EVERY = 10
        const val CYCLES_PER_SECOND = 10
        const val NANOS = 1e9
        const val MILLIS = 1_000_000L
    }
}

const val MAX_SAMPLES = 3000
