package com.nendo.argosy.ui.screens.social

import com.nendo.argosy.data.social.FeedEventDto
import com.nendo.argosy.data.social.FeedEventType
import com.nendo.argosy.data.social.Friend
import com.nendo.argosy.data.social.PresenceStatus
import com.nendo.argosy.data.social.SocialUser
import com.nendo.argosy.ui.components.friends.shownExternalNetplay

enum class SocialFocusZone { STRIP, HEADER, RAIL, CONTENT, PEEK }


enum class NavDirection { UP, DOWN, LEFT, RIGHT }

enum class FeedFilter { ALL, DOODLES, REVIEWS, UNLOCKS, TEXT }

private val UNLOCK_TYPES = setOf(
    FeedEventType.ACHIEVEMENT_UNLOCKED,
    FeedEventType.ACHIEVEMENT_MILESTONE,
    FeedEventType.PERFECT_GAME
)

val FeedEventDto.doodleData: String?
    get() = (payload?.get("data") as? String)?.takeIf { it.isNotBlank() }

val FeedEventDto.reviewPreview: String?
    get() = (payload?.get("preview") as? String)?.takeIf { it.isNotBlank() }

val FeedEventDto.isUnlock: Boolean
    get() = eventType in UNLOCK_TYPES

val FeedEventDto.gameTitle: String?
    get() = (game?.title ?: fallbackTitle).takeIf { !it.isNullOrBlank() }

private const val MADE_UP_ID_PREFIX = "anon-"

/**
 * Whose profile can be opened. Null for somebody who posts anonymously: the server gives them no
 * id, or one with [MADE_UP_ID_PREFIX] that belongs to a single review.
 */
val SocialUser.profileId: String?
    get() = id.takeIf { it.isNotBlank() && !it.startsWith(MADE_UP_ID_PREFIX) }

val FeedEventDto.profileName: String?
    get() = user?.takeIf { it.profileId != null }?.displayName

fun FeedEventDto.matches(filter: FeedFilter): Boolean = when (filter) {
    FeedFilter.ALL -> true
    FeedFilter.DOODLES -> doodleData != null
    FeedFilter.REVIEWS -> eventType == FeedEventType.GAME_REVIEWED || eventType == FeedEventType.GAME_RATED
    FeedFilter.UNLOCKS -> isUnlock || eventType == FeedEventType.ACHIEVEMENTS_REACHED
    FeedFilter.TEXT -> eventType == FeedEventType.DISCUSSION && doodleData == null
}

fun filterFeed(events: List<FeedEventDto>, filter: FeedFilter): List<FeedEventDto> =
    if (filter == FeedFilter.ALL) events else events.filter { it.matches(filter) }

sealed class FeedRailItem {
    data object CreatePost : FeedRailItem()
    data class Show(val mode: FeedMode) : FeedRailItem()
    data class Posts(val filter: FeedFilter) : FeedRailItem()
    data object FindCommunities : FeedRailItem()
    data class Playing(val friendId: String) : FeedRailItem()
}

fun feedRailItems(mode: FeedMode, playingFriendIds: List<String>): List<FeedRailItem> = buildList {
    add(FeedRailItem.CreatePost)
    add(FeedRailItem.Show(FeedMode.FRIENDS))
    add(FeedRailItem.Show(FeedMode.COMMUNITY))
    if (mode == FeedMode.COMMUNITY) add(FeedRailItem.FindCommunities)
    FeedFilter.entries.forEach { add(FeedRailItem.Posts(it)) }
    playingFriendIds.forEach { add(FeedRailItem.Playing(it)) }
}

enum class FriendGroup { REQUESTS, IN_GAME, ONLINE, OFFLINE }

enum class FriendRowKind { RECEIVED, SENT, FRIEND }

enum class FriendState { PLAYING, HOSTING, PLAYING_ONLINE, WATCHING, ONLINE, AWAY, OFFLINE }

data class FriendRow(val friend: Friend, val kind: FriendRowKind, val group: FriendGroup)

fun friendState(friend: Friend): FriendState {
    val game = friend.currentGame
    return when (friend.presence) {
        PresenceStatus.IN_GAME -> when {
            game?.netplaySession != null -> FriendState.HOSTING
            game?.shownExternalNetplay != null -> FriendState.PLAYING_ONLINE
            else -> FriendState.PLAYING
        }
        PresenceStatus.WATCHING -> FriendState.WATCHING
        PresenceStatus.ONLINE -> FriendState.ONLINE
        PresenceStatus.AWAY -> FriendState.AWAY
        PresenceStatus.OFFLINE, null -> FriendState.OFFLINE
    }
}

