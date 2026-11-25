package app.obdmain.live

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.obdmain.R
import app.obdmain.core.Sensor
import app.obdmain.ui.DragState
import app.obdmain.ui.MutedText
import app.obdmain.ui.SensorKpi
import app.obdmain.ui.kit.BtnKind
import app.obdmain.ui.kit.BtnSize
import app.obdmain.ui.kit.DkButton
import app.obdmain.ui.kit.DkSpace
import app.obdmain.ui.kit.DkTheme
import app.obdmain.ui.kit.Panel

fun LazyGridScope.liveCharts(state: LiveState, drag: DragState, pausedAt: Double?, onPause: (Double?) -> Unit) {
    val latest = state.tracks.values.maxOfOrNull { it.samples.last().seconds } ?: 0.0
    item(key = "charts-pause", span = { GridItemSpan(maxLineSpan) }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DkSpace.s3)) {
            DkButton(
                stringResource(if (pausedAt == null) R.string.pause else R.string.resume),
                { onPause(if (pausedAt == null) latest else null) },
                kind = BtnKind.Secondary,
                size = BtnSize.Md,
            )
            MutedText(stringResource(if (pausedAt == null) R.string.charts_hint else R.string.charts_paused_hint), Modifier.weight(1f))
        }
    }
    state.selected.forEach { sensor ->
        item(key = SENSOR + sensor.id, span = { GridItemSpan(maxLineSpan) }) {
            Box(Modifier.lifted(this, drag, SENSOR + sensor.id)) {
                Chart(sensor, state.tracks[sensor]?.samples.orEmpty(), pausedAt ?: latest, pausedAt != null)
            }
        }
    }
}

@Composable
private fun Chart(sensor: Sensor, all: List<Sample>, end: Double, paused: Boolean) {
    var shift by rememberSaveable(paused) { mutableDoubleStateOf(0.0) }
    val history by rememberUpdatedState(all)
    val until = end - shift
    val samples = remember(all, until) {
        val from = all.binarySearch { it.seconds.compareTo(until - WINDOW) }.let { if (it < 0) -it - 1 else it }
        val to = all.binarySearch(fromIndex = from) { it.seconds.compareTo(until) }.let { if (it < 0) -it - 1 else it + 1 }
        all.subList(from, to.coerceAtLeast(from))
    }
    val line = DkTheme.colors.accent
    val grid = DkTheme.colors.line
    val low = samples.minOfOrNull { it.value } ?: 0f
    val high = samples.maxOfOrNull { it.value } ?: 0f
    Panel {
        SensorKpi(sensor, samples.lastOrNull()?.value, stringResource(R.string.min_max, sensor.number(low), sensor.number(high)))
        Column(Modifier.padding(start = DkSpace.s4, end = DkSpace.s4, bottom = DkSpace.s4)) {
            Canvas(
                Modifier.fillMaxWidth().height(CHART_HEIGHT.dp).pointerInput(paused) {
                    if (paused) {
                        detectHorizontalDragGestures { _, drag ->
                            val reach = ((end - (history.firstOrNull()?.seconds ?: end)) - WINDOW).coerceAtLeast(0.0)
                            shift = (shift + drag / size.width * WINDOW).coerceIn(0.0, reach)
                        }
                    }
                },
            ) {
                val span = (high - low).takeIf { it > 0f } ?: 1f
                fun point(sample: Sample) = Offset(
                    x = ((sample.seconds - (until - WINDOW)) / WINDOW * size.width).toFloat(),
                    y = size.height - (sample.value - low) / span * size.height,
                )
                listOf(0f, size.height / 2, size.height).forEach { y -> drawLine(grid, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx()) }
                if (samples.size > 1) {
                    val path = Path().apply {
                        point(samples.first()).let { moveTo(it.x, it.y) }
                        samples.drop(1).forEach { point(it).let { at -> lineTo(at.x, at.y) } }
                    }
                    drawPath(path, line, style = Stroke(width = 2.dp.toPx()))
                }
            }
        }
    }
}

private const val WINDOW = 60.0
private const val CHART_HEIGHT = 120
