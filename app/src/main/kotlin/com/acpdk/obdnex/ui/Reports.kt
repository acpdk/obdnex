package com.acpdk.obdnex.ui

import androidx.annotation.StringRes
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
import com.acpdk.obdnex.R
import com.acpdk.obdnex.core.EngineStatus
import com.acpdk.obdnex.core.FreezeFrame
import com.acpdk.obdnex.core.FullScan
import com.acpdk.obdnex.core.LiveRecording
import com.acpdk.obdnex.core.QuickScan
import com.acpdk.obdnex.live.number
import com.acpdk.obdnex.ui.kit.Badge
import com.acpdk.obdnex.ui.kit.Cell
import com.acpdk.obdnex.ui.kit.DkSpace
import com.acpdk.obdnex.ui.kit.GridGroup
import com.acpdk.obdnex.ui.kit.Group
import com.acpdk.obdnex.ui.kit.Panel
import com.acpdk.obdnex.ui.kit.RowItem
import com.acpdk.obdnex.ui.kit.SettingRow
import com.acpdk.obdnex.ui.kit.Seg
import com.acpdk.obdnex.ui.kit.Tone
import com.acpdk.obdnex.ui.kit.badgeRow

enum class ScanTab(@StringRes val label: Int) { Faults(R.string.tab_faults), Modules(R.string.tab_modules), Data(R.string.tab_data) }

fun LazyListScope.scanTabs(tab: ScanTab, faults: Int, onTab: (ScanTab) -> Unit) = item {
    val resources = LocalResources.current
    Seg(
        ScanTab.entries.map { it to if (it == ScanTab.Faults && faults > 0) resources.getString(R.string.tab_count, resources.getString(it.label), faults) else resources.getString(it.label) },
        tab,
        onTab,
    )
}

fun LazyListScope.quickScanReport(
    scan: QuickScan,
    titles: Map<String, String>,
    onCode: (String) -> Unit,
    tab: ScanTab,
    onTab: (ScanTab) -> Unit,
    onClear: (() -> Unit)? = null,
) {
    verdict(scan.verdict)
    scanTabs(tab, scan.codes.size, onTab)
    when (tab) {
        ScanTab.Faults -> {
            codes(scan.codes, titles, onCode)
            if (onClear != null && scan.codes.isNotEmpty()) clearCodes(onClear)
        }
        ScanTab.Modules -> scan.status?.let { readiness(it) } ?: note(R.string.not_reported)
        ScanTab.Data -> item {
            val light = stringResource(R.string.engine_light)
            val battery = stringResource(R.string.battery)
            val facts = listOfNotNull(
                scan.status?.let { status -> light to @Composable { Badge(stringResource(if (status.engineLight) R.string.on else R.string.off), tone = if (status.engineLight) Tone.Danger else Tone.Ok) } },
                scan.battery?.let { volts -> battery to @Composable { VoltsText(volts) } },
            )
            GridGroup(stringResource(R.string.vehicle), facts) { (label, value), modifier -> Cell(label, modifier) { value() } }
        }
    }
}

fun LazyListScope.fullScanReport(
    scan: FullScan,
    titles: Map<String, String>,
    onCode: (String) -> Unit,
    tab: ScanTab,
    onTab: (ScanTab) -> Unit,
    onClear: (() -> Unit)? = null,
) {
    verdict(scan.verdict)
    scanTabs(tab, scan.codes.size, onTab)
    when (tab) {
        ScanTab.Faults -> {
            codes(scan.codes, titles, onCode)
            if (onClear != null && scan.codes.isNotEmpty()) clearCodes(onClear)
        }
        ScanTab.Modules -> {
            modules(scan)
            scan.status?.let { readiness(it) }
            monitorTests(scan)
        }
        ScanTab.Data -> item {
            Group(stringResource(R.string.vehicle)) {
                scan.info.vin?.let { row { SettingRow(stringResource(R.string.vin)) { MonoText(it) } } }
                scan.info.calibration?.let { row { SettingRow(stringResource(R.string.calibration)) { MonoText(it) } } }
                scan.info.calibrationCheck?.let { row { SettingRow(stringResource(R.string.calibration_check)) { MonoText(it) } } }
                scan.battery?.let { battery -> row { SettingRow(stringResource(R.string.battery)) { VoltsText(battery) } } }
                row { SettingRow(stringResource(R.string.protocol), small = scan.info.protocol) }
            }
        }
    }
}

private fun LazyListScope.modules(scan: FullScan) = item {
    val modules = (scan.info.modules + scan.codes.mapNotNull { it.module }).distinctBy { it.id }.sortedBy { it.id }
    val resources = LocalResources.current
    Group(stringResource(R.string.control_modules), hint = stringResource(R.string.not_reported).takeIf { modules.isEmpty() }) {
        modules.forEach { module ->
            val count = scan.codes.count { it.module?.id == module.id }
            badgeRow(
                resources.getString(module.role.label, module.id),
                if (count == 0) resources.getString(R.string.badge_ok) else resources.getQuantityString(R.plurals.codes, count, count),
                if (count == 0) Tone.Ok else Tone.Danger,
            )
        }
    }
}

private fun LazyListScope.monitorTests(scan: FullScan) = item {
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
