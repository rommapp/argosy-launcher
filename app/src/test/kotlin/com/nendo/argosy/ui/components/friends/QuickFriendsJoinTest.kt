package com.nendo.argosy.ui.components.friends

import com.nendo.argosy.data.preferences.MenuWrapMode
import com.nendo.argosy.data.social.Friend
import com.nendo.argosy.data.social.NetplaySession
import com.nendo.argosy.data.social.PresenceGameInfo
import com.nendo.argosy.data.social.PresenceStatus
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Test

class QuickFriendsJoinTest {

    private val joined = mutableListOf<String>()
    private val profiles = mutableListOf<String>()

    private fun friend(joinable: Boolean?) = Friend(
        id = "host",
        username = "host",
        displayName = "Host",
        avatarColor = "#ffffff",
        status = "accepted",
        presence = PresenceStatus.IN_GAME,
        currentGame = PresenceGameInfo(
            title = "Super Mario World",
            netplaySession = joinable?.let {
                NetplaySession(
                    sessionId = "session",
                    gameIgdbId = 1070,
                    gameTitle = "Super Mario World",
                    coreId = "snes9x",
                    romHashPrefix = "rom",
                    coreHash = "core",
                    joinable = it,
                    protocolVersion = 1
                )
            }
        )
    )

    private fun controller(friend: Friend): QuickFriendsController {
        val state = QuickFriendsState(socialConnected = true, friends = listOf(friend))
        val index = quickFriendsRows(false, state).lastIndex
        return mockk(relaxed = true) {
            every { this@mockk.state } returns MutableStateFlow(state.copy(focusIndex = index))
        }
    }

    private fun handler(controller: QuickFriendsController, canJoin: Boolean = true) = QuickFriendsInputHandler(
        controller = controller,
        showQuayPass = { false },
        quayPassEnabled = { false },
        wrapMode = { MenuWrapMode.entries.first() },
        onToggleQuayPass = {},
        onOpenProfile = { profiles += it },
        onEditAvatar = null,
        onJoinSession = if (canJoin) { friend -> joined += friend.id } else null
    )

    @Test
    fun `A joins a friend whose session is open`() {
        handler(controller(friend(joinable = true))).onConfirm()

        assertEquals(listOf("host"), joined)
        assertEquals(emptyList<String>(), profiles)
    }

    @Test
    fun `A opens the profile when the session cannot be joined`() {
        handler(controller(friend(joinable = false))).onConfirm()

        assertEquals(emptyList<String>(), joined)
        assertEquals(listOf("host"), profiles)
    }

    @Test
    fun `A opens the profile of a friend who is only playing`() {
        handler(controller(friend(joinable = null))).onConfirm()

        assertEquals(emptyList<String>(), joined)
        assertEquals(listOf("host"), profiles)
    }

    @Test
    fun `a panel without joining opens the profile`() {
        handler(controller(friend(joinable = true)), canJoin = false).onConfirm()

        assertEquals(emptyList<String>(), joined)
        assertEquals(listOf("host"), profiles)
    }

    @Test
    fun `holding A still offers the friend's options`() {
        val controller = controller(friend(joinable = true))
        handler(controller).onLongConfirm()

        verify { controller.showFriendOptions("host") }
        assertEquals(emptyList<String>(), joined)
    }
}
