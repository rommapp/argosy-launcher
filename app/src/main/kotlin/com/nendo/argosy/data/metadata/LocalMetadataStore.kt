package com.nendo.argosy.data.metadata

import com.nendo.argosy.data.cache.ArtSourceRecorder
import com.nendo.argosy.data.cache.ImageCacheManager
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.GameScreenshotDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.ArtSlot
import com.nendo.argosy.data.model.LocalMetadataState
import com.nendo.argosy.data.remote.romm.RomMUtils
import com.nendo.argosy.util.SearchNormalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The metadata chain's reads and writes. Every write is limited to `LOCAL_ONLY` games;
 * [writeHashes], [writeMetadata] without `replace`, and [setState] also leave a
 * [LocalMetadataState.MANUAL] game alone. [requeue] and [rematchIds] skip games flagged as missing
 * their file; [rematchIds] is every other local game the chain may write.
 */
interface LocalMetadataStore {
    suspend fun pendingIds(): List<Long>
    suspend fun rematchIds(): List<Long>
    suspend fun game(gameId: Long): GameEntity?
    suspend fun requeue(states: List<LocalMetadataState>)
    suspend fun writeHashes(gameId: Long, hashes: RomHashes)
    suspend fun writeMetadata(gameId: Long, update: LocalMetadataUpdate, replace: Boolean)
    suspend fun writeArt(gameId: Long, title: String, art: LocalArt)
    suspend fun setState(gameId: Long, state: LocalMetadataState)
    suspend fun markManual(gameId: Long)
}

@Singleton
class RoomLocalMetadataStore @Inject constructor(
    private val gameDao: GameDao,
    private val gameScreenshotDao: GameScreenshotDao,
    private val artSourceRecorder: ArtSourceRecorder,
    private val imageCacheManager: ImageCacheManager
) : LocalMetadataStore {

    override suspend fun pendingIds(): List<Long> = io { gameDao.getPendingLocalMetadataIds() }

    override suspend fun rematchIds(): List<Long> = io { gameDao.getRematchLocalMetadataIds() }

    override suspend fun game(gameId: Long): GameEntity? = io { gameDao.getById(gameId) }

    override suspend fun requeue(states: List<LocalMetadataState>) {
        io { gameDao.requeueLocalMetadata(states.map { it.code }) }
    }

    override suspend fun writeHashes(gameId: Long, hashes: RomHashes) {
        if (hashes.isEmpty) return
        io { gameDao.updateLocalHashes(gameId, hashes.crc, hashes.md5, hashes.sha1) }
    }

    override suspend fun writeMetadata(gameId: Long, update: LocalMetadataUpdate, replace: Boolean) {
        val title = update.title?.trim()?.takeIf { it.isNotEmpty() }
        io {
            gameDao.applyLocalMetadata(
                gameId = gameId,
                replace = replace,
                title = title,
                sortTitle = title?.let(RomMUtils::createSortTitle),
                searchTitle = title?.let(SearchNormalizer::normalize),
                igdbId = update.igdbId,
                raId = update.raId,
                hasheousId = update.hasheousId,
                description = update.description,
                developer = update.developer,
                publisher = update.publisher,
                releaseYear = update.releaseYear,
                genre = update.genres.firstOrNull(),
                genres = update.genres.joinedOrNull(),
                franchises = update.franchises.joinedOrNull(),
                gameModes = update.gameModes.joinedOrNull(),
                alternativeNames = update.alternativeNames.joinedOrNull(),
                rating = update.rating
            )
        }
    }

    override suspend fun writeArt(gameId: Long, title: String, art: LocalArt) {
        if (art.isEmpty) return
        io {
            if (art.coverUrls.isNotEmpty()) artSourceRecorder.record(gameId, ArtSlot.COVER, art.coverUrls, title)
            if (art.backgroundUrls.isNotEmpty()) {
                artSourceRecorder.record(gameId, ArtSlot.BACKGROUND, art.backgroundUrls, title)
            }
            if (art.screenshotUrls.isNotEmpty()) {
                val rows = gameScreenshotDao.replaceSources(gameId, art.screenshotUrls)
                if (rows.isNotEmpty()) imageCacheManager.queueScreenshotCacheByGameId(gameId)
            }
        }
    }

    override suspend fun setState(gameId: Long, state: LocalMetadataState) {
        io { gameDao.setLocalMetadataState(gameId, state.code) }
    }

    override suspend fun markManual(gameId: Long) {
        io { gameDao.markLocalMetadataManual(gameId) }
    }

    private fun List<String>.joinedOrNull(): String? = takeIf { it.isNotEmpty() }?.joinToString(",")

    private suspend fun <T> io(block: suspend () -> T): T = withContext(Dispatchers.IO) { block() }
}
