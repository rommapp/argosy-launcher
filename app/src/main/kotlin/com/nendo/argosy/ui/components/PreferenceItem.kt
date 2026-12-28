package com.nendo.argosy.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SettingsBackupRestore
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import com.nendo.argosy.R
import com.nendo.argosy.ui.primitives.ArgosyRow
import com.nendo.argosy.ui.primitives.ArgosyToggle
import com.nendo.argosy.ui.primitives.ArgosyTrackSlider
import com.nendo.argosy.ui.primitives.EnumForm
import com.nendo.argosy.ui.primitives.EnumHost
import com.nendo.argosy.ui.primitives.FocusedEnumPickerRequest
import com.nendo.argosy.ui.primitives.PillRowLayout
import com.nendo.argosy.ui.primitives.RowActionButton
import com.nendo.argosy.ui.primitives.RowBadge
import com.nendo.argosy.ui.primitives.RowChevron
import com.nendo.argosy.ui.primitives.RowIcon
import com.nendo.argosy.ui.primitives.RowResetButton
import com.nendo.argosy.ui.primitives.RowText
import com.nendo.argosy.ui.primitives.RowValue
import com.nendo.argosy.ui.primitives.SegmentedControl
import com.nendo.argosy.ui.primitives.StepperControl
import com.nendo.argosy.ui.primitives.ValueRowClaim
import com.nendo.argosy.ui.primitives.ValueRowKind
import com.nendo.argosy.ui.primitives.enumForm
import com.nendo.argosy.ui.primitives.rowFrameModifier
import com.nendo.argosy.ui.primitives.rowLabelColor
import com.nendo.argosy.ui.primitives.rowSupportingColor
import com.nendo.argosy.ui.primitives.segmentedInlineWidth
import com.nendo.argosy.ui.theme.AspectRatioClass
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.LocalUiScale
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.generated.MotionTokens
import com.nendo.argosy.ui.theme.isShortScreen
import com.nendo.argosy.ui.theme.readableAccent
import com.nendo.argosy.ui.util.clickableNoFocus

@Composable
internal fun preferenceModifier(
    isFocused: Boolean,
    isDangerous: Boolean = false,
    onClick: (() -> Unit)? = null
): Modifier = rowFrameModifier(
    focused = isFocused,
    critical = isDangerous,
    restFill = true,
    minHeight = Dimens.settingsItemMinHeight,
    onClick = onClick
)

@Composable
internal fun preferenceContentColor(isFocused: Boolean, isDangerous: Boolean = false): Color =
    rowLabelColor(focused = isFocused, critical = isDangerous)

@Composable
internal fun preferenceSecondaryColor(isFocused: Boolean): Color =
    if (isFocused) LocalArgosyTheme.current.textPrimary else rowSupportingColor()

@Composable
internal fun PreferenceResetButton(onReset: () -> Unit) {
    RowResetButton(
        onReset = onReset,
        contentDescription = stringResource(R.string.ui_cycle_preference_reset_to_global)
    )
}

@Composable
internal fun PreferenceTrailingButton(label: String, icon: ImageVector, isFocused: Boolean, onClick: () -> Unit) {
    RowActionButton(label = label, icon = icon, focused = isFocused, onClick = onClick)
}

@Composable
private fun SettingsRow(
    isFocused: Boolean,
    isDangerous: Boolean = false,
    isEnabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    below: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit
) {
    ArgosyRow(
        focused = isFocused,
        enabled = isEnabled,
        critical = isDangerous,
        restFill = true,
        minHeight = Dimens.settingsItemMinHeight,
        onClick = onClick,
        onLongClick = onLongClick,
        below = below,
        content = content
    )
}

@Composable
fun NavigationPreference(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    isFocused: Boolean,
    onClick: () -> Unit,
    badge: String? = null
) {
    SettingsRow(isFocused = isFocused, onClick = onClick) {
        RowIcon(icon = icon, focused = isFocused)
        RowText(
            label = title,
            supporting = subtitle,
            focused = isFocused,
            modifier = Modifier.weight(1f)
        )
        if (badge != null) RowBadge(badge)
        RowChevron(focused = isFocused)
    }
}

