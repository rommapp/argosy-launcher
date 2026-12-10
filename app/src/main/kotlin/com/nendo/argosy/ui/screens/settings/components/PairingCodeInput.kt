package com.nendo.argosy.ui.screens.settings.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import com.nendo.argosy.ui.primitives.CodeEntryField
import com.nendo.argosy.ui.primitives.codeEntryFilter

internal const val PAIRING_CODE_LENGTH = 8
private const val GROUP_SIZE = 4

fun pairingCodeFilter(raw: String): String? = codeEntryFilter(raw, PAIRING_CODE_LENGTH)

@Composable
fun PairingCodeInput(
    code: String,
    onCodeChange: (String) -> Unit,
    isFocused: Boolean,
    focusRequester: FocusRequester,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
    onImeAction: (() -> Unit)? = null,
    onInputFocused: () -> Unit = {}
) {
    CodeEntryField(
        code = code,
        onCodeChange = onCodeChange,
        length = PAIRING_CODE_LENGTH,
        focused = isFocused,
        focusRequester = focusRequester,
        modifier = modifier,
        groupSize = GROUP_SIZE,
        onTap = onTap,
        onImeAction = onImeAction,
        onInputFocused = onInputFocused
    )
}
