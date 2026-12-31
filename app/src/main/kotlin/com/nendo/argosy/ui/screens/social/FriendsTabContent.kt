package com.nendo.argosy.ui.screens.social

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import com.nendo.argosy.ui.quickmenu.components.StatBlock
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.data.netplay.NetplayPreflightResult
import com.nendo.argosy.data.social.Friend
import com.nendo.argosy.data.social.NetplaySession
import com.nendo.argosy.data.social.UserProfileData
import com.nendo.argosy.ui.components.friends.SocialAvatar
import com.nendo.argosy.ui.components.friends.emulatorName
import com.nendo.argosy.ui.components.friends.presenceOnlineColor
import com.nendo.argosy.ui.components.friends.shownExternalNetplay
import com.nendo.argosy.ui.components.scrollToItemCentered
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.IconActionButton
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ColorTokens
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.clickableNoFocus
import com.nendo.argosy.ui.util.scrollEdgeFade

sealed class FriendNetplayJoinState {
    data object Loading : FriendNetplayJoinState()
    data class Joinable(val filePath: String) : FriendNetplayJoinState()
    data object RomNotFound : FriendNetplayJoinState()
    data object RomVersionMismatch : FriendNetplayJoinState()
    data object CoreVersionMismatch : FriendNetplayJoinState()
    data object CoreNotSupported : FriendNetplayJoinState()
    data object SessionBusy : FriendNetplayJoinState()
}

fun NetplayPreflightResult.toFriendJoinState(): FriendNetplayJoinState = when (this) {
    is NetplayPreflightResult.Joinable -> FriendNetplayJoinState.Joinable(localFilePath)
    NetplayPreflightResult.RomNotFound -> FriendNetplayJoinState.RomNotFound
    NetplayPreflightResult.RomVersionMismatch -> FriendNetplayJoinState.RomVersionMismatch
    NetplayPreflightResult.CoreVersionMismatch -> FriendNetplayJoinState.CoreVersionMismatch
    NetplayPreflightResult.CoreNotSupported -> FriendNetplayJoinState.CoreNotSupported
}

private val FriendGroup.labelRes: Int
    get() = when (this) {
        FriendGroup.REQUESTS -> R.string.social_friends_group_requests
        FriendGroup.IN_GAME -> R.string.social_friends_group_in_game
        FriendGroup.ONLINE -> R.string.social_friends_group_online
        FriendGroup.OFFLINE -> R.string.social_friends_group_offline
    }

private val FriendState.labelRes: Int
    get() = when (this) {
        FriendState.PLAYING -> R.string.social_friend_state_playing
        FriendState.HOSTING -> R.string.social_friend_state_hosting
        FriendState.PLAYING_ONLINE -> R.string.social_friend_state_playing_online
        FriendState.WATCHING -> R.string.social_friend_state_watching
        FriendState.ONLINE -> R.string.social_friend_state_online
        FriendState.AWAY -> R.string.social_friend_state_away
        FriendState.OFFLINE -> R.string.social_friend_state_offline
    }

@Composable
private fun stateColor(state: FriendState): Color = when (state) {
    FriendState.AWAY -> ColorTokens.Domain.Presence.away
    FriendState.OFFLINE -> LocalArgosyTheme.current.textFaint
    else -> presenceOnlineColor()
}

