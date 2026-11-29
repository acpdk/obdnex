package com.acpdk.obdnex.live

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.acpdk.obdnex.R
import com.acpdk.obdnex.core.Baseline
import com.acpdk.obdnex.core.Gauge
import com.acpdk.obdnex.core.LiveRecording
import com.acpdk.obdnex.core.fitted
import com.acpdk.obdnex.core.SensorTrack
import com.acpdk.obdnex.core.end
import com.acpdk.obdnex.core.gauge
import com.acpdk.obdnex.core.start
import com.acpdk.obdnex.data.Analysis
import com.acpdk.obdnex.data.Session
import com.acpdk.obdnex.data.analysis
import com.acpdk.obdnex.ui.Load
import com.acpdk.obdnex.ui.LocalToast
import com.acpdk.obdnex.ui.MutedText
import com.acpdk.obdnex.ui.ReadScreen
import com.acpdk.obdnex.ui.app
import com.acpdk.obdnex.ui.date
import com.acpdk.obdnex.ui.kit.BtnKind
import com.acpdk.obdnex.ui.kit.BtnSize
import com.acpdk.obdnex.ui.kit.ConfirmSheet
import com.acpdk.obdnex.ui.kit.DkButton
import com.acpdk.obdnex.ui.kit.DkIcons
import com.acpdk.obdnex.ui.kit.DkSpace
import com.acpdk.obdnex.ui.kit.DkTheme
import com.acpdk.obdnex.ui.kit.Empty
import com.acpdk.obdnex.ui.kit.IconBtn
import com.acpdk.obdnex.ui.kit.Panel
import com.acpdk.obdnex.ui.kit.SectionTitle
import com.acpdk.obdnex.ui.label
import kotlin.math.abs
import kotlinx.coroutines.launch

data class Opened(val session: Session, val recording: LiveRecording, val learned: Map<String, Baseline> = emptyMap())

/** The whole of a saved live session, every sensor on one time line, to zoom into and read back value by value. */
@Composable
fun RecordingScreen(id: Long, onBack: () -> Unit) {
    val app = app()
    val state by produceState<Load<Opened>>(Load.Loading, id) {
        val session = app.history.session(id)
        val live = session?.analysis as? Analysis.Live
        value = if (session == null || live == null) {
            Load.Failed
        } else {
            Load.Ready(Opened(session, app.history.full(live), session.profileId?.let { app.history.baselines(it) }.orEmpty()))
        }
    }
    val ready = (state as? Load.Ready)?.value
    val duration = ready?.recording?.let { it.end - it.start } ?: 0.0
    var from by rememberSaveable(duration) { mutableDoubleStateOf(0.0) }
    var to by rememberSaveable(duration) { mutableDoubleStateOf(duration) }
    var cursor by rememberSaveable(duration) { mutableStateOf<Double?>(null) }
    val window = Window(from, to, duration)
    val onWindow: (Window) -> Unit = {
        from = it.from
        to = it.to
    }
    ReadScreen(R.string.recording, state, onBack, actions = { RecordingActions(it, onBack) }) { (session, recording, learned) ->
        item { SectionTitle(session.date(), style = MaterialTheme.typography.headlineSmall) }
        if (recording.tracks.isEmpty()) {
            item { Empty(stringResource(R.string.recording_empty_title), stringResource(R.string.recording_empty), icon = DkIcons.Record) }
            return@ReadScreen
        }
        val origin = recording.start
        item {
            Panel {
                Column(Modifier.padding(DkSpace.s4), verticalArrangement = Arrangement.spacedBy(DkSpace.s2)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DkSpace.s3)) {
                        Text(
                            stringResource(R.string.recording_window, clock(window.from), clock(window.to), clock(duration)),
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.titleSmall,
                            color = DkTheme.colors.text,
                        )
                        DkButton(stringResource(R.string.show_all), { onWindow(Window(0.0, duration, duration)) }, kind = BtnKind.Secondary, size = BtnSize.Sm, enabled = window.span < duration)
                    }
                    Overview(recording.tracks.first(), origin, window, onWindow)
                    MutedText(cursor?.let { stringResource(R.string.recording_at, clock(it)) } ?: stringResource(R.string.recording_hint_charts))
                }
            }
        }
        recording.tracks.forEach { track ->
            item(key = track.sensor.id) {
                val gauge = remember(track.sensor, learned) { track.sensor.gauge.fitted(learned[track.sensor.id]) }
                TrackChart(track, gauge, origin, window, cursor, onWindow) { cursor = it }
            }
        }
    }
}

