package com.nendo.argosy.libretro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.nendo.argosy.R
import com.nendo.argosy.data.social.NetplaySessionMode
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.ArgosyRow
import com.nendo.argosy.ui.primitives.BusyIndicator
import com.nendo.argosy.ui.primitives.OptionItem
import com.nendo.argosy.ui.primitives.RowText
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ColorTokens
import com.nendo.argosy.ui.theme.gripReserveBottomInset

enum class NetplayProgressStage { RequestingJoin, WaitingForHost, Connecting, Measuring, LoadingState, Ready, Failed }

data class NetplayProgressState(
    val stage: NetplayProgressStage,
    val message: String? = null
)

@Composable
private fun NetplayModal(
    title: String?,
    actions: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Modal(
        title = title,
        centered = true,
        actions = actions,
        contentPadding = PaddingValues(bottom = gripReserveBottomInset()),
        content = content
    )
}

@Composable
private fun NetplayMessage(text: String) {
    Text(
        text = text,
        style = LocalArgosyType.current.body,
        textAlign = TextAlign.Center,
        color = LocalArgosyTheme.current.textSecondary,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
fun NetplayConnectionProgressOverlay(
    state: NetplayProgressState,
    onDismiss: () -> Unit
): InputHandler {
    val currentOnDismiss = rememberUpdatedState(onDismiss)
    val label = when (state.stage) {
        NetplayProgressStage.RequestingJoin ->
            stringResource(R.string.ingame_netplay_progress_requesting_join)
        NetplayProgressStage.WaitingForHost ->
            stringResource(R.string.ingame_netplay_progress_waiting_for_host)
        NetplayProgressStage.Connecting ->
            stringResource(R.string.ingame_netplay_progress_connecting)
        NetplayProgressStage.Measuring ->
            stringResource(R.string.ingame_netplay_progress_measuring)
        NetplayProgressStage.LoadingState ->
            stringResource(R.string.ingame_netplay_progress_loading_state)
        NetplayProgressStage.Ready ->
            state.message ?: stringResource(R.string.ingame_netplay_progress_ready)
        NetplayProgressStage.Failed ->
            state.message ?: stringResource(R.string.ingame_netplay_progress_failed)
    }
    val isTerminal = state.stage == NetplayProgressStage.Failed

    val inputHandler = remember(isTerminal) {
        object : InputHandler {
            override fun onConfirm(): InputResult {
                if (isTerminal) currentOnDismiss.value()
                return InputResult.HANDLED
            }
            override fun onBack(): InputResult {
                currentOnDismiss.value()
                return InputResult.HANDLED
            }
        }
    }

    val dismissAction: (@Composable RowScope.() -> Unit)? = if (isTerminal) {
        {
            ActionButton(
                label = stringResource(R.string.ingame_netplay_progress_dismiss),
                icon = Icons.Default.Close,
                focused = true,
                onClick = { currentOnDismiss.value() }
            )
        }
    } else {
        null
    }

    NetplayModal(
        title = stringResource(R.string.ingame_netplay_progress_title),
        actions = dismissAction
    ) {
        if (!isTerminal && state.stage != NetplayProgressStage.Ready) {
            BusyIndicator(modifier = Modifier.size(Dimens.iconXl))
            Spacer(modifier = Modifier.height(Dimens.spacingMd))
        }
        NetplayMessage(label)
    }

    return inputHandler
}

@Composable
fun NetplayReconnectingOverlay(lastRttMs: Int? = null) {
    val detail = if (lastRttMs != null) {
        stringResource(R.string.ingame_netplay_reconnecting_with_ping, lastRttMs)
    } else {
        stringResource(R.string.ingame_netplay_reconnecting)
    }
    NetplayModal(title = null) {
        BusyIndicator(modifier = Modifier.size(Dimens.iconXl))
        Spacer(modifier = Modifier.height(Dimens.spacingMd))
        Text(
            text = detail,
            style = LocalArgosyType.current.row,
            textAlign = TextAlign.Center,
            color = LocalArgosyTheme.current.textPrimary
        )
    }
}

private fun twoButtonHandler(
    focus: () -> Int,
    onFocusChange: (Int) -> Unit,
    onFirst: () -> Unit,
    onSecond: () -> Unit,
    onCancel: () -> Unit
): InputHandler = object : InputHandler {
    override fun onLeft(): InputResult {
        if (focus() != 0) onFocusChange(0)
        return InputResult.HANDLED
    }
    override fun onRight(): InputResult {
        if (focus() != 1) onFocusChange(1)
        return InputResult.HANDLED
    }
    override fun onConfirm(): InputResult {
        if (focus() == 0) onFirst() else onSecond()
        return InputResult.HANDLED
    }
    override fun onBack(): InputResult {
        onCancel()
        return InputResult.HANDLED
    }
}

@Composable
fun NetplayHostDisconnectPrompt(
    peerDisplayName: String,
    focusedIndex: Int,
    onFocusChange: (Int) -> Unit,
    onKeepOpen: () -> Unit,
    onCloseAndEnd: () -> Unit
): InputHandler {
    val currentFocus = rememberUpdatedState(focusedIndex)
    val currentOnFocusChange = rememberUpdatedState(onFocusChange)
    val currentOnKeepOpen = rememberUpdatedState(onKeepOpen)
    val currentOnClose = rememberUpdatedState(onCloseAndEnd)

    val inputHandler = remember {
        twoButtonHandler(
            focus = { currentFocus.value },
            onFocusChange = { currentOnFocusChange.value(it) },
            onFirst = { currentOnKeepOpen.value() },
            onSecond = { currentOnClose.value() },
            onCancel = { currentOnKeepOpen.value() }
        )
    }

    NetplayModal(
        title = stringResource(R.string.ingame_netplay_disconnect_title),
        actions = {
            ActionButton(
                label = stringResource(R.string.ingame_netplay_disconnect_keep_open),
                icon = Icons.Default.Groups,
                focused = focusedIndex == 0,
                onClick = onKeepOpen
            )
            ActionButton(
                label = stringResource(R.string.ingame_netplay_disconnect_close),
                icon = Icons.Default.Close,
                focused = focusedIndex == 1,
                onClick = onCloseAndEnd
            )
        }
    ) {
        NetplayMessage(stringResource(R.string.ingame_netplay_disconnect_message, peerDisplayName))
    }

    return inputHandler
}

@Composable
fun NetplayQualityWarningPrompt(
    rttMs: Int,
    jitterMs: Int,
    ratingLabel: String,
    focusedIndex: Int,
    onFocusChange: (Int) -> Unit,
    onAccept: () -> Unit,
    onDecline: () -> Unit
): InputHandler {
    val currentFocus = rememberUpdatedState(focusedIndex)
    val currentOnFocusChange = rememberUpdatedState(onFocusChange)
    val currentOnAccept = rememberUpdatedState(onAccept)
    val currentOnDecline = rememberUpdatedState(onDecline)

    val inputHandler = remember {
        twoButtonHandler(
            focus = { currentFocus.value },
            onFocusChange = { currentOnFocusChange.value(it) },
            onFirst = { currentOnAccept.value() },
            onSecond = { currentOnDecline.value() },
            onCancel = { currentOnDecline.value() }
        )
    }

    NetplayModal(
        title = stringResource(R.string.ingame_netplay_quality_warning_title),
        actions = {
            ActionButton(
                label = stringResource(R.string.ingame_netplay_quality_warning_accept),
                icon = Icons.Default.Check,
                focused = focusedIndex == 0,
                onClick = onAccept
            )
            ActionButton(
                label = stringResource(R.string.ingame_netplay_quality_warning_decline),
                icon = Icons.Default.Close,
                focused = focusedIndex == 1,
                onClick = onDecline
            )
        }
    ) {
        NetplayMessage(
            stringResource(
                R.string.ingame_netplay_quality_warning_message,
                ratingLabel,
                rttMs,
                jitterMs
            )
        )
    }

    return inputHandler
}

data class NetplayFriendPickerEntry(
    val userId: String,
    val displayName: String,
    val avatarColorHex: String,
    val isOnline: Boolean
)

@Composable
fun NetplayFriendPickerDialog(
    friends: List<NetplayFriendPickerEntry>,
    focusedIndex: Int,
    onFocusChange: (Int) -> Unit,
    onSelect: (NetplayFriendPickerEntry) -> Unit,
    onDismiss: () -> Unit
): InputHandler {
    val currentFocus = rememberUpdatedState(focusedIndex)
    val currentOnFocusChange = rememberUpdatedState(onFocusChange)
    val currentOnSelect = rememberUpdatedState(onSelect)
    val currentOnDismiss = rememberUpdatedState(onDismiss)

    val inputHandler = remember(friends.size) {
        object : InputHandler {
            override fun onUp(): InputResult {
                if (friends.isEmpty()) return InputResult.HANDLED
                val next = (currentFocus.value - 1).mod(friends.size)
                currentOnFocusChange.value(next)
                return InputResult.HANDLED
            }
            override fun onDown(): InputResult {
                if (friends.isEmpty()) return InputResult.HANDLED
                val next = (currentFocus.value + 1).mod(friends.size)
                currentOnFocusChange.value(next)
                return InputResult.HANDLED
            }
            override fun onConfirm(): InputResult {
                friends.getOrNull(currentFocus.value)?.let { currentOnSelect.value(it) }
                return InputResult.HANDLED
            }
            override fun onBack(): InputResult {
                currentOnDismiss.value()
                return InputResult.HANDLED
            }
        }
    }

    val closeAction: (@Composable RowScope.() -> Unit)? = if (friends.isEmpty()) {
        {
            ActionButton(
                label = stringResource(R.string.ingame_netplay_friend_picker_close),
                icon = Icons.Default.Close,
                focused = true,
                onClick = onDismiss
            )
        }
    } else {
        null
    }

    NetplayModal(
        title = stringResource(R.string.ingame_netplay_friend_picker_title),
        actions = closeAction
    ) {
        if (friends.isEmpty()) {
            NetplayMessage(stringResource(R.string.ingame_netplay_friend_picker_empty))
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
            ) {
                itemsIndexed(friends, key = { _, friend -> friend.userId }) { index, friend ->
                    FriendPickerRow(
                        friend = friend,
                        isFocused = index == focusedIndex,
                        onClick = { onSelect(friend) }
                    )
                }
            }
        }
    }

    return inputHandler
}

@Composable
private fun FriendPickerRow(
    friend: NetplayFriendPickerEntry,
    isFocused: Boolean,
    onClick: () -> Unit
) {
    ArgosyRow(focused = isFocused, onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .size(Dimens.avatarSm)
                .clip(CircleShape)
                .background(parseAvatarColor(friend.avatarColorHex)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = friend.displayName.take(1).uppercase(),
                style = LocalArgosyType.current.body,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
        }
        RowText(
            label = friend.displayName,
            supporting = if (friend.isOnline) {
                stringResource(R.string.ingame_netplay_friend_online)
            } else {
                stringResource(R.string.ingame_netplay_friend_offline)
            },
            focused = isFocused,
            labelMaxLines = 1,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
fun NetplayModePickerDialog(
    focusedIndex: Int,
    onFocusChange: (Int) -> Unit,
    onSelectOpen: () -> Unit,
    onSelectPrivate: () -> Unit,
    onSelectInvite: () -> Unit,
    onDismiss: () -> Unit
): InputHandler {
    val currentFocus = rememberUpdatedState(focusedIndex)
    val currentOnFocusChange = rememberUpdatedState(onFocusChange)
    val currentOnSelectOpen = rememberUpdatedState(onSelectOpen)
    val currentOnSelectPrivate = rememberUpdatedState(onSelectPrivate)
    val currentOnSelectInvite = rememberUpdatedState(onSelectInvite)
    val currentOnDismiss = rememberUpdatedState(onDismiss)

    data class ModeOption(val label: String, val description: String, val onSelect: () -> Unit)
    val openLabel = stringResource(R.string.ingame_netplay_mode_open_label)
    val openDescription = stringResource(R.string.ingame_netplay_mode_open_description)
    val privateLabel = stringResource(R.string.ingame_netplay_mode_private_label)
    val privateDescription = stringResource(R.string.ingame_netplay_mode_private_description)
    val inviteLabel = stringResource(R.string.ingame_netplay_mode_invite_label)
    val inviteDescription = stringResource(R.string.ingame_netplay_mode_invite_description)
    val options = remember(
        openLabel,
        openDescription,
        privateLabel,
        privateDescription,
        inviteLabel,
        inviteDescription
    ) {
        listOf(
            ModeOption(openLabel, openDescription) { currentOnSelectOpen.value() },
            ModeOption(privateLabel, privateDescription) { currentOnSelectPrivate.value() },
            ModeOption(inviteLabel, inviteDescription) { currentOnSelectInvite.value() }
        )
    }

    val inputHandler = remember {
        object : InputHandler {
            override fun onUp(): InputResult {
                val next = (currentFocus.value - 1).mod(options.size)
                currentOnFocusChange.value(next)
                return InputResult.HANDLED
            }
            override fun onDown(): InputResult {
                val next = (currentFocus.value + 1).mod(options.size)
                currentOnFocusChange.value(next)
                return InputResult.HANDLED
            }
            override fun onConfirm(): InputResult {
                options.getOrNull(currentFocus.value)?.onSelect?.invoke()
                return InputResult.HANDLED
            }
            override fun onBack(): InputResult {
                currentOnDismiss.value()
                return InputResult.HANDLED
            }
        }
    }

    Modal(
        title = stringResource(R.string.ingame_netplay_mode_picker_title),
        contentPadding = PaddingValues(bottom = gripReserveBottomInset())
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
        ) {
            options.forEachIndexed { index, option ->
                OptionItem(
                    label = option.label,
                    subtext = option.description,
                    isFocused = index == focusedIndex,
                    onClick = option.onSelect
                )
            }
        }
    }

    return inputHandler
}

@Composable
fun NetplayJoinRequestDialog(
    username: String,
    focusedIndex: Int,
    onFocusChange: (Int) -> Unit,
    onAccept: () -> Unit,
    onDecline: () -> Unit
): InputHandler {
    val currentFocus = rememberUpdatedState(focusedIndex)
    val currentOnFocusChange = rememberUpdatedState(onFocusChange)
    val currentOnAccept = rememberUpdatedState(onAccept)
    val currentOnDecline = rememberUpdatedState(onDecline)

    val inputHandler = remember {
        twoButtonHandler(
            focus = { currentFocus.value },
            onFocusChange = { currentOnFocusChange.value(it) },
            onFirst = { currentOnAccept.value() },
            onSecond = { currentOnDecline.value() },
            onCancel = { currentOnDecline.value() }
        )
    }

    NetplayModal(
        title = stringResource(R.string.ingame_netplay_join_request_title),
        actions = {
            ActionButton(
                label = stringResource(R.string.ingame_netplay_join_request_accept),
                icon = Icons.Default.Check,
                focused = focusedIndex == 0,
                onClick = onAccept
            )
            ActionButton(
                label = stringResource(R.string.ingame_netplay_join_request_decline),
                icon = Icons.Default.Close,
                focused = focusedIndex == 1,
                onClick = onDecline
            )
        }
    ) {
        NetplayMessage(stringResource(R.string.ingame_netplay_join_request_message, username))
    }

    return inputHandler
}

fun mapSessionStateToProgress(
    stateName: String,
    errorMessage: String? = null
): NetplayProgressState? {
    return when (stateName) {
        "Opening" -> NetplayProgressState(NetplayProgressStage.RequestingJoin)
        "Handshaking" -> NetplayProgressState(NetplayProgressStage.Connecting)
        "Connected" -> NetplayProgressState(NetplayProgressStage.Ready)
        "Error" -> NetplayProgressState(NetplayProgressStage.Failed, errorMessage ?: "Connection failed")
        else -> null
    }
}

@Composable
fun NetplayBorderHud(
    gameTitle: String,
    sessionMode: NetplaySessionMode?,
    playerCount: Int,
    averagePingMs: Int?,
    hostUsername: String,
    guestUsername: String?,
    hostAvatarColor: String?,
    guestAvatarColor: String?,
    observers: List<Pair<String, String?>> = emptyList(),
    modifier: Modifier = Modifier
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val nameColor = Color.White.copy(alpha = 0.6f)
    val statusColor = Color.White.copy(alpha = 0.4f)
    val tagColor = Color.White.copy(alpha = 0.35f)
    val headerColor = Color.White.copy(alpha = 0.35f)
    val accentColor = theme.accent
    val textStyle = type.caption
    val pingStyle = type.caption.copy(fontFamily = type.fact.fontFamily)

    val hostDotColor = parseAvatarColor(hostAvatarColor)
    val guestDotColor = parseAvatarColor(guestAvatarColor)

    val modeLabel = when (sessionMode) {
        NetplaySessionMode.OPEN -> stringResource(R.string.ingame_netplay_hud_mode_open)
        NetplaySessionMode.PRIVATE -> stringResource(R.string.ingame_netplay_hud_mode_private)
        NetplaySessionMode.INVITE_ONLY ->
            stringResource(R.string.ingame_netplay_hud_mode_invite_only)
        null -> null
    }

    val pingColor = when {
        averagePingMs == null -> statusColor
        averagePingMs < 80 -> theme.statusGood
        averagePingMs < 200 -> theme.statusWarning
        else -> theme.statusCritical
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(Dimens.radiusSmall))
            .background(Color.Black.copy(alpha = 0.35f))
    ) {
        Box(
            modifier = Modifier
                .width(Dimens.borderMedium)
                .heightIn(min = Dimens.spacingXl)
                .background(accentColor)
        )
        Column(
            modifier = Modifier.padding(horizontal = Dimens.spacingSm, vertical = Dimens.spacingXs),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs / 2)
        ) {
            Text(
                text = gameTitle,
                style = textStyle,
                color = Color.White.copy(alpha = 0.7f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (modeLabel != null) {
                    Text(
                        text = modeLabel,
                        style = textStyle,
                        color = statusColor,
                        maxLines = 1
                    )
                }
                if (averagePingMs != null) {
                    if (modeLabel != null) Text(text = " | ", style = textStyle, color = statusColor)
                    Text(
                        text = "${averagePingMs}ms",
                        style = pingStyle,
                        color = pingColor,
                        maxLines = 1
                    )
                }
            }
            Text(
                text = pluralStringResource(
                    R.plurals.ingame_netplay_hud_players,
                    playerCount,
                    playerCount
                ),
                style = textStyle,
                color = tagColor,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(Dimens.spacingXs))
            Text(
                text = stringResource(R.string.ingame_netplay_hud_player1_header),
                style = textStyle,
                color = headerColor
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(Dimens.dotLg)
                        .clip(CircleShape)
                        .background(hostDotColor)
                )
                Text(
                    text = hostUsername,
                    style = textStyle,
                    color = nameColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Text(
                    text = stringResource(R.string.ingame_netplay_hud_host_tag),
                    style = textStyle,
                    color = accentColor
                )
            }
            if (guestUsername != null && playerCount >= 2) {
                Spacer(modifier = Modifier.height(Dimens.spacingXs / 2))
                Text(
                    text = stringResource(R.string.ingame_netplay_hud_player2_header),
                    style = textStyle,
                    color = headerColor
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(Dimens.dotLg)
                            .clip(CircleShape)
                            .background(guestDotColor)
                    )
                    Text(
                        text = guestUsername,
                        style = textStyle,
                        color = nameColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
            }
            if (observers.isNotEmpty()) {
                Spacer(modifier = Modifier.height(Dimens.spacingXs))
                Text(
                    text = stringResource(R.string.ingame_netplay_hud_observers),
                    style = textStyle,
                    color = headerColor
                )
                for ((name, avatarColor) in observers) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(Dimens.dotLg)
                                .clip(CircleShape)
                                .background(parseAvatarColor(avatarColor))
                        )
                        Text(
                            text = name,
                            style = textStyle,
                            color = nameColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                }
            }
        }
    }
}

private fun parseAvatarColor(hex: String?): Color {
    if (hex == null) return ColorTokens.Domain.SocialBrand.accent
    return runCatching {
        Color(android.graphics.Color.parseColor(hex))
    }.getOrDefault(ColorTokens.Domain.SocialBrand.accent)
}
