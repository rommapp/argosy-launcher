package com.nendo.argosy.ui.primitives

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import com.nendo.argosy.ui.theme.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.PixelLook
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.clickableNoFocus

val rowGap: Dp get() = ComponentDefaults.RowFrame.gapDp.dp
val rowPaddingHorizontal: Dp get() = ComponentDefaults.RowFrame.paddingHorizontalDp.dp
val rowPaddingVertical: Dp get() = ComponentDefaults.RowFrame.paddingVerticalDp.dp

/**
 * The soft resting fill of a settings row, shared by the cards that sit among those rows so a
 * page has one backing.
 */
@Composable
fun rowRestFill(): Color = LocalArgosyTheme.current.textPrimary.copy(alpha = ComponentDefaults.RowFrame.restFillAlpha)

/**
 * The frame every row shares. [restFill] is the soft resting fill of a settings row; a menu row
 * is bare at rest. [radius] is the control radius, or the nested radius close inside a pane.
 * A disabled row takes no touch, and a host never passes one as [focused].
 */
@Composable
fun rowFrameModifier(
    focused: Boolean,
    enabled: Boolean = true,
    critical: Boolean = false,
    restFill: Boolean = false,
    radius: Dp = Dimens.radiusControl,
    minHeight: Dp = Dimens.menuRowHeight,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
): Modifier {
    val theme = LocalArgosyTheme.current
    val shape = RoundedCornerShape(radius)
    val rest = if (restFill) {
        Modifier.background(rowRestFill(), shape)
    } else {
        Modifier
    }
    val click = when {
        onClick == null || !enabled -> Modifier
        onLongClick != null -> Modifier.clickableNoFocus(onClick = onClick, onLongClick = onLongClick)
        else -> Modifier.clickableNoFocus(onClick = onClick)
    }
    return Modifier
        .fillMaxWidth()
        .heightIn(min = minHeight)
        .then(rest)
        .argosyFocusIndicators(
            focused = focused,
            indicators = FocusIndicators.ListRow,
            tint = if (critical) theme.statusCritical else null,
            shape = shape,
        )
        .clip(shape)
        .alpha(if (enabled) 1f else ComponentDefaults.RowFrame.disabledContentAlpha)
        .then(click)
        .padding(horizontal = rowPaddingHorizontal, vertical = rowPaddingVertical)
}

/**
 * A row on the shared frame. [content] is the label line: leading icon, label, trailing control.
 * [below] sits under it at full width, for a control that drops beneath its label.
 */
@Composable
fun ArgosyRow(
    focused: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    critical: Boolean = false,
    restFill: Boolean = false,
    radius: Dp = Dimens.radiusControl,
    minHeight: Dp = Dimens.menuRowHeight,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    below: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    Column(
        modifier = modifier.then(
            rowFrameModifier(
                focused = focused,
                enabled = enabled,
                critical = critical,
                restFill = restFill,
                radius = radius,
                minHeight = minHeight,
                onClick = onClick,
                onLongClick = onLongClick,
            )
        ),
        verticalArrangement = Arrangement.Center,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(rowGap),
            content = content,
        )
        if (below != null) below()
    }
}

/**
 * The colour of a row's label. The critical colour marks a destructive row and the accent marks
 * the chosen value; focus lifts the label onto the focus fill.
 */
@Composable
fun rowLabelColor(focused: Boolean, critical: Boolean = false, chosen: Boolean = false): Color {
    val theme = LocalArgosyTheme.current
    return when {
        critical -> if (focused) criticalOnFocus() else theme.statusCritical
        focused -> theme.focusLabel
        chosen -> theme.accentInk
        else -> theme.textPrimary
    }
}

/**
 * The colour of a destructive label on its focus fill, which is solid red in the 16-bit look.
 */
@Composable
fun criticalOnFocus(): Color =
    if (PixelLook.isOn) LocalArgosyTheme.current.focusLabel else LocalArgosyTheme.current.statusCritical

@Composable
fun rowSupportingColor(): Color = LocalArgosyTheme.current.textSecondary

@Composable
fun rowIconTint(focused: Boolean, critical: Boolean = false): Color {
    val theme = LocalArgosyTheme.current
    return when {
        critical -> if (focused) criticalOnFocus() else theme.statusCritical
        focused -> theme.focusLabel
        else -> theme.textSecondary
    }
}

@Composable
fun rowValueColor(focused: Boolean, chosen: Boolean = false): Color {
    val theme = LocalArgosyTheme.current
    return when {
        focused -> theme.textPrimary
        chosen -> theme.accentInk
        else -> theme.textSecondary
    }
}

@Composable
fun RowIcon(
    icon: ImageVector,
    focused: Boolean,
    modifier: Modifier = Modifier,
    critical: Boolean = false,
    tint: Color? = null,
    size: Dp = Dimens.iconMd,
    contentDescription: String? = null,
) {
    Icon(
        imageVector = icon,
        contentDescription = contentDescription,
        tint = tint ?: rowIconTint(focused, critical),
        modifier = modifier.size(size),
    )
}

/**
 * A row's text block: the label in the Row step, [supporting] under it and [overline] above it at
 * secondary strength. [labelTrailing] sits on the label's own line, after it.
 */