private fun friendGroup(friend: Friend): FriendGroup = when (friendState(friend)) {
    FriendState.PLAYING, FriendState.HOSTING, FriendState.PLAYING_ONLINE, FriendState.WATCHING -> FriendGroup.IN_GAME
    FriendState.ONLINE, FriendState.AWAY -> FriendGroup.ONLINE
    FriendState.OFFLINE -> FriendGroup.OFFLINE
}

/**
 * The Friends list in display order: requests received, requests sent, then accepted friends
 * grouped as in a game, online and offline. Order inside a group is the order given.
 */
fun buildFriendRows(received: List<Friend>, sent: List<Friend>, friends: List<Friend>): List<FriendRow> {
    val requests = received.map { FriendRow(it, FriendRowKind.RECEIVED, FriendGroup.REQUESTS) } +
        sent.map { FriendRow(it, FriendRowKind.SENT, FriendGroup.REQUESTS) }
    val accepted = friends.map { FriendRow(it, FriendRowKind.FRIEND, friendGroup(it)) }
    return requests + listOf(FriendGroup.IN_GAME, FriendGroup.ONLINE, FriendGroup.OFFLINE).flatMap { group ->
        accepted.filter { it.group == group }
    }
}

/**
 * The lazy list item index of the row at [focusIndex], counting one header item ahead of each
 * group's first row.
 */
fun friendRowItemIndex(rows: List<FriendRow>, focusIndex: Int): Int {
    if (rows.isEmpty()) return 0
    val clamped = focusIndex.coerceIn(0, rows.lastIndex)
    val headers = rows.take(clamped + 1).map { it.group }.distinct().size
    return clamped + headers
}

enum class FriendPeekStop { DECLINE, ACCEPT, CANCEL_REQUEST, FAVORITE, VIEW_PROFILE, GAME, HISTORY }

/**
 * The peek's focus stops as rows, top to bottom. Stops in one row sit side by side with the
 * positive action last. [hasHistory] adds the play graph and Most Played as the last stop.
 */
fun friendPeekRows(kind: FriendRowKind, hasGame: Boolean, hasHistory: Boolean = false): List<List<FriendPeekStop>> =
    when (kind) {
        FriendRowKind.RECEIVED -> listOf(listOf(FriendPeekStop.ACCEPT, FriendPeekStop.DECLINE))
        FriendRowKind.SENT -> listOf(listOf(FriendPeekStop.CANCEL_REQUEST))
        FriendRowKind.FRIEND -> buildList {
            add(listOf(FriendPeekStop.VIEW_PROFILE, FriendPeekStop.FAVORITE))
            if (hasGame) add(listOf(FriendPeekStop.GAME))
            if (hasHistory) add(listOf(FriendPeekStop.HISTORY))
        }
    }

data class PeekFocus(val row: Int = 0, val column: Int = 0)

data class PeekNavResult(val focus: PeekFocus, val leave: Boolean = false)

fun peekNavigate(focus: PeekFocus, direction: NavDirection, rows: List<List<FriendPeekStop>>): PeekNavResult {
    if (rows.isEmpty()) return PeekNavResult(focus, leave = true)
    val row = focus.row.coerceIn(0, rows.lastIndex)
    val column = focus.column.coerceIn(0, rows[row].lastIndex)
    return when (direction) {
        NavDirection.LEFT ->
            if (column > 0) PeekNavResult(PeekFocus(row, column - 1)) else PeekNavResult(PeekFocus(row, column), leave = true)
        NavDirection.RIGHT -> PeekNavResult(PeekFocus(row, (column + 1).coerceAtMost(rows[row].lastIndex)))
        NavDirection.UP -> {
            val target = (row - 1).coerceAtLeast(0)
            PeekNavResult(PeekFocus(target, if (target == row) column else 0))
        }
        NavDirection.DOWN -> {
            val target = (row + 1).coerceAtMost(rows.lastIndex)
            PeekNavResult(PeekFocus(target, if (target == row) column else 0))
        }
    }
}

fun peekStopAt(focus: PeekFocus, rows: List<List<FriendPeekStop>>): FriendPeekStop? =
    rows.getOrNull(focus.row)?.getOrNull(focus.column)

sealed class ProfileStop {
    data object Milestones : ProfileStop()
    data object Shelf : ProfileStop()
    data object Graph : ProfileStop()
    data class Post(val index: Int) : ProfileStop()
}

fun profileStops(
    mostPlayedCount: Int,
    hasGraph: Boolean,
    postCount: Int,
    hasMilestones: Boolean = false
): List<ProfileStop> = buildList {
    if (hasMilestones) add(ProfileStop.Milestones)
    if (mostPlayedCount > 0) add(ProfileStop.Shelf)
    if (hasGraph) add(ProfileStop.Graph)
    repeat(postCount) { add(ProfileStop.Post(it)) }
}

