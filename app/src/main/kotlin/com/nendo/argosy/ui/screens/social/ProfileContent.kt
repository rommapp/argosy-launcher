package com.nendo.argosy.ui.screens.social

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.data.social.DailyPlaytime
import com.nendo.argosy.data.social.FeedEventDto
import com.nendo.argosy.data.social.MostPlayedGame
import com.nendo.argosy.data.social.PresenceStatus
import com.nendo.argosy.data.social.SocialUser
import com.nendo.argosy.data.social.UserProfileData
import com.nendo.argosy.ui.components.friends.SocialAvatar
import com.nendo.argosy.ui.components.scrollToItemCentered
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.IconActionButton
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.screens.social.milestones.MilestoneProfileRow
import com.nendo.argosy.ui.screens.social.milestones.ProfileMilestones
import com.nendo.argosy.ui.screens.social.milestones.offlineText
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.isShortScreen
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.clickableNoFocus
import com.nendo.argosy.ui.util.scrollEdgeFade
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

private const val GRAPH_LABEL_COUNT = 4

data class ProfileAction(val label: String, val icon: ImageVector, val onClick: () -> Unit)

data class ProfileAvatar(val doodle: String? = null, val pngBase64: String? = null)

/**
 * A person's profile in two columns: who they are at the start, their history beside it.
 * [focus] is drawn only while [focused]. A profile with no history yet still draws the whole
 * start column and one line in place of the history.
 */
@Composable
fun ProfileLayout(
    user: SocialUser,
    profile: UserProfileData?,
    posts: List<FeedEventDto>,
    focus: ProfileFocus,
    focused: Boolean,
    actions: List<ProfileAction>,
    sideWidth: Dp,
    hasPane: Boolean,
    onFocus: (ProfileFocus) -> Unit,
    onOpenGame: (MostPlayedGame) -> Unit,
    onOpenPost: (String) -> Unit,
    modifier: Modifier = Modifier,
    avatar: ProfileAvatar = ProfileAvatar(),
    milestones: ProfileMilestones? = null
) {
    val mostPlayed = profile?.mostPlayed.orEmpty()
    val daily = profile?.dailyPlaytime.orEmpty()
    val stops = remember(mostPlayed.size, daily, posts.size, milestones != null) {
        profileStops(mostPlayed.size, daily.any { it.hours > 0 }, posts.size, hasMilestones = milestones != null)
    }
    val current = normalizeProfileFocus(focus, actions.size, stops, mostPlayed.size)
    val listState = rememberLazyListState()
    val reduced = reducedMotion()
    val identityScroll = rememberScrollState()
    val onTop = isShortScreen()
    val inList = !hasPane && !onTop
    val offlineSince = milestones?.offlineSinceMillis
    val leadingItems = listOf(inList, offlineSince != null).count { it }
    val showsIdentity = inList && !focused

    LaunchedEffect(current.onActions) {
        identityScroll.scrollTo(if (current.onActions) identityScroll.maxValue else 0)
    }
    LaunchedEffect(current.stopIndex, current.onActions, showsIdentity) {
        when {
            showsIdentity -> listState.scrollToItem(0)
            current.onActions -> if (inList) {
                listState.scrollToItem(1, -listState.layoutInfo.viewportSize.height)
            }
            current.stopIndex in stops.indices ->
                listState.scrollToItemCentered(current.stopIndex + leadingItems, animate = !reduced)
        }
    }

    val identity: @Composable (Modifier) -> Unit = { columnModifier ->
        ProfileIdentity(
            user = user,
            profile = profile,
            actions = actions,
            focusedAction = current.actionIndex.takeIf { focused && current.onActions },
            avatar = avatar,
            modifier = columnModifier
        )
    }

    val history: @Composable (Modifier) -> Unit = { listModifier ->
        LazyColumn(
            state = listState,
            modifier = listModifier.scrollEdgeFade(listState),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd),
            contentPadding = PaddingValues(bottom = Dimens.spacingXl)
        ) {
            if (inList) item(key = "profile_identity") { identity(Modifier.fillMaxWidth()) }
            if (offlineSince != null) {
                item(key = "profile_offline") {
                    Text(
                        text = offlineText(offlineSince),
                        style = LocalArgosyType.current.fact,
                        color = LocalArgosyTheme.current.textSecondary
                    )
                }
            }
            if (stops.isEmpty()) {
                item(key = "profile_empty") {
                    Text(
                        text = stringResource(R.string.social_profile_history_empty),
                        style = LocalArgosyType.current.body,
                        color = LocalArgosyTheme.current.textFaint
                    )
                }
            }
            itemsIndexed(stops, key = { _, stop -> stopKey(stop, posts) }) { index, stop ->
                val stopFocused = focused && !current.onActions && index == current.stopIndex
                when (stop) {
                    ProfileStop.Milestones -> milestones?.let { shown ->
                        MilestoneProfileRow(
                            milestones = shown,
                            focused = stopFocused,
                            isSmall = !hasPane || onTop,
                            onClick = {
                                onFocus(current.copy(onActions = false, stopIndex = index))
                                shown.onOpen()
                            }
                        )
                    }
                    ProfileStop.Shelf -> MostPlayedShelf(
                        games = mostPlayed,
                        focusedIndex = current.shelfIndex.takeIf { stopFocused },
                        onGame = { gameIndex, game ->
                            onFocus(current.copy(onActions = false, stopIndex = index, shelfIndex = gameIndex))
                            onOpenGame(game)
                        }
                    )
                    ProfileStop.Graph -> PlaytimeGraph(daily = daily, focused = stopFocused)
                    is ProfileStop.Post -> posts.getOrNull(stop.index)?.let { post ->
                        Column(verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
                            if (stop.index == 0) {
                                SocialHeader(title = stringResource(R.string.social_profile_header_posts), count = posts.size.toString())
                            }
                            PostCard(
                                event = post,
                                focused = stopFocused,
                                showPoster = false,
                                onClick = {
                                    onFocus(current.copy(onActions = false, stopIndex = index))
                                    onOpenPost(post.id)
                                }
                            )
                        }
                    }
                }
            }
            if (onTop) item(key = "profile_facts") { ProfileFacts(profile) }
        }
    }

    if (onTop) {
        Column(modifier = modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd)) {
            ShortProfileIdentity(
                user = user,
                actions = actions,
                focusedAction = current.actionIndex.takeIf { focused && current.onActions },
                avatar = avatar
            )
            history(Modifier.weight(1f).fillMaxWidth())
        }
        return
    }
    Row(modifier = modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(SocialTokens.columnGapDp.dp)) {
        if (hasPane) identity(Modifier.width(sideWidth).verticalScroll(identityScroll))
        history(Modifier.weight(1f).fillMaxHeight())
    }
}

