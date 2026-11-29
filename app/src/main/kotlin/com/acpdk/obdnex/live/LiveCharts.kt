package com.acpdk.obdnex.live

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import com.acpdk.obdnex.core.gauge
import com.acpdk.obdnex.ui.label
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
import com.acpdk.obdnex.R
import com.acpdk.obdnex.core.Sensor
import com.acpdk.obdnex.ui.DragState
import com.acpdk.obdnex.ui.MutedText
import com.acpdk.obdnex.ui.kit.BtnKind
import com.acpdk.obdnex.ui.kit.BtnSize
import com.acpdk.obdnex.ui.kit.DkButton
import com.acpdk.obdnex.ui.kit.DkSpace
import com.acpdk.obdnex.ui.kit.DkTheme
import com.acpdk.obdnex.ui.kit.Panel
import kotlin.math.abs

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
        item(key = SENSOR + sensor.id, span = { GridItemSpan(if (maxLineSpan > 2) maxLineSpan / 2 else maxLineSpan) }) {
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
    val c = DkTheme.colors
    val typography = MaterialTheme.typography
    val measurer = rememberTextMeasurer()
    val label = typography.labelSmall.copy(color = c.textFaint, fontFeatureSettings = "tnum")
    val gauge = remember(sensor) { sensor.gauge }
    val low = samples.minOfOrNull { it.value } ?: 0f
    val high = samples.maxOfOrNull { it.value } ?: 0f
    val pad = ((high - low).takeIf { it > 0f } ?: maxOf(abs(high), 1f)) * MARGIN
    val bottom = low - pad
    val top = high + pad
    Panel {
        Column(Modifier.padding(DkSpace.s4), verticalArrangement = Arrangement.spacedBy(DkSpace.s2)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DkSpace.s3)) {
                Text(sensor.label(), Modifier.weight(1f), style = typography.titleSmall, color = c.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                ValueText(sensor, samples.lastOrNull()?.value, typography.titleLarge)
            }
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
                val axis = AXIS.dp.toPx()
                val plot = size.width - axis
                fun y(value: Float) = size.height - (value - bottom) / (top - bottom) * size.height
                fun point(sample: Sample) = Offset(axis + ((sample.seconds - (until - WINDOW)) / WINDOW * plot).toFloat(), y(sample.value))
                listOf(top, (top + bottom) / 2, bottom).forEach { value ->
                    val at = y(value).coerceIn(0f, size.height)
                    drawLine(c.line, Offset(axis, at), Offset(size.width, at), strokeWidth = 1.dp.toPx())
                    val text = measurer.measure(sensor.number(value), label)
                    drawText(text, topLeft = Offset(0f, (at - text.size.height / 2).coerceIn(0f, size.height - text.size.height)))
                }
                (1 until TICKS).forEach { tick ->
                    val x = axis + plot * tick / TICKS
                    drawLine(c.line, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.dp.toPx(), pathEffect = DASH)
                }
                listOfNotNull(gauge.warn, gauge.danger, gauge.low).filter { it in bottom..top }.forEach { limit ->
                    drawLine(if (limit == gauge.danger) c.danger else c.warn, Offset(axis, y(limit)), Offset(size.width, y(limit)), strokeWidth = 1.dp.toPx(), pathEffect = DASH)
                }
                if (samples.size > 1) {
                    val line = Path().apply {
                        point(samples.first()).let { moveTo(it.x, it.y) }
                        for (index in 1 until samples.size) point(samples[index]).let { lineTo(it.x, it.y) }
                    }
                    val area = Path().apply {
                        addPath(line)
                        lineTo(point(samples.last()).x, size.height)
                        lineTo(point(samples.first()).x, size.height)
                        close()
                    }
                    drawPath(area, c.accent.copy(alpha = FILL))
                    drawPath(line, c.accent, style = Stroke(width = 2.dp.toPx()))
                }
            }
            Row(Modifier.fillMaxWidth().padding(start = AXIS.dp)) {
                Text(stringResource(R.string.seconds_ago, WINDOW.toInt()), style = label)
                Spacer(Modifier.weight(1f))
                Text(stringResource(R.string.seconds_ago, WINDOW.toInt() / 2), style = label)
                Spacer(Modifier.weight(1f))
                Text(stringResource(if (paused) R.string.paused else R.string.now), style = label)
            }
        }
    }
}

private val DASH = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
private const val WINDOW = 60.0
private const val CHART_HEIGHT = 160
private const val AXIS = 40
private const val TICKS = 4
private const val MARGIN = 0.1f
private const val FILL = 0.12f
