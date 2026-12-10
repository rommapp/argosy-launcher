package com.nendo.argosy.ui.primitives

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.theme.ArgosyThemeTokens
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

enum class TextFieldSurface { Raised, Sunken }

internal fun textFieldFill(theme: ArgosyThemeTokens, surface: TextFieldSurface, isError: Boolean): Color {
    val base = when (surface) {
        TextFieldSurface.Raised -> theme.surfaceRaised
        TextFieldSurface.Sunken -> theme.surfaceSunken
    }
    if (!isError) return base
    return theme.statusCritical.copy(alpha = ComponentDefaults.Focus.fillAlpha).compositeOver(base)
}

/**
 * The one text field: a filled box that takes the offered width, with [label] above it. [focused]
 * is the gamepad cursor and only draws the fill focus. [focusRequester] and [onFocusChanged] serve
 * the system keyboard hand-off. The host opens the Argosy keyboard, and the field opens none.
 */
@Composable
fun ArgosyTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    focused: Boolean = false,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    label: String? = null,
    placeholder: String? = null,
    leadingIcon: ImageVector? = null,
    trailing: (@Composable () -> Unit)? = null,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    isError: Boolean = false,
    surface: TextFieldSurface = TextFieldSurface.Raised,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    focusRequester: FocusRequester? = null,
    onFocusChanged: ((FocusState) -> Unit)? = null
) {
    val theme = LocalArgosyTheme.current
    LabeledField(label = label, isError = isError, modifier = modifier) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth().softKeyboardFocus(focusRequester, onFocusChanged),
            enabled = enabled,
            readOnly = readOnly,
            textStyle = fieldTextStyle(enabled),
            cursorBrush = SolidColor(theme.accent),
            singleLine = singleLine,
            minLines = minLines,
            maxLines = maxLines,
            visualTransformation = visualTransformation,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            decorationBox = { innerTextField ->
                FieldBox(
                    isEmpty = value.isEmpty(),
                    placeholder = placeholder,
                    leadingIcon = leadingIcon,
                    trailing = trailing,
                    focused = focused,
                    isError = isError,
                    surface = surface,
                    singleLine = singleLine,
                    innerTextField = innerTextField
                )
            }
        )
    }
}

/**
 * [ArgosyTextField] for a host that owns the selection and composition as well as the text.
 */
@Composable
fun ArgosyTextField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    modifier: Modifier = Modifier,
    focused: Boolean = false,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    label: String? = null,
    placeholder: String? = null,
    leadingIcon: ImageVector? = null,
    trailing: (@Composable () -> Unit)? = null,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    isError: Boolean = false,
    surface: TextFieldSurface = TextFieldSurface.Raised,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    focusRequester: FocusRequester? = null,
    onFocusChanged: ((FocusState) -> Unit)? = null
) {
    val theme = LocalArgosyTheme.current
    LabeledField(label = label, isError = isError, modifier = modifier) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth().softKeyboardFocus(focusRequester, onFocusChanged),
            enabled = enabled,
            readOnly = readOnly,
            textStyle = fieldTextStyle(enabled),
            cursorBrush = SolidColor(theme.accent),
            singleLine = singleLine,
            minLines = minLines,
            maxLines = maxLines,
            visualTransformation = visualTransformation,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            decorationBox = { innerTextField ->
                FieldBox(
                    isEmpty = value.text.isEmpty(),
                    placeholder = placeholder,
                    leadingIcon = leadingIcon,
                    trailing = trailing,
                    focused = focused,
                    isError = isError,
                    surface = surface,
                    singleLine = singleLine,
                    innerTextField = innerTextField
                )
            }
        )
    }
}

private fun Modifier.softKeyboardFocus(
    focusRequester: FocusRequester?,
    onFocusChanged: ((FocusState) -> Unit)?
): Modifier = this
    .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
    .then(if (onFocusChanged != null) Modifier.onFocusChanged(onFocusChanged) else Modifier)

@Composable
private fun fieldTextStyle(enabled: Boolean): TextStyle {
    val theme = LocalArgosyTheme.current
    return LocalArgosyType.current.body.copy(color = if (enabled) theme.textPrimary else theme.textDisabled)
}

@Composable
private fun LabeledField(
    label: String?,
    isError: Boolean,
    modifier: Modifier,
    field: @Composable () -> Unit
) {
    val theme = LocalArgosyTheme.current
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
        if (label != null) {
            Text(
                text = label,
                style = LocalArgosyType.current.caption,
                color = if (isError) theme.statusCritical else theme.textSecondary,
                modifier = Modifier.padding(horizontal = Dimens.spacingXs)
            )
        }
        field()
    }
}

@Composable
private fun FieldBox(
    isEmpty: Boolean,
    placeholder: String?,
    leadingIcon: ImageVector?,
    trailing: (@Composable () -> Unit)?,
    focused: Boolean,
    isError: Boolean,
    surface: TextFieldSurface,
    singleLine: Boolean,
    innerTextField: @Composable () -> Unit
) {
    val theme = LocalArgosyTheme.current
    val shape = RoundedCornerShape(Dimens.radiusControl)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = ComponentDefaults.TextField.minHeightDp.dp)
            .clip(shape)
            .background(textFieldFill(theme, surface, isError))
            .argosyFocusIndicators(focused = focused, indicators = FocusIndicators.ListRow, shape = shape)
            .padding(
                horizontal = ComponentDefaults.TextField.paddingHorizontalDp.dp,
                vertical = ComponentDefaults.TextField.paddingVerticalDp.dp
            ),
        verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(ComponentDefaults.TextField.iconGapDp.dp)
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = theme.textSecondary,
                modifier = Modifier.size(Dimens.iconSm)
            )
        }
        Box(modifier = Modifier.weight(1f)) {
            if (isEmpty && placeholder != null) {
                Text(
                    text = placeholder,
                    style = LocalArgosyType.current.body,
                    color = theme.textFaint,
                    maxLines = if (singleLine) 1 else Int.MAX_VALUE
                )
            }
            innerTextField()
        }
        trailing?.invoke()
    }
}