@Composable
private fun ShortProfileIdentity(
    user: SocialUser,
    actions: List<ProfileAction>,
    focusedAction: Int?,
    avatar: ProfileAvatar
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)) {
        SocialAvatar(
            displayName = user.displayName,
            avatarColor = user.avatarColor,
            size = SocialTokens.profileAvatarShortDp.dp,
            avatarDoodle = avatar.doodle,
            avatarPngBase64 = avatar.pngBase64,
            avatarUrl = user.avatarUrl,
            userId = user.id
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = user.displayName,
                style = type.sectionTitle,
                color = theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(text = stringResource(R.string.social_peek_handle, user.username), style = type.fact, color = theme.textFaint, maxLines = 1)
        }
        actions.forEachIndexed { index, action ->
            IconActionButton(
                icon = action.icon,
                contentDescription = action.label,
                focused = focusedAction == index,
                onClick = action.onClick
            )
        }
    }
}

private fun stopKey(stop: ProfileStop, posts: List<FeedEventDto>): String = when (stop) {
    ProfileStop.Milestones -> "profile_milestones"
    ProfileStop.Shelf -> "profile_shelf"
    ProfileStop.Graph -> "profile_graph"
    is ProfileStop.Post -> "profile_post_${posts.getOrNull(stop.index)?.id ?: stop.index}"
}

