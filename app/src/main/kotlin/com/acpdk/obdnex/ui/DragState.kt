package com.acpdk.obdnex.ui

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.grid.LazyGridItemInfo
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toOffset
import androidx.compose.ui.unit.toSize
import kotlin.math.hypot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

class DragState(
    private val grid: LazyGridState,
    private val scope: CoroutineScope,
    private val reach: Float,
    private val movable: (Any) -> Boolean,
    private val onLift: () -> Unit,
    private val onMove: (Any, Any) -> Unit,
) {

    var key by mutableStateOf<Any?>(null)
        private set

    private var start = Offset.Zero
    private var touch = Offset.Zero
    private var swapped: Any? = null
    private var dragged by mutableStateOf(Offset.Zero)

    val translation: Offset
        get() = item(key)?.let { start + dragged - it.offset.toOffset() } ?: Offset.Zero

    fun begin(position: Offset) {
        val item = items().firstOrNull { it.distanceTo(position) == 0f } ?: return
        key = item.key
        start = item.offset.toOffset()
        touch = position
        swapped = null
        dragged = Offset.Zero
        onLift()
    }

    fun drag(delta: Offset) {
        val current = item(key) ?: return
        dragged += delta
        val size = current.size.toSize()
        val top = start.y + dragged.y
        val finger = touch + dragged
        val target = items()
            .filter { it.key != current.key }
            .minByOrNull { it.distanceTo(finger) }
            ?.takeIf { it.distanceTo(finger) <= reach }
        if (target?.key != swapped) swapped = null
        if (target != null && swapped == null) {
            swapped = target.key
            if (minOf(current.index, target.index) == grid.firstVisibleItemIndex) {
                grid.requestScrollToItem(grid.firstVisibleItemIndex, grid.firstVisibleItemScrollOffset)
            }
            onMove(current.key, target.key)
        }
        val overflow = when {
            top + size.height > grid.layoutInfo.viewportEndOffset -> top + size.height - grid.layoutInfo.viewportEndOffset
            top < grid.layoutInfo.viewportStartOffset -> top - grid.layoutInfo.viewportStartOffset
            else -> 0f
        }
        if (overflow != 0f) {
            scope.launch {
                val scrolled = Offset(0f, grid.scrollBy(overflow))
                start -= scrolled
                touch -= scrolled
            }
        }
    }

    fun end() {
        key = null
        dragged = Offset.Zero
    }

    private fun items() = grid.layoutInfo.visibleItemsInfo.filter { movable(it.key) }

    private fun item(key: Any?) = grid.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }

    private fun LazyGridItemInfo.distanceTo(point: Offset): Float {
        val x = maxOf(offset.x - point.x, 0f, point.x - offset.x - size.width)
        val y = maxOf(offset.y - point.y, 0f, point.y - offset.y - size.height)
        return hypot(x, y)
    }
}

@Composable
fun rememberDragState(grid: LazyGridState, movable: (Any) -> Boolean, onMove: (Any, Any) -> Unit): DragState {
    val scope = rememberCoroutineScope()
    val move by rememberUpdatedState(onMove)
    val canMove by rememberUpdatedState(movable)
    val reach = with(LocalDensity.current) { REACH.dp.toPx() }
    val haptics = LocalHapticFeedback.current
    return remember(grid) {
        DragState(grid, scope, reach, { canMove(it) }, { haptics.performHapticFeedback(HapticFeedbackType.LongPress) }) { from, to -> move(from, to) }
    }
}

fun Modifier.dragToReorder(state: DragState) = pointerInput(state) {
    detectDragGesturesAfterLongPress(
        onDragStart = state::begin,
        onDrag = { change, amount ->
            change.consume()
            state.drag(amount)
        },
        onDragEnd = state::end,
        onDragCancel = state::end,
    )
}

private const val REACH = 16
