package com.acpdk.obdnex.live

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.acpdk.obdnex.R
import com.acpdk.obdnex.core.Gauge
import com.acpdk.obdnex.core.GaugeKind
import com.acpdk.obdnex.core.Level
import com.acpdk.obdnex.core.Sensor
import com.acpdk.obdnex.core.Unusual
import com.acpdk.obdnex.core.gauge
import com.acpdk.obdnex.ui.kit.DkMotion
import com.acpdk.obdnex.ui.kit.DkSpace
import com.acpdk.obdnex.ui.kit.DkTheme
import com.acpdk.obdnex.ui.shownUnit
import kotlin.math.abs

@Composable
fun Level.color(): Color = when (this) {
    Level.Normal -> DkTheme.colors.accent
    Level.Warn -> DkTheme.colors.warn
    Level.Danger -> DkTheme.colors.danger
}

@Composable
fun ValueText(sensor: Sensor, value: Float?, style: TextStyle, modifier: Modifier = Modifier, gauge: Gauge = remember(sensor) { sensor.gauge }) {
    val c = DkTheme.colors
    val level = value?.let(gauge::level) ?: Level.Normal
    Row(modifier, verticalAlignment = Alignment.Bottom) {
        Text(
            value?.let { sensor.number(it) } ?: stringResource(R.string.no_value),
            Modifier.alignByBaseline(),
            style = style.copy(fontFeatureSettings = "tnum"),
            color = if (level == Level.Normal) c.text else level.color(),
            maxLines = 1,
        )
        if (sensor.shownUnit.isNotEmpty()) {
            Text(sensor.shownUnit, Modifier.alignByBaseline().padding(start = DkSpace.s1), style = MaterialTheme.typography.bodyMedium, color = c.textMuted, maxLines = 1)
        }
    }
}

@Composable
fun DialGauge(sensor: Sensor, value: Float?, large: Boolean, modifier: Modifier = Modifier, gauge: Gauge = remember(sensor) { sensor.gauge }) {
    val c = DkTheme.colors
    val shown by animateFloatAsState(value?.let(gauge::fraction) ?: 0f, tween(DkMotion.FAST))
    val fill = (value?.let(gauge::level) ?: Level.Normal).color()
    BoxWithConstraints(modifier, Alignment.Center) {
        val side = minOf(maxWidth, maxHeight)
        Canvas(Modifier.size(side)) {
            val stroke = (if (large) 12.dp else 8.dp).toPx()
            val inset = stroke / 2
            val arc = Size(size.width - stroke, size.height - stroke)
            fun sweep(from: Float, to: Float, color: Color, width: Float = stroke) = drawArc(
                color,
                START + SWEEP * from,
                SWEEP * (to - from),
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arc,
                style = Stroke(width, cap = StrokeCap.Round),
            )
            sweep(0f, 1f, c.surfaceSunk)
            gauge.usual?.let { sweep(gauge.fraction(it.start), gauge.fraction(it.endInclusive), c.accentSoft) }
            zones(gauge, c.warnSoft, c.dangerSoft) { from, to, color -> sweep(from, to, color) }
            if (value != null && shown > 0f) sweep(0f, shown, fill)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            ValueText(sensor, value, if (large) MaterialTheme.typography.displayMedium else MaterialTheme.typography.headlineSmall, gauge = gauge)
            Text(
                "${sensor.number(gauge.min)} – ${sensor.number(gauge.max)}",
                style = MaterialTheme.typography.labelSmall,
                color = c.textFaint,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun BarGauge(sensor: Sensor, value: Float?, modifier: Modifier = Modifier, gauge: Gauge = remember(sensor) { sensor.gauge }) {
    val c = DkTheme.colors
    val shown by animateFloatAsState(value?.let(gauge::fraction) ?: gauge.fraction(gauge.origin), tween(DkMotion.FAST))
    val fill = (value?.let(gauge::level) ?: Level.Normal).color()
    Column(modifier, Arrangement.spacedBy(DkSpace.s1)) {
        Canvas(Modifier.fillMaxWidth().height(10.dp)) {
            val radius = CornerRadius(size.height / 2)
            fun span(from: Float, to: Float, color: Color) = drawRoundRect(
                color,
                Offset(size.width * minOf(from, to), 0f),
                Size(size.width * abs(to - from), size.height),
                radius,
            )
            span(0f, 1f, c.surfaceSunk)
            gauge.usual?.let { span(gauge.fraction(it.start), gauge.fraction(it.endInclusive), c.accentSoft) }
            zones(gauge, c.warnSoft, c.dangerSoft) { from, to, color -> span(from, to, color) }
            val origin = gauge.fraction(gauge.origin)
            if (value != null) span(origin, shown, fill)
            if (gauge.kind == GaugeKind.Center) {
                drawLine(c.lineStrong, Offset(size.width * origin, -2.dp.toPx()), Offset(size.width * origin, size.height + 2.dp.toPx()), strokeWidth = 2.dp.toPx())
            }
        }
        Box(Modifier.fillMaxWidth()) {
            Text(sensor.number(gauge.min), Modifier.align(Alignment.CenterStart), style = MaterialTheme.typography.labelSmall, color = c.textFaint)
            if (gauge.kind == GaugeKind.Center) Text(sensor.number(gauge.origin), Modifier.align(Alignment.Center), style = MaterialTheme.typography.labelSmall, color = c.textFaint)
            Text(sensor.number(gauge.max), Modifier.align(Alignment.CenterEnd), style = MaterialTheme.typography.labelSmall, color = c.textFaint)
        }
    }
}

/** The car's usual band and, past it, which way the reading left it: what the app learned, said in a line. */
@Composable
fun UsualText(sensor: Sensor, gauge: Gauge, value: Float?) {
    val usual = gauge.usual ?: return
    val unusual = value?.let(gauge::unusual)
    val range = "${sensor.number(usual.start)}–${sensor.number(usual.endInclusive)} ${sensor.shownUnit}".trim()
    Text(
        when (unusual) {
            Unusual.High -> stringResource(R.string.higher_than_usual, range)
            Unusual.Low -> stringResource(R.string.lower_than_usual, range)
            null -> stringResource(R.string.usual_range, range)
        },
        style = MaterialTheme.typography.labelSmall,
        color = if (unusual != null) DkTheme.colors.warn else DkTheme.colors.textFaint,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

private val Gauge.origin get() = if (kind == GaugeKind.Center) 0f else min

private fun DrawScope.zones(gauge: Gauge, warn: Color, danger: Color, draw: DrawScope.(Float, Float, Color) -> Unit) {
    val top = gauge.danger ?: gauge.max
    gauge.warn?.let { draw(gauge.fraction(it), gauge.fraction(top), warn) }
    gauge.danger?.let { draw(gauge.fraction(it), 1f, danger) }
    gauge.low?.let { draw(0f, gauge.fraction(it), warn) }
    if (gauge.kind == GaugeKind.Center) {
        gauge.warn?.let { draw(gauge.fraction(-top), gauge.fraction(-it), warn) }
        gauge.danger?.let { draw(0f, gauge.fraction(-it), danger) }
    }
}

private const val START = 135f
private const val SWEEP = 270f
