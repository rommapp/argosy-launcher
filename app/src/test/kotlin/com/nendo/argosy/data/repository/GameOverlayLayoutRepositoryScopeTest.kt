package com.nendo.argosy.data.repository

import com.nendo.argosy.data.emulator.PlaySessionTracker
import com.nendo.argosy.data.local.dao.GameOverlayLayoutDao
import com.nendo.argosy.data.local.entity.GameOverlayLayoutEntity
import com.nendo.argosy.data.model.GameOverlayLayout
import com.nendo.argosy.data.model.OverlayDetail
import com.nendo.argosy.data.model.OverlayGroupPlacement
import com.nendo.argosy.data.preferences.GameOverlayPreferencesRepository
import com.nendo.argosy.data.preferences.NoticeCorner
import com.nendo.argosy.data.repository.GameOverlayLayoutRepository.Companion.toEntity
import com.nendo.argosy.data.repository.GameOverlayLayoutRepository.Companion.toModel
import com.nendo.argosy.ui.common.OverlayScope
import com.nendo.argosy.ui.common.applyScope
import com.nendo.argosy.ui.common.editIn
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameOverlayLayoutRepositoryScopeTest {

    private val gameId = 7L
    private val universal = GameOverlayLayout(enabled = true)
    private val shared = MutableStateFlow(universal)
    private val row = MutableStateFlow<GameOverlayLayoutEntity?>(null)

    private val preferences = mockk<GameOverlayPreferencesRepository>(relaxed = true) {
        every { layout } returns shared
    }
    private val dao = mockk<GameOverlayLayoutDao> {
        every { observe(gameId) } returns row
        coEvery { get(gameId) } answers { row.value }
        coEvery { upsert(any()) } answers { row.value = firstArg() }
        coEvery { delete(gameId) } answers { row.value = null }
    }
    private val tracker = mockk<PlaySessionTracker> {
        every { activeSession } returns MutableStateFlow(null)
    }
    private val repository = GameOverlayLayoutRepository(preferences, dao) { tracker }

    private val expand: (GameOverlayLayout) -> GameOverlayLayout = { it.copy(detail = OverlayDetail.EXPANDED) }

    @Test
    fun `This game edits are stored on that game as they are made`() = runTest {
        repository.editIn(OverlayScope.THIS_GAME, gameId, expand)
        repository.editIn(OverlayScope.THIS_GAME, gameId) { it.copy(showClock = false) }

        val stored = row.value?.toModel()
        assertEquals(OverlayDetail.EXPANDED, stored?.detail)
        assertEquals(false, stored?.showClock)
        assertTrue(repository.resolved(gameId).first().perGame)
        coVerify(exactly = 0) { preferences.update(any()) }
    }

    @Test
    fun `the player list has one place, also for a game with its own layout and when moved from there`() = runTest {
        val edits = mutableListOf<(GameOverlayLayout) -> GameOverlayLayout>()
        coEvery { preferences.update(capture(edits)) } returns Unit
        val moved = OverlayGroupPlacement(NoticeCorner.BOTTOM_END, floating = false)
        shared.value = universal.copy(players = moved)
        repository.editIn(OverlayScope.THIS_GAME, gameId, expand)
        assertEquals(moved, repository.resolved(gameId).first().layout.players)
        assertTrue(edits.isEmpty())

        val back = moved.copy(corner = NoticeCorner.TOP_END)
        repository.editIn(OverlayScope.THIS_GAME, gameId) { it.copy(players = back) }
        assertEquals(listOf(universal.copy(players = back)), edits.map { it(universal) })
    }

    @Test
    fun `after choosing This game, moving the overlay or switching it off stays on that game`() = runTest {
        repository.applyScope(OverlayScope.THIS_GAME, gameId)

        repository.edit(gameId) { it.copy(enabled = false) }

        assertEquals(false, row.value?.enabled)
        coVerify(exactly = 0) { preferences.update(any()) }
    }

    @Test
    fun `choosing This game keeps a layout the game already has`() = runTest {
        row.value = expand(universal).toEntity(gameId)

        repository.applyScope(OverlayScope.THIS_GAME, gameId)

        assertEquals(OverlayDetail.EXPANDED, row.value?.toModel()?.detail)
    }

    @Test
    fun `going back to All games drops an unchanged copy and keeps a changed one`() = runTest {
        repository.applyScope(OverlayScope.THIS_GAME, gameId)
        repository.applyScope(OverlayScope.ALL_GAMES, gameId)
        assertNull(row.value)

        repository.editIn(OverlayScope.THIS_GAME, gameId, expand)
        repository.applyScope(OverlayScope.ALL_GAMES, gameId)
        assertEquals(OverlayDetail.EXPANDED, row.value?.toModel()?.detail)
    }

    @Test
    fun `an All games edit changes the universal layout even when the game has its own`() = runTest {
        row.value = universal.toEntity(gameId)

        repository.editIn(OverlayScope.ALL_GAMES, gameId, expand)

        coVerify(exactly = 1) { preferences.update(expand) }
        assertEquals(universal, repository.resolved(gameId).first().layout)
    }

    @Test
    fun `a This game edit without a running game changes the universal layout`() = runTest {
        repository.editIn(OverlayScope.THIS_GAME, null, expand)

        coVerify(exactly = 1) { preferences.update(expand) }
        coVerify(exactly = 0) { dao.upsert(any()) }
    }
}
