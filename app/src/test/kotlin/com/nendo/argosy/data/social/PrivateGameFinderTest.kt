package com.nendo.argosy.data.social

import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.PlaySessionDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.repository.PlayStatsRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class PrivateGameFinderTest {

    private fun game(id: Long, igdbId: Long? = null, raId: Long? = null) = GameEntity(
        id = id,
        platformId = 1L,
        platformSlug = "snes",
        title = "Game $id",
        sortTitle = "game $id",
        localPath = null,
        rommId = null,
        igdbId = igdbId,
        raId = raId,
        source = GameSource.ROMM_SYNCED
    )

    private val unmatched = game(1L, raId = 228L)
    private val matched = game(2L, igdbId = 1070L, raId = 9L)
    private val shown = game(3L, igdbId = 5L, raId = 10L)

    private val gameDao = mockk<GameDao> {
        coEvery { getWithAnyId(any(), any(), any(), any()) } returns listOf(unmatched, matched, shown)
    }

    private fun preferences(marks: PrivateGameMarks) = mockk<SyncPreferencesRepository> {
        every { privateGameMarks() } returns flowOf(marks)
        coEvery { getRommUserId() } returns OWNER
    }

    private fun finder(marks: PrivateGameMarks) = PrivateGameFinder(gameDao, preferences(marks))

    @Test
    fun `a Private game without an IGDB id is left out by its place in the library`() = runTest {
        val marks = PrivateGameMarks(igdbIds = setOf(1070), raGameIds = setOf(228L), coversAllIds = true)

        val hidden = finder(marks).privatePlay()

        assertEquals(listOf(1070L), hidden.igdbIds)
        assertEquals(listOf(1L, 2L), hidden.gameIds.sorted())
        assertEquals(setOf(228L, 9L), hidden.raGameIds)
    }

    @Test
    fun `with an old server games are left out by IGDB id alone`() = runTest {
        val hidden = finder(PrivateGameMarks(igdbIds = setOf(1070))).privatePlay()

        assertEquals(PrivatePlay(igdbIds = listOf(1070L), raGameIds = setOf(9L)), hidden)
    }

    @Test
    fun `the library is searched for unsupported versions of a Private game too`() = runTest {
        val marks = PrivateGameMarks(raGameIds = setOf(228L), coversAllIds = true)

        finder(marks).privatePlay()

        coVerify {
            gameDao.getWithAnyId(any(), any(), any(), listOf(228L, 1_000_000_228L, 1_100_000_228L, 1_200_000_228L))
        }
    }

    @Test
    fun `a visible game that shares an id is noticed`() = runTest {
        val marks = PrivateGameMarks(raGameIds = setOf(9L), coversAllIds = true)
        val sharesWithShown = SocialGameKey(igdbId = 5, otherIds = GameIds(raGameId = 9L))

        assertTrue(finder(marks).sharesIdWithVisibleGame(sharesWithShown, marks))
        assertFalse(finder(marks).sharesIdWithVisibleGame(SocialGameKey.of(matched), marks))
    }

    @Test
    fun `play totals ask to leave out a Private game without an IGDB id`() = runTest {
        val marks = PrivateGameMarks(raGameIds = setOf(228L), coversAllIds = true)
        val playSessionDao = mockk<PlaySessionDao> {
            coEvery { getActiveMsPerGame(any(), any(), any(), any(), any(), any()) } returns emptyList()
        }
        val stats = PlayStatsRepository(
            context = mockk(),
            playSessionDao = playSessionDao,
            playRecordDeletionDao = mockk(),
            syncPreferencesRepository = preferences(marks),
            privateGameFinder = finder(marks),
            platformRepository = mockk()
        )

        stats.activeMsPerGameSince(Instant.EPOCH)

        coVerify(exactly = 1) {
            playSessionDao.getActiveMsPerGame(OWNER, Instant.EPOCH, any(), any(), emptyList(), listOf(1L))
        }
    }

    private companion object {
        const val OWNER = 7L
    }
}