@Composable
private fun rememberEnumPickerVisible(requestToken: Int, canOpen: Boolean): MutableState<Boolean> {
    val visible = remember { mutableStateOf(false) }
    var consumedToken by remember { mutableIntStateOf(requestToken) }
    LaunchedEffect(requestToken) {
        if (canOpen && requestToken > consumedToken) visible.value = true
        consumedToken = requestToken
    }
    return visible
}

private fun valueFooterSlot(content: (@Composable () -> Unit)?): (@Composable ColumnScope.() -> Unit)? {
    if (content == null) return null
    return {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            content()
        }
    }
}

private val CustomValueMarker: @Composable RowScope.() -> Unit = {
    Text(
        text = stringResource(R.string.ui_toggle_preference_custom_marker),
        style = LocalArgosyType.current.caption,
        color = LocalArgosyTheme.current.accentInk
    )
}

@Composable
private fun EnumPreferenceRow(
    title: String,
    subtitle: String?,
    options: List<String>,
    selectedIndex: Int,
    valueText: String,
    isFocused: Boolean,
    onSelect: (Int) -> Unit,
    host: EnumHost,
    alwaysStacked: Boolean = false,
    pickerRequestToken: Int = 0,
    onPickerVisibilityChange: ((Boolean) -> Unit)? = null,
    onReset: (() -> Unit)? = null,
    valueFooter: (@Composable () -> Unit)? = null,
    formOverride: EnumForm? = null,
    optionLeading: (@Composable (Int) -> Unit)? = null
) {
    val form = formOverride ?: remember(options, host) { enumForm(options, host) }
    val picker = rememberEnumPickerVisible(pickerRequestToken, canOpen = form == EnumForm.List)
    FocusedEnumPickerRequest(isFocused = isFocused, canOpen = form == EnumForm.List) { picker.value = true }
    ValueRowClaim(focused = isFocused && form == EnumForm.List, kind = ValueRowKind.Picker)
    val labelBlock: @Composable RowScope.(Modifier) -> Unit = { modifier ->
        RowText(label = title, supporting = subtitle, focused = isFocused, modifier = modifier)
        if (onReset != null) PreferenceResetButton(onReset)
    }
    val footer = valueFooterSlot(valueFooter)
    when (form) {
        EnumForm.Pill -> PillRowLayout(
            labelText = title,
            pillWidth = segmentedInlineWidth(options),
            focused = isFocused,
            restFill = true,
            minHeight = Dimens.settingsItemMinHeight,
            alwaysStacked = alwaysStacked,
            footer = footer,
            label = labelBlock
        ) { modifier ->
            SegmentedControl(
                options = options,
                selectedIndex = selectedIndex,
                onSelect = onSelect,
                focused = isFocused,
                modifier = modifier
            )
        }
        EnumForm.List -> {
            SettingsRow(
                isFocused = isFocused,
                onClick = { picker.value = true },
                below = footer
            ) {
                if (host == EnumHost.Narrow) {
                    labelBlock(Modifier)
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                        RowValue(
                            text = valueText,
                            focused = isFocused,
                            chosen = true,
                            onOpen = { picker.value = true }
                        )
                    }
                } else {
                    labelBlock(Modifier.weight(1f))
                    RowValue(
                        text = valueText,
                        focused = isFocused,
                        chosen = true,
                        onOpen = { picker.value = true }
                    )
                }
            }
            if (picker.value && onPickerVisibilityChange != null) {
                DisposableEffect(Unit) {
                    onPickerVisibilityChange(true)
                    onDispose { onPickerVisibilityChange(false) }
                }
            }
            EnumPickerModal(
                title = title,
                options = options,
                selectedIndex = selectedIndex,
                onSelect = { index ->
                    picker.value = false
                    onSelect(index)
                },
                onDismiss = { picker.value = false },
                visible = picker.value,
                optionLeading = optionLeading
            )
        }
    }
}

