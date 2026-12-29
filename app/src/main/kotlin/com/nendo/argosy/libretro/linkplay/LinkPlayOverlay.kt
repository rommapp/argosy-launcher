package com.nendo.argosy.libretro.linkplay

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import com.nendo.argosy.libretro.ui.NetplayPlayerList
import com.nendo.argosy.libretro.ui.NetplayPlayers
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
 * A link match dialog: a title, what is going on, who is there and up to two buttons. Back does
 * what the last button does, or [onBack] when it is given.
 */
@Composable
fun LinkPlayDialog(
    title: String,
    messages: List<String>,
    actions: List<LinkPlayAction>,
    players: NetplayPlayers = NetplayPlayers(),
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
        if (!players.isEmpty) NetplayPlayerList(players, Modifier.padding(top = Dimens.spacingSm))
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
fun LinkPlayWorking(step: LinkPlayStep, core: LinkCore?, players: NetplayPlayers, onLeave: () -> Unit): InputHandler {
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
        players = players,
        isBusy = true
    )
}

/**
 * What a link room is doing while its dialog is open: waiting for someone to join, waiting for the
 * partner to come back, or paused in the menu.
 */
enum class LinkRoomMoment(
    @StringRes val title: Int,
    @StringRes val body: Int,
    @StringRes val stay: Int,
    val stayIcon: ImageVector,
    @StringRes val end: Int
) {
    OPEN(R.string.link_play_room_title, R.string.link_play_room_body, R.string.link_play_room_invite, Icons.Filled.PersonAdd, R.string.link_play_room_close),
    WAITING(R.string.link_play_waiting_title, R.string.link_play_waiting_body, R.string.link_play_waiting_keep, Icons.Filled.Groups, R.string.link_play_leave),
    MENU(R.string.link_play_option_label, R.string.link_play_menu_body, R.string.link_play_menu_continue, Icons.Filled.PlayArrow, R.string.link_play_leave)
}

/**
 * The room at one [moment]. [name] is the game's title while the room is open, the partner's after.
 */
@Composable
fun LinkPlayRoom(moment: LinkRoomMoment, name: String, players: NetplayPlayers, onStay: () -> Unit, onEnd: () -> Unit): InputHandler =
    LinkPlayDialog(
        title = stringResource(moment.title, name),
        messages = listOf(stringResource(moment.body, name)),
        actions = listOf(LinkPlayAction(moment.stay, moment.stayIcon, onStay), LinkPlayAction(moment.end, Icons.Filled.Close, onEnd)),
        players = players,
        onBack = onStay.takeIf { moment != LinkRoomMoment.OPEN }
    )

private fun nameOf(core: LinkCore?): String = core?.let { LibretroCoreRegistry.getCoreById(it.coreId)?.displayName }.orEmpty()

@Composable
fun LinkPlayEnded(ended: LinkPlayState.Ended, core: LinkCore?, onClose: () -> Unit): InputHandler {
    return LinkPlayDialog(
        title = stringResource(R.string.link_play_ended_title),
        messages = listOf(endText(ended, nameOf(core))) + saveTextsOf(ended).map { stringResource(it, ended.partner) },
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

internal fun saveTextsOf(ended: LinkPlayState.Ended): List<Int> {
    val isLost = ended.isLastSaveLost
    val own = when (ended.save) {
        LinkSaveNote.NONE -> R.string.link_play_saves_unchanged.takeIf { isLost }
        LinkSaveNote.KEPT -> if (isLost) R.string.link_play_saves_before_last else R.string.link_play_saves_kept
        LinkSaveNote.IN_HISTORY -> R.string.link_play_saves_in_history
        LinkSaveNote.IN_DOUBT -> R.string.link_play_saves_doubt
        LinkSaveNote.NOT_KEPT -> R.string.link_play_saves_not_kept
    }
    return listOfNotNull(R.string.link_play_saves_last_lost.takeIf { isLost }, own)
}