@Composable
fun RowText(
    label: String,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    overline: String? = null,
    focused: Boolean = false,
    critical: Boolean = false,
    chosen: Boolean = false,
    supportingColor: Color? = null,
    labelStyle: TextStyle = LocalArgosyType.current.row,
    supportingStyle: TextStyle = LocalArgosyType.current.body,
    labelMaxLines: Int = Int.MAX_VALUE,
    supportingMaxLines: Int = Int.MAX_VALUE,
    labelTrailing: (@Composable RowScope.() -> Unit)? = null,
) {
    Column(modifier = modifier) {
        if (overline != null) {
            Text(
                text = overline,
                style = LocalArgosyType.current.caption,
                color = rowSupportingColor(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
        ) {
            Text(
                text = label,
                style = labelStyle,
                color = rowLabelColor(focused, critical, chosen),
                maxLines = labelMaxLines,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (labelTrailing != null) labelTrailing()
        }
        if (supporting != null) {
            Text(
                text = supporting,
                style = supportingStyle,
                color = supportingColor ?: rowSupportingColor(),
                maxLines = supportingMaxLines,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

enum class RowChevronDirection { Right, Down }

/**
 * The trailing chevron: right on a navigation row, down on a value that opens a list.
 */
@Composable
fun RowChevron(
    focused: Boolean,
    modifier: Modifier = Modifier,
    direction: RowChevronDirection = RowChevronDirection.Right,
) {
    Icon(
        imageVector = when (direction) {
            RowChevronDirection.Right -> Icons.Default.ChevronRight
            RowChevronDirection.Down -> Icons.Default.KeyboardArrowDown
        },
        contentDescription = null,
        tint = rowValueColor(focused),
        modifier = modifier.size(Dimens.iconSm),
    )
}

/**
 * A trailing value. With [onOpen] it is the list form of an enum: the current value and a down
 * chevron, and a tap opens the list. Without it the value is a readout.
 */
@Composable
fun RowValue(
    text: String,
    focused: Boolean,
    modifier: Modifier = Modifier,
    chosen: Boolean = false,
    onOpen: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .widthIn(max = ComponentDefaults.RowFrame.valueMaxWidthDp.dp)
            .then(if (onOpen != null) Modifier.clickableNoFocus(onClick = onOpen) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs),
    ) {
        Text(
            text = text,
            style = LocalArgosyType.current.body,
            color = rowValueColor(focused, chosen),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (onOpen != null) RowChevron(focused = focused, direction = RowChevronDirection.Down)
    }
}

@Composable
fun RowChosenMark(modifier: Modifier = Modifier, contentDescription: String? = null) {
    Icon(
        imageVector = Icons.Default.Check,
        contentDescription = contentDescription,
        tint = LocalArgosyTheme.current.accentInk,
        modifier = modifier.size(Dimens.iconSm),
    )
}

/**
 * The verb an action row carries at its trailing end, with the [icon] of its action.
 */
@Composable
fun RowActionButton(
    label: String,
    icon: ImageVector,
    focused: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    critical: Boolean = false,
) {
    ActionButton(
        label = label,
        onClick = onClick,
        modifier = modifier,
        focused = focused && enabled,
        accentColor = if (critical) LocalArgosyTheme.current.statusCritical else null,
        enabled = enabled,
        icon = icon,
    )
}

@Composable
fun RowResetButton(onReset: () -> Unit, contentDescription: String, modifier: Modifier = Modifier) {
    val theme = LocalArgosyTheme.current
    Box(
        modifier = modifier
            .size(Dimens.iconMd)
            .clip(CircleShape)
            .background(theme.surfaceSunken)
            .clickableNoFocus(onClick = onReset),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Default.Close,
            contentDescription = contentDescription,
            tint = theme.textSecondary,
            modifier = Modifier.size(Dimens.iconXs),
        )
    }
}

@Composable
fun RowBadge(text: String, modifier: Modifier = Modifier) {
    val theme = LocalArgosyTheme.current
    Box(
        modifier = modifier
            .background(theme.accent, RoundedCornerShape(Dimens.radiusSmall))
            .padding(horizontal = Dimens.spacingXs, vertical = Dimens.borderMedium),
    ) {
        Text(text = text, style = LocalArgosyType.current.caption, color = theme.onAccent, maxLines = 1)
    }
}

/**
 * A row whose control is a sliding pill. The pill sits at the trailing end of the label line
 * until it is wider than half the row or leaves no room for the label, and then drops under the
 * label and spans the row. [label] receives the modifier its text block takes. [footer] sits
 * under everything else.
 */
@Composable
fun PillRowLayout(
    labelText: String,
    pillWidth: Dp,
    focused: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    restFill: Boolean = false,
    minHeight: Dp = Dimens.menuRowHeight,
    alwaysStacked: Boolean = false,
    onClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    label: @Composable RowScope.(Modifier) -> Unit,
    pill: @Composable (Modifier) -> Unit,
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val labelStyle = LocalArgosyType.current.row
    val labelWidth = remember(labelText, labelStyle, density) {
        with(density) { measurer.measure(labelText, labelStyle).size.width.toDp() }
    }
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val contentWidth = maxWidth - rowPaddingHorizontal * 2
        val leadingWidth = if (leading != null) Dimens.iconMd + rowGap else 0.dp
        val inline = !alwaysStacked &&
            pillWidth <= contentWidth * ComponentDefaults.RowFrame.pillMaxRowShareRatio &&
            leadingWidth + labelWidth + rowGap + pillWidth <= contentWidth
        val underLabel: @Composable ColumnScope.() -> Unit = {
            if (!inline) pill(Modifier.fillMaxWidth().padding(top = Dimens.spacingXs))
            if (footer != null) footer()
        }
        ArgosyRow(
            focused = focused,
            enabled = enabled,
            restFill = restFill,
            minHeight = minHeight,
            onClick = onClick,
            below = if (inline && footer == null) null else underLabel,
        ) {
            if (leading != null) leading()
            label(Modifier.weight(1f))
            if (inline) pill(Modifier.width(pillWidth))
        }
    }
}
