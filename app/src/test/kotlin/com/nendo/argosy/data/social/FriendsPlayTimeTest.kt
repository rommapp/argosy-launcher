package com.nendo.argosy.data.social

import com.nendo.argosy.ui.screens.gamedetail.layout.FinishTime
import com.nendo.argosy.ui.screens.gamedetail.layout.RankedTime
import com.nendo.argosy.ui.screens.gamedetail.layout.rankedTimes
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FriendsPlayTimeTest {

    private val asked = mutableListOf<Int>()
    private val playTime = FriendsPlayTime { asked += it; true }

    private fun user(id: String) = SocialUser(id = id, username = id, displayName = id, avatarColor = "#fff")

    @Test
    fun `an unknown-type error belongs to the question while it is open`() {
        assertFalse(playTime.takesUnknownType())

        playTime.request(7)
        assertTrue(playTime.takesUnknownType())
        assertFalse(playTime.takesUnknownType())
    }

    @Test
    fun `a server that doesn't know the question is asked again only after a new connection`() {
        playTime.request(7)
        playTime.takesUnknownType()
        playTime.request(8)
        assertEquals(listOf(7), asked)

        playTime.onConnected()
        playTime.request(8)
        assertEquals(listOf(7, 8), asked)
    }

    @Test
    fun `an error after the answer is not this question's`() {
        playTime.request(7)
        playTime.onAnswer(7, listOf(FriendPlayTime(user("mika"), 90)))

        assertFalse(playTime.takesUnknownType())
        assertEquals(90, playTime.byGame.value[7]?.single()?.totalMinutes)
    }

    @Test
    fun `rows without a person or without time are left out`() {
        val payload = JSONObject(
            """{"igdb_id":7,"friends":[{"user_id":"mika","total_minutes":412},{"user_id":"gone","total_minutes":9},
                {"user_id":"jun","total_minutes":0}]}"""
        )

        val friends = FriendsPlayTime.parse(payload, mapOf("mika" to user("mika"), "jun" to user("jun")))

        assertEquals(listOf("mika" to 412), friends.map { it.user.id to it.totalMinutes })
    }

    @Test
    fun `friends, the player and the finish times share one order`() {
        val friends = listOf(FriendPlayTime(user("jun"), 10), FriendPlayTime(user("mika"), 200), FriendPlayTime(user("sol"), 5))

        val rows = rankedTimes(ownMinutes = 60, friends = friends, finishTimes = listOf(FinishTime(1, 6000)), maxFriends = 2)

        assertEquals(listOf(12_000, 6000, 3600, 600), rows.map { it.seconds })
        assertTrue(rows[1] is RankedTime.ToFinish)
        assertTrue(rows[2] is RankedTime.Own)
        assertTrue(rankedTimes(60, emptyList(), listOf(FinishTime(1, 6000)), 2).isEmpty())
    }
}
