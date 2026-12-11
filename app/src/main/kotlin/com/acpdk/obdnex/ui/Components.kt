package com.acpdk.obdnex.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.acpdk.obdnex.R
import com.acpdk.obdnex.connection.ConnectionState
import com.acpdk.obdnex.core.CodeKind
import com.acpdk.obdnex.core.Progress
import com.acpdk.obdnex.core.ScanStep
import com.acpdk.obdnex.core.TroubleCode
import com.acpdk.obdnex.core.Verdict
import com.acpdk.obdnex.ui.kit.Badge
import com.acpdk.obdnex.ui.kit.Banner
import com.acpdk.obdnex.ui.kit.BtnKind
import com.acpdk.obdnex.ui.kit.ConfirmSheet
import com.acpdk.obdnex.ui.kit.DkButton
import com.acpdk.obdnex.ui.kit.DkIcons
import com.acpdk.obdnex.ui.kit.Empty
import com.acpdk.obdnex.ui.kit.Group
import com.acpdk.obdnex.ui.kit.Loading
import com.acpdk.obdnex.ui.kit.Page
import com.acpdk.obdnex.ui.kit.RowItem
import com.acpdk.obdnex.ui.kit.SettingRow
import com.acpdk.obdnex.ui.kit.Tone

@Composable
fun <T> ReadScreen(
    @StringRes title: Int,
    state: Load<T>,
    onBack: () -> Unit,
    onRetry: (() -> Unit)? = null,
    @StringRes failedTitle: Int = R.string.read_failed,
    @StringRes failedText: Int = R.string.read_failed_hint,
    actions: @Composable RowScope.(T) -> Unit = {},
    progress: Progress? = null,
    content: LazyListScope.(T) -> Unit,
) {
    Page(stringResource(title), onBack, actions = { if (state is Load.Ready) actions(state.value) }) {
        when (state) {
            Load.Loading -> item { Loading(stringResource(progress?.step?.label ?: R.string.reading_vehicle), fraction = progress?.fraction) }
            Load.Failed -> item {
                Empty(
                    stringResource(failedTitle),
                    stringResource(failedText),
                    icon = DkIcons.Alert,
                    action = onRetry?.let { stringResource(R.string.retry) },
                    onAction = onRetry ?: {},
                )
            }
            is Load.Ready -> content(state.value)
        }
    }
}

@Composable
fun <T> ReadScreen(
    @StringRes title: Int,
    model: ReadViewModel<T>,
    onBack: () -> Unit,
    actions: @Composable RowScope.(T) -> Unit = {},
    content: LazyListScope.(T) -> Unit,
) {
    val state by model.state.collectAsStateWithLifecycle()
    val progress by model.progress.collectAsStateWithLifecycle()
    ReadScreen(title, state, onBack, model::refresh, actions = actions, progress = progress, content = content)
}

val ScanStep.label
    get() = when (this) {
        ScanStep.Status -> R.string.step_status
        ScanStep.Codes -> R.string.step_codes
        ScanStep.Modules -> R.string.step_modules
        ScanStep.Tests -> R.string.step_tests
        ScanStep.Vehicle -> R.string.step_vehicle
    }

val Verdict.tone
    get() = when (this) {
        Verdict.Good -> Tone.Ok
        Verdict.Attention -> Tone.Warn
        Verdict.Fault -> Tone.Danger
    }

fun LazyListScope.verdict(verdict: Verdict) = item {
    Banner(stringResource(verdict.summary), tone = verdict.tone, title = stringResource(verdict.title))
}

val CodeKind.tone
    get() = when (this) {
        CodeKind.Pending -> Tone.Warn
        else -> Tone.Danger
    }

fun LazyListScope.codes(codes: List<TroubleCode>, titles: Map<String, String>, onCode: (String) -> Unit) = item {
    Group(stringResource(R.string.trouble_codes)) {
        if (codes.isEmpty()) row { SettingRow(stringResource(R.string.no_trouble_codes)) }
        codes.forEach { code ->
            row {
                val resources = LocalResources.current
                RowItem(
                    code.code,
                    mono = true,
                    sub = listOfNotNull(titles[code.code] ?: stringResource(R.string.unknown_code), code.where(resources)).joinToString("\n"),
                    trailing = { Badge(stringResource(code.kind.label), tone = code.kind.tone) },
                    onClick = { onCode(code.code) },
                )
            }
        }
    }
}

fun LazyListScope.clearCodes(onClear: () -> Unit) = item {
    var asking by rememberSaveable { mutableStateOf(false) }
    DkButton(stringResource(R.string.clear_codes), { asking = true }, kind = BtnKind.Danger, icon = DkIcons.Trash)
    if (asking) {
        // The adapter is picked automatically, so name it: nearby Bluetooth LE adapters can belong to another car.
        val state by app().connection.state.collectAsStateWithLifecycle()
        val adapter = (state as? ConnectionState.Connected)?.adapter
        val warning = stringResource(R.string.clear_codes_warning)
        ConfirmSheet(
            stringResource(R.string.clear_codes_title),
            adapter?.let { warning + "\n\n" + stringResource(R.string.clear_codes_adapter, it) } ?: warning,
            stringResource(R.string.clear_codes),
            onClear,
            { asking = false },
            danger = true,
            acknowledge = stringResource(R.string.clear_codes_understood),
        )
    }
}

fun LazyListScope.note(@StringRes text: Int) = item { Banner(stringResource(text)) }
