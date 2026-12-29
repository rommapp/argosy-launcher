package com.nendo.argosy.libretro.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NetplaySectionRowsTest {

    private val actions = listOf(NetplaySectionAction.InviteFriend, NetplaySectionAction.RemoveGuest, NetplaySectionAction.CloseServer)
    private val people = NetplayPlayers(List(10) { NetplayPlayer(NetplayHudPerson("$it", "Player $it", avatarColor = null, isHost = it == 0)) })

    private fun List<NetplaySectionRow>.focusedAt(index: Int) = indexOfAction(index)?.let { this[it].key }

    @Test
    fun `a long list of people scrolls with the actions, and the focused action is the one scrolled to`() {
        val rows = netplaySectionRows(people, actions)
        assertEquals(listOf("players") + actions.map { it.name }, rows.map { it.key })
        assertEquals(actions.map { it.name }, actions.indices.map { rows.focusedAt(it) })
    }

    @Test
    fun `without people the actions stand alone, and a focus past the end stays on the last`() {
        val rows = netplaySectionRows(NetplayPlayers(), actions)
        assertEquals(actions.map { it.name }, rows.map { it.key })
        assertEquals(actions.last().name, rows.focusedAt(9))
        assertNull(netplaySectionRows(people, emptyList()).focusedAt(0))
    }
}
