package com.nendo.argosy.ui.components

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.lazy.grid.LazyGridItemInfo
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.toOffset
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.zIndex
import kotlinx.coroutines.CoroutineScope

private const val EDGE_RATIO = 0.5f

/**
 * [DragReorderState] for a vertical grid, where an item is dragged both ways.
 */
@Stable
class GridDragReorderState internal constructor(
    private val gridState: LazyGridState,
    scope: CoroutineScope,
    private val canDrag: (Any) -> Boolean,
    private val onLift: (Any) -> Unit,
    private val onMove: (Int) -> Unit,
    private val onDrop: () -> Unit
) {
    var draggingKey by mutableStateOf<Any?>(null)
        private set

    private var liftedAt = Offset.Zero
    private var totalDrag by mutableStateOf(Offset.Zero)
    private var expectedIndex = -1
    private val autoscroller = EdgeAutoscroller(gridState, scope) { resolveMove() }

    fun itemTranslation(key: Any): Offset {
        if (draggingKey != key) return Offset.Zero
        val item = itemOf(key) ?: return Offset.Zero
        return liftedAt + totalDrag - item.offset.toOffset()
    }

    internal fun startDrag(position: Offset) {
        val inContent = position - Offset(0f, gridState.layoutInfo.beforeContentPadding.toFloat())
        val item = gridState.layoutInfo.visibleItemsInfo.firstOrNull { inContent in it.bounds() } ?: return
        if (!canDrag(item.key)) return
        draggingKey = item.key
        liftedAt = item.offset.toOffset()
        totalDrag = Offset.Zero
        expectedIndex = item.index
        onLift(item.key)
    }

    internal fun drag(amount: Offset) {
        val key = draggingKey ?: return
        totalDrag += amount
        resolveMove()
        val item = itemOf(key) ?: return
        val top = (liftedAt + totalDrag).y
        val viewport = gridState.layoutInfo.viewportStartOffset..gridState.layoutInfo.viewportEndOffset
        autoscroller.update(edgeScrollSpeed(viewport, top, top + item.size.height, item.size.height * EDGE_RATIO))
    }

    internal fun endDrag() {
        autoscroller.stop()
        if (draggingKey == null) return
        draggingKey = null
        totalDrag = Offset.Zero
        onDrop()
    }

    private fun itemOf(key: Any): LazyGridItemInfo? =
        gridState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }

    private fun resolveMove() {
        val key = draggingKey ?: return
        val item = itemOf(key) ?: return
        val center = Rect(liftedAt + totalDrag, item.size.toSize()).center
        val target = gridState.layoutInfo.visibleItemsInfo.firstOrNull {
            it.key != key && canDrag(it.key) && center in it.bounds()
        } ?: return
        if (target.index == expectedIndex) return
        expectedIndex = target.index
        onMove(target.index)
    }

    private fun LazyGridItemInfo.bounds() = Rect(offset.toOffset(), size.toSize())
}

@Composable
fun rememberGridDragReorderState(
    gridState: LazyGridState,
    canDrag: (Any) -> Boolean,
    onLift: (Any) -> Unit,
    onMove: (Int) -> Unit,
    onDrop: () -> Unit
): GridDragReorderState {
    val scope = rememberCoroutineScope()
    val canDragCurrent = rememberUpdatedState(canDrag)
    val onLiftCurrent = rememberUpdatedState(onLift)
    val onMoveCurrent = rememberUpdatedState(onMove)
    val onDropCurrent = rememberUpdatedState(onDrop)
    return remember(gridState, scope) {
        GridDragReorderState(
            gridState = gridState,
            scope = scope,
            canDrag = { canDragCurrent.value(it) },
            onLift = { onLiftCurrent.value(it) },
            onMove = { onMoveCurrent.value(it) },
            onDrop = { onDropCurrent.value() }
        )
    }
}

/**
 * Lets a held item be dragged. [sidePadding] is the grid's content padding beside its first column.
 */
fun Modifier.gridDragReorderContainer(state: GridDragReorderState, sidePadding: Dp): Modifier = pointerInput(state, sidePadding) {
    detectDragGesturesAfterLongPress(
        onDragStart = { state.startDrag(it - Offset(sidePadding.toPx(), 0f)) },
        onDrag = { change, amount ->
            if (state.draggingKey != null) {
                change.consume()
                state.drag(amount)
            }
        },
        onDragEnd = { state.endDrag() },
        onDragCancel = { state.endDrag() }
    )
}

fun Modifier.gridDragReorderItem(state: GridDragReorderState, key: Any): Modifier =
    if (state.draggingKey == key) {
        this
            .zIndex(1f)
            .graphicsLayer {
                val offset = state.itemTranslation(key)
                translationX = offset.x
                translationY = offset.y
            }
    } else {
        this
    }
