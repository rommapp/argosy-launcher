package com.nendo.argosy.ui.cardart

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nendo.argosy.data.preferences.CardArt
import com.nendo.argosy.data.preferences.CardArtRepository
import com.nendo.argosy.data.preferences.RetroPatternsRepository
import com.nendo.argosy.domain.model.HomeSectionKey
import com.nendo.argosy.ui.ModalResetSignal
import com.nendo.argosy.ui.components.SectionCardUi
import com.nendo.argosy.ui.components.withArt
import com.nendo.argosy.ui.screens.pattern.PatternChooser
import com.nendo.argosy.ui.screens.pattern.PatternTarget
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class CardArtTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val snes = HomeSectionKey.platform("snes", null)

    private fun TestScope.store(): DataStore<Preferences> {
        val file = tempFolder.newFile("settings.preferences_pb")
        return PreferenceDataStoreFactory.create(scope = CoroutineScope(StandardTestDispatcher(testScheduler))) { file }
    }

    private fun TestScope.viewModel(repository: CardArtRepository, patterns: RetroPatternsRepository = mockk()): CardArtViewModel {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        return CardArtViewModel(repository, PatternChooser(patterns), ModalResetSignal()).also { advanceUntilIdle() }
    }

    @Test
    fun `a platform that can have a pattern opens the menu without a picture, and no other card does`() = runTest {
        val patterns = mockk<RetroPatternsRepository> { every { patterns } returns flowOf(emptyList()) }
        val viewModel = viewModel(CardArtRepository(store()), patterns)

        viewModel.open(HomeSectionKey.ALL_GAMES, "All Games", offersPattern = true)
        assertTrue(viewModel.target.value!!.isBrowsing)

        viewModel.open(HomeSectionKey.platform("snes", "sfc"), "SNES", offersPattern = true)
        assertEquals(listOf(CardArtRow.CHOOSE, CardArtRow.PATTERN), viewModel.target.value!!.rows)
        assertTrue(viewModel.moveFocus(1))
        assertFalse(viewModel.moveFocus(1))
        viewModel.confirmFocused()
        advanceUntilIdle()

        assertNull(viewModel.target.value)
        assertEquals(PatternTarget.platform("snes", "SNES"), viewModel.pattern.state.value!!.target)
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `a card without a picture goes straight to picking one, which starts without its name`() = runTest {
        val repository = CardArtRepository(store())
        val viewModel = viewModel(repository)

        viewModel.open(snes, "SNES")
        assertTrue(viewModel.target.value!!.isBrowsing)

        viewModel.choose("/pictures/snes.png")
        advanceUntilIdle()

        assertNull(viewModel.target.value)
        assertEquals(mapOf(snes to CardArt("/pictures/snes.png", showName = false)), repository.arts.first())
    }

    @Test
    fun `a card with a picture opens the menu, and a new picture keeps the name setting`() = runTest {
        val repository = CardArtRepository(store())
        repository.update(snes) { CardArt("/a.png") }
        val viewModel = viewModel(repository)

        viewModel.open(snes, "SNES")
        assertFalse(viewModel.target.value!!.isBrowsing)
        viewModel.run(CardArtRow.SHOW_NAME)
        advanceUntilIdle()
        viewModel.run(CardArtRow.CHOOSE)
        viewModel.choose("/b.png")
        advanceUntilIdle()

        assertEquals(CardArt("/b.png", showName = true), repository.arts.first()[snes])
    }

    @Test
    fun `back to covers takes off one card's picture and leaves the others`() = runTest {
        val repository = CardArtRepository(store())
        val other = HomeSectionKey.library("tv")
        repository.update(snes) { CardArt("/a.png") }
        repository.update(other) { CardArt("/tv.png", showName = true) }
        val viewModel = viewModel(repository)

        viewModel.open(snes, "SNES")
        viewModel.run(CardArtRow.REMOVE)
        advanceUntilIdle()

        assertEquals(mapOf(other to CardArt("/tv.png", showName = true)), repository.arts.first())
    }

    @Test
    fun `leaving the file browser without a picture changes nothing`() = runTest {
        val repository = CardArtRepository(store())
        val viewModel = viewModel(repository)

        viewModel.open(snes, "SNES")
        viewModel.close()
        viewModel.choose("/late.png")
        advanceUntilIdle()

        assertTrue(repository.arts.first().isEmpty())
    }

    @Test
    fun `unreadable stored pictures count as none`() = runTest {
        val store = store()
        store.edit { it[stringPreferencesKey("section_card_art")] = "{broken" }

        assertTrue(CardArtRepository(store).arts.first().isEmpty())
    }

    @Test
    fun `only a picture without its name leaves the naming to the page`() {
        val card = SectionCardUi(name = "SNES", countText = "3 games")

        assertFalse(card.withArt(null).hidesName)
        assertTrue(card.withArt(CardArt("/a.png")).hidesName)
        assertFalse(card.withArt(CardArt("/a.png", showName = true)).hidesName)
    }
}
