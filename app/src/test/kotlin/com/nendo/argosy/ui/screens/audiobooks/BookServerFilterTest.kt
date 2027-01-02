package com.nendo.argosy.ui.screens.audiobooks

import com.nendo.argosy.data.local.entity.AudiobookEntity
import com.nendo.argosy.data.model.AudiobookServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BookServerFilterTest {

    private fun server(id: String, address: String, username: String = "reader") =
        AudiobookServer(id, address, username, version = null, needsSignIn = false)

    private val home = server("s", "https://books.example/")
    private val friend = server("f", "http://10.0.0.2:13378")
    private val servers = bookServersOf(listOf(home, friend))

    @Test
    fun `one server gives nothing to choose, and two are named by their address`() {
        assertTrue(bookServersOf(listOf(home)).isEmpty())
        assertFalse(BookFilterCategory.SERVER in BookFilterPanel().categories)
        assertEquals(listOf("books.example", "10.0.0.2:13378"), servers.map { it.name })
        assertTrue(BookFilterCategory.SERVER in BookFilterPanel(servers = servers).categories)
    }

    @Test
    fun `accounts on the same server are told apart`() {
        val shared = bookServersOf(listOf(home, server("o", home.address, "other"), friend))
        assertEquals(listOf("reader@books.example", "other@books.example", "10.0.0.2:13378"), shared.map { it.name })
    }

    @Test
    fun `the filter lists the books of the chosen server`() {
        val panel = BookFilterPanel(servers = servers).withCategory(BookFilterCategory.SERVER).copy(optionIndex = 1).confirmed()
        val mine = book("Ash")
        val theirs = mine.copy(key = BookKey("f", "Ash"))

        assertFalse(panel.filters.admits(mine))
        assertTrue(panel.filters.admits(theirs))
        assertTrue(panel.confirmed().filters.admits(mine))
        assertTrue(panel.categoryReset().filters.admits(mine))
    }

    @Test
    fun `the filter takes the other servers out of Continue Listening, and a genre doesn't`() {
        val mine = book("Ash", position = 60.0)
        val theirs = mine.copy(key = BookKey("f", "Ash"))
        val shelves = BookShelves(listOf(mine, theirs), listOf(mine, theirs))
        fun listening(filters: BookFilters) = bookListingOf(shelves, BookChoice(filters = filters)).listening

        assertEquals(listOf(theirs), listening(BookFilters(servers = setOf(servers[1]))))
        assertEquals(listOf(mine, theirs), listening(BookFilters(genres = setOf("Horror"))))
    }

    @Test
    fun `only a book both servers have is named after its server`() {
        fun entity(serverId: String, title: String) = AudiobookEntity(
            serverId = serverId, itemId = title, libraryId = "l", mediaId = null, title = title, sortTitle = title,
            subtitle = null, author = "Ann Lee", authorSort = null, narrator = null, seriesName = null,
            seriesSequence = null, description = null, genres = null, publishedYear = null, language = null,
            durationSeconds = 1.0, sizeBytes = null, addedAt = null, updatedAt = null
        )
        val library = listOf(entity("s", "Ash"), entity("f", "ash"), entity("f", "Birch"))

        val named = bookShelvesOf(library, emptyList(), servers = servers) { _, _ -> null }.books.map { it.serverName }

        assertEquals(listOf("books.example", "10.0.0.2:13378", null), named)
    }

    @Test
    fun `a server that is gone stops filtering and closes its group`() {
        val panel = BookFilterPanel(servers = servers).withCategory(BookFilterCategory.SERVER).copy(optionIndex = 1).confirmed()

        val left = panel.withServers(emptyList())

        assertTrue(left.filters.admits(book("Ash")))
        assertEquals(0, left.filters.activeCount)
        assertEquals(BookFilterCategory.SORT, left.category)
    }

    @Test
    fun `resetting the order keeps the other filters`() {
        val filters = BookFilters(sort = BookSort.YEAR, show = BookShow.FINISHED, genres = setOf("Horror"), servers = servers.toSet())

        assertEquals(filters.copy(sort = BookSort.TITLE, descending = false), BookFilterPanel(filters).categoryReset().filters)
    }
}
