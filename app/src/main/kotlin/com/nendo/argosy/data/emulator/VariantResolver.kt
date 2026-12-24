package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.local.dao.GameFileDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.GameFileEntity
import com.nendo.argosy.data.model.VariantCategory
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

private fun pathOnDisk(path: String?): Boolean = path != null && File(path).exists()

private val GameFileEntity.isOnDisk: Boolean get() = pathOnDisk(localPath)

/**
 * The file name of the game's own rom. RomM names a game kept as a folder after the folder, so the
 * file on this device names that one.
 */
val GameEntity.mainFileName: String?
    get() {
        val onDevice = localPath?.let(::File)
        return onDevice?.name?.takeIf { onDevice.parentFile?.name == rommFileName } ?: rommFileName ?: onDevice?.name
    }

/**
 * True when this file may run in place of [game]'s own rom as a variant session: it belongs to
 * [game], the platform offers variants, both the row and its category are launch targets, and it
 * is not [game]'s primary file.
 */
fun GameFileEntity.isLaunchableVariantOf(game: GameEntity): Boolean =
    gameId == game.id &&
        game.platformSlug !in VariantCategory.VARIANT_EXCLUDED_PLATFORMS &&
        isLaunchTarget &&
        VariantCategory.fromKey(category).isLaunchTarget &&
        fileName != game.mainFileName &&
        !isDiscOf(game) &&
        (localPath == null || localPath != game.localPath)

private fun GameFileEntity.isDiscOf(game: GameEntity): Boolean =
    game.isMultiDisc && VariantCategory.fromKey(category) == VariantCategory.GAME && DiscNames.numberOf(fileName) != null

data class VariantOption(
    val fileId: Long?,
    val fileName: String,
    val category: String,
    val isDownloaded: Boolean,
    val isMultiDisc: Boolean,
    val fileSizeBytes: Long
)

@Singleton
class VariantResolver @Inject constructor(
    private val gameFileDao: GameFileDao
) {
    /**
     * The active version of [game]: the last played one when its file is on the device, null for the
     * main file. A game whose main file is not downloaded plays its first downloaded version.
     */
    suspend fun resolveVariant(game: GameEntity): GameFileEntity? {
        val lastPlayed = game.lastPlayedFileId?.let { gameFileDao.getById(it) }
        if (lastPlayed != null && lastPlayed.isLaunchableVariantOf(game) && lastPlayed.isOnDisk) return lastPlayed
        if (game.runsOnThisDevice) return null
        return gameFileDao.getVariantsForGame(game.id)
            .filter { it.isLaunchableVariantOf(game) && it.isOnDisk }
            .minByOrNull { VariantCategory.fromKey(it.category).sortOrder }
    }

    suspend fun getVariantOptions(game: GameEntity): List<VariantOption>? {
        val variants = gameFileDao.getVariantsForGame(game.id).filter { it.isLaunchableVariantOf(game) }
        if (variants.isEmpty()) return null

        val primary = VariantOption(
            fileId = null,
            fileName = game.mainFileName ?: game.title,
            category = VariantCategory.GAME.key,
            isDownloaded = pathOnDisk(game.localPath),
            isMultiDisc = game.isMultiDisc,
            fileSizeBytes = game.fileSizeBytes ?: 0
        )
        return listOf(primary) + variants.map { file ->
            VariantOption(
                fileId = file.id,
                fileName = file.fileName,
                category = file.category,
                isDownloaded = file.isOnDisk,
                isMultiDisc = file.isMultiDisc,
                fileSizeBytes = file.fileSize
            )
        }
    }
}
