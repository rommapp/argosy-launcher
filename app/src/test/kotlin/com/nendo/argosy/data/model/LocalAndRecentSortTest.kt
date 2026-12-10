package com.nendo.argosy.data.model

import org.junit.Assert.assertEquals
import org.junit.Test

class LocalAndRecentSortTest {

    private data class Item(
        val title: String,
        val installed: Boolean = false,
        val favorite: Boolean = false,
        val lastPlayed: Long? = null
    )

    private object ItemProps : SortableProps<Item> {
        override fun isInstalled(item: Item) = item.installed
        override fun isFavorite(item: Item) = item.favorite
        override fun sortTitle(item: Item) = item.title
        override fun rating(item: Item): Float? = null
        override fun userRating(item: Item) = 0
        override fun userDifficulty(item: Item) = 0
        override fun releaseYear(item: Item): Int? = null
        override fun playCount(item: Item) = 0
        override fun playTimeMinutes(item: Item) = 0
        override fun lastPlayedEpochMilli(item: Item) = item.lastPlayed
        override fun addedAtEpochMilli(item: Item) = 0L
    }

    private val sort = ActiveSort(SortOption.LOCAL_AND_RECENT)

    private fun titles(items: List<Item>, sort: ActiveSort = this.sort, partition: SortPartition = SortPartition.NONE) =
        computePartitionedSections(items, sort, ItemProps, partition).flatMap { it.items }.map { it.title }

    private val mixed = listOf(
        Item("rest-old", lastPlayed = 10),
        Item("fav", favorite = true, lastPlayed = 900),
        Item("installed", installed = true, lastPlayed = 20),
        Item("both", installed = true, favorite = true, lastPlayed = 5),
        Item("rest-new", lastPlayed = 800)
    )

    @Test
    fun `the tiers run installed favourites, installed, favourites, then the rest`() {
        assertEquals(listOf("both", "installed", "fav", "rest-new", "rest-old"), titles(mixed))
    }

    @Test
    fun `a tier outranks how recently a game was played`() {
        val items = listOf(Item("played-today", lastPlayed = 1_000_000), Item("installed-never", installed = true))

        assertEquals(listOf("installed-never", "played-today"), titles(items))
    }

    @Test
    fun `inside a tier the most recently played game leads and unplayed games follow by title`() {
        val items = listOf(
            Item("zeta"),
            Item("older", lastPlayed = 100),
            Item("alpha"),
            Item("newer", lastPlayed = 200)
        )

        assertEquals(listOf("newer", "older", "alpha", "zeta"), titles(items))
    }

    @Test
    fun `ascending reverses recency inside a tier and leaves the tiers in place`() {
        val ascending = ActiveSort(SortOption.LOCAL_AND_RECENT, descending = false)

        assertEquals(listOf("both", "installed", "fav", "rest-old", "rest-new"), titles(mixed, ascending))
    }

    @Test
    fun `only tiers that hold games become sections, in tier order`() {
        val sections = computePartitionedSections(
            listOf(Item("rest"), Item("installed", installed = true)),
            sort,
            ItemProps
        )

        assertEquals(listOf("Installed", "Everything Else"), sections.map { it.label })
        assertEquals(listOf("Inst", "Rest"), sections.map { it.sidebarLabel })
    }

    @Test
    fun `the installed and favourites partition adds nothing on top of the sort`() {
        val partition = SortPartition(installedFirst = true, favoritesFirst = true)

        assertEquals(titles(mixed), titles(mixed, partition = partition))
        assertEquals(
            listOf("Installed Favorites", "Installed", "Favorites", "Everything Else"),
            computePartitionedSections(mixed, sort, ItemProps, partition).map { it.label }
        )
    }

    @Test
    fun `the tenth sort defaults to most recent first`() {
        assertEquals(10, SortOption.entries.size)
        assertEquals(SortOption.LOCAL_AND_RECENT, SortOption.entries.last())
        assertEquals(true, SortOption.LOCAL_AND_RECENT.defaultDescending)
    }
}