@Composable
private fun RecordingActions(opened: Opened, onBack: () -> Unit) {
    val recording = opened.recording
    val app = app()
    var deleting by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    val failed = stringResource(R.string.export_failed)
    val done = stringResource(R.string.saved_to_phone)
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(CSV)) { uri ->
        if (uri != null) scope.launch { saveCsv(context, recording, uri).onSuccess { toast.show(done) }.onFailure { toast.show(failed, error = true) } }
    }
    val name = stringResource(R.string.recording_file)
    IconBtn(DkIcons.Archive, stringResource(R.string.save_to_phone), { save.launch("$name.csv") }, enabled = recording.tracks.isNotEmpty())
    IconBtn(DkIcons.Upload, stringResource(R.string.export_csv), { scope.launch { shareCsv(context, recording).onFailure { toast.show(failed, error = true) } } }, enabled = recording.tracks.isNotEmpty())
    IconBtn(DkIcons.Trash, stringResource(R.string.delete_forever), { deleting = true })
    if (deleting) {
        ConfirmSheet(
            stringResource(R.string.delete_recording_title),
            stringResource(R.string.delete_recording_warning),
            stringResource(R.string.delete_forever),
            {
                app.scope.launch { app.history.delete(opened.session) }
                onBack()
            },
            { deleting = false },
            danger = true,
        )
    }
}

/** The visible stretch of a recording, in seconds from its start, kept inside the recording and never shorter than [SHORTEST]. */
data class Window(val from: Double, val to: Double, val length: Double) {
    val span get() = to - from

    fun zoom(factor: Float, anchor: Float, shift: Float): Window {
        val shortest = minOf(SHORTEST, length)
        val span = (span / factor).coerceIn(shortest, length.coerceAtLeast(shortest))
        val at = from + anchor * this.span
        return place(at - anchor * span - shift * span, span)
    }

    fun move(start: Double) = place(start, span)

    private fun place(start: Double, span: Double): Window {
        val from = start.coerceIn(0.0, (length - span).coerceAtLeast(0.0))
        return Window(from, from + span, length)
    }
}

@Composable
private fun Overview(track: SensorTrack, origin: Double, window: Window, onWindow: (Window) -> Unit) {
    val c = DkTheme.colors
    val current by rememberUpdatedState(window)
    val points = remember(track) { outline(track, origin, 0.0, window.length, OVERVIEW_POINTS) }
    val low = remember(track) { track.values.min() }
    val high = remember(track) { track.values.max() }
    Canvas(
        Modifier.fillMaxWidth().height(OVERVIEW_HEIGHT.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val at = offset.x / size.width * current.length
                    onWindow(current.move(at - current.span / 2))
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, drag ->
                    change.consume()
                    onWindow(current.move(current.from + drag / size.width * current.length))
                }
            },
    ) {
        if (window.length <= 0.0) return@Canvas
        val range = (high - low).takeIf { it > 0f } ?: 1f
        fun x(seconds: Double) = (seconds / window.length * size.width).toFloat()
        fun y(value: Float) = size.height - (value - low) / range * size.height
        drawRect(c.accent.copy(alpha = FILL), Offset(x(window.from), 0f), Size((x(window.to) - x(window.from)).coerceAtLeast(2.dp.toPx()), size.height))
        if (points.size > 1) {
            val line = Path().apply {
                moveTo(x(points.first().first), y(points.first().second))
                points.drop(1).forEach { (seconds, value) -> lineTo(x(seconds), y(value)) }
            }
            drawPath(line, c.textFaint, style = Stroke(width = 1.dp.toPx()))
        }
        drawLine(c.accent, Offset(x(window.from), 0f), Offset(x(window.from), size.height), strokeWidth = 2.dp.toPx())
        drawLine(c.accent, Offset(x(window.to), 0f), Offset(x(window.to), size.height), strokeWidth = 2.dp.toPx())
    }
}

