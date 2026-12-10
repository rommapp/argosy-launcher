package com.nendo.argosy.ui.screens.library

import com.nendo.argosy.data.local.entity.GameListItem
import com.nendo.argosy.data.model.ActiveSort
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.model.SortPartition
import com.nendo.argosy.data.model.SourceFilter
import com.nendo.argosy.data.model.computeSections
import com.nendo.argosy.data.remote.romm.ServerState
import com.nendo.argosy.ui.gameoptions.GameOptionId
import com.nendo.argosy.ui.gameoptions.buildGameOptions
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryPeanutsBuiltTest {

    @Test
    fun `playable admits a remote row flagged playable in Peanuts`() {
        assertTrue(SourceFilter.PLAYABLE.admitsSource(item(playableInPeanuts = true)))
    }

    @Test
    fun `playable still rejects a remote row with no flag`() {
        assertFalse(SourceFilter.PLAYABLE.admitsSource(item(playableInPeanuts = false)))
    }

    @Test
    fun `playable rejects a hidden flagged row`() {
        assertFalse(SourceFilter.PLAYABLE.admitsSource(item(playableInPeanuts = true, isHidden = true)))
    }

    @Test
    fun `installed first lifts a flagged row with no local file`() {
        val sections = computeSections(
            listOf(item(id = 1, playableInPeanuts = false), item(id = 2, playableInPeanuts = true)),
            ActiveSort(),
            SortPartition(installedFirst = true)
        )

        assertEquals(listOf(2L), sections.first().games.map { it.id })
    }

    @Test
    fun `a built game with no dump offers play but no delete`() {
        val rows = optionIds(ui(playableWithoutFile = true))

        assertTrue(rows.contains(GameOptionId.PLAY))
        assertFalse(rows.contains(GameOptionId.DELETE))
    }

    @Test
    fun `a built game that still has its dump offers delete`() {
        assertTrue(optionIds(ui(playableWithoutFile = false)).contains(GameOptionId.DELETE))
    }

    @Test
    fun `a built game that still has its dump offers removing the original beside delete`() {
        val rows = optionIds(ui(playableWithoutFile = false).copy(canRemoveOriginal = true))

        assertTrue(rows.contains(GameOptionId.DELETE))
        assertTrue(rows.contains(GameOptionId.REMOVE_ORIGINAL))
    }

    @Test
    fun `a built game with no dump offers no original to remove`() {
        assertFalse(optionIds(ui(playableWithoutFile = true)).contains(GameOptionId.REMOVE_ORIGINAL))
    }

    private fun optionIds(game: LibraryGameUi): List<GameOptionId> = buildGameOptions(
        libraryGameOptionsContext(
            game,
            isCustomGridHome = false,
            hasSiblingGroup = false,
            serverState = ServerState.ONLINE
        )
    ).map { it.id }

    @Test
    fun `only a dump counts as a removable original`() {
        assertTrue(com.nendo.argosy.data.emulator.hasRemovableOriginal(true, "/roms/switch/Zelda.nsz"))
        assertTrue(com.nendo.argosy.data.emulator.hasRemovableOriginal(true, "/roms/switch/Zelda.xcz"))
        assertFalse(com.nendo.argosy.data.emulator.hasRemovableOriginal(true, "/roms/switch/Zelda/Zelda.nup"))
        assertFalse(com.nendo.argosy.data.emulator.hasRemovableOriginal(false, "/roms/switch/Zelda.nsp"))
        assertFalse(com.nendo.argosy.data.emulator.hasRemovableOriginal(true, null))
    }

    private fun ui(playableWithoutFile: Boolean) = LibraryGameUi(
        id = 1,
        title = "Game",
        sortTitle = "game",
        platformId = 7,
        platformSlug = "switch",
        platformDisplayName = "Switch",
        coverPath = null,
        source = GameSource.ROMM_REMOTE,
        isFavorite = false,
        isDownloaded = true,
        playableWithoutFile = playableWithoutFile,
        isRommGame = true,
        isAndroidApp = false,
        emulatorName = null,
        listDetails = com.nendo.argosy.ui.common.GameListDetails()
    )

    private fun item(id: Long = 1, playableInPeanuts: Boolean, isHidden: Boolean = false) = GameListItem(
        id = id,
        platformId = 7,
        platformSlug = "switch",
        title = "Game $id",
        sortTitle = "game $id",
        localPath = null,
        source = GameSource.ROMM_REMOTE,
        isFavorite = false,
        isHidden = isHidden,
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
        rating = null,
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
        timeToBeatMainSec = null,
        playableInPeanuts = playableInPeanuts
    )
}
