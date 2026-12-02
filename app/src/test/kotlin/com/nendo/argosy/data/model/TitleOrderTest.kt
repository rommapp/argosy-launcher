package com.nendo.argosy.data.model

import org.junit.Assert.assertEquals
import org.junit.Test
import java.text.Collator

class TitleOrderTest {

    private data class Titled(val id: Int, val title: String)

    private object TitledProps : SortableProps<Titled> {
        override fun isInstalled(item: Titled) = false
        override fun isFavorite(item: Titled) = false
        override fun sortTitle(item: Titled) = item.title
        override fun rating(item: Titled): Float? = null
        override fun userRating(item: Titled) = 0
        override fun userDifficulty(item: Titled) = 0
        override fun releaseYear(item: Titled): Int? = null
        override fun playCount(item: Titled) = 0
        override fun playTimeMinutes(item: Titled) = 0
        override fun lastPlayedEpochMilli(item: Titled): Long? = null
        override fun addedAtEpochMilli(item: Titled) = 0L
    }

    private val titles = listOf(
        "zelda", "Zelda", "eclair", "éclair", "Eclair", "10 pin", "2 fast", "", "  spaced",
        "!bang", "metroid", "Metroid II", "metroid ii", "ゼルダ", "Ångström",
        "zelda", "a", "A", "aa", "æon", "street fighter", "Street Fighter", "_under"
    ).mapIndexed { index, title -> Titled(index, title) }

    private fun comparatorOrder(items: List<Titled>, descending: Boolean): List<Titled> {
        val collator = Collator.getInstance().apply { strength = Collator.SECONDARY }
        val sorted = items.sortedWith(compareBy(collator) { it.title })
        val grouped = sorted.groupBy { item ->
            val first = item.title.uppercase().firstOrNull()
            if (first != null && first.isLetter()) first.toString() else "#"
        }
        val letterKeys = grouped.keys.filter { it != "#" }.sortedWith(collator.reversed())
        val orderedKeys = if (grouped.containsKey("#")) letterKeys + listOf("#") else letterKeys
        val sections = orderedKeys.mapNotNull { grouped[it] }
        return (if (descending) sections else sections.reversed()).flatten()
    }

    @Test
    fun `title order from collation keys matches collator comparison ascending`() {
        assertEquals(
            comparatorOrder(titles, descending = false).map { it.id },
            flatOrdered(titles, ActiveSort(SortOption.TITLE, descending = false), TitledProps).map { it.id }
        )
    }

    @Test
    fun `title order from collation keys matches collator comparison descending`() {
        assertEquals(
            comparatorOrder(titles, descending = true).map { it.id },
            flatOrdered(titles, ActiveSort(SortOption.TITLE, descending = true), TitledProps).map { it.id }
        )
    }

    @Test
    fun `equal titles keep their input order`() {
        val ties = listOf(Titled(1, "zelda"), Titled(2, "Zelda"), Titled(3, "zelda"))

        assertEquals(
            listOf(1, 2, 3),
            flatOrdered(ties, ActiveSort(SortOption.TITLE, descending = false), TitledProps).map { it.id }
        )
    }
}