@Composable
private fun TrackChart(track: SensorTrack, gauge: Gauge, origin: Double, window: Window, cursor: Double?, onWindow: (Window) -> Unit, onCursor: (Double?) -> Unit) {
    val sensor = track.sensor
    val c = DkTheme.colors
    val typography = MaterialTheme.typography
    val measurer = rememberTextMeasurer()
    val label = typography.labelSmall.copy(color = c.textFaint, fontFeatureSettings = "tnum")
    val current by rememberUpdatedState(window)
    val range = remember(track, window.from, window.to) { indices(track, origin, window.from, window.to) }
    val visible = if (range.isEmpty()) emptyList() else track.values.subList(range.first, range.last + 1)
    val low = visible.minOrNull() ?: 0f
    val high = visible.maxOrNull() ?: 0f
    val pad = ((high - low).takeIf { it > 0f } ?: maxOf(abs(high), 1f)) * MARGIN
    val bottom = low - pad
    val top = high + pad
    val at = cursor?.let { nearest(track, origin + it) }
    Panel {
        Column(Modifier.padding(DkSpace.s4), verticalArrangement = Arrangement.spacedBy(DkSpace.s2)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DkSpace.s3)) {
                Text(sensor.label(), Modifier.weight(1f), style = typography.titleSmall, color = c.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                ValueText(sensor, at?.let { track.values[it] } ?: visible.takeIf { it.isNotEmpty() }?.average()?.toFloat(), typography.titleLarge, gauge = gauge)
            }
            if (visible.isNotEmpty()) {
                MutedText(
                    stringResource(
                        R.string.recording_stats,
                        sensor.number(low),
                        sensor.number(visible.average().toFloat()),
                        sensor.number(high),
                    ),
                )
            }
            UsualText(sensor, gauge, at?.let { track.values[it] })
            var width by remember { mutableIntStateOf(0) }
            val axisPx = with(LocalDensity.current) { AXIS.dp.roundToPx() }
            val points = remember(track, window.from, window.to, width) { outline(track, origin, window.from, window.to, (width - axisPx).coerceAtLeast(1)) }
            Canvas(
                Modifier.fillMaxWidth().height(CHART_HEIGHT.dp)
                    .onSizeChanged { width = it.width }
                    .pointerInput(Unit) {
                        detectTapGestures { offset -> onCursor(time(offset.x, AXIS.dp.toPx(), size.width.toFloat(), current)) }
                    }
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures { change, _ ->
                            change.consume()
                            onCursor(time(change.position.x, AXIS.dp.toPx(), size.width.toFloat(), current))
                        }
                    }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            do {
                                val event = awaitPointerEvent()
                                if (event.changes.count { it.pressed } >= 2) {
                                    val plot = size.width - AXIS.dp.toPx()
                                    val anchor = ((event.calculateCentroid().x - AXIS.dp.toPx()) / plot).coerceIn(0f, 1f)
                                    onWindow(current.zoom(event.calculateZoom(), anchor, event.calculatePan().x / plot))
                                    event.changes.forEach { it.consume() }
                                }
                            } while (event.changes.any { it.pressed })
                        }
                    },
            ) {
                val axis = AXIS.dp.toPx()
                val plot = size.width - axis
                fun x(seconds: Double) = axis + ((seconds - window.from) / window.span.coerceAtLeast(EPSILON) * plot).toFloat()
                fun y(value: Float) = size.height - (value - bottom) / (top - bottom) * size.height
                listOf(top, (top + bottom) / 2, bottom).forEach { value ->
                    val line = y(value).coerceIn(0f, size.height)
                    drawLine(c.line, Offset(axis, line), Offset(size.width, line), strokeWidth = 1.dp.toPx())
                    val text = measurer.measure(sensor.number(value), label)
                    drawText(text, topLeft = Offset(0f, (line - text.size.height / 2).coerceIn(0f, size.height - text.size.height)))
                }
                gauge.usual?.let { usual ->
                    val upper = y(usual.endInclusive).coerceIn(0f, size.height)
                    val lower = y(usual.start).coerceIn(0f, size.height)
                    if (lower > upper) drawRect(c.accentSoft, Offset(axis, upper), Size(plot, lower - upper))
                }
                (1 until TICKS).forEach { tick ->
                    val x = axis + plot * tick / TICKS
                    drawLine(c.line, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.dp.toPx(), pathEffect = DASH)
                }
                listOfNotNull(gauge.warn, gauge.danger, gauge.low).filter { it in bottom..top }.forEach { limit ->
                    drawLine(if (limit == gauge.danger) c.danger else c.warn, Offset(axis, y(limit)), Offset(size.width, y(limit)), strokeWidth = 1.dp.toPx(), pathEffect = DASH)
                }
                if (points.size > 1) {
                    val line = Path().apply {
                        moveTo(x(points.first().first), y(points.first().second))
                        for (index in 1 until points.size) lineTo(x(points[index].first), y(points[index].second))
                    }
                    drawPath(line, c.accent, style = Stroke(width = 2.dp.toPx()))
                } else if (points.size == 1) {
                    drawCircle(c.accent, 3.dp.toPx(), Offset(x(points.first().first), y(points.first().second)))
                }
                if (cursor != null && cursor in window.from..window.to) {
                    drawLine(c.text, Offset(x(cursor), 0f), Offset(x(cursor), size.height), strokeWidth = 1.dp.toPx())
                    at?.let { drawCircle(c.accent, 4.dp.toPx(), Offset(x(track.seconds[it] - origin), y(track.values[it]))) }
                }
            }
            Row(Modifier.fillMaxWidth().padding(start = AXIS.dp)) {
                Text(clock(window.from), style = label)
                Spacer(Modifier.weight(1f))
                Text(clock((window.from + window.to) / 2), style = label)
                Spacer(Modifier.weight(1f))
                Text(clock(window.to), style = label)
            }
        }
    }
}

