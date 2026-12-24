package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.platform.PlatformDefinitions
import com.nendo.argosy.util.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The title ID, save ID and cartridge features of a game's other files, read from the files and
 * kept in memory only. A file is read again once its size or modified time changes, or when it gave
 * nothing the last time.
 */
@Singleton
class VersionFileIds @Inject constructor(
    private val titleIdExtractor: TitleIdExtractor,
    private val cartFeatureScanner: CartFeatureScanner,
    private val emulatorResolver: EmulatorResolver
) {
    /**
     * [titleId] and [saveId] are null on a platform whose saves go by no ID, or when the file gave
     * none.
     */
    data class Ids(val titleId: String?, val saveId: String?, val fromBinary: Boolean, val features: Int)

    private data class FileIdentity(val path: String, val platformSlug: String, val length: Long, val modified: Long)

    private val reads = ConcurrentHashMap<FileIdentity, Ids>()

    /**
     * The IDs of [romFile], a file of [game] that need not be its main one.
     */
    suspend fun of(game: GameEntity, romFile: File): Ids = withContext(Dispatchers.IO) {
        val hasTitleId = PlatformDefinitions.hasTitleId(game.platformSlug)
        val hasFeatures = cartFeatureScanner.appliesTo(game.platformSlug)
        if (!hasTitleId && !hasFeatures) return@withContext NONE
        val source = discOf(romFile)
        val identity = FileIdentity(source.absolutePath, game.platformSlug, source.length(), source.lastModified())
        reads[identity]?.let { return@withContext it }
        if (!source.exists()) return@withContext NONE

        val emulatorPackage = emulatorResolver.getEmulatorPackageForGame(game.id, game.platformId, game.platformSlug)
        val result = titleIdExtractor.extractTitleIdWithSource(source, game.platformSlug, emulatorPackage)
            ?: return@withContext NONE
        val ids = Ids(
            titleId = result.titleId.takeIf { hasTitleId && it.isNotBlank() },
            saveId = result.saveId.takeIf { hasTitleId && it.isNotBlank() },
            fromBinary = result.fromBinary,
            features = if (hasFeatures) result.features else 0
        )
        Logger.debug(TAG, "[SaveSync] VERSION gameId=${game.id} | file=${source.name}, titleId=${ids.titleId}, saveId=${ids.saveId}, features=${ids.features}")
        reads.keys.removeAll { it.path == identity.path && it.platformSlug == identity.platformSlug }
        reads[identity] = ids
        ids
    }

    private fun discOf(romFile: File): File =
        if (romFile.extension.equals("m3u", ignoreCase = true)) M3uManager.parseFirstDisc(romFile) ?: romFile else romFile

    companion object {
        val NONE = Ids(titleId = null, saveId = null, fromBinary = false, features = 0)
        private const val TAG = "VersionFileIds"
    }
}
