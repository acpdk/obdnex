package com.acpdk.obdnex.live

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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.acpdk.obdnex.R
import com.acpdk.obdnex.ui.LocalToast
import com.acpdk.obdnex.ui.app
import com.acpdk.obdnex.ui.dragToReorder
import com.acpdk.obdnex.ui.kit.Banner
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
import kotlinx.coroutines.launch

enum class LiveView(@StringRes val label: Int) { Cards(R.string.cards), Charts(R.string.charts) }

@Composable
fun LiveScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val failed = stringResource(R.string.export_failed)
    val application = app()
    val model = viewModel { LiveViewModel(application.connection, application.getSharedPreferences("live", 0), application.history, application.scope, { application.share(it) }) { application.manufacturer() } }
    val scope = rememberCoroutineScope()
    val state by model.state.collectAsStateWithLifecycle()
    var view by rememberSaveable { mutableStateOf(LiveView.Cards) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    var templating by rememberSaveable { mutableStateOf(false) }
    val templates by model.templates.collectAsStateWithLifecycle()
    var pausedAt by rememberSaveable { mutableStateOf<Double?>(null) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(model) { lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { model.poll() } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { model.save() }
    PageScaffold(
        stringResource(R.string.live_data),
        onBack,
        actions = {
            IconBtn(DkIcons.Download, stringResource(R.string.export_csv), { scope.launch { shareCsv(context, state.recording).onFailure { toast.show(failed, error = true) } } }, enabled = state.tracks.isNotEmpty())
            IconBtn(DkIcons.Folder, stringResource(R.string.templates), { templating = true }, enabled = state.available != null)
            IconBtn(DkIcons.Edit, stringResource(R.string.choose_sensors), { choosing = true }, enabled = state.available != null)
        },
    ) {
        LiveGrid(state, view, { view = it }, pausedAt, { pausedAt = it }, model::resize, model::move)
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
