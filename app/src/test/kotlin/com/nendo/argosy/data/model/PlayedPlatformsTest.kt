package com.nendo.argosy.data.model

import com.nendo.argosy.data.local.entity.PlatformEntity
import com.nendo.argosy.data.local.entity.PlaySessionEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class PlayedPlatformsTest {

    private fun platform(id: Long, fsSlug: String?, name: String, slug: String = "snes") =
        PlatformEntity(id = id, slug = slug, fsSlug = fsSlug, name = name, shortName = name, romExtensions = "")

    private fun session(gameId: Long, minutes: Long, slug: String = "snes") = PlaySessionEntity(
        userId = null,
        gameId = gameId,
        igdbId = null,
        gameTitle = "Game $gameId",
        platformSlug = slug,
        startTime = Instant.EPOCH,
        endTime = Instant.EPOCH.plusSeconds(minutes * 60),
        deviceId = "device",
        deviceManufacturer = "Acme",
        deviceModel = "One",
        activePlayMs = minutes * 60_000
    )

    private val snes = platform(1, "snes", "Super Nintendo")
    private val hacks = platform(2, "snes-hacks", "Super Nintendo Hacks")
    private val homebrew = platform(3, "snes-homebrew", "Super Nintendo Homebrew")
    private val games = mapOf(10L to 1L, 20L to 2L)

    @Test
    fun `platforms sharing a system keep their own play time and names, in any order`() {
        for (library in listOf(listOf(snes, homebrew, hacks), listOf(hacks, homebrew, snes))) {
            val totals = PlayedPlatforms(library, games)
                .totals(listOf(session(10, 30), session(20, 50), session(10, 40)), minActiveMs = 60_000)

            assertEquals(listOf("Super Nintendo" to 70L, "Super Nintendo Hacks" to 50L), totals.map { it.platform.name to it.activeMs / 60_000 })
            assertEquals(listOf(2, 1), totals.map { it.sessionCount })
        }
    }

    @Test
    fun `a game that left the library counts toward the main platform`() {
        val played = PlayedPlatforms(listOf(hacks, snes), games)

        assertEquals("Super Nintendo", played.of(99, "snes").name)
        assertEquals(played.of(10, "snes"), played.of(99, "snes"))
    }

    @Test
    fun `a system with no platform left keeps its slug`() {
        assertEquals(PlayedPlatform("n64", "n64", "n64"), PlayedPlatforms(listOf(snes), games).of(99, "n64"))
    }

    @Test
    fun `platform keys never read as a game id`() {
        assertNull(PlayedPlatforms(listOf(snes), games).of(10, "snes").key.toLongOrNull())
    }

    @Test
    fun `totals under the floor are left out`() {
        assertEquals(emptyList<PlayedPlatformTotal>(), PlayedPlatforms(listOf(snes), games).totals(listOf(session(10, 1)), minActiveMs = 120_000))
    }
}
