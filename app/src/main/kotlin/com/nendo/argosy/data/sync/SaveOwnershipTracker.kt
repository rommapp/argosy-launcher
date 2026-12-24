package com.nendo.argosy.data.sync

import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.SaveOwnershipDao
import com.nendo.argosy.data.local.entity.SaveOwnershipEntity
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.sync.platform.SigilSaveHandler
import kotlinx.coroutines.flow.first
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

sealed interface SaveClaim {
    data object Unowned : SaveClaim
    data object Mine : SaveClaim
    data class Foreign(val ownerUserId: Long) : SaveClaim
}

/**
 * Tracks which account wrote the bytes currently at a live save path.
 *
 * The save path carries no account dimension, so without this a save found on disk cannot be
 * told apart from one the signed-in account wrote. Recording happens wherever Argosy writes a
 * live save; [claim] is what lets a reader refuse to adopt another account's progress.
 *
 * The same row carries the per-artifact transition state an account switch advances through, so
 * this class is also the only writer of that state.
 */
@Singleton
class SaveOwnershipTracker @Inject constructor(
    private val saveOwnershipDao: SaveOwnershipDao,
    private val gameDao: GameDao,
    private val syncPreferencesRepository: SyncPreferencesRepository,
    private val sigilSaveHandler: dagger.Lazy<SigilSaveHandler>
) {
    suspend fun signedInUserId(): Long? = syncPreferencesRepository.preferences.first().rommUserId

    suspend fun claim(savePath: String, emulatorId: String): SaveClaim {
        val record = saveOwnershipDao.get(savePath, emulatorId) ?: return SaveClaim.Unowned
        val owner = record.ownerUserId ?: return SaveClaim.Unowned
        val current = signedInUserId() ?: return SaveClaim.Unowned
        return if (owner == current) SaveClaim.Mine else SaveClaim.Foreign(owner)
    }

    /**
     * Records the signed-in account as the owner of the bytes now at [savePath], or no account
     * when [deviceScoped] is set, and [version] as the version they are the save of. A null
     * [version] leaves the recorded one. A row an account switch is part-way through keeps its
     * transition state and has only its hash, version and channel refreshed.
     */
    suspend fun record(
        savePath: String,
        emulatorId: String,
        contentHash: String?,
        version: SaveVersion?,
        channelName: String? = null,
        deviceScoped: Boolean = false
    ) {
        val ownerUserId = if (deviceScoped) null else signedInUserId() ?: return
        val existing = saveOwnershipDao.get(savePath, emulatorId)
        val gameId = version?.gameId
        val romFileId = version?.let { recordedFileId(it) } ?: existing?.romFileId ?: SaveVersionKeys.MAIN_FILE
        if (existing != null && existing.transitionState != SaveOwnershipEntity.STATE_STABLE) {
            saveOwnershipDao.upsert(
                existing.copy(
                    contentHash = contentHash,
                    romFileId = romFileId,
                    gameId = gameId ?: existing.gameId,
                    channelName = channelName ?: existing.channelName,
                    updatedAt = Instant.now()
                )
            )
            return
        }
        saveOwnershipDao.upsert(
            SaveOwnershipEntity(
                id = existing?.id ?: 0,
                savePath = savePath,
                emulatorId = emulatorId,
                ownerUserId = ownerUserId,
                contentHash = contentHash,
                transitionState = SaveOwnershipEntity.STATE_STABLE,
                updatedAt = Instant.now(),
                gameId = gameId ?: existing?.gameId,
                romFileId = romFileId,
                channelName = channelName ?: existing?.channelName,
                pendingOwnerUserId = null,
                archivedCacheId = null,
                incomingCacheId = null,
                needsSync = false
            )
        )
    }

    /**
     * The library game other than [version]'s that last wrote the save at [savePath] for
     * [emulatorId], or null when [version]'s game wrote it, nothing is recorded, or that game is
     * gone. For a folder many games save into, only one that writes the same save as [version] counts.
     */
    suspend fun otherGameAt(savePath: String, emulatorId: String, version: SaveVersion): Long? {
        val last = lastVersionAt(savePath, emulatorId)?.takeIf { it.gameId != version.gameId } ?: return null
        return last.gameId.takeIf { gameDao.getById(it) != null && isSameSave(savePath, emulatorId, version, last) }
    }

    /**
     * The other version of the same game that last had the save at [savePath] for [emulatorId], or
     * null when [version] had it, another game did, or nothing is recorded. For a folder many games
     * save into, only one that writes the same save as [version] counts.
     */
    suspend fun otherVersionAt(savePath: String, emulatorId: String, version: SaveVersion): SaveVersion? {
        val last = lastVersionAt(savePath, emulatorId)?.takeIf { it.gameId == version.gameId } ?: return null
        val mainFileId = SaveVersionKeys.ofMainFile(gameDao.getById(version.gameId))
        if (last.fileIdWhen(mainFileId) == version.fileIdWhen(mainFileId)) return null
        return last.takeIf { isSameSave(savePath, emulatorId, version, last) }
    }

    suspend fun lastVersionAt(savePath: String, emulatorId: String): SaveVersion? =
        saveOwnershipDao.get(savePath, emulatorId)?.version

    private suspend fun isSameSave(savePath: String, emulatorId: String, version: SaveVersion, last: SaveVersion): Boolean {
        val own = sigilSaveHandler.get().saveWithin(version, emulatorId, savePath) ?: return true
        return sigilSaveHandler.get().saveWithin(last, emulatorId, savePath)?.key == own.key
    }

    private suspend fun recordedFileId(version: SaveVersion): Long =
        if (version.romFileId != SaveVersionKeys.MAIN_FILE) version.romFileId
        else SaveVersionKeys.ofMainFile(gameDao.getById(version.gameId))

    suspend fun recordedHash(savePath: String, emulatorId: String): String? =
        saveOwnershipDao.get(savePath, emulatorId)?.contentHash

    suspend fun clear(savePath: String, emulatorId: String) {
        saveOwnershipDao.delete(savePath, emulatorId)
    }

    suspend fun ownedBy(ownerUserId: Long): List<SaveOwnershipEntity> =
        saveOwnershipDao.getByOwner(ownerUserId)

    suspend fun inTransition(): List<SaveOwnershipEntity> = saveOwnershipDao.getInTransition()

    suspend fun advance(row: SaveOwnershipEntity): SaveOwnershipEntity {
        saveOwnershipDao.upsert(row.copy(updatedAt = Instant.now()))
        return saveOwnershipDao.get(row.savePath, row.emulatorId) ?: row
    }
}
