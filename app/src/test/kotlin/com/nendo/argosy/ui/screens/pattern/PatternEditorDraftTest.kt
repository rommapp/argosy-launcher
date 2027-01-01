package com.nendo.argosy.ui.screens.pattern

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.data.local.entity.GameNames
import com.nendo.argosy.data.preferences.ReadyMadePatterns
import com.nendo.argosy.data.preferences.RetroPatternsRepository
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.data.repository.PlatformRepository
import com.nendo.argosy.domain.model.PatternDrawing
import com.nendo.argosy.domain.model.PatternGrid
import com.nendo.argosy.domain.model.PatternInk
import com.nendo.argosy.domain.model.PatternUse
import com.nendo.argosy.domain.model.PatternUseKind
import com.nendo.argosy.domain.model.ReadyMadePattern
import com.nendo.argosy.domain.model.RetroPattern
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private const val WAIT_MS = 30_000L

@OptIn(ExperimentalCoroutinesApi::class)
class PatternEditorDraftTest {

    private val square = PatternDrawing.BLANK.painted(listOf(1 to 1, 2 to 1), PatternInk.SHAPE)
    private val stored = RetroPattern("a", PatternGrid(square), uses = listOf(PatternUse(PatternUseKind.GAME, "1", "Contra")))
    private val patterns = mockk<RetroPatternsRepository> { every { patterns } returns flowOf(listOf(stored)) }
    private val metroid = ReadyMadePattern("metroid", "Metroid", listOf("metroid"), PatternGrid(square))
    private val readyMade = mockk<ReadyMadePatterns> { every { all } returns flowOf(listOf(metroid)) }
    private val games = mockk<GameRepository> {
        coEvery { getNames() } returns listOf(GameNames(1, "Contra", null, "nes"), GameNames(2, "Metroid", null, "nes"))
        coEvery { getRecentlyPlayed(any()) } returns emptyList()
        coEvery { coverPath(any()) } returns null
    }
    private val platforms = mockk<PlatformRepository> { coEvery { getAllPlatforms() } returns emptyList() }

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    private val opened = mutableListOf<PatternEditorViewModel>()

    @After
    fun tearDown() {
        runBlocking { opened.forEach { it.viewModelScope.coroutineContext.job.cancelAndJoin() } }
        Dispatchers.resetMain()
    }

    private suspend fun editor(handle: SavedStateHandle): PatternEditorViewModel =
        PatternEditorViewModel(handle, patterns, readyMade, games, platforms).also { editor ->
            opened += editor
            withTimeout(WAIT_MS) { editor.state.first { it.isLoaded && it.matches.isNotEmpty() } }
        }

    @Test
    fun `a ready-made pattern opens as a new one for its franchise`() = runBlocking {
        val editor = editor(SavedStateHandle(mapOf("patternId" to "metroid", "copy" to "true")))

        val state = editor.state.value
        assertEquals(square, state.grid.drawing)
        assertEquals("Metroid", state.use?.key)
        assertEquals(listOf("Metroid"), state.matches.map { it.title })
        assertEquals(null, state.saved)
    }

    private fun draw(editor: PatternEditorViewModel) {
        editor.touch(5, 5)
        editor.endTouch()
    }

    private fun SavedStateHandle.afterRestart() = SavedStateHandle(keys().associateWith { get<Any>(it) })

    @Test
    fun `a new drawing is there again after the app was closed in the background`() = runBlocking {
        val handle = SavedStateHandle()
        val before = editor(handle)
        draw(before)
        before.stepValue(PatternOption.OFFSET, 2)

        val after = editor(handle.afterRestart()).state.value

        assertEquals(PatternInk.SHAPE, after.sketch.drawing[5, 5])
        assertEquals(50, after.offset)
        assertTrue(after.hasChanges)
    }

    @Test
    fun `changes to a saved pattern come back as changes to it`() = runBlocking {
        val handle = SavedStateHandle(mapOf("patternId" to "a"))
        draw(editor(handle))

        val after = editor(handle.afterRestart()).state.value

        assertEquals(PatternInk.SHAPE, after.sketch.drawing[5, 5])
        assertEquals(stored, after.saved)
        assertTrue(after.hasChanges)
    }

    @Test
    fun `a saved pattern nobody changed opens as it was saved`() = runBlocking {
        val handle = SavedStateHandle(mapOf("patternId" to "a"))
        editor(handle)

        val after = editor(handle.afterRestart()).state.value

        assertEquals(square, after.sketch.drawing)
        assertFalse(after.hasChanges)
    }
}
