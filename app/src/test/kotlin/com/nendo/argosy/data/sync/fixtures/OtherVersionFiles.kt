package com.nendo.argosy.data.sync.fixtures

import com.nendo.argosy.data.emulator.VersionFileIds
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.GameFileDao
import com.nendo.argosy.data.local.entity.GameFileEntity
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.VersionFileResolver
import io.mockk.coEvery
import io.mockk.mockk

/**
 * A resolver that knows, beside the main file, one other downloaded file of the game.
 */
fun versionFilesWith(gameDao: GameDao, other: SaveVersion, localPath: String): VersionFileResolver {
    val row = GameFileEntity(
        id = 40L, gameId = other.gameId, rommFileId = other.romFileId, fileName = localPath.substringAfterLast('/'),
        filePath = "roms", category = "game", fileSize = 1L, localPath = localPath, isLaunchTarget = true
    )
    val gameFileDao = mockk<GameFileDao> {
        coEvery { getByRommFileId(any()) } returns null
        coEvery { getByRommFileId(other.romFileId) } returns row
        coEvery { getById(row.id) } returns row
        coEvery { getVariantsForGame(other.gameId) } returns listOf(row)
        coEvery { getFilesForGame(other.gameId) } returns listOf(row)
    }
    return VersionFileResolver(gameDao, gameFileDao, mockk { coEvery { of(any(), any()) } returns VersionFileIds.NONE })
}
