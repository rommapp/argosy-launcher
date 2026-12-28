package com.nendo.argosy.data.quaypass

import com.nendo.argosy.data.local.dao.QuayPassPendingReportDao
import com.nendo.argosy.data.local.entity.QuayPassPendingReportEntity
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.quaypass.ble.QuayPassExchangeOrchestrator
import com.nendo.argosy.data.social.ArgosSocialService
import com.nendo.argosy.data.social.ArgosSocialService.ConnectionState
import com.nendo.argosy.data.social.SocialRepository
import com.nendo.argosy.libretro.slot.GameSlots
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.confirmVerified
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.mockk.verify
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.time.Instant

class QuayPassTestServerQueuesTest {

    private val connection = MutableStateFlow<ConnectionState>(ConnectionState.Connected)
    private val social = mockk<ArgosSocialService>(relaxed = true) {
        every { connectionState } returns connection
        every { isConnected() } returns true
        every { sendFriendRequest(any()) } returns true
        every { reportQuayPassEncounter(any(), any(), any(), any(), any(), any(), any(), any()) } returns true
    }
    private val preferences = mockk<SyncPreferencesRepository>(relaxed = true) {
        every { quayPassPendingFriendRequests() } returns MutableStateFlow(setOf("ana"))
    }
    private val reports = mockk<QuayPassPendingReportDao>(relaxed = true) {
        coEvery { all() } returns listOf(
            QuayPassPendingReportEntity(4, "ana", "", "", "", Instant.now().epochSecond, cardMessage = null, cardIgdbId = null, cardAvatarPngBase64 = null)
        )
    }

    @Before
    fun setUp() {
        mockkObject(GameSlots)
        every { GameSlots.isSlotProcess } returns false
    }

    @After
    fun tearDown() = unmockkObject(GameSlots)

    private fun friendRequests(isTestServer: Boolean) = QuayPassFriendRequestQueueCoordinator(
        social,
        mockk<SocialRepository> { every { friends } returns MutableStateFlow(emptyList()) },
        preferences,
        isTestServer
    )

    private fun encounters(isTestServer: Boolean) = QuayPassEncounterReporter(
        social,
        mockk<QuayPassExchangeOrchestrator> { every { newEncounters } returns MutableSharedFlow() },
        reports,
        isTestServer
    )

    @Test
    fun `queued friend requests go to the live server and leave the queue`() {
        friendRequests(isTestServer = false)
        coVerify(timeout = TIMEOUT_MS) { preferences.setQuayPassPendingFriendRequests(emptySet()) }
        verify(exactly = 1) { social.sendFriendRequest("ana") }
    }

    @Test
    fun `a test server neither gets queued friend requests nor empties the queue`() {
        friendRequests(isTestServer = true)
        Thread.sleep(SETTLE_MS)
        verify(exactly = 0) { social.sendFriendRequest(any()) }
        coVerify(exactly = 0) { preferences.setQuayPassPendingFriendRequests(any()) }
    }

    @Test
    fun `queued reports go to the live server and leave the queue`() {
        encounters(isTestServer = false)
        coVerify(timeout = TIMEOUT_MS) { reports.delete(4) }
        verify(exactly = 1) { social.reportQuayPassEncounter(any(), any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `a test server neither gets queued reports nor removes any, old ones included`() {
        encounters(isTestServer = true)
        Thread.sleep(SETTLE_MS)
        verify(exactly = 0) { social.reportQuayPassEncounter(any(), any(), any(), any(), any(), any(), any(), any()) }
        confirmVerified(reports)
    }

    private companion object {
        const val TIMEOUT_MS = 5_000L
        const val SETTLE_MS = 300L
    }
}
