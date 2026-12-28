package com.nendo.argosy.domain.usecase.achievement

import com.nendo.argosy.data.cache.ImageCacheManager
import com.nendo.argosy.data.local.dao.AchievementDao
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.remote.ra.RAAchievementPatch
import com.nendo.argosy.data.remote.ra.RAPatchData
import com.nendo.argosy.data.remote.ra.RAWebAchievementProgress
import com.nendo.argosy.data.remote.ra.RAWebAchievements
import com.nendo.argosy.data.remote.ra.RAWebGameProgress
import com.nendo.argosy.data.remote.romm.RomMAchievement
import com.nendo.argosy.data.remote.romm.RomMRepository
import com.nendo.argosy.data.repository.GameUserOverlayWriter
import com.nendo.argosy.data.repository.RAPatchFetchResult
import com.nendo.argosy.data.repository.RaMetadataSource
import com.nendo.argosy.data.repository.RetroAchievementsRepository
import com.nendo.argosy.data.repository.RetroAchievementsRepository.AchievementDefinition
import com.nendo.argosy.data.repository.RetroAchievementsRepository.Companion.toAchievementDefinitions
import com.nendo.argosy.data.repository.RetroAchievementsRepository.Companion.toEarnedByRaId
import com.nendo.argosy.data.repository.RetroAchievementsRepository.RommEarnedAchievement
import com.nendo.argosy.util.parseTimestamp
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private const val GAME_ID = 7L
private const val RA_ID = 700L

class FetchAchievementsUseCaseTest {

    private val romMRepository = mockk<RomMRepository>()
    private val raRepository = mockk<RetroAchievementsRepository>()
    private val raMetadataSource = mockk<RaMetadataSource>()
    private val achievementDao = mockk<AchievementDao>()
    private val gameDao = mockk<GameDao>(relaxed = true)
    private val overlayWriter = mockk<GameUserOverlayWriter>(relaxed = true)
    private val imageCacheManager = mockk<ImageCacheManager>(relaxed = true)

    private val useCase = FetchAchievementsUseCase(
        romMRepository = romMRepository,
        raRepository = raRepository,
        raMetadataSource = raMetadataSource,
        achievementDao = achievementDao,
        gameDao = gameDao,
        overlayWriter = overlayWriter,
        imageCacheManager = imageCacheManager
    )

    private val definitions = slot<List<AchievementDefinition>>()
    private val earned = slot<Map<Long, RommEarnedAchievement>>()

    @Before
    fun setUp() {
        coEvery { achievementDao.getAllForGame(GAME_ID) } returns emptyList()
        coEvery {
            raRepository.syncAchievementsForGame(GAME_ID, RA_ID, capture(definitions), any(), capture(earned))
        } answers {
            RetroAchievementsRepository.AchievementCounts(total = definitions.captured.size, earned = earned.captured.size)
        }
    }

    private fun patch(id: Long, title: String, memAddr: String = "0xH0001=1") = RAAchievementPatch(
        id = id,
        memAddr = memAddr,
        title = title,
        points = 5,
        badgeName = "b$id"
    )

    private fun webProgress(vararg achievements: RAWebAchievementProgress) =
        RAWebGameProgress(id = RA_ID, achievements = RAWebAchievements(achievements.associateBy { it.id.toString() }))

    @Test
    fun `no RetroAchievements login and no web progress yields nothing and writes nothing`() = runTest {
        coEvery { raRepository.isLoggedIn() } returns false
        coEvery { raMetadataSource.webGameProgress(RA_ID, any()) } returns null

        assertNull(useCase(gameId = GAME_ID, raId = RA_ID))
        coVerify(exactly = 0) { raRepository.syncAchievementsForGame(any(), any(), any(), any(), any()) }
        coVerify(exactly = 0) { raRepository.fetchPatchData(any()) }
    }

    @Test
    fun `a game without a rom or RetroAchievements id yields nothing`() = runTest {
        assertNull(useCase(gameId = GAME_ID))
    }

