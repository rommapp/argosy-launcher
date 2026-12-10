package com.nendo.argosy.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.keyboard.ControllerKeyboardSession
import com.nendo.argosy.ui.components.keyboard.ControllerKeyboardTapTarget
import com.nendo.argosy.ui.primitives.ArgosyTextField

/**
 * The one search field a modal uses. The caller owns [keyboardOpen] and [focused] so the field is a
 * stop in its modal's focus order: confirm on the stop or a tap on the field calls [onOpenKeyboard],
 * and [onCloseKeyboard] runs whenever the Argosy keyboard closes itself. The requester exists only
 * for the system keyboard hand-off and decides what is typed into, never what is selected.
 */
@Composable
fun ModalSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    keyboardOpen: Boolean,
    onOpenKeyboard: () -> Unit,
    onCloseKeyboard: () -> Unit,
    focused: Boolean,
    modifier: Modifier = Modifier,
    placeholder: String = stringResource(R.string.ui_modal_search_placeholder),
    onSearch: (() -> Unit)? = null
) {
    val focusRequester = remember { FocusRequester() }

    ControllerKeyboardSession(
        open = keyboardOpen,
        label = placeholder,
        text = query,
        onTextChange = onQueryChange,
        onSubmit = {
            onCloseKeyboard()
            onSearch?.invoke()
        },
        onClose = onCloseKeyboard,
        submitLabel = stringResource(R.string.ui_modal_search_keyboard_submit),
        onSystemKeyboard = {
            onCloseKeyboard()
            focusRequester.requestFocus()
        }
    )

    ControllerKeyboardTapTarget(onTap = onOpenKeyboard, modifier = modifier.fillMaxWidth()) {
        ArgosyTextField(
            value = query,
            onValueChange = onQueryChange,
            focused = focused,
            placeholder = placeholder,
            leadingIcon = Icons.Default.Search,
            keyboardOptions = KeyboardOptions(
                imeAction = if (onSearch != null) ImeAction.Search else ImeAction.Default
            ),
            keyboardActions = KeyboardActions(onSearch = { onSearch?.invoke() }),
            focusRequester = focusRequester,
            onFocusChanged = { if (it.isFocused && keyboardOpen) onCloseKeyboard() }
        )
    }
}
