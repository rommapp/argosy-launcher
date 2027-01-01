package com.nendo.argosy.ui.screens.pattern

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FormatColorFill
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.domain.model.PatternInk
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.dualscreen.selectSwapsRoles
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.ArgosyRow
import com.nendo.argosy.ui.primitives.ChoiceChip
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.primitives.InputGlyph
import com.nendo.argosy.ui.primitives.RowChevron
import com.nendo.argosy.ui.primitives.RowIcon
import com.nendo.argosy.ui.primitives.RowText
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.primitives.rowRestFill
import com.nendo.argosy.ui.retro.pixelPane
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.clickableNoFocus
import com.nendo.argosy.ui.util.scrollEdgeFade

class PatternToolActions(val onPress: (PatternToolButton) -> Unit, val onStamp: (Int) -> Unit)

@Composable
internal fun PatternToolPane(
    state: PatternEditorState,
    layout: PatternLayout,
    actions: PatternToolActions,
    modifier: Modifier = Modifier
) {
    if (layout == PatternLayout.SPLIT) {
        val sizes = ComponentDefaults.PatternEditor
        Row(modifier.height(sizes.splitToolsHeightDp.dp), horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)) {
            Column(
                Modifier.width(sizes.splitToolsWidthDp.dp).fillMaxHeight().pixelPane(),
                verticalArrangement = Arrangement.SpaceBetween
            ) { ToolRows(state, layout, actions) }
            Column(Modifier.weight(1f).fillMaxHeight().pixelPane()) { StampBox(state, layout, actions.onStamp) }
        }
        return
    }
    Column(modifier.pixelPane(), verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
        ToolRows(state, layout, actions)
        if (layout != PatternLayout.COMPACT) StampBox(state, layout, actions.onStamp)
    }
}

@Composable
internal fun PatternStampDrawer(state: PatternEditorState, layout: PatternLayout, actions: PatternToolActions) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
        ToolRows(state, layout, actions, listOf(stampSizes))
        StampBox(state, layout, actions.onStamp)
    }
}

@Composable
private fun ToolRows(
    state: PatternEditorState,
    layout: PatternLayout,
    actions: PatternToolActions,
    rows: List<List<PatternToolButton>> = layout.tools
) {
    val isTall = layout == PatternLayout.WIDE
    rows.forEach { row ->
        if (isTall) headerOver(row.first())?.let { GroupHeader(title = stringResource(it), inset = false) }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            row.forEach { button -> ToolButton(button, state, isTall, actions.onPress) }
        }
    }
}

@StringRes
private fun headerOver(button: PatternToolButton): Int? = when (button) {
    PatternToolButton.PEN -> R.string.pattern_header_tool
    PatternToolButton.SHAPE -> R.string.pattern_header_color
    PatternToolButton.SMALL_STAMP -> R.string.pattern_header_stamps
    else -> null
}

@Composable
private fun RowScope.ToolButton(
    button: PatternToolButton,
    state: PatternEditorState,
    isTall: Boolean,
    onPress: (PatternToolButton) -> Unit
) {
    val focused = state.focus == PatternFocus.Tool(button)
    val chosen = state.sketch.isChosen(button)
    val icon = button.icon
    val ink = button.ink
    when {
        ink != null -> Swatch(ink.color, button, chosen, focused, onPress)
        button == PatternToolButton.STAMPS || button == PatternToolButton.OPTIONS -> ArgosyRow(
            focused = focused,
            restFill = true,
            minHeight = ComponentDefaults.PatternEditor.toolRowHeightDp.dp,
            onClick = { onPress(button) }
        ) {
            RowText(
                label = stringResource(button.labelRes),
                focused = focused,
                chosen = chosen,
                labelMaxLines = 1,
                modifier = Modifier.weight(1f)
            )
            RowChevron(focused)
        }
        button == PatternToolButton.DISCARD || button == PatternToolButton.DONE -> ActionButton(
            label = stringResource(button.labelRes),
            onClick = { onPress(button) },
            modifier = Modifier.weight(1f),
            focused = focused,
            primary = button == PatternToolButton.DONE,
            enabled = button == PatternToolButton.DISCARD || state.canFinish
        )
        isTall && icon != null -> ArgosyRow(
            focused = focused,
            restFill = chosen,
            minHeight = ComponentDefaults.PatternEditor.toolRowHeightDp.dp,
            onClick = { onPress(button) }
        ) {
            RowIcon(icon, focused)
            RowText(label = stringResource(button.labelRes), focused = focused, chosen = chosen, labelMaxLines = 1)
        }
        else -> ChoiceChip(
            label = stringResource(button.labelRes),
            selected = chosen,
            focused = focused,
            onClick = { onPress(button) },
            modifier = Modifier
                .weight(1f)
                .background(LocalArgosyTheme.current.surfaceRaised, RoundedCornerShape(Dimens.radiusControl))
        )
    }
}

@Composable
private fun RowScope.Swatch(
    color: Color,
    button: PatternToolButton,
    chosen: Boolean,
    focused: Boolean,
    onPress: (PatternToolButton) -> Unit
) {
    val theme = LocalArgosyTheme.current
    val shape = RoundedCornerShape(Dimens.radiusControl)
    val label = stringResource(button.labelRes)
    Box(
        Modifier
            .weight(1f)
            .semantics { contentDescription = label }
            .height(ComponentDefaults.PatternEditor.swatchHeightDp.dp)
            .argosyFocusIndicators(focused = focused, indicators = FocusIndicators.Ring, shape = shape)
            .border(
                width = if (chosen) Dimens.borderThick else Dimens.borderThin,
                color = if (chosen) theme.accent else theme.hairlineHigh,
                shape = shape
            )
            .clip(shape)
            .clickableNoFocus { onPress(button) }
            .padding(Dimens.borderThick)
            .background(color, shape)
    )
}