@Composable
fun FriendsTabContent(
    rows: List<FriendRow>,
    peekInfo: UserProfileData?,
    focusedIndex: Int,
    listFocused: Boolean,
    peekFocused: Boolean,
    peekFocus: PeekFocus,
    peekRows: List<List<FriendPeekStop>>,
    joinable: Boolean,
    listWidth: Dp,
    hasPane: Boolean,
    onFocusRow: (Int) -> Unit,
    onPeekStop: (Int, FriendPeekStop) -> Unit,
    netplayPreflight: suspend (NetplaySession) -> NetplayPreflightResult,
    onJoinableChanged: (String, Boolean) -> Unit
) {
    if (rows.isEmpty()) {
        SocialMessage(
            title = stringResource(R.string.social_friends_empty_title),
            body = stringResource(R.string.social_friends_empty_body)
        )
        return
    }
    val listState = rememberLazyListState()
    val reduced = reducedMotion()
    val focusedRow = rows.getOrNull(focusedIndex)
    val focusedStop = if (peekFocused) peekStopAt(peekFocus, peekRows) else null
    val peekOnly = !hasPane && peekFocused && focusedRow?.kind == FriendRowKind.FRIEND
    val rowWidth = if (hasPane) listWidth else LocalConfiguration.current.screenWidthDp.dp - SocialTokens.edgeInsetDp.dp * 2

    LaunchedEffect(focusedIndex) {
        if (focusedIndex in rows.indices) listState.scrollToItemCentered(focusedIndex, animate = !reduced)
    }

    Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(SocialTokens.columnGapDp.dp)) {
        if (!peekOnly) {
            LazyColumn(
                state = listState,
                modifier = (if (hasPane) Modifier.width(listWidth) else Modifier.weight(1f)).fillMaxHeight().scrollEdgeFade(listState),
                verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs),
                contentPadding = PaddingValues(bottom = Dimens.spacingXl)
            ) {
                itemsIndexed(rows, key = { _, row -> "${row.kind.name}_${row.friend.id}" }) { index, row ->
                    val isFocused = index == focusedIndex
                    Column(verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
                        if (rows.getOrNull(index - 1)?.group != row.group) {
                            SocialHeader(
                                title = stringResource(row.group.labelRes),
                                count = rows.count { it.group == row.group }.toString(),
                                modifier = Modifier.padding(top = if (index == 0) 0.dp else Dimens.spacingSm)
                            )
                        }
                        if (row.kind == FriendRowKind.FRIEND) {
                            FriendListRow(
                                friend = row.friend,
                                focused = isFocused && listFocused,
                                held = isFocused && peekFocused,
                                onClick = { onFocusRow(index) }
                            )
                        } else {
                            RequestRow(
                                row = row,
                                focused = isFocused && listFocused,
                                focusedStop = focusedStop.takeIf { isFocused },
                                narrow = rowWidth < SocialTokens.requestLabelsMinWidthDp.dp,
                                onClick = { onFocusRow(index) },
                                onStop = { stop -> onPeekStop(index, stop) }
                            )
                        }
                    }
                }
            }
        }
        if ((hasPane || peekOnly) && focusedRow != null) {
            FriendPeek(
                row = focusedRow,
                info = peekInfo,
                focusedStop = focusedStop,
                joinable = joinable,
                modifier = Modifier.weight(1f),
                onStop = { stop -> onPeekStop(focusedIndex, stop) },
                netplayPreflight = netplayPreflight,
                onJoinableChanged = onJoinableChanged
            )
        }
    }
}

@Composable
private fun FriendListRow(friend: Friend, focused: Boolean, held: Boolean, onClick: () -> Unit) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val shape = RoundedCornerShape(Dimens.radiusControl)
    val state = friendState(friend)
    val offline = state == FriendState.OFFLINE
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(SocialTokens.friendRowHeightDp.dp)
            .background(if (held) theme.surfaceRaised else Color.Transparent, shape)
            .argosyFocusIndicators(focused = focused, indicators = FocusIndicators.ListRow, shape = shape)
            .clip(shape)
            .clickableNoFocus(onClick = onClick)
            .padding(horizontal = Dimens.spacingMd),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        SocialAvatar(
            displayName = friend.displayName,
            avatarColor = friend.avatarColor,
            size = Dimens.avatarSm,
            avatarPngBase64 = friend.quayPassAvatar
        )
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
        ) {
            Text(
                text = friend.displayName,
                style = type.body.copy(fontWeight = FontWeight.Bold),
                color = if (offline) theme.textFaint else theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (friend.isFavorite) {
                Icon(
                    imageVector = Icons.Filled.Star,
                    contentDescription = stringResource(R.string.social_friend_favorite_desc),
                    tint = ColorTokens.Domain.favoriteStar,
                    modifier = Modifier.size(Dimens.iconSm)
                )
            }
        }
        StateDot(color = stateColor(state))
        Text(
            text = stringResource(state.labelRes),
            style = type.fact,
            color = if (offline) theme.textFaint else theme.textSecondary,
            maxLines = 1
        )
    }
}

