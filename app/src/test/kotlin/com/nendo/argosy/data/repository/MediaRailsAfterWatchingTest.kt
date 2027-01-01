package com.nendo.argosy.data.repository

import com.nendo.argosy.data.local.dao.MediaUserDataDao
import com.nendo.argosy.data.local.entity.MediaItemEntity
import com.nendo.argosy.data.local.entity.MediaItemType
import com.nendo.argosy.data.local.entity.MediaUserDataEntity
import com.nendo.argosy.data.preferences.JellyfinPreferences
import com.nendo.argosy.data.preferences.JellyfinPreferencesRepository
import com.nendo.argosy.data.remote.jellyfin.JellyfinApiClient
import com.nendo.argosy.data.remote.jellyfin.JellyfinConnectionManager
import com.nendo.argosy.data.remote.jellyfin.JellyfinConnectionState
import com.nendo.argosy.data.remote.jellyfin.JellyfinItem
import com.nendo.argosy.data.remote.jellyfin.JellyfinLibrarySyncService
import com.nendo.argosy.data.remote.jellyfin.JellyfinResult
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test

class MediaRailsAfterWatchingTest {

    private val reports = MutableStateFlow(0L)
    private val service = mockk<JellyfinLibrarySyncService>(relaxed = true) {
        every { watchStateReports } returns reports
    }
    private val preferences = mockk<JellyfinPreferencesRepository> {
        every { this@mockk.preferences } returns MutableStateFlow(JellyfinPreferences(userId = OWNER))
    }

    private fun repository() = MediaRepository(
        preferences, mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true),
        mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true), service, mockk(relaxed = true),
        mockk(relaxed = true)
    )

    private fun episode(id: String) = MediaItemEntity(
        ownerUserId = OWNER,
        itemId = id,
        itemType = MediaItemType.EPISODE.wireValue,
        name = id,
        sortName = id
    )

    private fun ids(result: JellyfinResult<List<MediaItemEntity>>) =
        (result as JellyfinResult.Success).data.map { it.itemId }

    @Test
    fun `both rails are asked again once the server has the finished episode`() = runBlocking<Unit> {
        var finished = false
        coEvery { service.syncNextUp(any()) } answers {
            JellyfinResult.Success(listOf(episode(if (finished) "e2" else "e1")))
        }
        coEvery { service.syncContinueWatching(any()) } answers {
            JellyfinResult.Success(if (finished) emptyList() else listOf(episode("e1")))
        }
        val repository = repository()
        assertEquals(listOf("e1"), ids(repository.refreshNextUp()))
        assertEquals(listOf("e1"), ids(repository.refreshContinueWatching()))

        finished = true
        reports.value = 1

        withTimeout(WAIT_MS) {
            repository.observeNextUp().first { rail -> rail.map { it.itemId } == listOf("e2") }
            repository.observeContinueWatching().first { it.isEmpty() }
        }
    }

    @Test
    fun `asking twice without watching anything asks the server once`() = runBlocking<Unit> {
        coEvery { service.syncNextUp(any()) } returns JellyfinResult.Success(listOf(episode("e1")))
        val repository = repository()

        repository.refreshNextUp()
        repository.refreshNextUp()

        coVerify(exactly = 1) { service.syncNextUp(any()) }
    }

    @Test
    fun `only watch state the server took counts as reported`() = runBlocking<Unit> {
        val apiClient = mockk<JellyfinApiClient>(relaxed = true)
        val userData = mockk<MediaUserDataDao>(relaxed = true)
        val connection = mockk<JellyfinConnectionManager> {
            every { getUserId() } returns OWNER
            every { connectionState } returns MutableStateFlow(JellyfinConnectionState.Disconnected)
        }
        val syncService = JellyfinLibrarySyncService(
            apiClient, connection, mockk(), mockk(), mockk(), mockk(), userData
        )
        coEvery { userData.getNeedingSync(OWNER) } returns
            listOf(MediaUserDataEntity(ownerUserId = OWNER, itemId = "e1", played = true, pendingPlayed = true))
        coEvery { apiClient.getItem("e1", OWNER) } returns JellyfinResult.Error("offline")

        syncService.pushPendingUserData()
        assertEquals(0L, syncService.watchStateReports.value)

        coEvery { apiClient.getItem("e1", OWNER) } returns JellyfinResult.Success(JellyfinItem(id = "e1"))
        coEvery { apiClient.setPlayed("e1", OWNER, true) } returns JellyfinResult.Success(Unit)

        syncService.pushPendingUserData()
        assertEquals(1L, syncService.watchStateReports.value)
    }

    private companion object {
        const val OWNER = "u1"
        const val WAIT_MS = 5_000L
    }
}
