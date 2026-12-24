package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.GameDiscDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.sync.VersionFile
import com.nendo.argosy.util.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class StateSerialResolver @Inject constructor(
    private val gameDao: GameDao,
    private val gameDiscDao: GameDiscDao,
    private val titleIdExtractor: TitleIdExtractor
) {
    private val reads = ConcurrentHashMap<FileIdentity, TitleIdResult>()

    /**
     * The disc serials [file] itself carries, empty when [emulatorId] names nothing by serial or
     * none could be read.
     */
    suspend fun serialsFor(file: VersionFile, emulatorId: String): Set<String> {
        if (StatePathRegistry.serialPatternFor(emulatorId) == null) return emptySet()
        return withContext(Dispatchers.IO) {
            val serials = if (file.isMain) mainSerials(file.game.id) else otherFileSerials(file)
            if (serials.isEmpty()) {
                Logger.info(TAG, "No disc serial read for gameId=${file.game.id} file=${file.variantFileId}; its states are left untouched")
            }
            serials
        }
    }

    private suspend fun mainSerials(gameId: Long): Set<String> {
        val game = gameDao.getById(gameId) ?: return emptySet()
        val discPaths = gameDiscDao.getDiscsForGame(gameId).mapNotNull { it.localPath }
        return if (discPaths.isNotEmpty()) discSerials(game, discPaths) else romSerial(game)
    }

    private fun otherFileSerials(file: VersionFile): Set<String> {
        val romPath = file.romPath ?: return emptySet()
        val discPaths = M3uManager.parseAllDiscs(File(romPath)).map { it.path }
        return discSerials(file.game, discPaths.ifEmpty { listOf(romPath) })
    }

    private fun discSerials(game: GameEntity, discPaths: List<String>): Set<String> =
        discPaths.mapNotNull { binarySerial(File(it), game.platformSlug) }.toSet()

    private suspend fun romSerial(game: GameEntity): Set<String> {
        val romPath = game.localPath ?: return emptySet()
        val result = binaryRead(File(romPath), game.platformSlug) ?: return emptySet()
        if (!game.titleIdLocked || !result.titleId.equals(game.titleId, ignoreCase = true)) {
            val saveId = game.saveId?.takeIf { it.isNotBlank() } ?: result.saveId
            gameDao.setTitleAndSaveIdWithLock(game.id, result.titleId, saveId, locked = true)
        }
        return setOf(result.titleId)
    }

    private fun binarySerial(file: File, platformSlug: String): String? =
        binaryRead(file, platformSlug)?.titleId

    private fun binaryRead(file: File, platformSlug: String): TitleIdResult? {
        if (!file.isFile) return null
        val identity = FileIdentity(file.absolutePath, platformSlug, file.length(), file.lastModified())
        reads[identity]?.let { return it }
        val result = try {
            titleIdExtractor.extractTitleIdWithSource(file, platformSlug)
        } catch (e: Exception) {
            Logger.warn(TAG, "Sigil could not read ${file.name}", e)
            return null
        }?.takeIf { it.fromBinary && it.titleId.isNotBlank() } ?: return null
        reads.keys.removeAll { it.path == identity.path && it.platformSlug == platformSlug }
        reads[identity] = result
        return result
    }

    private data class FileIdentity(val path: String, val platformSlug: String, val length: Long, val modified: Long)

    private companion object {
        const val TAG = "StateSerialResolver"
    }
}
