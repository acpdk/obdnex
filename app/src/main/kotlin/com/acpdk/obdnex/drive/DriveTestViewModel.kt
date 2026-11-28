package com.acpdk.obdnex.drive

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.acpdk.obdnex.connection.Connection
import com.acpdk.obdnex.core.BATTERY
import com.acpdk.obdnex.core.BATTERY_SENSOR
import com.acpdk.obdnex.core.DriveTestKind
import com.acpdk.obdnex.core.DriveTestResult
import com.acpdk.obdnex.core.DriveTestRun
import com.acpdk.obdnex.core.Pid
import com.acpdk.obdnex.core.Prompt
import com.acpdk.obdnex.core.TestInput
import com.acpdk.obdnex.core.TestSample
import com.acpdk.obdnex.core.driveTest
import com.acpdk.obdnex.core.recording
import com.acpdk.obdnex.data.Analysis
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface DrivePhase {
    data object Checking : DrivePhase
    data class Missing(val sensors: List<String>) : DrivePhase
    data object Ready : DrivePhase
    data class Running(
        val step: Int,
        val steps: Int,
        val prompt: Prompt,
        val waiting: Boolean,
        val progress: Float?,
        val values: Map<String, Float>,
    ) : DrivePhase
    data class Done(val result: DriveTestResult) : DrivePhase
    data object Failed : DrivePhase
}

class DriveTestViewModel(
    private val connection: Connection,
    private val record: suspend (Analysis) -> Unit,
    private val catalog: List<Pid>,
    kind: DriveTestKind,
) : ViewModel() {

    val test = driveTest(kind)
    private val _phase = MutableStateFlow<DrivePhase>(DrivePhase.Checking)
    val phase = _phase.asStateFlow()
    val sensors = catalog.flatMap { it.sensors }.associateBy { it.id } + (BATTERY to BATTERY_SENSOR)
    private var pids = emptyList<Pid>()
    private var run: DriveTestRun? = null
    private var job: Job? = null

    init {
        viewModelScope.launch {
            val available = connection.read { liveSensors() } ?: return@launch fail()
            val ids = available.flatMap { it.sensors }.map { it.id }.toSet()
            val missing = test.sensors - BATTERY - ids
            pids = available.filter { pid -> pid.sensors.any { it.id in test.sensors || it.id in OPTIONAL } }
            _phase.value = if (missing.isEmpty()) DrivePhase.Ready else DrivePhase.Missing(missing.map { sensors[it]?.name ?: it })
        }
    }

    fun start(liters: Float?) {
        job?.cancel()
        job = viewModelScope.launch { measure(liters) }
    }

    fun confirm() {
        run?.confirm()
    }

    fun cancel() {
        job?.cancel()
        run = null
        _phase.value = DrivePhase.Ready
    }

    private suspend fun measure(liters: Float?) {
        val run = DriveTestRun(test).also { run = it }
        val misfire = test.kind == DriveTestKind.Misfire
        val before = if (misfire) connection.read { misfires() } else null
        val samples = mutableListOf<TestSample>()
        val start = System.nanoTime()
        while (!run.done) {
            val begun = System.nanoTime()
            val values = connection.read {
                val read = read(pids).associate { it.sensor.id to it.value }
                if (BATTERY in test.sensors) read + listOfNotNull(battery()?.let { BATTERY to it }) else read
            } ?: return fail()
            val sample = TestSample((System.nanoTime() - start) / NANOS, values)
            samples += sample
            run.feed(sample)
            run.current?.let { step ->
                _phase.value = DrivePhase.Running(run.step, test.steps.size, step.prompt, step.manual && !run.confirmed, run.progress, values)
            }
            delay((PERIOD - (System.nanoTime() - begun) / MILLIS).coerceAtLeast(0))
        }
        val after = if (misfire) connection.read { misfires() } else null
        val findings = test.analyze(TestInput(run.recorded, before, after, liters))
        val result = DriveTestResult(test.kind, findings, recording(samples, sensors))
        record(Analysis.Drive(result))
        _phase.value = DrivePhase.Done(result)
    }

    private fun fail() {
        _phase.value = DrivePhase.Failed
    }

    private companion object {
        const val PERIOD = 200L
        const val NANOS = 1e9
        const val MILLIS = 1_000_000L
        val OPTIONAL = setOf("SHRTFT2", "LONGFT2")
    }
}
