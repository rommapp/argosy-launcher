package com.nendo.argosy.data.social

import com.nendo.argosy.data.local.dao.PendingSocialSyncDao
import com.nendo.argosy.data.local.dao.PlaySessionDao
import com.nendo.argosy.data.local.entity.PendingSocialSyncEntity
import com.nendo.argosy.data.local.entity.PlaySessionEntity
import com.nendo.argosy.data.preferences.SyncPreferences
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.libretro.slot.GameSlots
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.time.Instant

class PlaySessionOwnerTest {

    private val queued = mutableListOf<PendingSocialSyncEntity>()
    private val waiting = mutableListOf<PlaySessionEntity>()
    private val preferences = mockk<SyncPreferencesRepository>(relaxed = true) {
        every { preferences } returns MutableStateFlow(SyncPreferences(socialUserId = ME, socialUsername = "me"))
    }

    private val repository by lazy {
        SocialRepository(
            context = mockk(relaxed = true),
            authManager = mockk(relaxed = true),
            socialService = mockk(relaxed = true) { every { isConnected() } returns false },
            playSessionDao = mockk<PlaySessionDao>(relaxed = true) {
                coEvery { getUnsyncedForSocial(any(), any(), any()) } answers { waiting.toList() }
            },
            playRecordDeletionDao = mockk(relaxed = true),
            pendingSocialSyncDao = mockk<PendingSocialSyncDao>(relaxed = true) {
                coEvery { insert(capture(queued)) } returns 1L
            },
            gameDao = mockk { coEvery { getById(any()) } returns null },
            achievementDao = mockk(relaxed = true),
            notificationManager = mockk(relaxed = true),
            discordTokenHolder = mockk(relaxed = true),
            playSessionTracker = mockk(relaxed = true),
            achievementUpdateBus = mockk(relaxed = true),
            socialSyncCoordinator = mockk(relaxed = true),
            syncPreferencesRepository = preferences,
            imageCacheManager = mockk(relaxed = true),
            playSessionBackfill = mockk(relaxed = true),
            attributionRepository = mockk(relaxed = true),
            quayPassService = mockk(relaxed = true),
            gameArtDao = mockk(relaxed = true),
            presenceNotices = mockk(relaxed = true),
            androidEntryFacts = mockk(relaxed = true),
            privateGames = mockk(relaxed = true)
        )
    }

    @Before
    fun setUp() {
        mockkObject(GameSlots)
        every { GameSlots.isSlotProcess } returns true
    }

    @After
    fun tearDown() = unmockkObject(GameSlots)

    private fun played(userId: String?, minute: Long) = PlaySessionEntity(
        userId = userId,
        gameId = 1L,
        igdbId = null,
        gameTitle = "Game",
        platformSlug = "gba",
        startTime = Instant.EPOCH.plusSeconds(minute * 60),
        endTime = Instant.EPOCH.plusSeconds(minute * 60 + 30),
        deviceId = "device",
        deviceManufacturer = "maker",
        deviceModel = "model"
    )

    @Test
    fun `only sessions played on the signed-in account are sent, wherever they are in the list`() = runBlocking {
        waiting += listOf(played(OTHER, 1), played(ME, 2), played(null, 3), played(ME, 4), played(OTHER, 5))

        repository.syncPlaySessions()

        val sent = queued.map { JSONObject(it.payloadJson) }
        assertEquals(listOf(ME, ME), sent.map { it.getString("user_id") })
        assertEquals(listOf(waiting[1], waiting[3]).map { it.startTime }, queued.map { it.occurredAt })
    }

    @Test
    fun `another account's sessions aren't looked at again`() = runBlocking {
        waiting += listOf(played(ME, 1), played(OTHER, 2))

        repository.syncPlaySessions()

        coVerify(exactly = 1) { preferences.setLastPlaySessionSyncTime(waiting.last().endTime) }
    }

    private companion object {
        const val ME = "me-id"
        const val OTHER = "other-id"
    }
}