data class ProfileFocus(
    val onActions: Boolean = false,
    val actionIndex: Int = 0,
    val stopIndex: Int = 0,
    val shelfIndex: Int = 0
)

data class ProfileNavResult(val focus: ProfileFocus, val exit: NavDirection? = null)

/**
 * Fits [focus] to what the profile holds now: it sits on the action row when the history is
 * empty, and on the history when there are no actions.
 */
fun normalizeProfileFocus(focus: ProfileFocus, actionCount: Int, stops: List<ProfileStop>, shelfCount: Int): ProfileFocus =
    focus.copy(
        onActions = when {
            stops.isEmpty() -> actionCount > 0
            actionCount == 0 -> false
            else -> focus.onActions
        },
        actionIndex = focus.actionIndex.coerceIn(0, (actionCount - 1).coerceAtLeast(0)),
        stopIndex = focus.stopIndex.coerceIn(0, (stops.size - 1).coerceAtLeast(0)),
        shelfIndex = focus.shelfIndex.coerceIn(0, (shelfCount - 1).coerceAtLeast(0))
    )

/**
 * Moves focus on a profile. [actionsOnTop] is the layout with the actions in a row above the
 * history, where Up and Down cross between the two.
 */
fun profileNavigate(
    focus: ProfileFocus,
    direction: NavDirection,
    actionCount: Int,
    stops: List<ProfileStop>,
    shelfCount: Int,
    actionsOnTop: Boolean = false
): ProfileNavResult {
    val current = normalizeProfileFocus(focus, actionCount, stops, shelfCount)
    if (actionsOnTop) {
        actionsOnTopMove(current, direction, actionCount, stops)?.let { return it }
    }
    if (current.onActions) {
        return when (direction) {
            NavDirection.UP ->
                if (current.actionIndex > 0) ProfileNavResult(current.copy(actionIndex = current.actionIndex - 1))
                else ProfileNavResult(current, exit = NavDirection.UP)
            NavDirection.DOWN ->
                ProfileNavResult(current.copy(actionIndex = (current.actionIndex + 1).coerceAtMost(actionCount - 1)))
            NavDirection.LEFT -> ProfileNavResult(current, exit = NavDirection.LEFT)
            NavDirection.RIGHT ->
                if (stops.isNotEmpty()) ProfileNavResult(current.copy(onActions = false)) else ProfileNavResult(current)
        }
    }
    if (stops.isEmpty()) return ProfileNavResult(current, exit = direction.takeIf { it == NavDirection.UP || it == NavDirection.LEFT })
    val onShelf = stops[current.stopIndex] == ProfileStop.Shelf
    return when (direction) {
        NavDirection.UP ->
            if (current.stopIndex > 0) ProfileNavResult(current.copy(stopIndex = current.stopIndex - 1))
            else ProfileNavResult(current, exit = NavDirection.UP)
        NavDirection.DOWN -> ProfileNavResult(current.copy(stopIndex = (current.stopIndex + 1).coerceAtMost(stops.lastIndex)))
        NavDirection.LEFT -> when {
            onShelf && current.shelfIndex > 0 -> ProfileNavResult(current.copy(shelfIndex = current.shelfIndex - 1))
            actionCount > 0 -> ProfileNavResult(current.copy(onActions = true, actionIndex = 0))
            else -> ProfileNavResult(current, exit = NavDirection.LEFT)
        }
        NavDirection.RIGHT ->
            if (onShelf) ProfileNavResult(current.copy(shelfIndex = (current.shelfIndex + 1).coerceAtMost((shelfCount - 1).coerceAtLeast(0))))
            else ProfileNavResult(current)
    }
}

private fun actionsOnTopMove(
    current: ProfileFocus,
    direction: NavDirection,
    actionCount: Int,
    stops: List<ProfileStop>
): ProfileNavResult? {
    if (!current.onActions) {
        val crossesUp = direction == NavDirection.UP && current.stopIndex == 0 && actionCount > 0
        val alongShelf = stops.getOrNull(current.stopIndex) == ProfileStop.Shelf && current.shelfIndex > 0
        val leavesStart = direction == NavDirection.LEFT && !alongShelf
        return when {
            crossesUp -> ProfileNavResult(current.copy(onActions = true, actionIndex = 0))
            leavesStart -> ProfileNavResult(current, exit = NavDirection.LEFT)
            else -> null
        }
    }
    return when (direction) {
        NavDirection.UP -> ProfileNavResult(current, exit = NavDirection.UP)
        NavDirection.DOWN -> ProfileNavResult(if (stops.isNotEmpty()) current.copy(onActions = false) else current)
        NavDirection.LEFT ->
            if (current.actionIndex > 0) ProfileNavResult(current.copy(actionIndex = current.actionIndex - 1))
            else ProfileNavResult(current, exit = NavDirection.LEFT)
        NavDirection.RIGHT ->
            ProfileNavResult(current.copy(actionIndex = (current.actionIndex + 1).coerceAtMost(actionCount - 1)))
    }
}

