package com.nendo.argosy.data.sync.snapshot

import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.entity.SaveCacheEntity
import com.nendo.argosy.data.remote.romm.RomMSave
import com.nendo.argosy.data.repository.ActiveSaveRepository
import com.nendo.argosy.data.repository.LinkSaveDoubts
import com.nendo.argosy.data.repository.SaveCacheManager
import com.nendo.argosy.data.sync.SaveVersion
import com.squareup.moshi.JsonClass
import dagger.Lazy
import org.json.JSONObject
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [uncertainWith] names the friend who may not have this save's link match on their side.
 */
data class LocalSaveCopy(val cacheId: Long, val fileName: String, val cachedAt: Instant, val uncertainWith: String? = null)

/**
 * One save of a version's history on this device, under the RomM [channelLabel] it belongs to.
 */
data class CachedSave(
    val cacheId: Long,
    val channelLabel: String,
    val cachedAt: Instant,
    val contentHash: String?,
    val serverSaveId: Long?,
    val isActive: Boolean,
    val isHardcore: Boolean,
    val isOnServer: Boolean
)

/**
 * The ids and content hashes of every save a server holds for one game.
 */
@JsonClass(generateAdapter = true)
data class ServerSaveKeys(val ids: List<Long>, val hashes: List<String>) {
    fun has(row: SaveCacheEntity): Boolean = row.rommSaveId in ids || row.contentHash in hashes

    companion object {
        fun of(saves: List<RomMSave>) = ServerSaveKeys(saves.map { it.id }, saves.mapNotNull { it.contentHash }.distinct())
    }
}

/**
 * The saves in a version's history on this device that its RomM server doesn't have.
 */
@Singleton
class LocalSaveCopies @Inject constructor(
    private val saveCacheManager: Lazy<SaveCacheManager>,
    private val activeSaveRepository: ActiveSaveRepository,
    private val gameDao: GameDao,
    private val engine: SnapshotSyncEngine,
    private val emulatorStamper: SnapshotEmulatorStamper,
    private val linkDoubts: LinkSaveDoubts
) {
    /**
     * Newest first, one per distinct save. The save in play is left out.
     */
    suspend fun missingFrom(server: ServerSaveKeys, version: SaveVersion): List<LocalSaveCopy> {
        val cache = saveCacheManager.get()
        val rows = cache.getCachesForGameOnce(version, activeSaveRepository.activeOwnerId())
        val partners = linkDoubts.partners()
        val inPlay = rows.firstOrNull { it.isActive }
        return rows
            .filterNot { it.isActive || server.has(it) || (it.contentHash != null && it.contentHash == inPlay?.contentHash) }
            .sortedByDescending { it.cachedAt }
            .distinctBy { it.contentHash ?: it.cachePath }
            .mapNotNull { row ->
                cache.getCacheFile(row).takeIf { it.isFile }?.let { LocalSaveCopy(row.id, it.name, row.cachedAt, partners[row.contentHash]) }
            }
    }

    /**
     * The whole history of [version], newest first and one per distinct save of a channel. A copy
     * kept when a save was replaced counts to the channel in play. With no answer from the
     * [server], a save is on it when it was sent or came from there.
     */
    suspend fun allOf(version: SaveVersion, server: ServerSaveKeys?): List<CachedSave> {
        val cache = saveCacheManager.get()
        val inPlay = SnapshotChannels.labelOf(activeSaveRepository.getActiveChannel(version))
        val rows = cache.getCachesForGameOnce(version, activeSaveRepository.activeOwnerId())
            .filter { cache.getCacheFile(it).isFile }
            .sortedWith(compareByDescending<SaveCacheEntity> { it.isActive }.thenBy { it.isRollback }.thenByDescending { it.cachedAt })
        val inChannels = rows.filterNot { it.isRollback }.mapNotNull { it.contentHash }.toSet()
        return rows
            .filterNot { it.isRollback && !it.isActive && it.contentHash in inChannels }
            .map { row ->
                CachedSave(
                    cacheId = row.id,
                    channelLabel = if (row.isRollback) inPlay else SnapshotChannels.labelOf(row.channelName),
                    cachedAt = row.cachedAt,
                    contentHash = row.contentHash,
                    serverSaveId = row.rommSaveId,
                    isActive = row.isActive,
                    isHardcore = row.isHardcore,
                    isOnServer = server?.has(row) ?: (row.rommSaveId != null || row.lastSyncedAt != null)
                )
            }
            .distinctBy { it.channelLabel.lowercase() to (it.contentHash ?: it.cacheId) }
            .sortedByDescending { it.cachedAt }
    }

    /**
     * Runs [push] with the save in history row [cacheId] and [manifest] describing it. Null when
     * the row or its file is gone.
     */
    suspend fun withUnit(
        cacheId: Long,
        manifest: JSONObject,
        push: suspend (SnapshotUnit) -> SnapshotActionResult
    ): SnapshotActionResult? {
        val row = saveCacheManager.get().getCacheById(cacheId) ?: return null
        val game = gameDao.getById(row.gameId) ?: return null
        val unit = engine.unitFromHistory(row) ?: return null
        return try {
            manifest
                .put("save", JSONObject().put("hash", unit.contentHash).put("shape", unit.shape).put("format", unit.format))
                .put("is_hardcore", row.isHardcore)
            emulatorStamper.stampFor(game, row.emulatorId).writeTo(manifest)
            push(unit)
        } finally {
            unit.bytes.release()
        }
    }
}
