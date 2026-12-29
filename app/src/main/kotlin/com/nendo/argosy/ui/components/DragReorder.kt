package com.nendo.argosy.ui.components

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.zIndex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Hold-drag-drop reorder state for a LazyColumn whose items map 1:1 to a flat keyed list. */
@Stable
class DragReorderState internal constructor(
    private val listState: LazyListState,
    scope: CoroutineScope,
    private val canDrag: (Any) -> Boolean,
    private val onLift: (Any) -> Unit,
    private val onMove: (Any, Int) -> Unit,
    private val onDrop: () -> Unit
) {
    var draggingKey by mutableStateOf<Any?>(null)
        private set

    private var liftedTop = 0f
    private var totalDrag by mutableFloatStateOf(0f)
    private var expectedIndex = -1
    private val autoscroller = EdgeAutoscroller(listState, scope) { resolveMove() }

    /** Viewport-relative translation pinning the dragged item to the pointer; 0 for other keys. */
    fun itemTranslation(key: Any): Float {
        if (draggingKey != key) return 0f
        val item = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key } ?: return 0f
        return liftedTop + totalDrag - item.offset
    }

    internal fun startDrag(position: Offset) {
        val item = listState.layoutInfo.visibleItemsInfo.firstOrNull {
            position.y >= it.offset && position.y < it.offset + it.size
        } ?: return
        if (!canDrag(item.key)) return
        draggingKey = item.key
        liftedTop = item.offset.toFloat()
        totalDrag = 0f
        expectedIndex = item.index
        onLift(item.key)
    }

    internal fun drag(deltaY: Float) {
        if (draggingKey == null) return
        totalDrag += deltaY
        resolveMove()
        updateAutoscroll()
    }

    internal fun endDrag() {
        autoscroller.stop()
        if (draggingKey == null) return
        draggingKey = null
        totalDrag = 0f
        onDrop()
    }

    private fun draggedItem() = draggingKey?.let { key ->
        listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }
    }

    private fun resolveMove() {
        val key = draggingKey ?: return
        val item = draggedItem() ?: return
        val draggedCenter = liftedTop + totalDrag + item.size / 2f
        val target = listState.layoutInfo.visibleItemsInfo.firstOrNull {
            it.key != key && canDrag(it.key) &&
                draggedCenter >= it.offset && draggedCenter < it.offset + it.size
        } ?: return
        if (target.index == expectedIndex) return
        expectedIndex = target.index
        onMove(key, target.index)
    }

    private fun updateAutoscroll() {
        val item = draggedItem() ?: return
        val top = liftedTop + totalDrag
        autoscroller.update(edgeScrollSpeed(listState.layoutInfo, top, top + item.size, item.size * 0.75f))
    }
}

internal fun edgeScrollSpeed(layout: LazyListLayoutInfo, leading: Float, trailing: Float, edge: Float): Float =
    edgeScrollSpeed(layout.viewportStartOffset..layout.viewportEndOffset, leading, trailing, edge)

internal fun edgeScrollSpeed(viewport: IntRange, leading: Float, trailing: Float, edge: Float): Float = when {
    leading < viewport.first + edge -> -(viewport.first + edge - leading) / edge * MAX_SCROLL_STEP
    trailing > viewport.last - edge -> (trailing - (viewport.last - edge)) / edge * MAX_SCROLL_STEP
    else -> 0f
}

internal class EdgeAutoscroller(
    private val listState: ScrollableState,
    private val scope: CoroutineScope,
    private val onScrolled: (Float) -> Unit
) {
    private var job: Job? = null
    private var speed = 0f

    fun update(next: Float) {
        speed = next
        if (speed == 0f) {
            stop()
            return
        }
        if (job?.isActive == true) return
        job = scope.launch {
            while (isActive && speed != 0f) {
                val consumed = listState.scrollBy(speed)
                if (consumed == 0f) break
                onScrolled(consumed)
                delay(FRAME_MILLIS)
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }
}

internal const val MAX_SCROLL_STEP = 12f
private const val FRAME_MILLIS = 16L

@Composable
fun rememberDragReorderState(
    listState: LazyListState,
    canDrag: (Any) -> Boolean,
    onLift: (Any) -> Unit,
    onMove: (Any, Int) -> Unit,
    onDrop: () -> Unit
): DragReorderState {
    val scope = rememberCoroutineScope()
    val canDragCurrent = rememberUpdatedState(canDrag)
    val onLiftCurrent = rememberUpdatedState(onLift)
    val onMoveCurrent = rememberUpdatedState(onMove)
    val onDropCurrent = rememberUpdatedState(onDrop)
    return remember(listState, scope) {
        DragReorderState(
            listState = listState,
            scope = scope,
            canDrag = { canDragCurrent.value(it) },
            onLift = { onLiftCurrent.value(it) },
            onMove = { key, index -> onMoveCurrent.value(key, index) },
            onDrop = { onDropCurrent.value() }
        )
    }
}

fun Modifier.dragReorderContainer(state: DragReorderState): Modifier =
    pointerInput(state) {
        detectDragGesturesAfterLongPress(
            onDragStart = { offset -> state.startDrag(offset) },
            onDrag = { change, amount ->
                if (state.draggingKey != null) {
                    change.consume()
                    state.drag(amount.y)
                }
            },
            onDragEnd = { state.endDrag() },
            onDragCancel = { state.endDrag() }
        )
    }

fun Modifier.dragReorderItem(state: DragReorderState, key: Any): Modifier =
    if (state.draggingKey == key) {
        this
            .zIndex(1f)
            .graphicsLayer { translationY = state.itemTranslation(key) }
    } else {
        this
    }
