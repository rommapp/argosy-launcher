package com.nendo.argosy.ui.screens.pattern

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.nendo.argosy.data.preferences.RetroPatternsRepository
import com.nendo.argosy.domain.model.PatternDrawing
import com.nendo.argosy.domain.model.PatternGrid
import com.nendo.argosy.domain.model.PatternInk
import com.nendo.argosy.domain.model.PatternUse
import com.nendo.argosy.domain.model.PatternUseKind
import com.nendo.argosy.domain.model.RetroPattern
import com.nendo.argosy.ui.navigation.Screen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class PatternChooserTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val drawing = PatternDrawing.BLANK.painted(listOf(3 to 3), PatternInk.SHAPE)
    private val contra = PatternTarget.game(7, "Contra", "nes")
    private val metroid = PatternUse(PatternUseKind.GAME, "8", "Metroid")

    private fun pattern(id: String, vararg uses: PatternUse) = RetroPattern(id, PatternGrid(drawing), uses = uses.toList())

    private suspend fun TestScope.repository(vararg patterns: RetroPattern): RetroPatternsRepository {
        val file = tempFolder.newFile("settings.preferences_pb")
        val store = PreferenceDataStoreFactory.create(scope = CoroutineScope(StandardTestDispatcher(testScheduler))) { file }
        return RetroPatternsRepository(store).also { repository -> patterns.forEach { repository.save(it) } }
    }

    private suspend fun RetroPatternsRepository.usesById() = patterns.first().associate { it.id to it.uses.map(PatternUse::label) }

    private fun TestScope.choose(chooser: PatternChooser, target: PatternTarget, row: Int) {
        chooser.open(this, target)
        advanceUntilIdle()
        chooser.choose(this, row)
        advanceUntilIdle()
    }

    @Test
    fun `a chosen pattern moves to the game and keeps what it was for already`() = runTest {
        val repository = repository(pattern("a", contra.use), pattern("b", metroid))
        val chooser = PatternChooser(repository)

        chooser.open(this, contra)
        advanceUntilIdle()
        assertEquals(PatternChooserState.FIRST_PATTERN, chooser.state.value!!.focusIndex)

        chooser.moveFocus(1)
        assertFalse(chooser.moveFocus(1))
        chooser.confirmFocused(this)
        advanceUntilIdle()

        assertNull(chooser.state.value)
        assertEquals(mapOf("a" to emptyList(), "b" to listOf("Metroid", "Contra")), repository.usesById())
    }

    @Test
    fun `default takes the pattern off this game alone`() = runTest {
        val repository = repository(pattern("a", metroid, contra.use))

        choose(PatternChooser(repository), contra, PatternChooserState.DEFAULT)

        assertEquals(mapOf("a" to listOf("Metroid")), repository.usesById())
    }

    @Test
    fun `a platform is known by any of its names, and choosing what it has changes nothing`() = runTest {
        val snes = PatternTarget.platform("snes", "SNES")
        val repository = repository(pattern("a", snes.use))
        val chooser = PatternChooser(repository)

        choose(chooser, PatternTarget.platform("sfc", "Super Famicom"), PatternChooserState.FIRST_PATTERN)

        assertEquals(1, repository.patterns.first().single().uses.size)
    }

    @Test
    fun `a new pattern starts from what it was opened on`() = runTest {
        val chooser = PatternChooser(repository())

        choose(chooser, contra, PatternChooserState.NEW)
        assertEquals(Screen.PatternEditor.createRoute(gameId = 7), chooser.routes.first())
        choose(chooser, PatternTarget.platform("nes", "NES"), PatternChooserState.NEW)
        assertEquals(Screen.PatternEditor.createRoute(platform = "nes"), chooser.routes.first())
    }

    @Test
    fun `editing a pattern keeps it for everything it was for`() {
        val saved = pattern("a", metroid, contra.use)
        val state = PatternEditorState(sketch = PatternSketch(drawing = drawing), use = metroid, saved = saved)

        assertFalse(state.hasChanges)
        assertEquals(listOf(metroid, contra.use), state.copy(spacing = 40).pattern("a").uses)
        assertEquals(listOf(contra.use), state.copy(use = contra.use).pattern("a").uses)
    }
}