@Composable
fun CyclePreference(
    title: String,
    value: String,
    isFocused: Boolean,
    onClick: (() -> Unit)? = null,
    subtitle: String? = null,
    showResetButton: Boolean = false,
    onReset: (() -> Unit)? = null,
    valueFooter: (@Composable () -> Unit)? = null,
    options: List<String>? = null,
    onSelect: ((Int) -> Unit)? = null,
    pickerRequestToken: Int = 0,
    onPickerVisibilityChange: ((Boolean) -> Unit)? = null,
    selectedIndex: Int? = null,
    host: EnumHost = EnumHost.Wide,
    formOverride: EnumForm? = null,
    optionLeading: (@Composable (Int) -> Unit)? = null
) {
    val reset = onReset.takeIf { showResetButton }
    if (options != null && onSelect != null) {
        EnumPreferenceRow(
            title = title,
            subtitle = subtitle,
            options = options,
            selectedIndex = selectedIndex ?: options.indexOf(value),
            valueText = value,
            isFocused = isFocused,
            onSelect = onSelect,
            host = host,
            pickerRequestToken = pickerRequestToken,
            onPickerVisibilityChange = onPickerVisibilityChange,
            onReset = reset,
            valueFooter = valueFooter,
            formOverride = formOverride,
            optionLeading = optionLeading
        )
        return
    }
    SettingsRow(
        isFocused = isFocused,
        onClick = onClick,
        onLongClick = reset,
        below = valueFooterSlot(valueFooter)
    ) {
        RowText(label = title, supporting = subtitle, focused = isFocused, modifier = Modifier.weight(1f))
        if (reset != null) PreferenceResetButton(reset)
        RowValue(text = value, focused = isFocused, chosen = true, onOpen = onClick)
    }
}

/**
 * An enum row whose options are always supplied. It takes the same two forms as
 * [CyclePreference]: a sliding pill within the width budget of [host], the value and a list
 * above it. [alwaysStacked] puts the pill under the label at any width.
 */
@Composable
fun SegmentedPreference(
    title: String,
    options: List<String>,
    selectedIndex: Int,
    isFocused: Boolean,
    onSelect: (Int) -> Unit,
    subtitle: String? = null,
    alwaysStacked: Boolean = false,
    onReset: (() -> Unit)? = null,
    pickerRequestToken: Int = 0,
    host: EnumHost = EnumHost.Wide
) {
    EnumPreferenceRow(
        title = title,
        subtitle = subtitle,
        options = options,
        selectedIndex = selectedIndex,
        valueText = options.getOrNull(selectedIndex).orEmpty(),
        isFocused = isFocused,
        onSelect = onSelect,
        host = host,
        alwaysStacked = alwaysStacked,
        pickerRequestToken = pickerRequestToken,
        onReset = onReset
    )
}

@Composable
fun SliderPreference(
    title: String,
    value: Int,
    minValue: Int,
    maxValue: Int,
    isFocused: Boolean,
    step: Int = 1,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    onAdjust: ((Int) -> Unit)? = null,
    valueLabel: String? = null
) {
    SettingsRow(isFocused = isFocused, onClick = onClick) {
        RowText(label = title, supporting = subtitle, focused = isFocused, modifier = Modifier.weight(1f))
        StepperControl(
            display = valueLabel ?: value.toString(),
            focused = isFocused,
            numericValue = value,
            onDecrement = { onAdjust?.invoke(-step) },
            onIncrement = { onAdjust?.invoke(step) ?: onClick?.invoke() }
        )
    }
}

@Composable
fun TrackSliderPreference(
    title: String,
    value: Float,
    minValue: Float = 0f,
    maxValue: Float = 1f,
    steps: Int = 0,
    isFocused: Boolean,
    suffix: String = "%",
    valueLabel: String? = null,
    locked: Boolean = false,
    onValueChange: (Float) -> Unit
) {
    val display = valueLabel ?: "${(value * 100).toInt()}$suffix"
    val aspectRatioClass = LocalUiScale.current.aspectRatioClass
    val isWideDisplay = aspectRatioClass == AspectRatioClass.ULTRA_WIDE ||
        aspectRatioClass == AspectRatioClass.WIDE
    val slider: @Composable (Modifier) -> Unit = { modifier ->
        ArgosyTrackSlider(
            value = value,
            onValueChange = onValueChange,
            minValue = minValue,
            maxValue = maxValue,
            focused = isFocused,
            locked = locked,
            modifier = modifier
        )
    }
    val stackedSlider: @Composable ColumnScope.() -> Unit = {
        slider(Modifier.padding(top = Dimens.spacingXs))
    }
    SettingsRow(isFocused = isFocused, below = if (isWideDisplay) null else stackedSlider) {
        RowText(label = title, focused = isFocused, modifier = Modifier.weight(1f))
        if (isWideDisplay) slider(Modifier.weight(1f))
        RowValue(text = display, focused = isFocused)
    }
}