    @Test
    fun `signed in reads definitions from the patch and dates from web progress`() = runTest {
        coEvery { raRepository.isLoggedIn() } returns true
        coEvery { raRepository.fetchPatchData(RA_ID) } returns RAPatchFetchResult.Fetched(
            RAPatchData(id = RA_ID, achievements = listOf(patch(1L, "First"), patch(2L, "Second")))
        )
        coEvery { raMetadataSource.webGameProgress(RA_ID, any()) } returns webProgress(
            RAWebAchievementProgress(1L, "b1", dateEarned = "2026-10-01 10:30:00")
        )

        val counts = useCase(gameId = GAME_ID, raId = RA_ID)

        assertEquals(AchievementCounts(total = 2, earned = 1), counts)
        assertEquals(listOf(1L, 2L), definitions.captured.map { it.raId })
        assertEquals(parseTimestamp("2026-10-01 10:30:00"), earned.captured[1L]?.unlockedAt)
        coVerify { gameDao.updateAchievementsFetchedAt(GAME_ID, any()) }
        coVerify { overlayWriter.updateAchievementCount(GAME_ID, 2, 1) }
    }

    @Test
    fun `signed in and offline falls back to the stored patch`() = runTest {
        coEvery { raRepository.isLoggedIn() } returns true
        coEvery { raRepository.fetchPatchData(RA_ID) } returns RAPatchFetchResult.RetryLater
        coEvery { raRepository.getCachedPatchData(RA_ID) } returns
            RAPatchData(id = RA_ID, achievements = listOf(patch(3L, "Stored")))
        coEvery { raMetadataSource.webGameProgress(RA_ID, any()) } returns null

        useCase(gameId = GAME_ID, raId = RA_ID)

        assertEquals(listOf(3L), definitions.captured.map { it.raId })
        assertTrue(earned.captured.isEmpty())
    }

    @Test
    fun `web key alone reads definitions from web progress`() = runTest {
        coEvery { raRepository.isLoggedIn() } returns false
        coEvery { raMetadataSource.webGameProgress(RA_ID, any()) } returns webProgress(
            RAWebAchievementProgress(4L, "b4", title = "Web", points = 10, type = "progression"),
            RAWebAchievementProgress(5L, "b5")
        )

        useCase(gameId = GAME_ID, raId = RA_ID)

        val only = definitions.captured.single()
        assertEquals(4L, only.raId)
        assertEquals("Web", only.title)
        assertEquals(10, only.points)
        assertEquals("progression", only.type)
        assertTrue(earned.captured.isEmpty())
        coVerify(exactly = 0) { raRepository.fetchPatchData(any()) }
    }

    @Test
    fun `RomM mapping drops warning entries`() {
        val listed = listOf(1L, 101000000L, 101000001L).map { id ->
            RomMAchievement(id, "b$id", "Title $id", null, 5, null, null, null)
        }

        assertEquals(listOf(1L), listed.toAchievementDefinitions().map { it.raId })
    }

    @Test
    fun `patch mapping drops warning and triggerless entries and builds badge urls`() {
        val patchData = RAPatchData(
            id = RA_ID,
            achievements = listOf(
                patch(1L, "Real"),
                patch(101000001L, "Warning: Unknown Emulator"),
                patch(2L, "Blank", memAddr = " ")
            )
        )

        val mapped = patchData.toAchievementDefinitions()

        assertEquals(listOf(1L), mapped.map { it.raId })
        assertEquals("https://media.retroachievements.org/Badge/b1.png", mapped.single().badgeUrl)
        assertEquals("https://media.retroachievements.org/Badge/b1_lock.png", mapped.single().badgeUrlLock)
    }

    @Test
    fun `web earned mapping keys by achievement id and keeps both modes`() {
        val progress = webProgress(
            RAWebAchievementProgress(1L, "shared", dateEarned = "2026-10-01 10:00:00", dateEarnedHardcore = "2026-10-01 10:00:00"),
            RAWebAchievementProgress(2L, "shared"),
            RAWebAchievementProgress(3L, "c", dateEarned = "not a date")
        )

        val mapped = progress.toEarnedByRaId()

        assertEquals(setOf(1L), mapped.keys)
        assertEquals(parseTimestamp("2026-10-01 10:00:00"), mapped.getValue(1L).unlockedHardcoreAt)
    }
}
