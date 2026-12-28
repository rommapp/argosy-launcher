package com.nendo.argosy.ui.screens.social.milestones

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.data.social.milestones.Milestone
import com.nendo.argosy.ui.common.localName
import com.nendo.argosy.ui.components.milestones.rememberMilestoneColors
import com.nendo.argosy.ui.components.scrollToItemCentered
import com.nendo.argosy.ui.components.shouldFollowFocus
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.screens.social.SocialHeader
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.clickableNoFocus
import com.nendo.argosy.ui.util.scrollEdgeFade

private val Tokens = ComponentDefaults.Milestone

private data class GridRow(val group: MilestoneGroup, val milestones: List<Milestone>, val isFirst: Boolean)

@Composable
internal fun MilestoneGrid(
    state: MilestonePageState,
    columns: Int,
    onTap: (String) -> Unit,
    onShown: (List<String>) -> Unit,
    modifier: Modifier = Modifier
) {
    val rows = remember(state.sections, columns) {
        state.sections.flatMap { section ->
            section.milestones.chunked(columns).mapIndexed { index, row -> GridRow(section.group, row, index == 0) }
        }
    }
    val focusedKey = state.focused?.key
    val focusedRow = rows.indexOfFirst { row -> row.milestones.any { it.key == focusedKey } }
    val listState = rememberLazyListState()
    val reduced = reducedMotion()
    val isTouchMode by rememberUpdatedState(state.isTouchMode)
    var isInitialPass by remember(listState) { mutableStateOf(true) }

    LaunchedEffect(focusedKey, focusedRow) {
        if (focusedRow < 0 || !shouldFollowFocus(isInitialPass, isTouchMode)) return@LaunchedEffect
        isInitialPass = false
        listState.scrollToItemCentered(focusedRow, animate = !reduced)
    }
    LaunchedEffect(rows) {
        snapshotFlow {
            val layout = listState.layoutInfo
            layout.visibleItemsInfo
                .filter { it.offset >= layout.viewportStartOffset && it.offset + it.size <= layout.viewportEndOffset }
                .map { it.index }
        }.collect { visible -> onShown(visible.mapNotNull(rows::getOrNull).flatMap { it.milestones }.map { it.key }) }
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize().scrollEdgeFade(listState),
        verticalArrangement = Arrangement.spacedBy(Tokens.gridGapDp.dp)
    ) {
        itemsIndexed(rows, key = { _, row -> "${row.group.name}_${row.milestones.first().key}" }) { index, row ->
            Column {
                if (row.isFirst) {
                    SocialHeader(
                        title = stringResource(row.group.titleRes),
                        count = stringResource(R.string.milestone_list_total, state.pins.size, state.list?.maxPins ?: 0)
                            .takeIf { row.group == MilestoneGroup.PINNED },
                        modifier = Modifier.padding(top = if (index == 0) 0.dp else Dimens.spacingSm, bottom = Dimens.spacingXs)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(Tokens.gridGapDp.dp)) {
                    row.milestones.forEach { milestone ->
                        val isFocused = milestone.key == focusedKey
                        GridCell(
                            milestone = milestone,
                            isFocused = isFocused,
                            isLifted = isFocused && state.isLifted,
                            showsNew = state.isOwn && milestone.isNew,
                            onClick = { onTap(milestone.key) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    repeat(columns - row.milestones.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

private val MilestoneGroup.titleRes: Int
    get() = when (this) {
        MilestoneGroup.PINNED -> R.string.milestone_list_header_pinned
        MilestoneGroup.EARNED -> R.string.milestone_list_header_earned
        MilestoneGroup.NOT_EARNED -> R.string.milestone_list_header_not_earned
    }

@Composable
private fun GridCell(
    milestone: Milestone,
    isFocused: Boolean,
    isLifted: Boolean,
    showsNew: Boolean,
    onClick: () -> Unit,
    modifier: Modifier
) {
    val shape = RoundedCornerShape(Dimens.radiusControl)
    val liftedFill = rememberMilestoneColors().accent.copy(alpha = Tokens.heldFillAlpha)
    Box(
        modifier = modifier
            .argosyFocusIndicators(focused = isFocused, indicators = FocusIndicators.ListRow, shape = shape)
            .then(if (isLifted) Modifier.background(liftedFill, shape) else Modifier)
            .clip(shape)
            .clickableNoFocus(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = Dimens.spacingSm),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
        ) {
            MilestoneBadge(milestone = milestone, size = Tokens.gridMedalDp.dp, showsNew = showsNew)
            MilestoneName(name = milestone.localName(), isEarned = milestone.isEarned)
        }
        if (isLifted) LiftedArrows()
    }
}

@Composable
private fun BoxScope.LiftedArrows() {
    val color = LocalArgosyTheme.current.textPrimary
    val side = Tokens.heldArrowDp.dp
    val top = Dimens.spacingSm + Tokens.gridMedalDp.dp / 2 - side
    listOf(Alignment.TopStart, Alignment.TopEnd).forEach { corner ->
        Canvas(modifier = Modifier.align(corner).padding(top = top, start = Dimens.spacingXs, end = Dimens.spacingXs).size(side, side * 2)) {
            val pointsLeft = corner == Alignment.TopStart
            val tip = if (pointsLeft) 0f else size.width
            val base = size.width - tip
            drawPath(
                path = Path().apply {
                    moveTo(tip, size.height / 2)
                    lineTo(base, 0f)
                    lineTo(base, size.height)
                    close()
                },
                color = color
            )
        }
    }
}
