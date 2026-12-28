package com.nendo.argosy.libretro.linkplay

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.data.social.NetplayAccess
import com.nendo.argosy.libretro.ui.NetplayVisibility
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.primitives.OptionItem
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.gripReserveBottomInset

private enum class Choice(@StringRes val label: Int, @StringRes val description: Int, val access: NetplayAccess) {
    OPEN(R.string.ingame_netplay_mode_open_label, R.string.ingame_netplay_mode_open_description, NetplayAccess.OPEN),
    PRIVATE(R.string.ingame_netplay_mode_private_label, R.string.ingame_netplay_mode_private_description, NetplayAccess.PRIVATE),
    INVITE(R.string.ingame_netplay_mode_invite_label, R.string.ingame_netplay_mode_invite_description, NetplayAccess.INVITE_ONLY)
}

/**
 * Asks who may join a link match. A game its player keeps private can only be played by invite.
 */
@Composable
fun LinkPlayModePicker(visibility: NetplayVisibility, onSelect: (NetplayAccess) -> Unit, onDismiss: () -> Unit): InputHandler {
    val choices = remember(visibility) { Choice.entries.filter { visibility == NetplayVisibility.SHOWN || it == Choice.INVITE } }
    var focus by remember(choices) { mutableIntStateOf(0) }
    val current = rememberUpdatedState(choices)
    val currentOnSelect = rememberUpdatedState(onSelect)
    val currentOnDismiss = rememberUpdatedState(onDismiss)
    Modal(
        title = stringResource(R.string.link_play_mode_title),
        contentPadding = PaddingValues(bottom = gripReserveBottomInset())
    ) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
            choices.forEachIndexed { index, choice ->
                OptionItem(
                    label = stringResource(choice.label),
                    subtext = stringResource(choice.description),
                    isFocused = index == focus,
                    onClick = { onSelect(choice.access) }
                )
            }
            Note(R.string.link_play_mode_note)
            when (visibility) {
                NetplayVisibility.REVEALED -> Note(R.string.ingame_netplay_mode_reveals_game)
                NetplayVisibility.HIDDEN -> Note(R.string.ingame_netplay_mode_hides_game)
                NetplayVisibility.SHOWN -> Unit
            }
        }
    }
    return remember {
        object : InputHandler {
            private fun move(by: Int): InputResult {
                focus = (focus + by).mod(current.value.size)
                return InputResult.HANDLED
            }

            override fun onUp() = move(-1)
            override fun onDown() = move(1)
            override fun onLeft() = InputResult.HANDLED
            override fun onRight() = InputResult.HANDLED

            override fun onConfirm(): InputResult {
                current.value.getOrNull(focus)?.let { currentOnSelect.value(it.access) }
                return InputResult.HANDLED
            }

            override fun onBack(): InputResult {
                currentOnDismiss.value()
                return InputResult.HANDLED
            }
        }
    }
}

@Composable
private fun Note(@StringRes text: Int) {
    Text(
        text = stringResource(text),
        style = LocalArgosyType.current.caption,
        color = LocalArgosyTheme.current.textSecondary,
        modifier = Modifier.padding(horizontal = Dimens.spacingSm, vertical = Dimens.spacingXs)
    )
}
