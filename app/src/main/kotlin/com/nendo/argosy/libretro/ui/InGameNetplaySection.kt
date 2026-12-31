package com.nendo.argosy.libretro.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.SwapHoriz
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.nendo.argosy.R
import com.nendo.argosy.data.netplay.NetplaySeat
import com.nendo.argosy.ui.components.animateScrollToItemCentered
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.util.clickableNoFocus

enum class NetplaySectionAction(@StringRes val labelRes: Int, val icon: ImageVector) {
    OpenServer(R.string.ingame_menu_open_netplay_server, Icons.Filled.Groups),
    PassController(R.string.ingame_menu_pass_controller, Icons.Filled.SwapHoriz),
    TakeController(R.string.ingame_menu_take_controller, Icons.Filled.SportsEsports),
    InviteFriend(R.string.ingame_menu_invite_friend, Icons.Filled.PersonAdd),
    RemoveGuest(R.string.ingame_menu_remove_guest, Icons.Filled.PersonRemove),
    OpenToAllFriends(R.string.ingame_menu_open_to_all_friends, Icons.Filled.LockOpen),
    CloseServer(R.string.ingame_menu_close_netplay_server, Icons.Filled.LinkOff),
    LeaveSession(R.string.ingame_menu_leave_netplay_session, Icons.Filled.LinkOff)
}

data class NetplaySectionSession(
    val isInSession: Boolean,
    val role: NetplayMenuRole?,
    val isReserved: Boolean,
    val peerConnected: Boolean,
    val seat: NetplaySeat?,
    val canInvite: Boolean = false,
    val canRemove: Boolean = false
)

internal fun netplaySectionActions(session: NetplaySectionSession): List<NetplaySectionAction> = buildList {
    val isHost = session.role == NetplayMenuRole.Host
    if (session.isInSession && session.peerConnected) {
        when (session.seat) {
            NetplaySeat.PLAYING -> add(NetplaySectionAction.PassController)
            NetplaySeat.SPECTATING -> if (isHost) add(NetplaySectionAction.TakeController)
            null -> Unit
        }
    }
    when {
        !session.isInSession -> add(NetplaySectionAction.OpenServer)
        isHost -> {
            add(NetplaySectionAction.InviteFriend)
            if (session.canRemove) add(NetplaySectionAction.RemoveGuest)
            if (session.isReserved) add(NetplaySectionAction.OpenToAllFriends)
            add(NetplaySectionAction.CloseServer)
        }
        else -> {
            if (session.canInvite) add(NetplaySectionAction.InviteFriend)
            add(NetplaySectionAction.LeaveSession)
        }
    }
}

internal sealed class NetplaySectionRow(val key: String) {
    class Players(val shown: NetplayPlayers) : NetplaySectionRow("players")
    class Action(val action: NetplaySectionAction, val index: Int) : NetplaySectionRow(action.name)
}

internal fun netplaySectionRows(players: NetplayPlayers, actions: List<NetplaySectionAction>): List<NetplaySectionRow> =
    listOfNotNull(NetplaySectionRow.Players(players).takeUnless { players.isEmpty }) +
        actions.mapIndexed { index, action -> NetplaySectionRow.Action(action, index) }

internal fun List<NetplaySectionRow>.indexOfAction(focused: Int): Int? =
    indexOfLast { it is NetplaySectionRow.Action && it.index <= focused }.takeIf { it >= 0 }

/**
 * Netplay panel hosted in the in-game menu shell: a session status header, then the players and
 * the actions that apply to the current session, which scroll together. Up and down wrap through the actions, confirm
 * runs the focused one, back returns to the menu list, and left returns UNHANDLED for the
 * shell to close the section.
 */
@Composable
fun InGameNetplaySection(
    session: NetplaySectionSession,
    players: NetplayPlayers,
    focusedIndex: Int,
    onFocusChange: (Int) -> Unit,
    onAction: (NetplaySectionAction) -> Unit,
    onDismiss: () -> Unit
): InputHandler {
    val actions = remember(session) { netplaySectionActions(session) }

    LaunchedEffect(actions.size) {
        val clamped = focusedIndex.coerceIn(0, (actions.size - 1).coerceAtLeast(0))
        if (clamped != focusedIndex) onFocusChange(clamped)
    }

    val currentActions = rememberUpdatedState(actions)
    val currentFocusedIndex = rememberUpdatedState(focusedIndex)
    val currentOnFocusChange = rememberUpdatedState(onFocusChange)
    val currentOnAction = rememberUpdatedState(onAction)
    val currentOnDismiss = rememberUpdatedState(onDismiss)

    val inputHandler = remember {
        object : InputHandler {
            private fun move(delta: Int): InputResult {
                val count = currentActions.value.size
                if (count > 0) currentOnFocusChange.value((currentFocusedIndex.value + delta).mod(count))
                return InputResult.HANDLED
            }

            override fun onUp(): InputResult = move(-1)

            override fun onDown(): InputResult = move(1)

            override fun onConfirm(): InputResult {
                currentActions.value.getOrNull(currentFocusedIndex.value)?.let { currentOnAction.value(it) }
                return InputResult.HANDLED
            }

            override fun onBack(): InputResult {
                currentOnDismiss.value()
                return InputResult.HANDLED
            }
        }
    }

    val rows = remember(actions, players) { netplaySectionRows(players, actions) }
    val listState = rememberLazyListState()
    val reduced = reducedMotion()
    LaunchedEffect(focusedIndex, rows.size) {
        rows.indexOfAction(focusedIndex)?.let { listState.animateScrollToItemCentered(it, reduced) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .focusProperties { canFocus = false }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(Dimens.spacingMd),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
        ) {
            NetplaySessionHeader(session)
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(vertical = Dimens.spacingXs),
                verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
            ) {
                items(rows, key = { it.key }) { row ->
                    when (row) {
                        is NetplaySectionRow.Players -> NetplayPlayerList(row.shown)
                        is NetplaySectionRow.Action -> NetplayActionRow(
                            action = row.action,
                            isFocused = row.index == focusedIndex,
                            onClick = {
                                onFocusChange(row.index)
                                onAction(row.action)
                            }
                        )
                    }
                }
            }
        }
    }

    return inputHandler
}

@Composable
private fun NetplaySessionHeader(session: NetplaySectionSession) {
    val statusRes = when {
        !session.isInSession -> R.string.ingame_netplay_section_status_idle
        session.seat == NetplaySeat.PLAYING -> R.string.ingame_netplay_section_seat_playing
        session.seat == NetplaySeat.SPECTATING -> R.string.ingame_netplay_section_seat_spectating
        session.role == NetplayMenuRole.Host -> R.string.ingame_netplay_section_role_host
        else -> R.string.ingame_netplay_section_role_guest
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        val theme = LocalArgosyTheme.current
        val type = com.nendo.argosy.ui.theme.LocalArgosyType.current
        Icon(
            imageVector = Icons.Filled.Groups,
            contentDescription = null,
            tint = theme.textSecondary,
            modifier = Modifier.size(Dimens.iconMd)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.ingame_netplay_section_title),
                style = type.sectionTitle,
                color = theme.textPrimary
            )
            Text(
                text = stringResource(statusRes),
                style = type.body,
                color = theme.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun NetplayActionRow(
    action: NetplaySectionAction,
    isFocused: Boolean,
    onClick: () -> Unit
) {
    com.nendo.argosy.ui.primitives.OptionItem(
        label = stringResource(action.labelRes),
        icon = action.icon,
        isFocused = isFocused,
        onClick = onClick
    )
}
