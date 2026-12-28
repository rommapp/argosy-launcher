package com.nendo.argosy.libretro.linkplay

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.nendo.argosy.R
import com.nendo.argosy.libretro.LibretroCoreRegistry
import com.nendo.argosy.libretro.netplayErrorText
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.BusyIndicator
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.gripReserveBottomInset

class LinkPlayAction(@StringRes val label: Int, val icon: ImageVector, val run: () -> Unit)

/**
 * A link match dialog: a title, what is going on and up to two buttons. Back does what the last
 * button does, or [onBack] when it is given.
 */
@Composable
fun LinkPlayDialog(
    title: String,
    messages: List<String>,
    actions: List<LinkPlayAction>,
    isBusy: Boolean = false,
    onBack: (() -> Unit)? = null
): InputHandler {
    var focus by remember(actions.size) { mutableIntStateOf(0) }
    val current = rememberUpdatedState(actions)
    val back = rememberUpdatedState(onBack)
    Modal(
        title = title,
        centered = true,
        contentPadding = PaddingValues(bottom = gripReserveBottomInset()),
        actions = {
            actions.forEachIndexed { index, action ->
                ActionButton(label = stringResource(action.label), icon = action.icon, focused = index == focus, onClick = action.run)
            }
        }
    ) {
        if (isBusy) BusyIndicator(modifier = Modifier.size(Dimens.iconXl))
        messages.forEach {
            Text(
                text = it,
                style = LocalArgosyType.current.body,
                textAlign = TextAlign.Center,
                color = LocalArgosyTheme.current.textSecondary,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
    return remember {
        object : InputHandler {
            private fun move(by: Int): InputResult {
                if (current.value.isNotEmpty()) focus = (focus + by).mod(current.value.size)
                return InputResult.HANDLED
            }

            override fun onLeft() = move(-1)
            override fun onRight() = move(1)
            override fun onUp() = InputResult.HANDLED
            override fun onDown() = InputResult.HANDLED

            override fun onConfirm(): InputResult {
                current.value.getOrNull(focus)?.run?.invoke()
                return InputResult.HANDLED
            }

            override fun onBack(): InputResult {
                (back.value ?: current.value.lastOrNull()?.run)?.invoke()
                return InputResult.HANDLED
            }
        }
    }
}

@Composable
fun LinkPlayWorking(step: LinkPlayStep, core: LinkCore?, onLeave: () -> Unit): InputHandler {
    val text = when (step) {
        LinkPlayStep.GETTING_CORE -> stringResource(R.string.link_play_step_core, nameOf(core))
        LinkPlayStep.OPENING -> stringResource(R.string.link_play_step_opening)
        LinkPlayStep.ASKING -> stringResource(R.string.ingame_netplay_progress_waiting_for_host)
        LinkPlayStep.CONNECTING -> stringResource(R.string.ingame_netplay_progress_connecting)
        LinkPlayStep.CHECKING -> stringResource(R.string.link_play_step_checking)
        LinkPlayStep.LOADING -> stringResource(R.string.link_play_step_loading)
        LinkPlayStep.SAVING -> stringResource(R.string.link_play_step_saving)
    }
    val leave = LinkPlayAction(R.string.link_play_leave, Icons.Filled.Close, onLeave)
    return LinkPlayDialog(
        title = stringResource(R.string.link_play_option_label),
        messages = listOf(text),
        actions = if (step == LinkPlayStep.SAVING) emptyList() else listOf(leave),
        isBusy = true
    )
}

@Composable
fun LinkPlayRoomOpen(gameTitle: String, onInvite: () -> Unit, onClose: () -> Unit): InputHandler = LinkPlayDialog(
    title = stringResource(R.string.link_play_room_title),
    messages = listOf(stringResource(R.string.link_play_room_body, gameTitle)),
    actions = listOf(
        LinkPlayAction(R.string.link_play_room_invite, Icons.Filled.PersonAdd, onInvite),
        LinkPlayAction(R.string.link_play_room_close, Icons.Filled.Close, onClose)
    ),
    isBusy = true
)

@Composable
fun LinkPlayWaiting(partner: String, onKeepWaiting: () -> Unit, onLeave: () -> Unit): InputHandler = LinkPlayDialog(
    title = stringResource(R.string.link_play_waiting_title, partner),
    messages = listOf(stringResource(R.string.link_play_waiting_body)),
    actions = listOf(
        LinkPlayAction(R.string.link_play_waiting_keep, Icons.Filled.Groups, onKeepWaiting),
        LinkPlayAction(R.string.link_play_leave, Icons.Filled.Close, onLeave)
    ),
    onBack = onKeepWaiting
)

@Composable
fun LinkPlayMenu(partner: String, onContinue: () -> Unit, onLeave: () -> Unit): InputHandler = LinkPlayDialog(
    title = stringResource(R.string.link_play_option_label),
    messages = listOf(stringResource(R.string.link_play_menu_body, partner)),
    actions = listOf(
        LinkPlayAction(R.string.link_play_menu_continue, Icons.Filled.PlayArrow, onContinue),
        LinkPlayAction(R.string.link_play_leave, Icons.Filled.Close, onLeave)
    ),
    onBack = onContinue
)

private fun nameOf(core: LinkCore?): String = core?.let { LibretroCoreRegistry.getCoreById(it.coreId)?.displayName }.orEmpty()

@Composable
fun LinkPlayEnded(ended: LinkPlayState.Ended, core: LinkCore?, onClose: () -> Unit): InputHandler {
    return LinkPlayDialog(
        title = stringResource(R.string.link_play_ended_title),
        messages = listOfNotNull(endText(ended, nameOf(core)), saveText(ended)),
        actions = listOf(LinkPlayAction(R.string.ingame_netplay_progress_dismiss, Icons.Filled.Check, onClose))
    )
}

@Composable
private fun endText(ended: LinkPlayState.Ended, coreName: String): String = when (ended.end) {
    LinkPlayEnd.YOU_LEFT -> stringResource(R.string.link_play_ended_you_left)
    LinkPlayEnd.PARTNER_LEFT -> stringResource(R.string.link_play_ended_left, ended.partner)
    LinkPlayEnd.LOST -> stringResource(R.string.link_play_ended_lost, ended.partner)
    LinkPlayEnd.DIFFERENT -> stringResource(R.string.link_play_ended_different)
    LinkPlayEnd.NO_START -> stringResource(R.string.link_play_ended_start)
    LinkPlayEnd.YOU_LACK_GAME -> stringResource(R.string.link_play_ended_partner_game_missing, ended.game)
    LinkPlayEnd.PARTNER_LACKS_GAME -> stringResource(R.string.link_play_ended_own_game_missing, ended.partner)
    LinkPlayEnd.OTHER_CORE -> stringResource(R.string.link_play_ended_core, ended.partner, coreName)
    LinkPlayEnd.HARDCORE_SAVE -> stringResource(R.string.link_play_refused_hardcore)
    LinkPlayEnd.NO_BACKUP -> stringResource(R.string.link_play_refused_backup)
    LinkPlayEnd.NO_CORE -> stringResource(R.string.link_play_refused_core, coreName)
    LinkPlayEnd.ROOM -> stringResource(netplayErrorText(ended.roomReason))
}

@Composable
private fun saveText(ended: LinkPlayState.Ended): String? = when (ended.save) {
    LinkSaveNote.NONE -> null
    LinkSaveNote.KEPT -> stringResource(R.string.link_play_saves_kept)
    LinkSaveNote.IN_HISTORY -> stringResource(R.string.link_play_saves_in_history)
    LinkSaveNote.IN_DOUBT -> stringResource(R.string.link_play_saves_doubt, ended.partner)
    LinkSaveNote.NOT_KEPT -> stringResource(R.string.link_play_saves_not_kept)
}
