package com.nendo.argosy.ui.screens.social

import com.nendo.argosy.data.social.FeedEventDto
import com.nendo.argosy.data.social.Friend
import com.nendo.argosy.data.social.NetplaySession
import com.nendo.argosy.data.social.PresenceGameInfo
import com.nendo.argosy.data.social.PresenceStatus
import com.nendo.argosy.data.social.SocialUser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SocialNavModelsTest {

    private fun event(id: String, type: String, payload: Map<String, Any?>? = null) =
        FeedEventDto(id = id, userId = "u", type = type, payload = payload, createdAt = "2026-12-01T00:00:00Z")

    private fun friend(id: String, presence: PresenceStatus?, game: PresenceGameInfo? = null) = Friend(
        id = id,
        username = id,
        displayName = id,
        avatarColor = "#000000",
        status = "accepted",
        presence = presence,
        currentGame = game
    )

    private val session = NetplaySession(
        sessionId = "s",
        gameTitle = "Game",
        coreId = "core",
        romHashPrefix = "abc",
        coreHash = "def",
        protocolVersion = 1
    )

    @Test
    fun `a post with a doodle counts as a doodle whatever its kind`() {
        val textWithDoodle = event("1", "discussion", mapOf("data" to "AAAA", "body" to "hi"))
        val text = event("2", "discussion", mapOf("body" to "hi"))
        val unlock = event("3", "achievement_unlocked")
        val rated = event("4", "game_rated")
        val all = listOf(textWithDoodle, text, unlock, rated)

        assertEquals(all, filterFeed(all, FeedFilter.ALL))
        assertEquals(listOf(textWithDoodle), filterFeed(all, FeedFilter.DOODLES))
        assertEquals(listOf(text), filterFeed(all, FeedFilter.TEXT))
        assertEquals(listOf(unlock), filterFeed(all, FeedFilter.UNLOCKS))
        assertEquals(listOf(rated), filterFeed(all, FeedFilter.REVIEWS))
    }

    @Test
    fun `somebody who posts anonymously has no profile to open`() {
        val named = event("1", "discussion").copy(user = SocialUser("u", "ana", "Ana", "#000000"))
        val anonymous = named.copy(user = SocialUser("", "quiet-otter", "Quiet Otter", "#000000"))
        val options = FeedOptionsDelegate().apply { moveOptionsFocus(1, anonymous.profileName, hasEvent = true) }

        assertEquals("Ana", named.profileName)
        assertEquals("u", named.user?.profileId)
        assertNull(anonymous.profileName)
        assertNull(anonymous.user?.profileId)
        assertEquals(FeedOption.SHARE_SCREENSHOT, options.resolveOptionAction(anonymous.profileName, hasEvent = true))
        assertEquals(FeedOption.VIEW_PROFILE, options.resolveOptionAction(named.profileName, hasEvent = true))
    }

    @Test
    fun `a review shows under Reviews with its preview`() {
        val review = event("1", "game_reviewed", mapOf("recommended" to true, "preview" to "The boats..."))

        assertEquals(listOf(review), filterFeed(listOf(review), FeedFilter.REVIEWS))
        assertEquals("The boats...", review.reviewPreview)
        assertNull(event("2", "game_reviewed", mapOf("recommended" to true, "preview" to "")).reviewPreview)
    }

    @Test
    fun `a blank doodle payload is no doodle`() {
        assertNull(event("1", "doodle", mapOf("data" to " ")).doodleData)
    }

    @Test
    fun `the rail offers Find Communities only on the community feed`() {
        val friends = feedRailItems(FeedMode.FRIENDS, listOf("a"))
        val community = feedRailItems(FeedMode.COMMUNITY, emptyList())

        assertFalse(FeedRailItem.FindCommunities in friends)
        assertTrue(FeedRailItem.FindCommunities in community)
        assertEquals(FeedRailItem.CreatePost, friends.first())
        assertEquals(FeedRailItem.Playing("a"), friends.last())
    }

    @Test
    fun `friend state names the game state`() {
        assertEquals(FriendState.HOSTING, friendState(friend("a", PresenceStatus.IN_GAME, PresenceGameInfo("G", netplaySession = session))))
        assertEquals(FriendState.PLAYING, friendState(friend("a", PresenceStatus.IN_GAME, PresenceGameInfo("G"))))
        assertEquals(FriendState.WATCHING, friendState(friend("a", PresenceStatus.WATCHING, PresenceGameInfo("G"))))
        assertEquals(FriendState.AWAY, friendState(friend("a", PresenceStatus.AWAY)))
        assertEquals(FriendState.OFFLINE, friendState(friend("a", null)))
    }

    @Test
    fun `friend rows run requests then in a game then online then offline`() {
        val offline = friend("off", PresenceStatus.OFFLINE)
        val online = friend("on", PresenceStatus.ONLINE)
        val playing = friend("play", PresenceStatus.IN_GAME, PresenceGameInfo("G"))
        val rows = buildFriendRows(
            received = listOf(friend("in", null)),
            sent = listOf(friend("out", null)),
            friends = listOf(offline, online, playing)
        )

        assertEquals(listOf("in", "out", "play", "on", "off"), rows.map { it.friend.id })
        assertEquals(
            listOf(FriendGroup.REQUESTS, FriendGroup.REQUESTS, FriendGroup.IN_GAME, FriendGroup.ONLINE, FriendGroup.OFFLINE),
            rows.map { it.group }
        )
        assertEquals(FriendRowKind.RECEIVED, rows[0].kind)
        assertEquals(FriendRowKind.SENT, rows[1].kind)
    }

    @Test
    fun `friend row item index counts a header ahead of each group reached`() {
        val rows = buildFriendRows(
            received = listOf(friend("in", null)),
            sent = emptyList(),
            friends = listOf(friend("on", PresenceStatus.ONLINE), friend("off", PresenceStatus.OFFLINE))
        )

        assertEquals(1, friendRowItemIndex(rows, 0))
        assertEquals(3, friendRowItemIndex(rows, 1))
        assertEquals(5, friendRowItemIndex(rows, 2))
        assertEquals(0, friendRowItemIndex(emptyList(), 0))
    }

    @Test
    fun `peek opens on its first stop and Left from the first stop leaves`() {
        val rows = friendPeekRows(FriendRowKind.FRIEND, hasGame = true)
        assertEquals(FriendPeekStop.VIEW_PROFILE, peekStopAt(PeekFocus(), rows))

        val right = peekNavigate(PeekFocus(), NavDirection.RIGHT, rows)
        assertEquals(FriendPeekStop.FAVORITE, peekStopAt(right.focus, rows))
        assertFalse(right.leave)

        val down = peekNavigate(right.focus, NavDirection.DOWN, rows)
        assertEquals(FriendPeekStop.GAME, peekStopAt(down.focus, rows))

        assertTrue(peekNavigate(PeekFocus(), NavDirection.LEFT, rows).leave)
        assertFalse(peekNavigate(right.focus, NavDirection.LEFT, rows).leave)
    }

    @Test
    fun `the play history is the last peek stop, below the game when there is one`() {
        val playing = friendPeekRows(FriendRowKind.FRIEND, hasGame = true, hasHistory = true)
        val toGame = peekNavigate(PeekFocus(), NavDirection.DOWN, playing).focus
        assertEquals(FriendPeekStop.GAME, peekStopAt(toGame, playing))
        assertEquals(FriendPeekStop.HISTORY, peekStopAt(peekNavigate(toGame, NavDirection.DOWN, playing).focus, playing))

        val idle = friendPeekRows(FriendRowKind.FRIEND, hasGame = false, hasHistory = true)
        assertEquals(FriendPeekStop.HISTORY, peekStopAt(peekNavigate(PeekFocus(), NavDirection.DOWN, idle).focus, idle))
    }

    @Test
    fun `a request row offers accept first and a sent request only cancel`() {
        assertEquals(
            listOf(listOf(FriendPeekStop.ACCEPT, FriendPeekStop.DECLINE)),
            friendPeekRows(FriendRowKind.RECEIVED, hasGame = false)
        )
        assertEquals(listOf(listOf(FriendPeekStop.CANCEL_REQUEST)), friendPeekRows(FriendRowKind.SENT, hasGame = true))
        assertTrue(peekNavigate(PeekFocus(), NavDirection.UP, emptyList()).leave)
    }

    @Test
    fun `profile focus walks the shelf then crosses to the actions`() {
        val stops = profileStops(mostPlayedCount = 3, hasGraph = true, postCount = 2)
        assertEquals(listOf(ProfileStop.Shelf, ProfileStop.Graph, ProfileStop.Post(0), ProfileStop.Post(1)), stops)

        val right = profileNavigate(ProfileFocus(), NavDirection.RIGHT, 2, stops, 3).focus
        assertEquals(1, right.shelfIndex)
        val back = profileNavigate(right, NavDirection.LEFT, 2, stops, 3).focus
        assertEquals(0, back.shelfIndex)
        val actions = profileNavigate(back, NavDirection.LEFT, 3, stops, 3).focus
        assertTrue(actions.onActions)
        assertEquals(0, actions.actionIndex)
        val second = profileNavigate(actions, NavDirection.DOWN, 3, stops, 3).focus
        assertEquals(1, second.actionIndex)
        val last = profileNavigate(profileNavigate(second, NavDirection.DOWN, 3, stops, 3).focus, NavDirection.DOWN, 3, stops, 3).focus
        assertEquals(2, last.actionIndex)
        assertEquals(0, profileNavigate(second, NavDirection.UP, 3, stops, 3).focus.actionIndex)
        assertEquals(NavDirection.UP, profileNavigate(actions, NavDirection.UP, 3, stops, 3).exit)
        assertEquals(NavDirection.LEFT, profileNavigate(second, NavDirection.LEFT, 3, stops, 3).exit)
        assertFalse(profileNavigate(second, NavDirection.RIGHT, 3, stops, 3).focus.onActions)
    }

    @Test
    fun `the milestones are the first stop and one press each way`() {
        val stops = profileStops(mostPlayedCount = 2, hasGraph = false, postCount = 0, hasMilestones = true)
        assertEquals(listOf(ProfileStop.Milestones, ProfileStop.Shelf), stops)

        assertTrue(profileNavigate(ProfileFocus(), NavDirection.LEFT, 2, stops, 2).focus.onActions)
        assertEquals(ProfileFocus(), profileNavigate(ProfileFocus(), NavDirection.RIGHT, 2, stops, 2).focus)
        assertEquals(1, profileNavigate(ProfileFocus(), NavDirection.DOWN, 2, stops, 2).focus.stopIndex)
    }

    @Test
    fun `an author with a made-up name has no profile to open`() {
        assertNull(SocialUser("anon-1f2e", "quiet-heron", "Quiet Heron", "#000000").profileId)
        assertEquals("anonymous-fan", SocialUser("anonymous-fan", "a", "A", "#000000").profileId)
    }

    @Test
    fun `with the actions on top the milestones row stands first under them`() {
        val stops = profileStops(mostPlayedCount = 2, hasGraph = false, postCount = 0, hasMilestones = true)
        fun move(focus: ProfileFocus, direction: NavDirection) = profileNavigate(focus, direction, 2, stops, 2, actionsOnTop = true)

        val actions = move(ProfileFocus(), NavDirection.UP).focus
        assertTrue(actions.onActions)
        assertEquals(ProfileFocus(), move(actions, NavDirection.DOWN).focus)
        assertEquals(1, move(ProfileFocus(), NavDirection.DOWN).focus.stopIndex)
        assertEquals(0, move(ProfileFocus(), NavDirection.RIGHT).focus.stopIndex)
    }

    @Test
    fun `with the actions above the history, up and down cross between them`() {
        val stops = profileStops(mostPlayedCount = 3, hasGraph = true, postCount = 0)
        fun move(focus: ProfileFocus, direction: NavDirection) = profileNavigate(focus, direction, 3, stops, 3, actionsOnTop = true)

        val actions = move(ProfileFocus(), NavDirection.UP).focus
        assertTrue(actions.onActions)
        val second = move(actions, NavDirection.RIGHT).focus
        assertEquals(1, second.actionIndex)
        assertEquals(0, move(second, NavDirection.LEFT).focus.actionIndex)
        assertEquals(NavDirection.UP, move(second, NavDirection.UP).exit)
        assertFalse(move(second, NavDirection.DOWN).focus.onActions)

        val alongShelf = move(ProfileFocus(), NavDirection.RIGHT).focus
        assertEquals(0, move(alongShelf, NavDirection.LEFT).focus.shelfIndex)
        assertEquals(NavDirection.LEFT, move(ProfileFocus(), NavDirection.LEFT).exit)
    }

    @Test
    fun `profile focus leaves upward from the first stop and stops at the last`() {
        val stops = profileStops(mostPlayedCount = 0, hasGraph = true, postCount = 1)
        assertEquals(NavDirection.UP, profileNavigate(ProfileFocus(), NavDirection.UP, 2, stops, 0).exit)
        val down = profileNavigate(ProfileFocus(), NavDirection.DOWN, 2, stops, 0).focus
        assertEquals(1, down.stopIndex)
        assertEquals(1, profileNavigate(down, NavDirection.DOWN, 2, stops, 0).focus.stopIndex)
    }

    @Test
    fun `a profile with no history rests on its actions`() {
        val focus = normalizeProfileFocus(ProfileFocus(stopIndex = 4), actionCount = 2, stops = emptyList(), shelfCount = 0)
        assertTrue(focus.onActions)
        assertEquals(0, focus.stopIndex)
        assertFalse(normalizeProfileFocus(ProfileFocus(onActions = true), 0, listOf(ProfileStop.Graph), 0).onActions)
    }

    @Test
    fun `post page crosses to the comments on Right and back on Left`() {
        val start = PostPageFocus()
        val game = postPageNavigate(start, NavDirection.RIGHT, hasPoster = true, hasGame = true, commentCount = 2, stacked = false)
        assertEquals(PostPageStop.VIEW_GAME, game.postStop)
        val comments = postPageNavigate(game, NavDirection.RIGHT, true, true, 2, false)
        assertTrue(comments.onComments)
        val add = postPageNavigate(postPageNavigate(comments, NavDirection.DOWN, true, true, 2, false), NavDirection.DOWN, true, true, 2, false)
        assertEquals(2, add.commentIndex)
        assertEquals(2, postPageNavigate(add, NavDirection.DOWN, true, true, 2, false).commentIndex)
        val post = postPageNavigate(add, NavDirection.LEFT, true, true, 2, false)
        assertFalse(post.onComments)
        assertEquals(PostPageStop.VIEW_GAME, post.postStop)
    }

    @Test
    fun `post page without a game goes straight from Like to the comments`() {
        val comments = postPageNavigate(PostPageFocus(), NavDirection.RIGHT, hasPoster = false, hasGame = false, commentCount = 0, stacked = false)
        assertTrue(comments.onComments)
        assertEquals(PostPageStop.LIKE, postPageNavigate(PostPageFocus(), NavDirection.UP, false, false, 0, false).postStop)
    }

    @Test
    fun `stacked post page crosses on Down and Up`() {
        val down = postPageNavigate(PostPageFocus(), NavDirection.DOWN, true, false, 1, stacked = true)
        assertTrue(down.onComments)
        assertFalse(postPageNavigate(down, NavDirection.UP, true, false, 1, stacked = true).onComments)
        assertFalse(postPageNavigate(PostPageFocus(), NavDirection.RIGHT, true, false, 1, stacked = true).onComments)
    }

    @Test
    fun `create post reaches every part and returns from the doodle to where it left`() {
        var section = PostEditorSection.BODY
        section = postEditorNavigate(section, NavDirection.DOWN, true, PostEditorSection.BODY)
        assertEquals(PostEditorSection.GAME, section)
        assertEquals(PostEditorSection.DOODLE, postEditorNavigate(section, NavDirection.LEFT, true, section))
        assertEquals(PostEditorSection.GAME, postEditorNavigate(PostEditorSection.DOODLE, NavDirection.RIGHT, true, PostEditorSection.GAME))
        section = postEditorNavigate(section, NavDirection.DOWN, true, section)
        assertEquals(PostEditorSection.POST, section)
        section = postEditorNavigate(section, NavDirection.LEFT, true, section)
        assertEquals(PostEditorSection.DISCARD, section)
        section = postEditorNavigate(section, NavDirection.LEFT, true, section)
        assertEquals(PostEditorSection.VISIBILITY, section)
        assertEquals(PostEditorSection.GAME, postEditorNavigate(section, NavDirection.UP, true, section))
    }

    @Test
    fun `create post skips visibility when no game is linked`() {
        assertEquals(
            PostEditorSection.DOODLE,
            postEditorNavigate(PostEditorSection.DISCARD, NavDirection.LEFT, false, PostEditorSection.DISCARD)
        )
        assertEquals(
            PostEditorSection.POST,
            postEditorNavigate(PostEditorSection.VISIBILITY, NavDirection.RIGHT, false, PostEditorSection.BODY)
        )
    }
}
