package com.nendo.argosy.ui.screens.library

import com.nendo.argosy.data.local.entity.GameListItem
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.ui.components.sectionCardColumns
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryLandingFanTest {

    @Test
    fun `the fan leads with installed favourites, then installed, then favourites, then the rest`() {
        val games = listOf(
            game(1, rating = 99f),
            game(2, isFavorite = true, rating = 10f),
            game(3, installed = true, rating = 20f),
            game(4, installed = true, isFavorite = true, rating = 5f)
        )

        assertEquals(listOf(4L, 3L, 2L, 1L), landingFanGameIds(games, limit = 4))
    }

    @Test
    fun `rating orders a tier and an unrated game comes last in it`() {
        val games = listOf(game(1, rating = null), game(2, rating = 60f), game(3, rating = 90f))

        assertEquals(listOf(3L, 2L, 1L), landingFanGameIds(games, limit = 3))
    }

    @Test
    fun `the fan holds no more covers than its limit`() {
        val games = (1L..10L).map { game(it, rating = it.toFloat()) }

        assertEquals(listOf(10L, 9L, 8L), landingFanGameIds(games, limit = 3))
        assertTrue(landingFanGameIds(emptyList(), limit = 3).isEmpty())
    }

    @Test
    fun `columns follow the width and never drop under two`() {
        assertEquals(5, sectionCardColumns(1220f))
        assertEquals(5, sectionCardColumns(1199.9999f))
        assertEquals(3, sectionCardColumns(880f))
        assertEquals(2, sectionCardColumns(200f))
    }

    private fun game(
        id: Long,
        installed: Boolean = false,
        isFavorite: Boolean = false,
        rating: Float? = null
    ) = GameListItem(
        id = id,
        platformId = 7,
        platformSlug = "snes",
        title = "game $id",
        sortTitle = "game $id",
        localPath = if (installed) "/roms/$id" else null,
        source = GameSource.ROMM_REMOTE,
        isFavorite = isFavorite,
        isHidden = false,
        isMultiDisc = false,
        rommId = id,
        steamAppId = null,
        packageName = null,
        steamLauncher = null,
        playCount = 0,
        playTimeMinutes = 0,
        lastPlayed = null,
        genre = null,
        players = null,
        rating = rating,
        userRating = 0,
        userDifficulty = 0,
        releaseYear = null,
        addedAt = Instant.EPOCH,
        achievementCount = 0,
        earnedAchievementCount = 0,
        completion = 0,
        status = null,
        developer = null,
        igdbId = null,
        timeToBeatMainSec = null
    )
}
