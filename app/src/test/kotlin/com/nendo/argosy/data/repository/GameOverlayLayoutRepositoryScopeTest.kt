package com.nendo.argosy.data.repository

import com.nendo.argosy.data.emulator.PlaySessionTracker
import com.nendo.argosy.data.local.dao.GameOverlayLayoutDao
import com.nendo.argosy.data.local.entity.GameOverlayLayoutEntity
import com.nendo.argosy.data.model.GameOverlayLayout
import com.nendo.argosy.data.model.OverlayDetail
import com.nendo.argosy.data.preferences.GameOverlayPreferencesRepository
import com.nendo.argosy.data.repository.GameOverlayLayoutRepository.Companion.toEntity
import com.nendo.argosy.data.repository.GameOverlayLayoutRepository.Companion.toModel
import com.nendo.argosy.ui.common.OverlayScope
import com.nendo.argosy.ui.common.editIn
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GameOverlayLayoutRepositoryScopeTest {

    private val gameId = 7L
    private val universal = GameOverlayLayout(enabled = true)
    private val row = MutableStateFlow<GameOverlayLayoutEntity?>(null)

    private val preferences = mockk<GameOverlayPreferencesRepository>(relaxed = true) {
        every { layout } returns MutableStateFlow(universal)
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
    fun `the first This game edit gives the game its own copy of the universal layout`() = runTest {
        repository.editIn(OverlayScope.THIS_GAME, gameId, expand)

        assertEquals(universal, row.value?.toModel())
        val resolved = repository.resolved(gameId).first()
        assertTrue(resolved.perGame)
        assertTrue(resolved.unsaved)
        assertEquals(OverlayDetail.EXPANDED, resolved.layout.detail)
        coVerify(exactly = 0) { preferences.update(any()) }
    }

    @Test
    fun `a later This game edit builds on the draft instead of copying again`() = runTest {
        repository.editIn(OverlayScope.THIS_GAME, gameId, expand)
        repository.editIn(OverlayScope.THIS_GAME, gameId) { it.copy(showClock = false) }

        val resolved = repository.resolved(gameId).first()
        assertEquals(OverlayDetail.EXPANDED, resolved.layout.detail)
        assertEquals(false, resolved.layout.showClock)
        coVerify(exactly = 1) { dao.upsert(any()) }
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
