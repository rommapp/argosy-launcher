package com.nendo.argosy.data.social

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class FriendListChangesTest {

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
    fun `a friend with a live status keeps it when their profile is opened`() {
        val list = emptyList<Friend>().withNewFriend(mira).map { it.copy(presence = PresenceStatus.ONLINE) }

        assertSame(list, list.reconciledWith(profile("friend", ProfilePresence("offline"))))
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

        val drawn = list.withAvatar("mira", "png")
        assertEquals("png", drawn.single().quayPassAvatar)
        assertNull(drawn.withAvatar("mira", null).single().quayPassAvatar)
        assertEquals("png", drawn.withAvatar("someone else", null).single().quayPassAvatar)
    }

    @Test
    fun `being added twice lists the friend once`() {
        assertEquals(1, emptyList<Friend>().withNewFriend(mira).withNewFriend(mira).size)
    }
}