@Composable
private fun RequestRow(
    row: FriendRow,
    focused: Boolean,
    focusedStop: FriendPeekStop?,
    narrow: Boolean,
    onClick: () -> Unit,
    onStop: (FriendPeekStop) -> Unit
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val friend = row.friend
    val received = row.kind == FriendRowKind.RECEIVED
    SocialPanel(
        modifier = Modifier.fillMaxWidth().height(SocialTokens.requestRowHeightDp.dp),
        focused = focused,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = Dimens.spacingMd),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
        ) {
            SocialAvatar(
                displayName = friend.displayName,
                avatarColor = friend.avatarColor,
                size = Dimens.avatarMd,
                avatarPngBase64 = friend.quayPassAvatar
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = friend.displayName,
                    style = type.body.copy(fontWeight = FontWeight.Bold),
                    color = theme.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(
                        if (received) R.string.social_friends_request_received_fact else R.string.social_friends_request_sent_fact
                    ),
                    style = type.fact,
                    color = theme.textFaint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (received) {
                ActionButton(
                    label = stringResource(R.string.social_friends_request_accept),
                    icon = Icons.Default.Check,
                    focused = focusedStop == FriendPeekStop.ACCEPT,
                    primary = true,
                    onClick = { onStop(FriendPeekStop.ACCEPT) }
                )
                if (narrow) {
                    IconActionButton(
                        icon = Icons.Default.Close,
                        contentDescription = stringResource(R.string.social_friends_request_decline),
                        focused = focusedStop == FriendPeekStop.DECLINE,
                        onClick = { onStop(FriendPeekStop.DECLINE) }
                    )
                } else {
                    ActionButton(
                        label = stringResource(R.string.social_friends_request_decline),
                        icon = Icons.Default.Close,
                        focused = focusedStop == FriendPeekStop.DECLINE,
                        onClick = { onStop(FriendPeekStop.DECLINE) }
                    )
                }
            } else {
                ActionButton(
                    label = stringResource(R.string.social_friends_request_cancel),
                    icon = Icons.Default.Close,
                    focused = focusedStop == FriendPeekStop.CANCEL_REQUEST,
                    onClick = { onStop(FriendPeekStop.CANCEL_REQUEST) }
                )
            }
        }
    }
}

