package app.obdmain.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import app.obdmain.R
import app.obdmain.core.EngineStatus
import app.obdmain.core.FreezeFrame
import app.obdmain.core.FullScan
import app.obdmain.core.LiveRecording
import app.obdmain.core.QuickScan
import app.obdmain.live.number
import app.obdmain.ui.kit.Badge
import app.obdmain.ui.kit.Cell
import app.obdmain.ui.kit.DkSpace
import app.obdmain.ui.kit.GridGroup
import app.obdmain.ui.kit.Group
import app.obdmain.ui.kit.Panel
import app.obdmain.ui.kit.RowItem
import app.obdmain.ui.kit.SettingRow
import app.obdmain.ui.kit.Tone

fun LazyListScope.quickScanReport(scan: QuickScan, titles: Map<String, String>, onCode: (String) -> Unit, onClear: (() -> Unit)? = null) {
    verdict(scan.verdict)
    codes(scan.codes, titles, onCode)
    if (onClear != null && scan.codes.isNotEmpty()) clearCodes(onClear)
    scan.status?.let { readiness(it) }
    item {
        val light = stringResource(R.string.engine_light)
        val battery = stringResource(R.string.battery)
        val facts = listOfNotNull(
            scan.status?.let { status -> light to @Composable { Badge(stringResource(if (status.engineLight) R.string.on else R.string.off), tone = if (status.engineLight) Tone.Danger else Tone.Ok) } },
            scan.battery?.let { volts -> battery to @Composable { VoltsText(volts) } },
        )
        GridGroup(stringResource(R.string.vehicle), facts) { (label, value), modifier -> Cell(label, modifier) { value() } }
    }
}

fun LazyListScope.fullScanReport(scan: FullScan, titles: Map<String, String>, onCode: (String) -> Unit, onClear: (() -> Unit)? = null) {
    verdict(scan.verdict)
    codes(scan.codes, titles, onCode)
    if (onClear != null && scan.codes.isNotEmpty()) clearCodes(onClear)
    scan.status?.let { readiness(it) }
    item {
        Group(stringResource(R.string.monitor_tests), hint = stringResource(R.string.no_monitor_tests).takeIf { scan.tests.isEmpty() }) {
            scan.tests.forEach { test ->
                row {
                    val resources = LocalResources.current
                    RowItem(
                        test.target.text(resources),
                        sub = test.name(resources) + "\n" + test.result(resources),
                        trailing = {
                            Badge(stringResource(if (test.passed) R.string.test_passed else R.string.test_failed), tone = if (test.passed) Tone.Ok else Tone.Danger)
                        },
                    )
                }
            }
        }
    }
    item {
        Group(stringResource(R.string.vehicle)) {
            scan.info.vin?.let { row { SettingRow(stringResource(R.string.vin)) { MonoText(it) } } }
            scan.info.calibration?.let { row { SettingRow(stringResource(R.string.calibration)) { MonoText(it) } } }
            scan.info.calibrationCheck?.let { row { SettingRow(stringResource(R.string.calibration_check)) { MonoText(it) } } }
            scan.battery?.let { battery -> row { SettingRow(stringResource(R.string.battery)) { VoltsText(battery) } } }
            row { SettingRow(stringResource(R.string.protocol), small = scan.info.protocol) }
        }
    }
}

fun LazyListScope.freezeFrameReport(frames: List<FreezeFrame>, titles: Map<String, String>, onCode: (String) -> Unit) {
    if (frames.isEmpty()) note(R.string.no_freeze_frame)
    frames.forEach { frame ->
        item {
            Column(verticalArrangement = Arrangement.spacedBy(DkSpace.s2)) {
                Group(stringResource(R.string.freeze_frame_for)) {
                    row {
                        RowItem(frame.code, mono = true, sub = titles[frame.code] ?: stringResource(R.string.unknown_code), onClick = { onCode(frame.code) })
                    }
                }
                GridGroup(null, frame.readings) { reading, modifier ->
                    Cell(reading.sensor.name, modifier) { MonoText(reading.text()) }
                }
            }
        }
    }
}

fun LazyListScope.liveReport(recording: LiveRecording) {
    recording.tracks.chunked(2).forEach { pair ->
        item {
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(DkSpace.s2)) {
                pair.forEach { track ->
                    val sensor = track.sensor
                    Panel(Modifier.weight(1f).fillMaxHeight()) {
                        SensorKpi(
                            sensor,
                            track.values.average().toFloat(),
                            stringResource(R.string.min_max, sensor.number(track.values.min()), sensor.number(track.values.max())),
                            label = stringResource(R.string.average_of, sensor.label()),
                        )
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

fun LazyListScope.readiness(status: EngineStatus) = item {
    GridGroup(stringResource(R.string.readiness), status.monitors) { (monitor, complete), modifier ->
        Cell(stringResource(monitor.label), modifier) {
            Badge(stringResource(if (complete) R.string.ready else R.string.not_ready), tone = if (complete) Tone.Ok else Tone.Warn)
        }
    }
}
