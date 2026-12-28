package com.nendo.argosy.ui.primitives

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

private enum class HeaderSlot { TITLE, LABELLED, ICON_ONLY }

internal fun headerActionsKeepLabels(titleWidth: Int, labelledWidth: Int, gap: Int, available: Int): Boolean =
    titleWidth + gap + labelledWidth <= available

/**
 * A page header: [title] at the start and [actions] at the end of the full width. [actions] draws
 * its labels while [titleWidth], the width the name needs uncut, fits beside them, and icons alone
 * past that.
 */
@Composable
fun HeaderActionsRow(
    titleWidth: Dp,
    actions: @Composable (labelled: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    gap: Dp = Dimens.spacingSm,
    verticalAlignment: Alignment.Vertical = Alignment.CenterVertically,
    title: @Composable () -> Unit
) {
    SubcomposeLayout(modifier = modifier) { constraints ->
        val available = constraints.maxWidth
        val gapPx = gap.roundToPx()
        val loose = Constraints(maxWidth = available, maxHeight = constraints.maxHeight)
        val labelled = subcompose(HeaderSlot.LABELLED) { Box { actions(true) } }.first()
        val keepsLabels = headerActionsKeepLabels(
            titleWidth = titleWidth.roundToPx(),
            labelledWidth = labelled.maxIntrinsicWidth(constraints.maxHeight),
            gap = gapPx,
            available = available
        )
        val shown = if (keepsLabels) labelled else subcompose(HeaderSlot.ICON_ONLY) { Box { actions(false) } }.first()
        val actionsPlaceable = shown.measure(loose)
        val titleRoom = (available - actionsPlaceable.width - gapPx).coerceAtLeast(0)
        val titlePlaceable = subcompose(HeaderSlot.TITLE) { Box { title() } }.first()
            .measure(Constraints(maxWidth = titleRoom, maxHeight = constraints.maxHeight))
        val height = maxOf(titlePlaceable.height, actionsPlaceable.height)
        layout(available, height) {
            titlePlaceable.placeRelative(0, verticalAlignment.align(titlePlaceable.height, height))
            actionsPlaceable.placeRelative(
                available - actionsPlaceable.width,
                verticalAlignment.align(actionsPlaceable.height, height)
            )
        }
    }
}

/**
 * The width [text] takes on one line in [style], the screen title style unless given.
 */
@Composable
fun rememberTitleWidth(text: String, style: TextStyle = LocalArgosyType.current.screenTitle): Dp {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(text, style, density) {
        with(density) { measurer.measure(text = text, style = style, maxLines = 1, softWrap = false).size.width.toDp() }
    }
}

/**
 * A page header's button, with its [label] beside the icon or, not [labelled], as the icon alone.
 */
@Composable
fun HeaderActionButton(
    label: String,
    icon: ImageVector,
    labelled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    focused: Boolean = false,
    enabled: Boolean = true,
    glyph: InputButton? = null,
    raised: Boolean = false
) {
    if (labelled) {
        ActionButton(
            label = label,
            onClick = onClick,
            modifier = modifier,
            focused = focused,
            enabled = enabled,
            glyph = glyph,
            icon = icon,
            raised = raised
        )
        return
    }
    if (glyph == null) {
        IconActionButton(
            icon = icon,
            contentDescription = label,
            onClick = onClick,
            modifier = modifier.raisedButtonFill(raised),
            focused = focused,
            enabled = enabled
        )
        return
    }
    ActionButton(
        onClick = onClick,
        modifier = modifier.raisedButtonFill(raised),
        focused = focused,
        enabled = enabled
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = actionButtonIconColor(focused = focused, enabled = enabled),
            modifier = Modifier.size(ComponentDefaults.ActionButton.iconSize.dp)
        )
        Spacer(modifier = Modifier.width(Dimens.spacingSm))
        InputGlyph(button = glyph, tint = actionButtonLabelColor(focused = focused, enabled = enabled))
    }
}