@Composable
private fun FriendPeek(
    row: FriendRow,
    info: UserProfileData?,
    focusedStop: FriendPeekStop?,
    joinable: Boolean,
    modifier: Modifier,
    onStop: (FriendPeekStop) -> Unit,
    netplayPreflight: suspend (NetplaySession) -> NetplayPreflightResult,
    onJoinableChanged: (String, Boolean) -> Unit
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val friend = row.friend
    val state = friendState(friend)
    val scroll = rememberScrollState()
    var gameTopPx by remember { mutableIntStateOf(0) }
    LaunchedEffect(focusedStop, friend.id) {
        when (focusedStop) {
            FriendPeekStop.GAME -> scroll.animateScrollTo(gameTopPx)
            FriendPeekStop.HISTORY -> scroll.animateScrollTo(scroll.maxValue)
            else -> scroll.animateScrollTo(0)
        }
    }
    SocialPanel(modifier = modifier.fillMaxHeight()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .scrollEdgeFade(scroll)
                .verticalScroll(scroll)
                .padding(SocialTokens.peekPaddingDp.dp),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)) {
                SocialAvatar(
                    displayName = friend.displayName,
                    avatarColor = friend.avatarColor,
                    size = SocialTokens.peekAvatarDp.dp,
                    avatarPngBase64 = friend.quayPassAvatar
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = friend.displayName,
                        style = type.screenTitle,
                        color = theme.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.social_peek_handle, friend.username),
                        style = type.fact,
                        color = theme.textFaint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            val peek = info?.takeIf { it.user.id == friend.id && row.kind == FriendRowKind.FRIEND }
            if (peek != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXl)) {
                    StatBlock(
                        value = playTimeText((peek.totalPlayHours * MINUTES_PER_HOUR).roundToInt()),
                        label = stringResource(R.string.social_statsgrid_total_play_time)
                    )
                    StatBlock(value = peek.gameCount.toString(), label = stringResource(R.string.social_statsgrid_games_played))
                    StatBlock(value = peek.friendCount.toString(), label = stringResource(R.string.social_statsgrid_friends))
                }
                listOf(
                    R.string.social_statsgrid_top_genre to peek.topGenre,
                    R.string.social_statsgrid_top_platform to peek.topPlatform,
                    R.string.social_statsgrid_fav_decade to peek.favoriteDecade
                ).forEach { (labelRes, value) ->
                    if (value != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
                            Text(text = stringResource(labelRes), style = type.body, color = theme.textFaint, maxLines = 1)
                            Text(
                                text = value,
                                style = type.fact,
                                color = theme.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = androidx.compose.ui.text.style.TextAlign.End,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
            if (row.kind == FriendRowKind.FRIEND) {
                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
                    ActionButton(
                        label = stringResource(R.string.social_peek_view_profile),
                        icon = Icons.Default.Person,
                        focused = focusedStop == FriendPeekStop.VIEW_PROFILE,
                        raised = true,
                        onClick = { onStop(FriendPeekStop.VIEW_PROFILE) }
                    )
                    ActionButton(
                        label = stringResource(
                            if (friend.isFavorite) R.string.social_peek_remove_favorite else R.string.social_peek_add_favorite
                        ),
                        icon = if (friend.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        focused = focusedStop == FriendPeekStop.FAVORITE,
                        raised = true,
                        onClick = { onStop(FriendPeekStop.FAVORITE) }
                    )
                }
            }
            val game = friend.currentGame
            if (row.group == FriendGroup.IN_GAME && game != null) {
                SocialHeader(title = stringResource(R.string.social_peek_header_now))
                val shape = RoundedCornerShape(Dimens.radiusControl)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onPlaced { gameTopPx = it.positionInParent().y.roundToInt() }
                        .height(SocialTokens.peekGameHeightDp.dp)
                        .background(theme.surfaceSunken, shape)
                        .argosyFocusIndicators(
                            focused = focusedStop == FriendPeekStop.GAME,
                            indicators = FocusIndicators.ListRow,
                            shape = shape
                        )
                        .clip(shape)
                        .padding(Dimens.spacingMd),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacingLg)
                ) {
                    GameCover(thumb = game.coverThumb, modifier = Modifier.height(SocialTokens.peekCoverHeightDp.dp), contentDescription = game.title)
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
                        Text(text = stringResource(state.labelRes), style = type.fact, color = theme.textSecondary, maxLines = 1)
                        Text(
                            text = game.title,
                            style = type.sectionTitle,
                            color = theme.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        game.shownExternalNetplay?.emulatorName?.let { name ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
                                Icon(Icons.Filled.SportsEsports, contentDescription = null, tint = theme.textFaint, modifier = Modifier.size(Dimens.iconSm))
                                Text(text = name, style = type.fact, color = theme.textFaint, maxLines = 1)
                            }
                        }
                    }
                    game.netplaySession?.let { session ->
                        NetplayJoin(
                            friend = friend,
                            session = session,
                            joinable = joinable,
                            focused = focusedStop == FriendPeekStop.GAME,
                            preflight = netplayPreflight,
                            onJoin = { onStop(FriendPeekStop.GAME) },
                            onJoinableChanged = onJoinableChanged
                        )
                    }
                }
            }
            val daily = peek?.dailyPlaytime.orEmpty()
            val mostPlayed = peek?.mostPlayed.orEmpty().take(SocialTokens.peekMostPlayedMax)
            val historyShape = RoundedCornerShape(Dimens.radiusControl)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .argosyFocusIndicators(
                        focused = focusedStop == FriendPeekStop.HISTORY,
                        indicators = FocusIndicators.ListRow,
                        shape = historyShape
                    )
                    .clip(historyShape)
                    .padding(Dimens.spacingSm),
                verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
            ) {
                if (daily.any { it.hours > 0 }) {
                    PlaytimeGraph(daily = daily, focused = false, height = SocialTokens.peekGraphHeightDp.dp)
                }
                if (mostPlayed.isNotEmpty()) {
                    SocialHeader(title = stringResource(R.string.social_peek_header_most_played))
                    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)) {
                        mostPlayed.forEach { game ->
                            Column(
                                modifier = Modifier.width(IntrinsicSize.Min),
                                verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
                            ) {
                                GameCover(
                                    thumb = game.coverThumb,
                                    modifier = Modifier.height(SocialTokens.peekShelfCoverHeightDp.dp),
                                    contentDescription = game.title
                                )
                                Text(
                                    text = game.title,
                                    style = type.body.copy(fontWeight = FontWeight.Bold),
                                    color = theme.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = playTimeText((game.totalHours * MINUTES_PER_HOUR).roundToInt()),
                                    style = type.fact,
                                    color = theme.textSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NetplayJoin(
    friend: Friend,
    session: NetplaySession,
    joinable: Boolean,
    focused: Boolean,
    preflight: suspend (NetplaySession) -> NetplayPreflightResult,
    onJoin: () -> Unit,
    onJoinableChanged: (String, Boolean) -> Unit
) {
    val theme = LocalArgosyTheme.current
    var joinState by remember(session.sessionId, session.joinable) {
        mutableStateOf<FriendNetplayJoinState>(
            if (!session.joinable) FriendNetplayJoinState.SessionBusy else FriendNetplayJoinState.Loading
        )
    }

    LaunchedEffect(session.sessionId, session.joinable) {
        joinState = if (session.joinable) {
            runCatching { preflight(session) }.getOrDefault(NetplayPreflightResult.RomNotFound).toFriendJoinState()
        } else {
            FriendNetplayJoinState.SessionBusy
        }
        onJoinableChanged(friend.id, joinState is FriendNetplayJoinState.Joinable)
    }

    DisposableEffect(friend.id) {
        onDispose { onJoinableChanged(friend.id, false) }
    }

    val reason = when (joinState) {
        FriendNetplayJoinState.Loading -> R.string.social_netplayjoin_checking
        is FriendNetplayJoinState.Joinable -> null
        FriendNetplayJoinState.RomNotFound -> R.string.social_netplayjoin_rom_not_found
        FriendNetplayJoinState.RomVersionMismatch -> R.string.social_netplayjoin_rom_version_mismatch
        FriendNetplayJoinState.CoreVersionMismatch -> R.string.social_netplayjoin_core_version_mismatch
        FriendNetplayJoinState.CoreNotSupported -> R.string.social_netplayjoin_core_not_supported
        FriendNetplayJoinState.SessionBusy -> R.string.social_netplayjoin_session_busy
    }
    if (reason == null) {
        ActionButton(
            label = stringResource(
                if (session.isOnlyToSpectate) R.string.social_netplayjoin_spectate else R.string.social_netplayjoin_join
            ),
            icon = Icons.Filled.SportsEsports,
            focused = focused && joinable,
            primary = true,
            onClick = onJoin
        )
    } else {
        Text(text = stringResource(reason), style = LocalArgosyType.current.fact, color = theme.textFaint, maxLines = 2)
    }
}