@Composable
fun SwitchPreference(
    title: String,
    isEnabled: Boolean,
    isFocused: Boolean,
    onToggle: (Boolean) -> Unit,
    icon: ImageVector? = null,
    subtitle: String? = null,
    onLabelClick: (() -> Unit)? = null,
    isCustom: Boolean = false,
    showResetButton: Boolean = false,
    onReset: (() -> Unit)? = null,
    subtitleColor: Color? = null,
    isInteractive: Boolean = true
) {
    SettingsRow(
        isFocused = isFocused,
        isEnabled = isInteractive,
        onClick = onLabelClick ?: { onToggle(!isEnabled) }
    ) {
        if (icon != null) RowIcon(icon = icon, focused = isFocused)
        RowText(
            label = title,
            supporting = subtitle,
            supportingColor = subtitleColor,
            focused = isFocused,
            modifier = Modifier.weight(1f),
            labelTrailing = if (isCustom && !isFocused) CustomValueMarker else null
        )
        if (showResetButton && onReset != null) {
            RowResetButton(
                onReset = onReset,
                contentDescription = stringResource(R.string.ui_toggle_preference_reset_to_global)
            )
        }
        ArgosyToggle(checked = isEnabled, onToggle = onToggle, focused = isFocused, enabled = isInteractive)
    }
}

@Composable
fun InfoPreference(
    title: String,
    value: String,
    isFocused: Boolean,
    icon: ImageVector? = null,
    subtitle: String? = null
) {
    SettingsRow(isFocused = isFocused) {
        if (icon != null) RowIcon(icon = icon, focused = isFocused)
        RowText(label = title, supporting = subtitle, focused = isFocused, modifier = Modifier.weight(1f))
        RowValue(text = value, focused = isFocused)
    }
}

private val clockwiseArrowIcons = setOf(Icons.Default.Refresh)

@Composable
private fun spinModifier(icon: ImageVector): Modifier {
    val transition = rememberInfiniteTransition(label = "spin")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = if (icon in clockwiseArrowIcons) 360f else -360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = MotionTokens.Tween.longMs, easing = LinearEasing)
        ),
        label = "spin-rotation"
    )
    return Modifier.rotate(rotation)
}

/**
 * A settings row that runs [onClick]. Its verb is a trailing button, drawn when both
 * [trailingButtonLabel] and [trailingButtonIcon] are set.
 * [leading] receives the drawn icon and may wrap it, for motion behind the icon;
 * [trailingContent] sits after the trailing button for row actions the plain button cannot
 * express, such as a hold-to-confirm. [isDangerous] draws the row in the critical colour.
 */
