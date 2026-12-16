package com.nendo.argosy.ui.screens.quaypass

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CheckInCardActionTest {

    private fun card(
        accountId: String? = "acct",
        isFriend: Boolean = false,
        isBlocked: Boolean = false,
        requestSent: Boolean = false,
        requestReceived: Boolean = false
    ) = CheckInCard(
        key = "k",
        accountId = accountId,
        username = "user",
        displayName = null,
        avatarPngBase64 = null,
        greeting = null,
        lastGameTitle = null,
        coverThumbUrl = null,
        encounteredAt = Instant.EPOCH,
        meetCount = 1,
        isFriend = isFriend,
        isBlocked = isBlocked,
        requestSent = requestSent,
        requestReceived = requestReceived
    )

    @Test
    fun `a stranger offers add friend`() {
        assertEquals(CheckInAction.ADD_FRIEND, card().action)
    }

    @Test
    fun `a received request offers accept`() {
        assertEquals(CheckInAction.ACCEPT, card(requestReceived = true).action)
    }

    @Test
    fun `a card with no account offers nothing`() {
        assertNull(card(accountId = null).action)
        assertNull(card(accountId = null, requestReceived = true).action)
    }

    @Test
    fun `friends, blocked players and sent requests offer nothing`() {
        assertNull(card(isFriend = true).action)
        assertNull(card(isBlocked = true, requestReceived = true).action)
        assertNull(card(requestSent = true).action)
    }
}
