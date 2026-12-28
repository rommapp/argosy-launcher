package com.nendo.argosy.ui.primitives

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.components.keyboard.ControllerKeyboardTapTarget
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

private const val GROUP_SEPARATOR = "-"

/**
 * Upper-cases [raw] and drops everything but letters and digits. Null when the result is longer
 * than [length], so a caller keeps the code it already holds.
 */
fun codeEntryFilter(raw: String, length: Int): String? {
    val filtered = raw.uppercase().filter { it.isLetterOrDigit() }
    return filtered.takeIf { it.length <= length }
}

/**
 * The one field for a short code typed by hand: [length] cells, split into groups of [groupSize].
 * [focused] is the gamepad cursor. With [onTap] set, a tap is handed to the host, which opens
 * the Argosy keyboard; without it a tap focuses the field for the system keyboard.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CodeEntryField(
    code: String,
    onCodeChange: (String) -> Unit,
    length: Int,
    focused: Boolean,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
    groupSize: Int = length,
    isError: Boolean = false,
    onTap: (() -> Unit)? = null,
    onImeAction: (() -> Unit)? = null,
    onInputFocused: () -> Unit = {}
) {
    val theme = LocalArgosyTheme.current
    val shape = RoundedCornerShape(Dimens.radiusSmall)
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    var hasInputFocus by remember { mutableStateOf(false) }
    val imeBottom = WindowInsets.ime.getBottom(LocalDensity.current)
    val restBorder = if (isError) theme.statusCritical else theme.hairlineHigh

    LaunchedEffect(hasInputFocus, imeBottom) {
        if (hasInputFocus && imeBottom > 0) {
            bringIntoViewRequester.bringIntoView()
        }
    }

    ControllerKeyboardTapTarget(onTap = { onTap?.invoke() }, modifier = modifier, enabled = onTap != null) {
        BasicTextField(
            value = code,
            onValueChange = { newValue -> codeEntryFilter(newValue, length)?.let(onCodeChange) },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Text,
                capitalization = KeyboardCapitalization.Characters,
                imeAction = if (onImeAction != null) ImeAction.Go else ImeAction.Default
            ),
            keyboardActions = KeyboardActions(onGo = { onImeAction?.invoke() }),
            cursorBrush = SolidColor(theme.accent),
            modifier = Modifier
                .bringIntoViewRequester(bringIntoViewRequester)
                .focusRequester(focusRequester)
                .onFocusChanged {
                    hasInputFocus = it.isFocused
                    if (it.isFocused) onInputFocused()
                },
            decorationBox = {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (i in 0 until length) {
                        if (i > 0 && i % groupSize == 0) {
                            Text(text = GROUP_SEPARATOR, style = LocalArgosyType.current.sectionTitle, color = theme.textFaint)
                        }
                        val char = code.getOrNull(i)
                        val isCurrentSlot = i == code.length && focused
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .size(
                                    width = ComponentDefaults.PairingCode.cellWidthDp.dp,
                                    height = ComponentDefaults.PairingCode.cellHeightDp.dp
                                )
                                .clip(shape)
                                .background(if (char != null) theme.surfaceRaised else theme.surfaceSunken)
                                .border(
                                    width = if (isCurrentSlot) Dimens.borderMedium else Dimens.borderThin,
                                    color = if (isCurrentSlot) theme.accent else restBorder,
                                    shape = shape
                                )
                        ) {
                            Text(
                                text = char?.toString().orEmpty(),
                                style = LocalArgosyType.current.sectionTitle,
                                color = theme.textPrimary,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        )
    }
}
