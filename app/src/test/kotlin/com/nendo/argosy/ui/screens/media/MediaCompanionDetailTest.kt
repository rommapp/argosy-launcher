package com.nendo.argosy.ui.screens.media

import android.content.Context
import com.nendo.argosy.R
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Test

class MediaCompanionDetailTest {

    private val names = mapOf(
        R.string.media_companion_fact_year to "year",
        R.string.media_companion_fact_seasons to "seasons",
        R.string.media_companion_fact_runtime to "runtime",
        R.string.media_companion_fact_time_left to "left",
        R.string.media_companion_fact_genre to "genre",
        R.string.media_companion_fact_studio to "studio",
        R.string.media_companion_fact_status to "status"
    )
    private val context = mockk<Context>(relaxed = true) {
        every { getString(any()) } answers { names[firstArg()].orEmpty() }
    }

    private val film = MediaItemUi(
        itemId = "film",
        title = "Film",
        posterUrl = "poster/film",
        backdropUrl = "backdrop/film",
        thumbUrl = "",
        year = 1984,
        runTimeTicks = 100,
        genres = "Drama, War, History",
        studios = "First, Second"
    )

    private fun labels(item: MediaItemUi) = item.toCompanionDetail(context).facts.map { it.label }

    @Test
    fun `a film lists what the server knows, and two genres and one studio at most`() {
        val facts = film.toCompanionDetail(context).facts.associate { it.label to it.value }

        assertEquals(listOf("year", "runtime", "genre", "studio"), labels(film))
        assertEquals("Drama, War", facts["genre"])
        assertEquals("First", facts["studio"])
    }

    @Test
    fun `a part watched film shows the time left and a watched one says so`() {
        assertEquals(listOf("year", "runtime", "left", "genre", "studio"), labels(film.copy(resumeTicks = 40)))
        assertEquals(listOf("year", "runtime", "genre", "studio", "status"), labels(film.copy(played = true)))
    }

    @Test
    fun `an episode is drawn with its show's poster`() {
        val episode = film.copy(seriesId = "show", showPosterUrl = "poster/show")

        assertEquals("poster/show", episode.toCompanionDetail(context).artUrl)
        assertEquals("poster/film", film.toCompanionDetail(context).artUrl)
    }

    @Test
    fun `an episode borrows only what it doesn't have from its show`() {
        val show = film.copy(itemId = "show", overview = "About the show", communityRating = 8f, year = 1970)
        val episode = MediaItemUi(
            itemId = "episode",
            title = "Episode",
            posterUrl = "",
            backdropUrl = "",
            thumbUrl = "",
            genres = "Comedy",
            year = 1984
        )
        val filled = episode.filledFrom(show)

        assertEquals("About the show", filled.overview)
        assertEquals("Comedy", filled.genres)
        assertEquals("First, Second", filled.studios)
        assertEquals(1984, filled.year)
        assertEquals(null, filled.communityRating)
        assertEquals("Its own", episode.copy(overview = "Its own").filledFrom(show).overview)
    }

    @Test
    fun `a title with nothing known has no facts`() {
        val bare = MediaItemUi(itemId = "a", title = "A", posterUrl = "", backdropUrl = "", thumbUrl = "")

        assertEquals(emptyList<String>(), labels(bare))
    }
}
