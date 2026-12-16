package com.nendo.argosy.data.repository

import com.nendo.argosy.core.event.AchievementUpdateBus
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.SteamAchievementDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.SteamAccountEntity
import com.nendo.argosy.data.local.entity.SteamAchievementEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.steam.SteamAuthManager
import com.nendo.argosy.data.steam.achievements.SteamAchievement
import com.nendo.argosy.data.steam.achievements.SteamAchievementReader
import com.nendo.argosy.data.steam.achievements.SteamProgress
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class SteamAchievementsRepositoryTest {

    private val dao = mockk<SteamAchievementDao>(relaxed = true)
    private val gameDao = mockk<GameDao>(relaxed = true)
    private val reader = mockk<SteamAchievementReader>()
    private val auth = mockk<SteamAuthManager>()
    private val retroAchievements = mockk<RetroAchievementsRepository>()
    private val repository = SteamAchievementsRepository(dao, gameDao, reader, auth, AchievementUpdateBus())
    private val achievements = GameAchievements(retroAchievements, repository)

    private fun account(id: Long) = mockk<SteamAccountEntity> { every { steamId } returns id }

    private fun game(
        id: Long = GAME,
        appId: Long = APP.toLong(),
        source: GameSource = GameSource.STEAM,
        total: Int = 0,
        earned: Int = 0,
        fetchedAt: Long? = null
    ) = GameEntity(
        id = id, platformId = 1L, title = "Portal", sortTitle = "portal", localPath = null, rommId = null,
        igdbId = null, steamAppId = appId, source = source, achievementCount = total,
        earnedAchievementCount = earned, achievementsFetchedAt = fetchedAt
    )

    private fun given(game: GameEntity) {
        coEvery { gameDao.getById(game.id) } returns game
        coEvery { auth.getActiveAccount() } returns account(STEAM)
    }

    private fun read(name: String, unlockedAt: Long? = null, isUnlocked: Boolean = unlockedAt != null) =
        SteamAchievement(name, name, null, false, "icon", "locked", 12.5f, isUnlocked, unlockedAt)

    private fun row(name: String, unlockedAt: Long?, isUnlocked: Boolean = unlockedAt != null) =
        SteamAchievementEntity(GAME, STEAM, name, name, null, false, "icon", "locked", 12.5f, isUnlocked, unlockedAt)

    @Test
    fun `a read stores the account's rows in milliseconds with both counts`() = runTest {
        given(game())
        coEvery { reader.achievements(APP, any()) } returns listOf(read("A", 1_600_000_000L), read("B"))
        val rows = slot<List<SteamAchievementEntity>>()
        coEvery { dao.replaceForGame(GAME, STEAM, capture(rows)) } returns Unit

        val progress = repository.refresh(GAME)

        assertEquals(1, progress?.earned)
        assertEquals(2, progress?.total)
        assertEquals(listOf(1_600_000_000_000L, null), rows.captured.map { it.unlockedAt })
        assertTrue(rows.captured.all { it.steamId == STEAM })
        coVerify { dao.setCounts(GAME, total = 2, earned = 1) }
        coVerify { gameDao.updateAchievementsFetchedAt(GAME, any()) }
    }

    @Test
    fun `no answer from Steam changes nothing`() = runTest {
        given(game())
        coEvery { reader.achievements(any(), any()) } returns null

        assertNull(repository.refresh(GAME))

        coVerify(exactly = 0) { dao.replaceForGame(any(), any(), any()) }
        coVerify(exactly = 0) { dao.setCounts(any(), any(), any()) }
        coVerify(exactly = 0) { gameDao.updateAchievementsFetchedAt(any(), any()) }
    }

    @Test
    fun `an answer that arrives after the account changed is dropped`() = runTest {
        given(game())
        coEvery { auth.getActiveAccount() } returnsMany listOf(account(STEAM), null)
        coEvery { reader.achievements(any(), any()) } returns listOf(read("A"))

        assertNull(repository.refresh(GAME))

        coVerify(exactly = 0) { dao.replaceForGame(any(), any(), any()) }
    }

    @Test
    fun `a game from another store is never asked about`() = runTest {
        given(game(source = GameSource.GAMENATIVE))

        assertNull(repository.refresh(GAME))
        assertFalse(repository.isDue(GAME))

        coVerify(exactly = 0) { reader.achievements(any(), any()) }
    }

    @Test
    fun `a game is due once five minutes have passed since its last read`() = runTest {
        given(game(fetchedAt = 1_000L))
        assertFalse(repository.isDue(GAME, now = 1_000L + FIVE_MINUTES - 1))
        assertTrue(repository.isDue(GAME, now = 1_000L + FIVE_MINUTES))

        given(game(fetchedAt = null))
        assertTrue(repository.isDue(GAME))
    }

    @Test
    fun `library counts write only the games that changed`() = runTest {
        val changed = game(id = 1L, appId = 10L, total = 5, earned = 1)
        val same = game(id = 2L, appId = 20L, total = 5, earned = 5)
        val without = game(id = 3L, appId = 30L)
        listOf(changed, same, without).forEach { given(it) }
        coEvery { gameDao.getBySource(GameSource.STEAM) } returns listOf(changed, same, without)
        coEvery { reader.progress(listOf(10, 20, 30)) } returns
            mapOf(10 to SteamProgress(2, 5), 20 to SteamProgress(5, 5))
        coEvery { reader.achievements(any(), any()) } returns null

        assertTrue(repository.refreshCounts())

        coVerify(exactly = 1) { dao.setCounts(1L, total = 5, earned = 2) }
        coVerify(exactly = 1) { dao.setCounts(any(), any(), any()) }
    }

    @Test
    fun `library counts read the full list only of games with a new unlock`() = runTest {
        val rose = game(id = 1L, appId = 10L, total = 5, earned = 1)
        val neverCounted = game(id = 2L, appId = 20L)
        val grew = game(id = 3L, appId = 30L, total = 5, earned = 1)
        listOf(rose, neverCounted, grew).forEach { given(it) }
        coEvery { gameDao.getBySource(GameSource.STEAM) } returns listOf(rose, neverCounted, grew)
        coEvery { reader.progress(any()) } returns
            mapOf(10 to SteamProgress(2, 5), 20 to SteamProgress(3, 5), 30 to SteamProgress(1, 9))
        coEvery { reader.achievements(any(), any()) } returns listOf(read("A", 1_600_000_000L))

        assertTrue(repository.refreshCounts())

        coVerify(exactly = 1) { reader.achievements(10, any()) }
        coVerify(exactly = 1) { reader.achievements(any(), any()) }
    }

    @Test
    fun `library counts that Steam does not answer report a failure`() = runTest {
        coEvery { gameDao.getBySource(GameSource.STEAM) } returns listOf(game())
        coEvery { reader.progress(any()) } returns null

        assertFalse(repository.refreshCounts())
    }

    @Test
    fun `new unlocks are the ones earned this session, newest first`() = runTest {
        given(game())
        coEvery { dao.getForGame(GAME, STEAM) } returns listOf(
            row("before", START + 1), row("old", START - 1), row("first", START + 10), row("second", START + 20),
            row("undated", null, isUnlocked = true), row("locked", null)
        )

        val earned = achievements.newlyEarned(GAME, setOf("before"), Instant.ofEpochMilli(START))

        assertEquals(listOf("second", "first"), earned.map { it.title })
        assertEquals("icon", earned.first().badgePath)
    }

    @Test
    fun `an unlock in the second the session started counts as new`() = runTest {
        given(game())
        coEvery { dao.getForGame(GAME, STEAM) } returns listOf(row("A", START))

        val earned = achievements.newlyEarned(GAME, emptySet(), Instant.ofEpochMilli(START + 900))

        assertEquals(listOf("A"), earned.map { it.title })
    }

    @Test
    fun `a game without Steam rows reads RetroAchievements`() = runTest {
        given(game(source = GameSource.ROMM_SYNCED))
        coEvery { dao.getForGame(any(), any()) } returns emptyList()
        coEvery { retroAchievements.newlyEarned(GAME, setOf(7L)) } returns emptyList()

        achievements.newlyEarned(GAME, setOf("7"), Instant.ofEpochMilli(START))

        coVerify(exactly = 1) { retroAchievements.newlyEarned(GAME, setOf(7L)) }
    }

    private companion object {
        const val GAME = 1L
        const val APP = 400
        const val STEAM = 765L
        const val START = 1_700_000_000_000L
        const val FIVE_MINUTES = 5 * 60 * 1000L
    }
}