private fun time(x: Float, axis: Float, width: Float, window: Window): Double? {
    if (window.span <= 0.0 || width <= axis) return null
    return window.from + ((x - axis) / (width - axis)).coerceIn(0f, 1f) * window.span
}

/** The samples between two times, as a range of indices, widened by one on each side so the line runs to the edges. */
private fun indices(track: SensorTrack, origin: Double, from: Double, to: Double): IntRange {
    val seconds = track.seconds
    if (seconds.isEmpty()) return IntRange.EMPTY
    val first = seconds.binarySearch(origin + from).let { if (it < 0) -it - 1 else it }
    val last = seconds.binarySearch(origin + to).let { if (it < 0) -it - 2 else it }
    return (first - 1).coerceAtLeast(0)..(last + 1).coerceAtMost(seconds.lastIndex)
}

private fun nearest(track: SensorTrack, seconds: Double): Int? {
    val times = track.seconds
    if (times.isEmpty()) return null
    val found = times.binarySearch(seconds)
    if (found >= 0) return found
    val after = (-found - 1).coerceAtMost(times.lastIndex)
    val before = (after - 1).coerceAtLeast(0)
    return if (seconds - times[before] <= times[after] - seconds) before else after
}

/**
 * The points to draw between two times, at most two per pixel column: the lowest and highest reading of each column,
 * so a spike stays visible however far out the chart is zoomed.
 */
private fun outline(track: SensorTrack, origin: Double, from: Double, to: Double, columns: Int): List<Pair<Double, Float>> {
    val range = indices(track, origin, from, to)
    if (range.isEmpty()) return emptyList()
    if (range.last - range.first + 1 <= columns * 2) return range.map { track.seconds[it] - origin to track.values[it] }
    val span = (to - from).coerceAtLeast(EPSILON)
    val points = ArrayList<Pair<Double, Float>>(columns * 2)
    var column = -1
    var low = 0
    var high = 0
    fun flush() {
        if (column < 0) return
        listOf(low, high).distinct().sorted().forEach { points += track.seconds[it] - origin to track.values[it] }
    }
    for (index in range) {
        val at = ((track.seconds[index] - origin - from) / span * columns).toInt().coerceIn(0, columns - 1)
        if (at != column) {
            flush()
            column = at
            low = index
            high = index
        } else {
            if (track.values[index] < track.values[low]) low = index
            if (track.values[index] > track.values[high]) high = index
        }
    }
    flush()
    return points
}

private val DASH = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
private const val SHORTEST = 5.0
private const val EPSILON = 1e-6
private const val CHART_HEIGHT = 160
private const val OVERVIEW_HEIGHT = 48
private const val OVERVIEW_POINTS = 400
private const val AXIS = 40
private const val TICKS = 4
private const val MARGIN = 0.1f
private const val FILL = 0.12f
