package com.nendo.argosy.data.social

import com.nendo.argosy.data.preferences.SyncPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class FriendListChangesTest {

    private companion object {
        const val TIME = "2026-12-26T06:00:00Z"
    }

    private val mira = SocialUser("mira", "mira", "Mira", "#6366f1")

    private fun profile(relationship: String, presence: ProfilePresence? = null) = UserProfileData(
        user = mira,
        relationship = relationship,
        memberSince = "2026-01-01T00:00:00Z",
        presence = presence
    )

    @Test
    fun `someone who added this player joins the list at once`() {
        val list = emptyList<Friend>().withNewFriend(mira)

        assertEquals(listOf("Mira"), list.map { it.displayName })
        assertTrue(list.single().isAccepted)
        assertNull(list.single().presence)
    }

    @Test
    fun `the profile fills in a new friend's status and game`() {
        val list = emptyList<Friend>().withNewFriend(mira)
            .reconciledWith(profile("friend", ProfilePresence("in_game", "Super Mario World", 1070, "Odin3")))

        val friend = list.single()
        assertEquals(PresenceStatus.IN_GAME, friend.presence)
        assertEquals("Super Mario World", friend.currentGame?.title)
        assertEquals("Odin3", friend.deviceName)
    }

    @Test
    fun `a game that is no longer named isn't shown any more, whatever the status says`() {
        val mario = PresenceGameInfo(title = "Super Mario World")
        val playing = emptyList<Friend>().withNewFriend(mira)
            .withPresence(PresenceUpdate("mira", "in_game", mario, "Odin3", TIME), PresenceStatus.IN_GAME)
        assertEquals("Super Mario World", playing.single().currentGame?.title)

        for (status in PresenceStatus.entries) {
            val unnamed = playing.withPresence(PresenceUpdate("mira", status.value, timestamp = TIME), status).single()
            assertEquals(status, unnamed.presence)
            assertNull(status.name, unnamed.currentGame)
        }
        assertEquals(playing, playing.withPresence(PresenceUpdate("ana", "online", timestamp = TIME), PresenceStatus.ONLINE))
    }

    @Test
    fun `a friend with a live status keeps it when their profile is opened`() {
        val list = emptyList<Friend>().withNewFriend(mira).map { it.copy(presence = PresenceStatus.ONLINE) }

        assertSame(list, list.reconciledWith(profile("friend", ProfilePresence("offline"))))
    }

    @Test
    fun `opening the profile of someone who hasn't answered yet keeps their request`() {
        val list = emptyList<Friend>().withNewFriend(mira).map { it.copy(status = "pending") }

        assertSame(list, list.reconciledWith(profile("pending_outgoing")))
        assertEquals(emptyList<Friend>(), emptyList<Friend>().withNewFriend(mira).reconciledWith(profile("none")))
    }

    @Test
    fun `a profile that is not a friend never joins the list`() {
        assertEquals(emptyList<Friend>(), emptyList<Friend>().reconciledWith(profile("pending_outgoing")))
        assertEquals(emptyList<Friend>(), emptyList<Friend>().withNewFriend(mira).reconciledWith(profile("none")))
    }

    @Test
    fun `a removed friend leaves the list`() {
        assertEquals(emptyList<Friend>(), emptyList<Friend>().withNewFriend(mira).withoutFriend("mira"))
    }

    @Test
    fun `a friend's new avatar shows and a removed one goes away`() {
        val list = emptyList<Friend>().withNewFriend(mira)

        val drawn = list.withAvatar("mira", "png", "https://a/1.png")
        assertEquals("png", drawn.single().quayPassAvatar)
        assertEquals("https://a/1.png", drawn.single().avatarUrl)
        assertNull(drawn.withAvatar("mira", null, null).single().quayPassAvatar)
        assertNull(drawn.withAvatar("mira", null, null).single().avatarUrl)
        assertEquals("png", drawn.withAvatar("someone else", null, null).single().quayPassAvatar)
    }

    @Test
    fun `a friend's own picture wins over an older address, and nobody else's is touched`() {
        val friends = emptyList<Friend>().withNewFriend(mira).withAvatar("mira", "new", null)
        val prefs = SyncPreferences(socialUserId = "me", socialAvatarDoodle = "mine", socialAvatarUseDoodle = true)
        val avatars = PersonAvatars.of(prefs, friends)

        assertEquals(PersonPicture("new", null), avatars.pictureOf("mira", "https://a/old.png"))
        assertEquals(PersonPicture(null, "https://a/x.png"), avatars.pictureOf("stranger", "https://a/x.png"))
        assertEquals("mine", avatars.doodleOf("me"))
        assertNull(avatars.doodleOf("mira"))
        assertNull(avatars.doodleOf(null))
    }

    @Test
    fun `removed avatars don't come back from an older address`() {
        val friends = emptyList<Friend>().withNewFriend(mira).withAvatar("mira", null, null)
        val avatars = PersonAvatars.of(SyncPreferences(socialUserId = "me", socialAvatarDoodle = "mine"), friends)

        assertEquals(PersonPicture(null, null), avatars.pictureOf("mira", "https://a/old.png"))
        assertEquals(PersonPicture(null, null), avatars.pictureOf("me", "https://a/mine.png"))
        assertNull(avatars.doodleOf("me"))
    }

    @Test
    fun `the player's own initial and color come from their account`() {
        val named = SyncPreferences(socialUsername = "sam", socialDisplayName = "Sam", socialAvatarColor = "#112233")

        assertEquals("Sam", PersonAvatars.of(named, emptyList()).ownName)
        assertEquals("#112233", PersonAvatars.of(named, emptyList()).ownColor)
        assertEquals("sam", PersonAvatars.of(named.copy(socialDisplayName = null), emptyList()).ownName)
        assertNull(PersonAvatars.of(SyncPreferences(), emptyList()).ownName)
    }

    @Test
    fun `being added twice lists the friend once`() {
        assertEquals(1, emptyList<Friend>().withNewFriend(mira).withNewFriend(mira).size)
    }
}
