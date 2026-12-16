package com.nendo.argosy.ui.components.friends

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.components.keyboard.ControllerKeyboardSession
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.LocalInputDispatcher
import com.nendo.argosy.ui.input.ModalInputEffect
import com.nendo.argosy.ui.primitives.CodeEntryField
import com.nendo.argosy.ui.primitives.codeEntryFilter
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType

private const val FRIEND_CODE_LENGTH = 6

@Composable
fun AddFriendModal(
    onSubmit: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val inputDispatcher = LocalInputDispatcher.current
    var codeInput by remember { mutableStateOf("") }
    var errorRes by remember { mutableStateOf<Int?>(null) }
    var keyboardOpen by remember { mutableStateOf(true) }
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val setCode: (String) -> Unit = {
        codeInput = it
        errorRes = null
    }

    val submit = {
        if (codeInput.length == FRIEND_CODE_LENGTH) {
            onSubmit(codeInput.uppercase())
        } else {
            errorRes = R.string.ui_add_friend_error_length
            keyboardOpen = true
        }
    }

    val inputHandler = remember(onSubmit, onDismiss) {
        object : InputHandler {
            override fun onConfirm(): InputResult {
                submit()
                return InputResult.HANDLED
            }

            override fun onBack(): InputResult {
                onDismiss()
                return InputResult.handled(SoundType.CLOSE_MODAL)
            }
        }
    }

    ModalInputEffect(active = true, handler = inputHandler, inputDispatcher = inputDispatcher)

    LaunchedEffect(keyboardOpen) {
        if (keyboardOpen) focusManager.clearFocus()
    }

    ControllerKeyboardSession(
        open = keyboardOpen,
        label = stringResource(R.string.ui_add_friend_keyboard_label),
        text = codeInput,
        onTextChange = { raw -> codeEntryFilter(raw, FRIEND_CODE_LENGTH)?.let(setCode) },
        onSubmit = submit,
        onClose = { keyboardOpen = false },
        submitLabel = stringResource(R.string.ui_add_friend_keyboard_submit),
        placeholder = stringResource(R.string.ui_add_friend_code_placeholder),
        maxLength = FRIEND_CODE_LENGTH,
        error = errorRes?.let { stringResource(it) },
        onSystemKeyboard = {
            keyboardOpen = false
            focusRequester.requestFocus()
            keyboardController?.show()
        }
    )

    Modal(
        centered = true,
        title = stringResource(R.string.ui_add_friend_title),
        onDismiss = onDismiss,
        footerHints = listOf(
            InputButton.A to stringResource(R.string.ui_add_friend_footer_submit),
            InputButton.B to stringResource(R.string.ui_add_friend_footer_cancel)
        ),
        onHintClick = { button ->
            when (button) {
                InputButton.A -> submit()
                InputButton.B -> onDismiss()
                else -> Unit
            }
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
        ) {
            Text(
                text = stringResource(R.string.ui_add_friend_instructions),
                style = type.body,
                color = theme.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            CodeEntryField(
                code = codeInput,
                onCodeChange = setCode,
                length = FRIEND_CODE_LENGTH,
                focused = true,
                focusRequester = focusRequester,
                isError = errorRes != null,
                onTap = { keyboardOpen = true },
                onImeAction = submit,
                onInputFocused = { keyboardOpen = false }
            )
            errorRes?.let { messageRes ->
                Text(
                    text = stringResource(messageRes),
                    style = type.caption,
                    color = theme.statusCritical,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
