package com.acpdk.obdnex.live

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.acpdk.obdnex.R
import com.acpdk.obdnex.core.Gauge
import com.acpdk.obdnex.core.GaugeKind
import com.acpdk.obdnex.core.Sensor
import com.acpdk.obdnex.ui.DragState
import com.acpdk.obdnex.ui.MutedText
import com.acpdk.obdnex.ui.label
import com.acpdk.obdnex.ui.shown
import com.acpdk.obdnex.ui.kit.DkIcons
import com.acpdk.obdnex.ui.kit.DkSpace
import com.acpdk.obdnex.ui.kit.DkTheme
import com.acpdk.obdnex.ui.kit.IconBtn
import com.acpdk.obdnex.ui.kit.Panel

fun LazyGridScope.liveCards(state: LiveState, drag: DragState, onResize: (String) -> Unit) {
    item(key = "cards-hint", span = { GridItemSpan(maxLineSpan) }) { MutedText(stringResource(R.string.cards_hint)) }
    state.selected.forEach { sensor ->
        val large = sensor.id in state.large
        item(key = SENSOR + sensor.id, span = { GridItemSpan(if (large) minOf(LARGE_SPAN, maxLineSpan) else 1) }) {
            Box(Modifier.lifted(this, drag, SENSOR + sensor.id).aspectRatio(1f)) {
                val learned = state.learned[sensor.id]
                val gauge = remember(sensor, learned) { state.gauge(sensor) }
                SensorCard(sensor, state.tracks[sensor], large, gauge)
                IconBtn(
                    DkIcons.Resize,
                    stringResource(if (large) R.string.make_smaller else R.string.make_larger),
                    { onResize(sensor.id) },
                    Modifier.align(Alignment.TopEnd),
                    small = true,
                )
            }
        }
    }
}

fun Modifier.lifted(item: LazyGridItemScope, drag: DragState, key: String): Modifier =
    if (drag.key == key) {
        zIndex(1f).graphicsLayer {
            translationX = drag.translation.x
            translationY = drag.translation.y
            scaleX = LIFT
            scaleY = LIFT
        }
    } else {
        with(item) { animateItem() }
    }

@Composable
private fun SensorCard(sensor: Sensor, track: Track?, large: Boolean, gauge: Gauge) {
    val c = DkTheme.colors
    val typography = MaterialTheme.typography
    val kind = gauge.kind
    val value = track?.latest
    Panel(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(DkSpace.s4), verticalArrangement = Arrangement.spacedBy(DkSpace.s2)) {
            Text(
                sensor.label(),
                Modifier.padding(end = DkSpace.s6),
                style = typography.titleSmall,
                color = c.textMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            when (kind) {
                GaugeKind.Dial -> {
                    DialGauge(sensor, value, large, Modifier.fillMaxWidth().weight(1f), gauge)
                    UsualText(sensor, gauge, value)
                }
                GaugeKind.Bar, GaugeKind.Center -> {
                    ValueText(sensor, value, if (large) typography.displayMedium else typography.headlineLarge, gauge = gauge)
                    BarGauge(sensor, value, Modifier.fillMaxWidth(), gauge)
                    UsualText(sensor, gauge, value)
                    if (track != null) Sparkline(track.samples, Modifier.fillMaxWidth().weight(1f))
                }
                GaugeKind.Value -> {
                    ValueText(sensor, value, if (large) typography.displayMedium else typography.headlineLarge)
                    track?.let { MutedText(stringResource(R.string.min_max, sensor.number(it.min), sensor.number(it.max))) }
                    if (track != null) Sparkline(track.samples, Modifier.fillMaxWidth().weight(1f))
                }
            }
        }
    }
}

@Composable
private fun Sparkline(samples: List<Sample>, modifier: Modifier) {
    val line = DkTheme.colors.accent
    val since = samples.last().seconds - WINDOW
    val recent = samples.subList(samples.binarySearch { it.seconds.compareTo(since) }.let { if (it < 0) -it - 1 else it }, samples.size)
    val low = recent.minOf { it.value }
    val span = (recent.maxOf { it.value } - low).takeIf { it > 0f } ?: 1f
    val first = recent.first().seconds
    Canvas(modifier) {
        if (recent.size < 2) return@Canvas
        fun point(sample: Sample) = Offset(
            ((sample.seconds - first) / WINDOW * size.width).toFloat(),
            size.height - (sample.value - low) / span * size.height,
        )
        val path = Path().apply {
            point(recent.first()).let { moveTo(it.x, it.y) }
            for (index in 1 until recent.size) point(recent[index]).let { lineTo(it.x, it.y) }
        }
        drawPath(path, line, style = Stroke(width = 2.dp.toPx()))
    }
}

fun Sensor.number(value: Float) = shown(value).let { if (it.isInfinite()) "∞" else "%.${decimals}f".format(it) }

private const val LARGE_SPAN = 2
private const val LIFT = 1.04f
private const val WINDOW = 60.0
