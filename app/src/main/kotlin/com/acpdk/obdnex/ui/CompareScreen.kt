package com.acpdk.obdnex.ui

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.res.stringResource
import com.acpdk.obdnex.R
import com.acpdk.obdnex.core.Comparison
import com.acpdk.obdnex.core.EngineStatus
import com.acpdk.obdnex.core.TroubleCode
import com.acpdk.obdnex.core.compare
import com.acpdk.obdnex.data.Analysis
import com.acpdk.obdnex.data.Session
import com.acpdk.obdnex.data.analysis
import com.acpdk.obdnex.ui.kit.Badge
import com.acpdk.obdnex.ui.kit.Group
import com.acpdk.obdnex.ui.kit.RowItem
import com.acpdk.obdnex.ui.kit.SettingRow
import com.acpdk.obdnex.ui.kit.Tone

private data class Compared(val before: Session, val comparison: Comparison, val titles: Map<String, String>)

@Composable
fun CompareScreen(id: Long, onBack: () -> Unit, onCode: (String) -> Unit) {
    val app = app()
    val state by produceState<Load<Compared>>(Load.Loading, id) {
        val after = app.history.session(id)
        val before = after?.let { app.history.scanBefore(it) }
        val now = after?.analysis?.scanned()
        val then = before?.analysis?.scanned()
        value = if (before == null || now == null || then == null) {
            Load.Failed
        } else {
            val comparison = compare(then.second, then.first, now.second, now.first)
            Load.Ready(Compared(before, comparison, app.faults.titles(comparison.added + comparison.cleared + comparison.kept)))
        }
    }
    ReadScreen(R.string.compare_previous, state, onBack, failedTitle = R.string.no_previous_scan, failedText = R.string.no_previous_scan_hint) { (before, comparison, titles) ->
        item { Group(stringResource(R.string.compared_with)) { row { SettingRow(before.date()) } } }
        codeGroup(R.string.new_codes, comparison.added, titles, Tone.Danger, onCode)
        codeGroup(R.string.cleared_codes, comparison.cleared, titles, Tone.Ok, onCode) { code -> WhatFixedIt("$id:$code", code) }
        codeGroup(R.string.kept_codes, comparison.kept, titles, Tone.Warn, onCode)
        item {
            Group(stringResource(R.string.readiness_changes), hint = stringResource(R.string.no_changes).takeIf { comparison.monitors.isEmpty() }) {
                comparison.monitors.forEach { change ->
                    row {
                        SettingRow(stringResource(change.monitor.label), small = stringResource(R.string.change, readiness(change.before), readiness(change.after))) {
                            Badge(readiness(change.after), tone = if (change.after == true) Tone.Ok else Tone.Warn)
                        }
                    }
                }
            }
        }
    }
}

private fun LazyListScope.codeGroup(
    title: Int,
    codes: List<String>,
    titles: Map<String, String>,
    tone: Tone,
    onCode: (String) -> Unit,
    action: @Composable (String) -> Unit = {},
) = item {
    Group(stringResource(title), hint = stringResource(R.string.none).takeIf { codes.isEmpty() }) {
        codes.forEach { code ->
            row {
                RowItem(
                    code,
                    mono = true,
                    sub = titles[code] ?: stringResource(R.string.unknown_code),
                    trailing = { Badge(stringResource(title), tone = tone) },
                    onClick = { onCode(code) },
                )
                action(code)
            }
        }
    }
}

@Composable
private fun readiness(complete: Boolean?) = stringResource(
    when (complete) {
        true -> R.string.ready
        false -> R.string.not_ready
        null -> R.string.not_reported
    },
)

private fun Analysis.scanned(): Pair<EngineStatus?, List<TroubleCode>>? = when (this) {
    is Analysis.Quick -> scan.status to scan.codes
    is Analysis.Full -> scan.status to scan.codes
    else -> null
}
