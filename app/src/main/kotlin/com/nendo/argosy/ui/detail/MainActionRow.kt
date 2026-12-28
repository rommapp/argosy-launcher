package com.nendo.argosy.ui.detail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp

private enum class ButtonSlot { MAIN, LABELLED, ICON_ONLY }

/**
 * A detail page's buttons: [main] and the [rest] in one row where they fit, and on two lines where
 * they do not. The rest lose their labels when those fit neither way. [mainLast] puts the main
 * button after the rest, on the row and on the lines.
 */
@Composable
fun MainActionRow(
    gap: Dp,
    main: @Composable () -> Unit,
    rest: @Composable (iconOnly: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    mainLast: Boolean = false,
    onStackedChange: (Boolean) -> Unit = {}
) {
    val stackedState = remember { mutableStateOf(false) }
    LaunchedEffect(stackedState.value) { onStackedChange(stackedState.value) }
    SubcomposeLayout(modifier = modifier) { constraints ->
        val gapPx = gap.roundToPx()
        val mainMeasurable = subcompose(ButtonSlot.MAIN, main).first()
        val mainWidth = mainMeasurable.maxIntrinsicWidth(constraints.maxHeight)
        val labelled = subcompose(ButtonSlot.LABELLED) { rest(false) }
        val labelledWidths = labelled.map { it.maxIntrinsicWidth(constraints.maxHeight) }
        val labelledRow = mainWidth + labelledWidths.sum() + gapPx * labelledWidths.size
        val labelledStackedRest = (labelledWidths.maxOrNull() ?: 0) * labelledWidths.size +
            gapPx * (labelledWidths.size - 1).coerceAtLeast(0)
        val iconOnly = labelledRow > constraints.maxWidth && labelledStackedRest > constraints.maxWidth
        val restMeasurables = if (iconOnly) subcompose(ButtonSlot.ICON_ONLY) { rest(true) } else labelled
        val restWidths = if (iconOnly) {
            restMeasurables.map { it.maxIntrinsicWidth(constraints.maxHeight) }
        } else {
            labelledWidths
        }
        val rowWidth = mainWidth + restWidths.sum() + gapPx * restWidths.size
        val stacked = restMeasurables.size > 1 && rowWidth > constraints.maxWidth
        stackedState.value = stacked
        if (!stacked) {
            val measurables = if (mainLast) restMeasurables + mainMeasurable else listOf(mainMeasurable) + restMeasurables
            val placeables = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
            val height = placeables.maxOfOrNull { it.height } ?: 0
            layout(rowWidth.coerceAtMost(constraints.maxWidth), height) {
                var x = 0
                placeables.forEach { placeable ->
                    placeable.placeRelative(x, (height - placeable.height) / 2)
                    x += placeable.width + gapPx
                }
            }
        } else {
            val restCount = restMeasurables.size
            val width = maxOf(mainWidth, restWidths.max() * restCount + gapPx * (restCount - 1))
                .coerceAtMost(constraints.maxWidth)
            val restWidth = (width - gapPx * (restCount - 1)) / restCount
            val mainPlaceable = mainMeasurable.measure(Constraints.fixedWidth(width))
            val restPlaceables = restMeasurables.map { it.measure(Constraints.fixedWidth(restWidth)) }
            val restHeight = restPlaceables.maxOf { it.height }
            layout(width, mainPlaceable.height + gapPx + restHeight) {
                mainPlaceable.placeRelative(0, if (mainLast) restHeight + gapPx else 0)
                val restTop = if (mainLast) 0 else mainPlaceable.height + gapPx
                restPlaceables.forEachIndexed { index, placeable ->
                    placeable.placeRelative(index * (restWidth + gapPx), restTop + (restHeight - placeable.height) / 2)
                }
            }
        }
    }
}