enum class PostPageStop { POSTER, LIKE, VIEW_GAME }

data class PostPageFocus(
    val onComments: Boolean = false,
    val postStop: PostPageStop = PostPageStop.LIKE,
    val commentIndex: Int = 0
)

/**
 * Moves focus on the post page. Comment indices run from 0 to [commentCount], where
 * [commentCount] itself is the Add Comment row. [stacked] is the layout with the comments
 * under the post, where Down and Up cross between the two.
 */
fun postPageNavigate(
    focus: PostPageFocus,
    direction: NavDirection,
    hasPoster: Boolean,
    hasGame: Boolean,
    commentCount: Int,
    stacked: Boolean
): PostPageFocus {
    if (focus.onComments) {
        val index = focus.commentIndex.coerceIn(0, commentCount)
        return when (direction) {
            NavDirection.UP ->
                if (index > 0) focus.copy(commentIndex = index - 1)
                else if (stacked) focus.copy(onComments = false, commentIndex = 0)
                else focus.copy(commentIndex = 0)
            NavDirection.DOWN -> focus.copy(commentIndex = (index + 1).coerceAtMost(commentCount))
            NavDirection.LEFT -> if (stacked) focus else focus.copy(onComments = false)
            NavDirection.RIGHT -> focus
        }
    }
    val stop = when {
        focus.postStop == PostPageStop.POSTER && !hasPoster -> PostPageStop.LIKE
        focus.postStop == PostPageStop.VIEW_GAME && !hasGame -> PostPageStop.LIKE
        else -> focus.postStop
    }
    val toComments = focus.copy(onComments = true, postStop = stop)
    return when (direction) {
        NavDirection.UP -> if (stop != PostPageStop.POSTER && hasPoster) focus.copy(postStop = PostPageStop.POSTER) else focus.copy(postStop = stop)
        NavDirection.DOWN -> when {
            stop == PostPageStop.POSTER -> focus.copy(postStop = PostPageStop.LIKE)
            stacked -> toComments
            else -> focus.copy(postStop = stop)
        }
        NavDirection.LEFT -> if (stop == PostPageStop.VIEW_GAME) focus.copy(postStop = PostPageStop.LIKE) else focus.copy(postStop = stop)
        NavDirection.RIGHT -> when {
            stop == PostPageStop.LIKE && hasGame -> focus.copy(postStop = PostPageStop.VIEW_GAME)
            stacked -> focus.copy(postStop = stop)
            else -> toComments
        }
    }
}

/**
 * Where Create Post's focus goes from [section]. The bottom row runs Visibility (when
 * [showVisibility]), Discard, Post. [lastBodySection] is where Right returns to from the doodle.
 */
fun postEditorNavigate(
    section: PostEditorSection,
    direction: NavDirection,
    showVisibility: Boolean,
    lastBodySection: PostEditorSection
): PostEditorSection {
    val bottomRow = buildList {
        if (showVisibility) add(PostEditorSection.VISIBILITY)
        add(PostEditorSection.DISCARD)
        add(PostEditorSection.POST)
    }
    val current = if (section == PostEditorSection.VISIBILITY && !showVisibility) PostEditorSection.DISCARD else section
    return when (current) {
        PostEditorSection.DOODLE ->
            if (direction == NavDirection.RIGHT) lastBodySection.takeIf { it != PostEditorSection.DOODLE } ?: PostEditorSection.BODY
            else current
        PostEditorSection.BODY -> when (direction) {
            NavDirection.DOWN -> PostEditorSection.GAME
            NavDirection.LEFT -> PostEditorSection.DOODLE
            else -> current
        }
        PostEditorSection.GAME -> when (direction) {
            NavDirection.UP -> PostEditorSection.BODY
            NavDirection.DOWN -> PostEditorSection.POST
            NavDirection.LEFT -> PostEditorSection.DOODLE
            NavDirection.RIGHT -> current
        }
        else -> {
            val index = bottomRow.indexOf(current)
            when (direction) {
                NavDirection.UP -> PostEditorSection.GAME
                NavDirection.DOWN -> current
                NavDirection.LEFT -> if (index > 0) bottomRow[index - 1] else PostEditorSection.DOODLE
                NavDirection.RIGHT -> bottomRow[(index + 1).coerceAtMost(bottomRow.lastIndex)]
            }
        }
    }
}
