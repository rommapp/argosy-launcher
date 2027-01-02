package com.nendo.argosy.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.nendo.argosy.ui.primitives.ArgosyToggle
import com.nendo.argosy.ui.primitives.ArgosyTrackSlider
import com.nendo.argosy.ui.primitives.EnumForm
import com.nendo.argosy.ui.primitives.EnumHost
import com.nendo.argosy.ui.primitives.FocusedEnumPickerRequest
import com.nendo.argosy.ui.primitives.RowActionButton
import com.nendo.argosy.ui.primitives.RowIcon
import com.nendo.argosy.ui.primitives.RowValue
import com.nendo.argosy.ui.primitives.SegmentedControl
import com.nendo.argosy.ui.primitives.SwitchChip
import com.nendo.argosy.ui.primitives.SwitchedTrackSlider
import com.nendo.argosy.ui.primitives.ValueRowClaim
import com.nendo.argosy.ui.primitives.ValueRowKind
import com.nendo.argosy.ui.primitives.enumForm
import com.nendo.argosy.ui.primitives.rememberSwitchedPhase
import com.nendo.argosy.ui.primitives.rowFrameModifier
import com.nendo.argosy.ui.primitives.rowPaddingHorizontal
import com.nendo.argosy.ui.primitives.rowSupportingColor
import com.nendo.argosy.ui.primitives.segmentedInlineWidth
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.nestedRadius
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.primitives.InputGlyph
import com.nendo.argosy.ui.util.clickableNoFocus
import kotlin.math.roundToInt

private fun leadingSlotWidth(): Dp = ComponentDefaults.SwitchedSlider.chipSizeDp.dp

@Composable
fun quickPercentLabel(fraction: Float): String =
    stringResource(R.string.ui_quick_settings_percent, (fraction * 100f).roundToInt())

internal fun Modifier.quickPanelHeaderPadding(): Modifier = padding(
    start = Dimens.spacingSm + rowPaddingHorizontal,
    end = Dimens.spacingSm + rowPaddingHorizontal,
    top = Dimens.spacingMd,
    bottom = Dimens.spacingXs
)

@Composable
internal fun QuickRowFrame(
    isFocused: Boolean,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    twoLine: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .padding(horizontal = Dimens.spacingSm)
            .then(
                rowFrameModifier(
                    focused = isFocused && enabled,
                    enabled = enabled,
                    radius = nestedRadius(Dimens.radiusContainer, Dimens.spacingSm, Dimens.radiusControl),
                    minHeight = if (twoLine) Dimens.menuRowHeightLg else Dimens.menuRowHeight,
                    onClick = onClick,
                    onLongClick = onLongClick
                )
            ),
        verticalArrangement = Arrangement.Center,
        content = content
    )
}

@Composable
private fun QuickLabelLine(
    label: String,
    leading: @Composable () -> Unit,
    trailing: @Composable RowScope.() -> Unit = {}
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.width(leadingSlotWidth()), contentAlignment = Alignment.Center) {
            leading()
        }
        Spacer(modifier = Modifier.width(Dimens.spacingSm))
        Text(
            text = label,
            style = LocalArgosyType.current.row,
            color = LocalArgosyTheme.current.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        trailing()
    }
}

@Composable
private fun QuickRowIcon(icon: ImageVector, isFocused: Boolean) {
    RowIcon(icon = icon, focused = isFocused)
}

@Composable
internal fun QuickValueText(text: String, isFocused: Boolean) {
    RowValue(text = text, focused = isFocused)
}

@Composable
private fun QuickSupportingText(text: String, maxLines: Int, color: Color = rowSupportingColor()) {
    Text(
        text = text,
        style = LocalArgosyType.current.caption,
        color = color,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun SecondLine(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = leadingSlotWidth() + Dimens.spacingSm)
    ) {
        content()
    }
}