@Composable
fun ActionPreference(
    title: String,
    subtitle: String? = null,
    isFocused: Boolean,
    icon: ImageVector? = null,
    iconTint: Color? = null,
    isDangerous: Boolean = false,
    isEnabled: Boolean = true,
    trailingText: String? = null,
    trailingButtonLabel: String? = null,
    trailingButtonIcon: ImageVector? = null,
    badge: String? = null,
    spinIcon: Boolean = false,
    showResetButton: Boolean = false,
    onReset: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    leading: (@Composable (icon: @Composable () -> Unit) -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    SettingsRow(
        isFocused = isFocused,
        isDangerous = isDangerous,
        isEnabled = isEnabled,
        onClick = onClick,
        onLongClick = onLongClick
    ) {
        if (icon != null) {
            val iconModifier = if (spinIcon) spinModifier(icon) else Modifier
            val drawnIcon: @Composable () -> Unit = {
                RowIcon(
                    icon = icon,
                    focused = isFocused,
                    critical = isDangerous,
                    tint = iconTint,
                    modifier = iconModifier
                )
            }
            if (leading == null) drawnIcon() else leading(drawnIcon)
        }
        RowText(
            label = title,
            supporting = subtitle,
            focused = isFocused,
            critical = isDangerous,
            modifier = Modifier.weight(1f)
        )
        if (trailingButtonLabel != null && trailingButtonIcon != null) {
            RowActionButton(
                label = trailingButtonLabel,
                icon = trailingButtonIcon,
                focused = isFocused,
                onClick = onClick,
                enabled = isEnabled,
                critical = isDangerous
            )
        }
        if (trailingContent != null) trailingContent()
        if (showResetButton && onReset != null) {
            RowResetButton(
                onReset = onReset,
                contentDescription = stringResource(R.string.ui_action_preference_reset_to_default)
            )
        }
        if (trailingText != null || badge != null) {
            Column(horizontalAlignment = Alignment.End) {
                if (trailingText != null) RowValue(text = trailingText, focused = isFocused)
                if (badge != null) RowBadge(badge)
            }
        }
    }
}

@Composable
fun PlatformStatsPreference(
    platformName: String,
    gamesCount: String,
    downloadedText: String,
    isFocused: Boolean
) {
    SettingsRow(isFocused = isFocused) {
        RowText(label = platformName, focused = isFocused, modifier = Modifier.weight(1f))
        Column(horizontalAlignment = Alignment.End) {
            RowValue(text = gamesCount, focused = isFocused)
            Text(
                text = downloadedText,
                style = LocalArgosyType.current.caption,
                color = rowSupportingColor(),
                maxLines = 1
            )
        }
    }
}

@Composable
fun ColorPickerPreference(
    title: String,
    presetColors: List<Pair<Int?, String>>,
    currentColor: Int?,
    isFocused: Boolean,
    focusedColorIndex: Int,
    onColorSelect: (Int?) -> Unit,
    colorCircleContent: @Composable (color: Int?, isSelected: Boolean, isColorFocused: Boolean) -> Unit
) {
    SettingsRow(
        isFocused = isFocused,
        below = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = Dimens.spacingSm)
            ) {
                presetColors.forEachIndexed { index, (color, _) ->
                    Box(
                        modifier = Modifier.clickableNoFocus { onColorSelect(color) },
                        contentAlignment = Alignment.Center
                    ) {
                        colorCircleContent(
                            color,
                            currentColor == color,
                            isFocused && index == focusedColorIndex
                        )
                    }
                }
            }
        }
    ) {
        RowText(label = title, focused = isFocused, modifier = Modifier.weight(1f))
    }
}

@Composable
fun HueSliderPreference(
    title: String,
    currentHue: Float?,
    isFocused: Boolean,
    onHueChange: (Float?) -> Unit,
    saturation: Float = 0.7f,
    lightness: Float = 0.5f,
    readableOnTheme: Boolean = false,
    defaultLabel: String = stringResource(R.string.ui_hue_slider_default)
) {
    val theme = LocalArgosyTheme.current
    val editing = ValueRowClaim(isFocused, ValueRowKind.Adjust)
    fun swatch(hue: Float): Color {
        val raw = Color(ColorUtils.HSLToColor(floatArrayOf(hue, saturation, lightness)))
        return if (readableOnTheme) readableAccent(raw, theme.isDark) else raw
    }
    val hueSteps = ComponentDefaults.HueSlider.steps
    val hueColors = (0..hueSteps).map { step -> swatch(step * 360f / hueSteps) }
    val currentColor = currentHue?.let(::swatch)
    val barHeight = ComponentDefaults.HueSlider.barHeightDp.dp
    val thumbHeight = ComponentDefaults.HueSlider.thumbHeightDp.dp
    val thumbShape = RoundedCornerShape(Dimens.radiusSmall)

    SettingsRow(
        isFocused = isFocused,
        below = {
            var sliderSize by remember { mutableStateOf(IntSize.Zero) }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = Dimens.spacingSm)
                    .height(thumbHeight)
                    .onSizeChanged { sliderSize = it }
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                if (event.changes.any { it.pressed }) {
                                    val x = event.changes.first().position.x
                                    val width = sliderSize.width.toFloat()
                                    if (width > 0) {
                                        onHueChange((x / width * 360f).coerceIn(0f, 360f))
                                    }
                                }
                            }
                        }
                    },
                contentAlignment = Alignment.CenterStart
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(barHeight)
                        .clip(RoundedCornerShape(Dimens.radiusSmall))
                        .background(Brush.horizontalGradient(hueColors))
                )
                if (currentHue != null) {
                    Box(modifier = Modifier.fillMaxWidth(currentHue / 360f)) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .size(ComponentDefaults.HueSlider.thumbWidthDp.dp, thumbHeight)
                                .background(if (editing) theme.accent else theme.textPrimary, thumbShape)
                                .border(Dimens.borderThin, theme.surfaceBase, thumbShape)
                        )
                    }
                }
            }
        }
    ) {
        RowText(label = title, focused = isFocused, modifier = Modifier.weight(1f))
        if (currentColor != null) {
            Box(
                modifier = Modifier
                    .size(ComponentDefaults.HueSlider.swatchSizeDp.dp)
                    .clip(CircleShape)
                    .background(currentColor)
            )
        } else {
            RowValue(text = defaultLabel, focused = isFocused)
        }
    }
}

