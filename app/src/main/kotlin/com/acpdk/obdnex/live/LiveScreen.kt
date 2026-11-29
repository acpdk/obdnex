package com.acpdk.obdnex.live

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.acpdk.obdnex.R
import com.acpdk.obdnex.ui.LocalToast
import com.acpdk.obdnex.ui.app
import com.acpdk.obdnex.ui.dragToReorder
import com.acpdk.obdnex.ui.kit.Banner
import com.acpdk.obdnex.ui.kit.DkTheme
import com.acpdk.obdnex.ui.kit.DkIcons
import com.acpdk.obdnex.ui.kit.DkSpace
import com.acpdk.obdnex.ui.kit.Empty
import com.acpdk.obdnex.ui.kit.IconBtn
import com.acpdk.obdnex.ui.kit.Loading
import com.acpdk.obdnex.ui.kit.MAX_WIDTH
import com.acpdk.obdnex.ui.kit.PageScaffold
import com.acpdk.obdnex.ui.kit.Seg
import com.acpdk.obdnex.ui.kit.Tone
import com.acpdk.obdnex.ui.kit.pagePadding
import com.acpdk.obdnex.ui.rememberDragState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class LiveView(@StringRes val label: Int) { Cards(R.string.cards), Charts(R.string.charts) }

@Composable
fun LiveScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val failed = stringResource(R.string.export_failed)
    val application = app()
    val model = viewModel {
        LiveViewModel(application.connection, application.getSharedPreferences("live", 0), application.history, application.scope, { application.share(it) }, { application.manufacturer() }, application.recorder)
    }
    val scope = rememberCoroutineScope()
    val state by model.state.collectAsStateWithLifecycle()
    var view by rememberSaveable { mutableStateOf(LiveView.Cards) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    var templating by rememberSaveable { mutableStateOf(false) }
    val templates by model.templates.collectAsStateWithLifecycle()
    var pausedAt by rememberSaveable { mutableStateOf<Double?>(null) }
    LifecycleStartEffect(model) {
        model.visible(true)
        onStopOrDispose { model.visible(false) }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { model.save() }
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { model.record() }
    val record = {
        when {
            state.capture != null -> model.stopRecording()
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            else -> model.record()
        }
    }
    PageScaffold(
        stringResource(R.string.live_data),
        onBack,
        actions = {
            IconBtn(
                DkIcons.Record,
                stringResource(if (state.capture == null) R.string.record else R.string.stop_recording),
                record,
                dot = DkTheme.colors.danger.takeIf { state.capture != null },
                enabled = state.available != null,
            )
            IconBtn(DkIcons.Download, stringResource(R.string.export_csv), { scope.launch { shareCsv(context, state.recording).onFailure { toast.show(failed, error = true) } } }, enabled = state.tracks.isNotEmpty())
            IconBtn(DkIcons.Folder, stringResource(R.string.templates), { templating = true }, enabled = state.available != null)
            IconBtn(DkIcons.Edit, stringResource(R.string.choose_sensors), { choosing = true }, enabled = state.available != null)
        },
    ) {
        LiveGrid(state, view, { view = it }, pausedAt, { pausedAt = it }, model::resize, model::move, model::stopRecording)
    }
    val sensors = remember(state.available) { state.sensors }
    if (choosing) SensorSheet(sensors, state.selected, model::select) { choosing = false }
    if (templating) TemplateSheet(templates, sensors, state.selected, model::apply, model::keep, model::forget) { templating = false }
}

const val SENSOR = "sensor:"
private const val COLUMNS = 2
private const val WIDE_COLUMNS = 4
private const val WIDE = 600

@Composable
fun LiveGrid(
    state: LiveState,
    view: LiveView,
    onView: (LiveView) -> Unit,
    pausedAt: Double?,
    onPause: (Double?) -> Unit,
    onResize: (String) -> Unit,
    onMove: (String, String) -> Unit,
    onStopRecording: () -> Unit = {},
) {
    val resources = LocalResources.current
    val grid = rememberLazyGridState()
    val drag = rememberDragState(grid, movable = { it is String && it.startsWith(SENSOR) }) { from, to ->
        onMove((from as String).removePrefix(SENSOR), (to as String).removePrefix(SENSOR))
    }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val columns = if (maxWidth >= WIDE.dp) WIDE_COLUMNS else COLUMNS
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            modifier = Modifier.widthIn(max = MAX_WIDTH.dp).dragToReorder(drag),
            state = grid,
            userScrollEnabled = drag.key == null,
            contentPadding = pagePadding(),
            horizontalArrangement = Arrangement.spacedBy(DkSpace.s2),
            verticalArrangement = Arrangement.spacedBy(DkSpace.s2),
        ) {
            when {
                state.available == null && state.failed -> item(span = { GridItemSpan(maxLineSpan) }) {
                    Empty(stringResource(R.string.read_failed), stringResource(R.string.read_failed_hint), icon = DkIcons.Alert)
                }
                state.available == null -> item(span = { GridItemSpan(maxLineSpan) }) { Loading(stringResource(R.string.reading_vehicle)) }
                else -> {
                    if (state.failed) {
                        item(key = "failed", span = { GridItemSpan(maxLineSpan) }) {
                            Banner(stringResource(R.string.read_failed_hint), tone = Tone.Danger, title = stringResource(R.string.read_failed))
                        }
                    }
                    state.capture?.let { capture ->
                        item(key = "recording", span = { GridItemSpan(maxLineSpan) }) { RecordingBanner(capture, onStopRecording) }
                    }
                    item(key = "view", span = { GridItemSpan(maxLineSpan) }) {
                        Seg(LiveView.entries.map { it to resources.getString(it.label) }, view, onView)
                    }
                    when (view) {
                        LiveView.Cards -> liveCards(state, drag, onResize)
                        LiveView.Charts -> liveCharts(state, drag, pausedAt, onPause)
                    }
                }
            }
        }
    }
}

@Composable
private fun RecordingBanner(capture: Capture, onStop: () -> Unit) {
    val elapsed by produceState(0L, capture) {
        while (true) {
            value = (System.currentTimeMillis() - capture.since) / MILLIS_PER_SECOND
            delay(MILLIS_PER_SECOND - (System.currentTimeMillis() - capture.since) % MILLIS_PER_SECOND)
        }
    }
    Banner(
        stringResource(R.string.recording_hint),
        tone = Tone.Danger,
        title = stringResource(R.string.recording_since, clock(elapsed.toDouble())),
        action = stringResource(R.string.stop_recording),
        onAction = onStop,
    )
}

/** Minutes and seconds, with hours in front once a recording runs that long. */
fun clock(seconds: Double): String {
    val total = seconds.coerceAtLeast(0.0).toLong()
    val hours = total / SECONDS_PER_HOUR
    val minutes = total % SECONDS_PER_HOUR / SECONDS_PER_MINUTE
    val rest = total % SECONDS_PER_MINUTE
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, rest) else "%d:%02d".format(minutes, rest)
}

private const val MILLIS_PER_SECOND = 1000L
private const val SECONDS_PER_MINUTE = 60
private const val SECONDS_PER_HOUR = 3600