@Composable
private fun ProfileIdentity(
    user: SocialUser,
    profile: UserProfileData?,
    actions: List<ProfileAction>,
    focusedAction: Int?,
    avatar: ProfileAvatar,
    modifier: Modifier
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        SocialAvatar(
            displayName = user.displayName,
            avatarColor = user.avatarColor,
            size = SocialTokens.profileAvatarDp.dp,
            avatarDoodle = avatar.doodle,
            avatarPngBase64 = avatar.pngBase64,
            avatarUrl = user.avatarUrl,
            userId = user.id
        )
        Text(
            text = user.displayName,
            style = type.sectionTitle,
            color = theme.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = Dimens.spacingSm)
        )
        Text(text = stringResource(R.string.social_peek_handle, user.username), style = type.fact, color = theme.textFaint, maxLines = 1)
        val memberSince = profile?.memberSince?.let { formatMemberSince(it) }
        if (memberSince != null) {
            Text(
                text = stringResource(R.string.social_profile_member_since, memberSince),
                style = type.fact,
                color = theme.textFaint,
                maxLines = 1
            )
        }
        profilePresenceLine(profile)?.let { line ->
            Text(text = line, style = type.fact, color = theme.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(
            modifier = Modifier
                .padding(top = Dimens.spacingMd, bottom = Dimens.spacingXs)
                .fillMaxWidth()
                .height(Dimens.borderThin)
                .background(theme.hairlineLow)
        )
        ProfileFacts(profile)
        if (actions.isNotEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = Dimens.spacingMd),
                verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
            ) {
                actions.forEachIndexed { index, action ->
                    ActionButton(
                        label = action.label,
                        icon = action.icon,
                        focused = focusedAction == index,
                        raised = true,
                        onClick = action.onClick,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileFacts(profile: UserProfileData?) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val dash = stringResource(R.string.social_statsgrid_placeholder_dash)
    val facts = listOf(
        R.string.social_statsgrid_total_play_time to profile?.let { playTimeText((it.totalPlayHours * MINUTES_PER_HOUR).roundToInt()) },
        R.string.social_statsgrid_games_played to profile?.gameCount?.toString(),
        R.string.social_statsgrid_friends to profile?.friendCount?.toString(),
        R.string.social_statsgrid_top_genre to profile?.topGenre,
        R.string.social_statsgrid_top_platform to profile?.topPlatform,
        R.string.social_statsgrid_fav_decade to profile?.favoriteDecade
    )
    Column {
        facts.forEach { (labelRes, value) ->
            Row(
                modifier = Modifier.fillMaxWidth().height(SocialTokens.profileFactRowHeightDp.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
            ) {
                Text(text = stringResource(labelRes), style = type.body, color = theme.textFaint, maxLines = 1)
                Text(
                    text = value ?: dash,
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

@Composable
private fun profilePresenceLine(profile: UserProfileData?): String? {
    val presence = profile?.presence?.takeIf { profile.relationship != "self" } ?: return null
    return when (presence.presenceStatus) {
        PresenceStatus.IN_GAME -> presence.gameTitle?.let {
            stringResource(R.string.social_accountcard_presence_playing, it)
        } ?: stringResource(R.string.social_accountcard_presence_in_game)
        PresenceStatus.WATCHING -> presence.gameTitle?.let {
            stringResource(R.string.social_accountcard_presence_watching_game, it)
        } ?: stringResource(R.string.social_accountcard_presence_watching)
        PresenceStatus.ONLINE -> stringResource(R.string.social_accountcard_presence_online)
        PresenceStatus.AWAY -> stringResource(R.string.social_accountcard_presence_away)
        PresenceStatus.OFFLINE -> null
    }
}

@Composable
private fun MostPlayedShelf(
    games: List<MostPlayedGame>,
    focusedIndex: Int?,
    onGame: (Int, MostPlayedGame) -> Unit
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val rowState = rememberLazyListState()
    val reduced = reducedMotion()
    val shape = RoundedCornerShape(Dimens.radiusControl)

    LaunchedEffect(focusedIndex) {
        if (focusedIndex != null && focusedIndex in games.indices) rowState.scrollToItemCentered(focusedIndex, animate = !reduced)
    }

    Column(verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
        SocialHeader(title = stringResource(R.string.social_profile_header_most_played))
        LazyRow(
            state = rowState,
            modifier = Modifier.fillMaxWidth().scrollEdgeFade(rowState, orientation = androidx.compose.foundation.gestures.Orientation.Horizontal),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
        ) {
            itemsIndexed(games, key = { _, game -> game.igdbId }) { index, game ->
                Column(
                    modifier = Modifier
                        .width(SocialTokens.shelfTileWidthDp.dp)
                        .argosyFocusIndicators(focused = focusedIndex == index, indicators = FocusIndicators.ListRow, shape = shape)
                        .clip(shape)
                        .clickableNoFocus { onGame(index, game) }
                        .padding(Dimens.spacingSm)
                ) {
                    GameCover(
                        thumb = game.coverThumb,
                        modifier = Modifier.height(SocialTokens.shelfCoverHeightDp.dp),
                        contentDescription = game.title
                    )
                    Text(
                        text = game.title,
                        style = type.body.copy(fontWeight = FontWeight.Bold),
                        color = theme.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = Dimens.spacingXs)
                    )
                    Text(
                        text = playTimeText((game.totalHours * MINUTES_PER_HOUR).roundToInt()),
                        style = type.caption,
                        color = theme.textSecondary,
                        maxLines = 1
                    )
                    Text(
                        text = pluralStringResource(R.plurals.social_mostplayed_sessions, game.sessionCount, game.sessionCount),
                        style = type.caption,
                        color = theme.textFaint,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
internal fun PlaytimeGraph(
    daily: List<DailyPlaytime>,
    focused: Boolean,
    height: androidx.compose.ui.unit.Dp = SocialTokens.graphHeightDp.dp
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val shape = RoundedCornerShape(Dimens.radiusControl)
    val maxHours = daily.maxOfOrNull { it.hours }?.coerceAtLeast(0.1) ?: 0.1
    val labels = remember(daily) { graphLabels(daily) }
    val lineColor = theme.accent
    val fillColor = theme.accent.copy(alpha = SocialTokens.graphFillAlpha)
    val strokeWidth = SocialTokens.graphStrokeDp.dp

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .argosyFocusIndicators(focused = focused, indicators = FocusIndicators.ListRow, shape = shape)
            .clip(shape),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        SocialHeader(
            title = stringResource(R.string.social_profile_header_last_30_days),
            count = stringResource(R.string.social_profile_graph_peak, playTimeText((maxHours * MINUTES_PER_HOUR).roundToInt()))
        )
        Canvas(modifier = Modifier.fillMaxWidth().height(height)) {
            if (daily.size < 2) return@Canvas
            val stepX = size.width / (daily.size - 1)
            val line = Path().apply {
                daily.forEachIndexed { index, day ->
                    val x = index * stepX
                    val y = size.height - (day.hours / maxHours).toFloat() * size.height
                    if (index == 0) moveTo(x, y) else lineTo(x, y)
                }
            }
            val fill = Path().apply {
                addPath(line)
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
            drawPath(path = fill, color = fillColor)
            drawPath(path = line, color = lineColor, style = Stroke(width = strokeWidth.toPx()))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            labels.forEach { label ->
                Text(text = label, style = type.fact, color = theme.textFaint, maxLines = 1)
            }
        }
    }
}

internal fun graphLabels(daily: List<DailyPlaytime>): List<String> {
    if (daily.isEmpty()) return emptyList()
    if (daily.size <= GRAPH_LABEL_COUNT) return daily.map { formatGraphDay(it.date) }
    val last = daily.lastIndex
    return (0 until GRAPH_LABEL_COUNT).map { step -> formatGraphDay(daily[step * last / (GRAPH_LABEL_COUNT - 1)].date) }
}

private fun formatGraphDay(isoDate: String): String = runCatching {
    val date = LocalDate.parse(isoDate.take(10))
    "${date.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())} ${date.dayOfMonth}"
}.getOrDefault(isoDate)

private fun formatMemberSince(isoDate: String): String? = runCatching {
    val date = LocalDate.parse(isoDate.take(10))
    "${date.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())} ${date.year}"
}.getOrNull()