@Composable
internal fun QuickToggleRow(
    icon: ImageVector,
    label: String,
    checked: Boolean,
    isFocused: Boolean,
    onFocus: () -> Unit,
    onToggle: (Boolean) -> Unit,
    description: String? = null
) {
    val toggle = {
        onFocus()
        onToggle(!checked)
    }
    QuickRowFrame(isFocused = isFocused, onClick = toggle, twoLine = description != null) {
        QuickLabelLine(
            label = label,
            leading = { QuickRowIcon(icon, isFocused) }
        ) {
            Spacer(modifier = Modifier.width(Dimens.spacingSm))
            ArgosyToggle(checked = checked, onToggle = { toggle() }, focused = isFocused)
        }
        if (description != null) {
            SecondLine { QuickSupportingText(description, maxLines = 2) }
        }
    }
}

@Composable
internal fun QuickProfileRow(
    icon: ImageVector,
    label: String,
    valueText: String,
    detail: String,
    isFocused: Boolean,
    onClick: () -> Unit,
    enabled: Boolean,
    saveLabel: String?,
    onSave: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    ValueRowClaim(focused = isFocused && enabled, kind = ValueRowKind.Picker)
    QuickRowFrame(isFocused = isFocused, onClick = onClick, enabled = enabled, twoLine = true) {
        QuickLabelLine(
            label = label,
            leading = { QuickRowIcon(icon, isFocused) }
        ) {
            Spacer(modifier = Modifier.width(Dimens.spacingSm))
            QuickValueText(valueText, isFocused)
        }
        SecondLine {
            if (saveLabel == null) {
                QuickSupportingText(text = detail, maxLines = 1)
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickableNoFocus(enabled = enabled, onClick = onSave)
                ) {
                    InputGlyph(button = InputButton.Y)
                    Spacer(modifier = Modifier.width(Dimens.spacingXs))
                    Text(
                        text = saveLabel,
                        style = LocalArgosyType.current.body,
                        color = theme.accentInk,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
internal fun QuickStatusRow(
    icon: ImageVector,
    label: String,
    valueText: String
) {
    QuickDetailRow(icon = icon, label = label, isFocused = false, onClick = null, valueText = valueText)
}

@Composable
internal fun QuickReadoutRow(
    icon: ImageVector,
    label: String,
    valueText: String,
    readout: String
) {
    QuickRowFrame(isFocused = false, onClick = null, twoLine = true) {
        QuickLabelLine(
            label = label,
            leading = { QuickRowIcon(icon, false) }
        ) {
            Spacer(modifier = Modifier.width(Dimens.spacingSm))
            QuickValueText(valueText, false)
        }
        SecondLine { QuickSupportingText(readout, maxLines = 1) }
    }
}

@Composable
internal fun QuickDetailRow(
    icon: ImageVector,
    label: String,
    isFocused: Boolean,
    onClick: (() -> Unit)?,
    valueText: String? = null,
    labelWraps: Boolean = false,
    leading: (@Composable (icon: @Composable () -> Unit) -> Unit)? = null,
    enabled: Boolean = true,
    trailing: @Composable RowScope.() -> Unit = {}
) {
    val rowIcon: @Composable () -> Unit = { QuickRowIcon(icon, isFocused) }
    QuickRowFrame(isFocused = isFocused, onClick = onClick, enabled = enabled) {
        if (labelWraps) {
            QuickWrappingLabelLine(
                label = label,
                leading = { if (leading == null) rowIcon() else leading(rowIcon) }
            ) {
                if (valueText != null) QuickValueText(valueText, isFocused)
                trailing()
            }
        } else {
            QuickLabelLine(
                label = label,
                leading = { if (leading == null) rowIcon() else leading(rowIcon) }
            ) {
                if (valueText != null) {
                    Spacer(modifier = Modifier.width(Dimens.spacingSm))
                    QuickValueText(valueText, isFocused)
                }
                trailing()
            }
        }
    }
}

@Composable
private fun QuickWrappingLabelLine(
    label: String,
    leading: @Composable () -> Unit,
    trailing: @Composable RowScope.() -> Unit
) {
    val gap = Dimens.spacingSm
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.width(leadingSlotWidth()), contentAlignment = Alignment.Center) {
            leading()
        }
        Spacer(modifier = Modifier.width(gap))
        Layout(
            content = {
                Text(
                    text = label,
                    style = LocalArgosyType.current.row,
                    color = LocalArgosyTheme.current.textPrimary
                )
                Row(verticalAlignment = Alignment.CenterVertically, content = trailing)
            },
            modifier = Modifier.weight(1f)
        ) { measurables, constraints ->
            val width = constraints.maxWidth
            val gapPx = gap.roundToPx()
            val trailingPlaceable = measurables[1].measure(Constraints(maxWidth = width))
            val trailingWidth = trailingPlaceable.width
            val labelSingleLine = measurables[0].maxIntrinsicWidth(Constraints.Infinity)
            val sideBySide = trailingWidth == 0 || labelSingleLine + gapPx + trailingWidth <= width
            if (sideBySide) {
                val labelWidth = (width - if (trailingWidth == 0) 0 else gapPx + trailingWidth).coerceAtLeast(0)
                val labelPlaceable = measurables[0].measure(Constraints(maxWidth = labelWidth))
                val height = maxOf(labelPlaceable.height, trailingPlaceable.height, constraints.minHeight)
                layout(width, height) {
                    labelPlaceable.place(0, (height - labelPlaceable.height) / 2)
                    trailingPlaceable.place(width - trailingWidth, (height - trailingPlaceable.height) / 2)
                }
            } else {
                val labelPlaceable = measurables[0].measure(Constraints(maxWidth = width))
                val height = maxOf(labelPlaceable.height + trailingPlaceable.height, constraints.minHeight)
                layout(width, height) {
                    labelPlaceable.place(0, 0)
                    trailingPlaceable.place(0, labelPlaceable.height)
                }
            }
        }
    }
}

@Composable
internal fun QuickSliderRow(
    icon: ImageVector,
    label: String,
    valueText: String,
    fraction: Float,
    isFocused: Boolean,
    onFocus: () -> Unit,
    onFractionChange: (Float) -> Unit,
    enabled: Boolean = true,
    locked: Boolean = false
) {
    QuickRowFrame(isFocused = isFocused, onClick = onFocus, enabled = enabled, twoLine = true) {
        QuickLabelLine(
            label = label,
            leading = { QuickRowIcon(icon, isFocused) }
        ) {
            QuickValueText(valueText, isFocused)
        }
        SecondLine {
            ArgosyTrackSlider(
                value = fraction,
                onValueChange = { value ->
                    onFocus()
                    onFractionChange(value)
                },
                focused = isFocused,
                locked = locked
            )
        }
    }
}

@Composable
internal fun QuickSwitchedSliderRow(
    icon: ImageVector,
    label: String,
    on: Boolean,
    fraction: Float,
    valueText: String,
    isFocused: Boolean,
    onFocus: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onFractionChange: (Float) -> Unit,
    offText: String? = null,
    spectrum: List<Color>? = null
) {
    val phase = rememberSwitchedPhase(on)
    val offLabel = offText ?: stringResource(R.string.ui_quick_settings_off)
    QuickRowFrame(isFocused = isFocused, onClick = onFocus, twoLine = true) {
        QuickLabelLine(
            label = label,
            leading = {
                SwitchChip(
                    icon = icon,
                    on = on,
                    onToggle = {
                        onFocus()
                        onToggle(!on)
                    },
                    contentDescription = label
                )
            }
        ) {
            Crossfade(
                targetState = on,
                animationSpec = tween(Motion.durationMicro, easing = Motion.argosyEase),
                label = "quick-switched-value"
            ) { isOn ->
                QuickValueText(if (isOn) valueText else offLabel, isFocused)
            }
        }
        SecondLine {
            SwitchedTrackSlider(
                value = fraction,
                phase = phase,
                onValueChange = { value ->
                    onFocus()
                    onFractionChange(value)
                },
                focused = isFocused,
                spectrum = spectrum
            )
        }
    }
}

@Composable
internal fun QuickSegmentedRow(
    icon: ImageVector,
    label: String,
    options: List<String>,
    selectedIndex: Int,
    isFocused: Boolean,
    onFocus: () -> Unit,
    onSelect: (Int) -> Unit,
    inline: Boolean,
    enabled: Boolean = true,
    valueText: String? = null
) {
    val select: (Int) -> Unit = { index ->
        onFocus()
        onSelect(index)
    }
    if (enumForm(options, EnumHost.Narrow) == EnumForm.List) {
        var listOpen by remember { mutableStateOf(false) }
        val open = {
            onFocus()
            listOpen = true
        }
        FocusedEnumPickerRequest(isFocused = isFocused, canOpen = enabled) { listOpen = true }
        ValueRowClaim(focused = isFocused && enabled, kind = ValueRowKind.Picker)
        QuickRowFrame(isFocused = isFocused, onClick = open, enabled = enabled) {
            QuickLabelLine(
                label = label,
                leading = { QuickRowIcon(icon, isFocused) }
            ) {
                Spacer(modifier = Modifier.width(Dimens.spacingSm))
                RowValue(
                    text = valueText ?: options.getOrNull(selectedIndex).orEmpty(),
                    focused = isFocused,
                    chosen = true,
                    onOpen = if (enabled) open else null
                )
            }
        }
        EnumPickerModal(
            title = label,
            options = options,
            selectedIndex = selectedIndex,
            onSelect = { index ->
                listOpen = false
                select(index)
            },
            onDismiss = { listOpen = false },
            visible = listOpen
        )
        return
    }
    val row: @Composable (Boolean) -> Unit = { oneLine ->
        QuickRowFrame(isFocused = isFocused, onClick = onFocus, enabled = enabled, twoLine = !oneLine) {
            QuickLabelLine(
                label = label,
                leading = { QuickRowIcon(icon, isFocused) }
            ) {
                if (!oneLine && valueText != null) QuickValueText(valueText, isFocused)
                if (oneLine) {
                    SegmentedControl(
                        options = options,
                        selectedIndex = selectedIndex,
                        onSelect = select,
                        focused = isFocused,
                        enabled = enabled,
                        modifier = Modifier.width(segmentedInlineWidth(options))
                    )
                }
            }
            if (!oneLine) {
                SecondLine {
                    SegmentedControl(
                        options = options,
                        selectedIndex = selectedIndex,
                        onSelect = select,
                        focused = isFocused,
                        enabled = enabled,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = Dimens.spacingXs)
                    )
                }
            }
        }
    }
    if (inline) {
        val needed = inlineRowWidth(label, options)
        BoxWithConstraints { row(maxWidth >= needed) }
    } else {
        row(false)
    }
}

@Composable
private fun inlineRowWidth(label: String, options: List<String>): Dp {
    val measurer = rememberTextMeasurer()
    val style = LocalArgosyType.current.row
    val density = LocalDensity.current
    val labelWidth = remember(label, style, density) {
        with(density) { measurer.measure(label, style, maxLines = 1).size.width.toDp() }
    }
    val sides = (Dimens.spacingSm + rowPaddingHorizontal) * 2
    return sides + leadingSlotWidth() + Dimens.spacingSm + labelWidth + segmentedInlineWidth(options)
}

@Composable
internal fun QuickNoticeRow(
    message: String,
    actionLabel: String,
    actionIcon: ImageVector,
    isFocused: Boolean,
    onAction: () -> Unit,
    enabled: Boolean = true
) {
    QuickRowFrame(isFocused = isFocused, onClick = onAction, enabled = enabled) {
        TextAndAction(
            text = {
                Text(
                    text = message,
                    style = LocalArgosyType.current.body,
                    color = LocalArgosyTheme.current.textPrimary
                )
            },
            action = {
                RowActionButton(
                    label = actionLabel,
                    icon = actionIcon,
                    focused = isFocused,
                    onClick = onAction,
                    enabled = enabled
                )
            }
        )
    }
}

@Composable
private fun TextAndAction(text: @Composable () -> Unit, action: @Composable () -> Unit) {
    val gap = Dimens.spacingSm
    Layout(contents = listOf(text, action)) { (texts, actions), constraints ->
        val space = gap.roundToPx()
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val button = actions.first().measure(loose)
        val stacked = button.width > constraints.maxWidth / 2
        val textWidth = if (stacked) constraints.maxWidth else constraints.maxWidth - button.width - space
        val message = texts.first().measure(loose.copy(maxWidth = textWidth))
        val height = if (stacked) message.height + space + button.height else maxOf(message.height, button.height)
        layout(constraints.maxWidth, height) {
            message.placeRelative(0, if (stacked) 0 else (height - message.height) / 2)
            button.placeRelative(
                constraints.maxWidth - button.width,
                if (stacked) height - button.height else (height - button.height) / 2
            )
        }
    }
}
