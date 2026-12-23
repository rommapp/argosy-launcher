package com.nendo.argosy.ui.screens.media

import com.nendo.argosy.data.local.entity.MediaItemEntity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OpenLibraryTest {

    private val open = MutableStateFlow(OpenLibrary())
    private val films = MutableStateFlow(listOf(item("film")))
    private val shows = MutableStateFlow(listOf(item("show")))
    private val loaded = mutableListOf<List<String>>()

    private fun item(id: String) = MediaItemEntity(
        ownerUserId = "user",
        itemId = id,
        itemType = "Movie",
        name = id,
        sortName = id
    )

    private fun TestScope.collectItems() {
        backgroundScope.launch {
            open.items { if (it == "films") films else shows }
                .collect { items -> loaded += items.map { it.itemId } }
        }
        runCurrent()
    }

    private fun TestScope.select(libraryId: String?) {
        open.update { it.reopenedAs(libraryId) }
        runCurrent()
    }

    @Test
    fun `going to Up Next and back loads the same library again`() = runTest {
        collectItems()
        select("films")
        select(null)
        select("films")

        assertEquals(listOf(listOf("film"), listOf("film")), loaded)
    }

    @Test
    fun `leaving and coming back before anything reacts still loads it again`() = runTest {
        collectItems()
        select("films")
        open.update { it.reopenedAs(null) }
        open.update { it.reopenedAs("films") }
        runCurrent()

        assertEquals(listOf(listOf("film"), listOf("film")), loaded)
    }

    @Test
    fun `two libraries with nothing in them both load`() = runTest {
        films.value = emptyList()
        shows.value = emptyList()
        collectItems()
        select("films")
        select("shows")

        assertEquals(listOf(emptyList<String>(), emptyList()), loaded)
    }

    @Test
    fun `new cover colors alone don't load the list again`() = runTest {
        collectItems()
        select("films")
        films.value = listOf(item("film").copy(gradientColors = "red"))
        runCurrent()
        open.update { it.copy(libraryId = "films") }
        runCurrent()

        assertEquals(listOf(listOf("film")), loaded)
    }
}
