package com.acpdk.obdnex.drive

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.acpdk.obdnex.R
import com.acpdk.obdnex.core.BATTERY
import com.acpdk.obdnex.core.DriveTestKind
import com.acpdk.obdnex.core.DriveTestResult
import com.acpdk.obdnex.core.Verdict
import com.acpdk.obdnex.live.number
import com.acpdk.obdnex.ui.app
import com.acpdk.obdnex.ui.kit.Badge
import com.acpdk.obdnex.ui.kit.Banner
import com.acpdk.obdnex.ui.kit.BtnKind
import com.acpdk.obdnex.ui.kit.DkButton
import com.acpdk.obdnex.ui.kit.DkIcons
import com.acpdk.obdnex.ui.kit.DkSpace
import com.acpdk.obdnex.ui.kit.DkTheme
import com.acpdk.obdnex.ui.kit.Empty
import com.acpdk.obdnex.ui.kit.Field
import com.acpdk.obdnex.ui.kit.Group
import com.acpdk.obdnex.ui.kit.Loading
import com.acpdk.obdnex.ui.kit.Page
import com.acpdk.obdnex.ui.kit.SettingRow
import com.acpdk.obdnex.ui.kit.Tone
import com.acpdk.obdnex.ui.kit.valueRow
import com.acpdk.obdnex.ui.liveReport
import com.acpdk.obdnex.ui.shownUnit
import com.acpdk.obdnex.ui.speed
import com.acpdk.obdnex.ui.tone

@Composable
fun DriveTestScreen(kind: DriveTestKind, onBack: () -> Unit) {
    val app = app()
    val model = viewModel { DriveTestViewModel(app.connection, { app.history.record(it) }, app.catalog, kind) }
    val phase by model.phase.collectAsStateWithLifecycle()
    val engine by produceState<String?>(null) { value = app.history.active.value?.let { app.history.profile(it)?.engine } }
    var liters by rememberSaveable(engine) { mutableStateOf(engine?.let { LITERS.find(it)?.value?.replace(',', '.') }.orEmpty()) }
    val view = LocalView.current
    val running = phase is DrivePhase.Running
    DisposableEffect(running) {
        view.keepScreenOn = running
        onDispose { view.keepScreenOn = false }
    }
    Page(stringResource(kind.title), onBack) {
        when (val current = phase) {
            DrivePhase.Checking -> item { Loading(stringResource(R.string.reading_vehicle)) }
            DrivePhase.Failed -> item { Empty(stringResource(R.string.read_failed), stringResource(R.string.read_failed_hint), icon = DkIcons.Alert) }
            is DrivePhase.Missing -> item {
                Empty(stringResource(R.string.test_not_supported), stringResource(R.string.test_not_supported_hint, current.sensors.joinToString(", ")), icon = DkIcons.Info)
            }
            DrivePhase.Ready -> {
                item { Text(stringResource(kind.summary), style = MaterialTheme.typography.bodyLarge, color = DkTheme.colors.text) }
                if (kind.driving) item { Banner(stringResource(R.string.drive_tests_safety), tone = Tone.Warn) }
                item {
                    Group(stringResource(R.string.steps)) {
                        model.test.steps.forEachIndexed { index, step ->
                            row { SettingRow(stringResource(step.prompt.text, speed(DRIVE_SPEED)), small = stringResource(R.string.step_number, index + 1)) }
                        }
                    }
                }
                if (kind == DriveTestKind.AirFlow) {
                    item {
                        Field(
                            stringResource(R.string.engine_size),
                            liters,
                            { liters = it.filter { char -> char.isDigit() || char == '.' || char == ',' }.take(LITERS_DIGITS) },
                            hint = stringResource(R.string.engine_size_hint),
                            mono = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        )
                    }
                }
                item {
                    val size = liters.replace(',', '.').toFloatOrNull()
                    DkButton(
                        stringResource(R.string.start_test),
                        { model.start(size) },
                        enabled = kind != DriveTestKind.AirFlow || (size != null && size > 0f),
                        block = true,
                    )
                }
            }
            is DrivePhase.Running -> running(current, model)
            is DrivePhase.Done -> {
                driveTestReport(current.result)
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(DkSpace.s2)) {
                        DkButton(stringResource(R.string.done), onBack, block = true)
                        DkButton(stringResource(R.string.run_again), model::cancel, kind = BtnKind.Secondary, block = true)
                    }
                }
            }
        }
    }
}

private fun LazyListScope.running(phase: DrivePhase.Running, model: DriveTestViewModel) {
    item {
        Column(verticalArrangement = Arrangement.spacedBy(DkSpace.s3)) {
            Text(stringResource(R.string.step_of, phase.step + 1, phase.steps), style = MaterialTheme.typography.titleSmall, color = DkTheme.colors.textMuted)
            Text(stringResource(phase.prompt.text, speed(DRIVE_SPEED)), style = MaterialTheme.typography.headlineMedium, color = DkTheme.colors.text)
            if (phase.waiting) {
                DkButton(stringResource(R.string.continue_step), model::confirm, block = true)
            } else {
                val colors = DkTheme.colors
                val progress = phase.progress
                if (progress == null) {
                    LinearProgressIndicator(Modifier.fillMaxWidth(), color = colors.accent, trackColor = colors.surfaceSunk)
                } else {
                    LinearProgressIndicator({ progress }, Modifier.fillMaxWidth(), color = colors.accent, trackColor = colors.surfaceSunk, drawStopIndicator = {})
                }
            }
        }
    }
    item {
        val battery = stringResource(R.string.battery)
        Group(stringResource(R.string.reading_now)) {
            phase.values.forEach { (id, value) ->
                model.sensors[id]?.let { sensor ->
                    valueRow(if (id == BATTERY) battery else sensor.name, "${sensor.number(value)} ${sensor.shownUnit}".trim(), mono = true)
                }
            }
        }
    }
    item { DkButton(stringResource(R.string.cancel_test), model::cancel, kind = BtnKind.Secondary, block = true) }
}

fun LazyListScope.driveTestReport(result: DriveTestResult) {
    item {
        Banner(stringResource(result.kind.title), tone = result.verdict.tone, title = stringResource(result.verdict.result))
    }
    item {
        val resources = LocalResources.current
        Group(stringResource(R.string.findings)) {
            result.findings.forEach { finding ->
                row { SettingRow(finding.text(resources)) { Badge(stringResource(finding.verdict.badge), tone = finding.verdict.tone) } }
            }
        }
    }
    if (result.recording.tracks.isNotEmpty()) {
        item { Text(stringResource(R.string.recorded_data), style = MaterialTheme.typography.titleSmall, color = DkTheme.colors.textMuted) }
        liveReport(result.recording)
    }
}

private val Verdict.badge
    get() = when (this) {
        Verdict.Good -> R.string.badge_ok
        Verdict.Attention -> R.string.badge_check
        Verdict.Fault -> R.string.badge_fault
    }

private val LITERS = Regex("\\d[.,]\\d")
private const val LITERS_DIGITS = 4

private const val DRIVE_SPEED = 50f
