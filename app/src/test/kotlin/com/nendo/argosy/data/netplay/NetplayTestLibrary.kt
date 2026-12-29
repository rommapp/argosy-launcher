package com.nendo.argosy.data.netplay

import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.GameFileDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.GameFileEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.model.VariantCategory
import io.mockk.coEvery
import io.mockk.mockk
import java.io.File

/**
 * A library with files on disk, behind DAOs that answer from it.
 */
class NetplayTestLibrary {
    val games = mutableListOf<GameEntity>()
    val files = mutableListOf<GameFileEntity>()

    val gameDao: GameDao = mockk {
        coEvery { getAllByIgdbId(any()) } answers { games.filter { it.igdbId == firstArg<Long>() } }
        coEvery { getById(any()) } answers { games.firstOrNull { it.id == firstArg<Long>() } }
    }

    val gameFileDao: GameFileDao = mockk {
        coEvery { getPlatformSlugsInUse() } answers { games.map { it.platformSlug }.distinct() }
        coEvery { getGamesWithLocalFiles(any()) } answers {
            games.filter { game ->
                game.platformSlug in firstArg<List<String>>() &&
                    (game.localPath != null || files.any { it.gameId == game.id && it.localPath != null })
            }
        }
        coEvery { getLocalFilesOfPlatforms(any()) } answers {
            val ids = games.filter { it.platformSlug in firstArg<List<String>>() }.map { it.id }
            files.filter { it.gameId in ids && it.localPath != null }
        }
        coEvery { getFilesForGame(any()) } answers { files.filter { it.gameId == firstArg<Long>() } }
        coEvery { updateRomHashPrefix(any(), any()) } answers {
            files.replaceAll { if (it.id == firstArg<Long>()) it.copy(romHashPrefix = secondArg()) else it }
        }
    }

    fun game(title: String, rom: File?, platformSlug: String = "snes", igdbId: Long? = null): GameEntity {
        val id = games.size + 1L
        return GameEntity(
            id = id, platformId = 1L, platformSlug = platformSlug, title = title, sortTitle = title, localPath = rom?.path,
            rommId = null, igdbId = igdbId, source = GameSource.ROMM_SYNCED, rommFileName = rom?.name
        ).also { games += it }
    }

    fun file(game: GameEntity, rom: File, hash: String? = null, category: VariantCategory = VariantCategory.GAME): GameFileEntity =
        GameFileEntity(
            id = files.size + 100L, gameId = game.id, fileName = rom.name, filePath = rom.path, category = category.key,
            fileSize = rom.length(), localPath = rom.path, isLaunchTarget = category.isLaunchTarget, romHashPrefix = hash
        ).also { files += it }
}
