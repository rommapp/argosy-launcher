package com.nendo.argosy.ui.home.sections

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.domain.model.HomeSection
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.liftedReorderHints

@Composable
fun homeSectionName(section: HomeSection, layout: HomeLayoutKind): String =
    section.name ?: section.key.labelRes(layout)?.let { stringResource(it) }.orEmpty()

@Composable
fun homeSectionsHints(
    state: HomeSectionsEditorState,
    moveButton: InputButton = InputButton.DPAD_VERTICAL
): List<Pair<InputButton, String>> =
    if (state.isHolding) {
        liftedReorderHints(
            move = stringResource(R.string.home_sections_hint_held_move),
            cancel = stringResource(R.string.home_sections_hint_put_back),
            moveButton = moveButton
        )
    } else {
        listOf(
            InputButton.Y to stringResource(R.string.home_sections_hint_move),
            InputButton.X to stringResource(swapHintRes(state))
        )
    }

private fun swapHintRes(state: HomeSectionsEditorState): Int {
    val holdSwapsAll = state.focused?.key?.group?.repeat == true
    return when {
        state.focusedIsShown -> if (holdSwapsAll) R.string.home_sections_hint_hide_or_all else R.string.home_sections_hint_hide
        else -> if (holdSwapsAll) R.string.home_sections_hint_show_or_all else R.string.home_sections_hint_show
    }
}
