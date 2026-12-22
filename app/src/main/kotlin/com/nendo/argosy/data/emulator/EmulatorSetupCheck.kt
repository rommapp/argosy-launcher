package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.platform.PlatformFolderResolver
import com.nendo.argosy.data.storage.FileAccessLayer
import com.nendo.argosy.data.storage.StoragePathUtils
import com.nendo.argosy.domain.model.EmulatorSetupQuestion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A setup step an emulator needs before Argosy can sync its saves, found missing for one game.
 * [folder] is the folder the player should pick: the platform's game folder holding the game, or
 * the game's own folder when no platform folder holds it.
 */
data class MissingEmulatorSetup(val question: EmulatorSetupQuestion, val folder: String)

@Singleton
class EmulatorSetupCheck @Inject constructor(
    private val fal: FileAccessLayer,
    private val documentTreeGrants: DocumentTreeGrantReader,
    private val platformFolderResolver: PlatformFolderResolver
) {

    /**
     * The setup [emulatorId] still needs for the game at [romPath], or null when it needs none or
     * Argosy cannot tell. Super ZSNES opens games and writes their saves only inside a folder the
     * player picked in it. With root, the folders [emulatorPackage] holds grants on decide; without
     * it, a game data folder Super ZSNES leaves beside the games it opened does.
     */
    suspend fun missing(
        emulatorId: String?,
        emulatorPackage: String?,
        romPath: String?,
        platformId: Long,
        platformSlug: String
    ): MissingEmulatorSetup? = withContext(Dispatchers.IO) {
        if (emulatorId != EmulatorRegistry.SUPER_ZSNES_ID || romPath == null || emulatorPackage == null) {
            return@withContext null
        }
        val grants = documentTreeGrants.treesHeldBy(emulatorPackage)
        val platformRoots = platformFolderResolver.romRootsForPlatform(platformId, platformSlug)
            .map { it.absolutePath }
        missingFor(romPath, grants, platformRoots, fal)
    }

    companion object {
        private const val SUPER_ZSNES_GAME_DATA_SUFFIX = ".data.szsnes"

        internal fun missingFor(
            romPath: String,
            grants: List<GrantedTree>?,
            platformRoots: List<String>,
            fal: FileAccessLayer
        ): MissingEmulatorSetup? {
            val gameFolder = File(romPath).parent ?: return null
            val picked = if (grants != null) {
                val (volumeId, relativePath) = StoragePathUtils.extractVolumeAndPath(romPath) ?: return null
                val folder = relativePath.substringBeforeLast('/', missingDelimiterValue = "")
                nearestGrantedTree(grants, volumeId, folder) != null
            } else {
                val entries = fal.listFiles(gameFolder) ?: return null
                entries.any { it.isDirectory && it.name.endsWith(SUPER_ZSNES_GAME_DATA_SUFFIX) }
            }
            if (picked) return null
            return MissingEmulatorSetup(EmulatorSetupQuestion.PICK_GAME_FOLDER, folderToPick(gameFolder, platformRoots))
        }

        private fun folderToPick(gameFolder: String, platformRoots: List<String>): String =
            platformRoots.map { it.trimEnd('/') }
                .filter { gameFolder == it || gameFolder.startsWith("$it/") }
                .maxByOrNull { it.length }
                ?: gameFolder
    }
}