/**
 * A preference row carrying two inline buttons that the section's own focus index selects between.
 * The second button is not rendered when [showSecondary] is false, so the owning delegate must
 * clamp its action index to 0 in the same condition - a button that is drawn but inert is a bug.
 * [busyDisablesPrimary] is false for rows whose primary action stays safe while the secondary one
 * runs; touch and gamepad must agree on that, so the same condition gates both.
 */
@Composable
fun DualActionPreference(
    title: String,
    subtitle: String,
    primaryLabel: String,
    primaryIcon: ImageVector,
    secondaryLabel: String,
    secondaryIcon: ImageVector,
    showSecondary: Boolean,
    isFocused: Boolean,
    actionIndex: Int,
    icon: ImageVector? = null,
    isBusy: Boolean = false,
    busyDisablesPrimary: Boolean = true,
    onPrimary: () -> Unit,
    onSecondary: () -> Unit
) {
    val primaryBusy = isBusy && busyDisablesPrimary
    val buttons: @Composable () -> Unit = {
        RowActionButton(
            label = primaryLabel,
            icon = primaryIcon,
            focused = isFocused && actionIndex == 0,
            onClick = onPrimary,
            enabled = !primaryBusy
        )
        if (showSecondary) {
            RowActionButton(
                label = secondaryLabel,
                icon = secondaryIcon,
                focused = isFocused && actionIndex == 1,
                onClick = onSecondary,
                enabled = !isBusy
            )
        }
    }
    val buttonsBelow: @Composable ColumnScope.() -> Unit = {
        Row(
            modifier = Modifier.align(Alignment.End),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
        ) { buttons() }
    }
    val short = isShortScreen()
    SettingsRow(isFocused = isFocused, below = buttonsBelow.takeIf { short }) {
        if (icon != null) RowIcon(icon = icon, focused = isFocused)
        RowText(label = title, supporting = subtitle, focused = isFocused, modifier = Modifier.weight(1f))
        if (!short) buttons()
    }
}

@Composable
fun ImageCachePreference(
    title: String,
    displayPath: String,
    hasCustomPath: Boolean,
    isFocused: Boolean,
    actionIndex: Int,
    isMigrating: Boolean = false,
    onChange: () -> Unit,
    onReset: () -> Unit
) {
    DualActionPreference(
        title = title,
        subtitle = if (isMigrating) {
            stringResource(R.string.ui_image_cache_migrating)
        } else {
            displayPath
        },
        primaryLabel = stringResource(R.string.ui_image_cache_change),
        primaryIcon = Icons.Default.FolderOpen,
        secondaryLabel = stringResource(R.string.ui_image_cache_reset),
        secondaryIcon = Icons.Default.SettingsBackupRestore,
        showSecondary = hasCustomPath,
        isFocused = isFocused,
        actionIndex = actionIndex,
        isBusy = isMigrating,
        onPrimary = onChange,
        onSecondary = onReset
    )
}
