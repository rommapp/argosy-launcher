package com.nendo.argosy.libretro.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Restore
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.theme.gripReserveBottomInset
import kotlinx.coroutines.delay

@Composable
fun AutoRestorePrompt(
    focusedIndex: Int,
    onFocusChange: (Int) -> Unit,
    onRestore: () -> Unit,
    onSkip: () -> Unit
): InputHandler {
    val currentFocusedIndex = rememberUpdatedState(focusedIndex)
    val currentOnFocusChange = rememberUpdatedState(onFocusChange)
    val currentOnRestore = rememberUpdatedState(onRestore)
    val currentOnSkip = rememberUpdatedState(onSkip)

    LaunchedEffect(Unit) {
        delay(5000)
        currentOnSkip.value()
    }

    val inputHandler = remember {
        object : InputHandler {
            override fun onLeft(): InputResult {
                if (currentFocusedIndex.value != 0) currentOnFocusChange.value(0)
                return InputResult.HANDLED
            }
            override fun onRight(): InputResult {
                if (currentFocusedIndex.value != 1) currentOnFocusChange.value(1)
                return InputResult.HANDLED
            }
            override fun onConfirm(): InputResult {
                if (currentFocusedIndex.value == 0) currentOnRestore.value()
                else currentOnSkip.value()
                return InputResult.HANDLED
            }
            override fun onBack(): InputResult {
                currentOnSkip.value()
                return InputResult.HANDLED
            }
        }
    }

    Modal(
        title = stringResource(R.string.ingame_autorestore_title),
        centered = true,
        contentPadding = PaddingValues(bottom = gripReserveBottomInset()),
        actions = {
            ActionButton(
                label = stringResource(R.string.ingame_autorestore_confirm),
                icon = Icons.Default.Restore,
                focused = focusedIndex == 0,
                primary = true,
                onClick = onRestore
            )
            ActionButton(
                label = stringResource(R.string.ingame_autorestore_decline),
                icon = Icons.Default.Close,
                focused = focusedIndex == 1,
                onClick = onSkip
            )
        }
    ) {}

    return inputHandler
}
