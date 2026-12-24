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
     * when [deviceScoped] is set. A row an account switch is part-way through keeps its
     * transition state and has only its hash, game and channel refreshed.
     */
    suspend fun record(
        savePath: String,
        emulatorId: String,
        contentHash: String?,
        gameId: Long? = null,
        channelName: String? = null,
        deviceScoped: Boolean = false
    ) {
        val ownerUserId = if (deviceScoped) null else signedInUserId() ?: return
        val existing = saveOwnershipDao.get(savePath, emulatorId)
        val romFileId = gameId?.let { SaveVersionKeys.ofMainFile(gameDao.getById(it)) }
            ?: existing?.romFileId
            ?: SaveVersionKeys.MAIN_FILE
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
     * The library game other than [gameId] that last wrote the save at [savePath] for
     * [emulatorId], or null when [gameId] wrote it, nothing is recorded, or that game is gone.
     * For a folder many games save into, only a game that writes the same save as [gameId] counts.
     */
    suspend fun otherGameAt(savePath: String, emulatorId: String, gameId: Long): Long? {
        val record = saveOwnershipDao.get(savePath, emulatorId) ?: return null
        val other = record.gameId?.takeIf { it != gameId && gameDao.getById(it) != null } ?: return null
        val own = sigilSaveHandler.get().saveWithin(SaveVersionKeys.mainOf(gameId), emulatorId, savePath) ?: return other
        val otherVersion = SaveVersionKeys.ofRecord(other, record.romFileId)
        return other.takeIf { sigilSaveHandler.get().saveWithin(otherVersion, emulatorId, savePath)?.key == own.key }
    }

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