@Composable
private fun ColumnScope.StampBox(state: PatternEditorState, layout: PatternLayout, onStamp: (Int) -> Unit) {
    val grid = rememberLazyGridState()
    val focusedIndex = (state.focus as? PatternFocus.Stamp)?.index
    LaunchedEffect(focusedIndex) { focusedIndex?.let { grid.animateScrollToItem(it) } }
    val height = if (layout != PatternLayout.UPRIGHT) {
        Modifier.weight(1f, fill = false)
    } else {
        Modifier.height(ComponentDefaults.PatternEditor.flatStampBoxHeightDp.dp)
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(layout.stampColumns),
        state = grid,
        modifier = height.scrollEdgeFade(grid),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
    ) {
        items(patternStamps.size, key = { it }) { index ->
            StampTile(
                stamp = patternStamps[index],
                chosen = state.sketch.tool == PatternTool.STAMP && state.sketch.stamp == index,
                focused = focusedIndex == index,
                onClick = { onStamp(index) }
            )
        }
    }
}

@Composable
private fun StampTile(stamp: PatternStamp, chosen: Boolean, focused: Boolean, onClick: () -> Unit) {
    val theme = LocalArgosyTheme.current
    val shape = RoundedCornerShape(Dimens.radiusControl)
    Canvas(
        Modifier
            .aspectRatio(1f)
            .background(if (chosen) theme.surfaceOverlay else rowRestFill(), shape)
            .argosyFocusIndicators(focused = focused, indicators = FocusIndicators.Pill, shape = shape)
            .clip(shape)
            .clickableNoFocus(onClick = onClick)
            .padding(Dimens.spacingXs)
    ) {
        val cell = (size.width / STAMP_ROOM).toInt().coerceAtLeast(1).toFloat()
        val left = (size.width - stamp.width * cell) / 2
        val top = (size.height - stamp.height * cell) / 2
        stamp.cells.forEach { (x, y) ->
            drawRect(theme.textPrimary, Offset(left + x * cell, top + y * cell), Size(cell, cell))
        }
    }
}

private const val STAMP_ROOM = 16

private fun PatternSketch.isChosen(button: PatternToolButton): Boolean = when (button) {
    PatternToolButton.PEN -> tool == PatternTool.PEN
    PatternToolButton.LINE -> tool == PatternTool.LINE
    PatternToolButton.FILL -> tool == PatternTool.FILL
    PatternToolButton.MOVE -> tool == PatternTool.MOVE
    PatternToolButton.SMALL_STAMP -> stampScale == STAMP_SCALES.first()
    PatternToolButton.LARGE_STAMP -> stampScale == STAMP_SCALES.last()
    PatternToolButton.STAMPS -> tool == PatternTool.STAMP
    else -> button.ink == ink
}

private val PatternToolButton.ink: PatternInk?
    get() = when (this) {
        PatternToolButton.SHAPE -> PatternInk.SHAPE
        PatternToolButton.HALF -> PatternInk.HALF
        PatternToolButton.BACK -> PatternInk.BACK
        else -> null
    }

private val PatternToolButton.icon: ImageVector?
    get() = when (this) {
        PatternToolButton.PEN -> Icons.Default.Edit
        PatternToolButton.LINE -> Icons.Default.Timeline
        PatternToolButton.FILL -> Icons.Default.FormatColorFill
        PatternToolButton.MOVE -> Icons.Default.OpenWith
        else -> null
    }

private val PatternToolButton.labelRes: Int
    @StringRes get() = when (this) {
        PatternToolButton.PEN -> R.string.pattern_tool_pen
        PatternToolButton.LINE -> R.string.pattern_tool_line
        PatternToolButton.FILL -> R.string.pattern_tool_fill
        PatternToolButton.MOVE -> R.string.pattern_tool_move
        PatternToolButton.SHAPE -> R.string.pattern_color_shape
        PatternToolButton.HALF -> R.string.pattern_color_half
        PatternToolButton.BACK -> R.string.pattern_color_back
        PatternToolButton.FLIP -> R.string.pattern_action_flip
        PatternToolButton.INVERT -> R.string.pattern_action_invert
        PatternToolButton.CLEAR -> R.string.pattern_action_clear
        PatternToolButton.UNDO -> R.string.pattern_action_undo
        PatternToolButton.REDO -> R.string.pattern_action_redo
        PatternToolButton.SMALL_STAMP -> R.string.pattern_stamp_small
        PatternToolButton.LARGE_STAMP -> R.string.pattern_stamp_large
        PatternToolButton.STAMPS -> R.string.pattern_open_stamps
        PatternToolButton.OPTIONS -> R.string.pattern_open_options
        PatternToolButton.DISCARD -> R.string.pattern_action_discard
        PatternToolButton.DONE -> R.string.pattern_action_done
    }

private val editorButtons = listOf(
    InputButton.X to R.string.pattern_hint_tool,
    InputButton.Y to R.string.pattern_hint_color,
    InputButton.LT to R.string.pattern_hint_undo,
    InputButton.RT to R.string.pattern_hint_redo,
    InputButton.SELECT to R.string.pattern_hint_jump
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PatternButtonHints(modifier: Modifier = Modifier) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
    ) {
        editorButtons.filterNot { it.first == InputButton.SELECT && selectSwapsRoles() }.forEach { (button, label) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
                InputGlyph(button, size = Dimens.iconMd)
                Text(
                    text = stringResource(label),
                    style = LocalArgosyType.current.fact,
                    color = LocalArgosyTheme.current.textSecondary,
                    maxLines = 1
                )
            }
        }
    }
}
