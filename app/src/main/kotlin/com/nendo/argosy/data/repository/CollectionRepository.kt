package com.nendo.argosy.data.repository

import com.nendo.argosy.data.local.dao.CollectionDao
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.getListedByIdsChunked
import com.nendo.argosy.data.local.entity.CollectionEntity
import com.nendo.argosy.data.local.entity.CollectionGameEntity
import com.nendo.argosy.data.local.entity.CollectionType
import com.nendo.argosy.data.local.entity.GameEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CollectionRepository @Inject constructor(
    private val collectionDao: CollectionDao,
    private val gameDao: GameDao
) {
    fun observeCollectionById(id: Long): Flow<CollectionEntity?> =
        collectionDao.observeCollectionById(id)

    fun observeGamesInCollection(collectionId: Long): Flow<List<GameEntity>> =
        collectionDao.observeGameIdsInCollection(collectionId).map { ids ->
            val byId = gameDao.getListedByIdsChunked(ids).associateBy { it.id }
            ids.mapNotNull { byId[it] }
        }

    suspend fun getAllCollections(): List<CollectionEntity> =
        collectionDao.getAllCollections()

    suspend fun getAllByType(type: CollectionType): List<CollectionEntity> =
        collectionDao.getAllByType(type)

    fun observeGameIdsByTypeAndNames(type: CollectionType, names: List<String>): Flow<List<Long>> =
        collectionDao.observeGameIdsByTypeAndNames(type, names)

    suspend fun virtualGameIds(type: CollectionType, name: String): List<Long> =
        collectionDao.virtualGameIds(type, name)

    suspend fun getGameIdsInCollection(collectionId: Long): List<Long> =
        collectionDao.getGameIdsInCollection(collectionId)

    suspend fun getNamesWithGamesByType(type: CollectionType): List<String> =
        collectionDao.getNamesWithGamesByType(type)

    suspend fun getNamesByTypeForGames(type: CollectionType, gameIds: Collection<Long>): List<String> =
        gameIds.chunked(NAME_LOOKUP_CHUNK)
            .flatMap { collectionDao.getNamesByTypeForGames(type, it) }
            .distinct()
            .sorted()

    suspend fun getGamesInCollection(collectionId: Long): List<GameEntity> {
        val ids = collectionDao.getGameIdsInCollection(collectionId)
        val byId = gameDao.getListedByIdsChunked(ids).associateBy { it.id }
        return ids.mapNotNull { byId[it] }
    }

    suspend fun getCollectionIdsForGame(gameId: Long): List<Long> =
        collectionDao.getCollectionIdsForGame(gameId)

    /**
     * Name, game count and up to four newest covers for each collection in [ids] that exists. The
     * cover game is the one behind the first cover path.
     */
    suspend fun getTileSummaries(ids: Collection<Long>): Map<Long, CollectionTileSummary> {
        if (ids.isEmpty()) return emptyMap()
        val chunks = ids.distinct().chunked(NAME_LOOKUP_CHUNK)
        val collections = chunks.flatMap { collectionDao.getCollectionsByIds(it) }
        val counts = chunks.flatMap { collectionDao.getGameCountsInCollections(it) }
            .associate { it.collectionId to it.gameCount }
        val covers = collections.associate { collection ->
            collection.id to collectionDao.getNewestCoverRowsInCollection(collection.id, TILE_COVER_LIMIT)
        }
        return collections.associate { collection ->
            val rows = covers[collection.id].orEmpty()
            collection.id to CollectionTileSummary(
                name = collection.name,
                coverPaths = rows.map { it.coverPath },
                gameCount = counts[collection.id] ?: 0,
                coverGameId = rows.firstOrNull()?.gameId
            )
        }
    }

    /**
     * The collection's games in its own order, newest addition first, as its screen lists them.
     */
    suspend fun getOrderedGameIdsInCollection(collectionId: Long): List<Long> =
        collectionDao.getOrderedGameIdsInCollection(collectionId)

    suspend fun insertCollection(collection: CollectionEntity): Long =
        collectionDao.insertCollection(collection)

    suspend fun addGameToCollection(collectionGame: CollectionGameEntity) =
        collectionDao.addGameToCollection(collectionGame)

    suspend fun removeGameFromCollection(collectionId: Long, gameId: Long) =
        collectionDao.removeGameFromCollection(collectionId, gameId)
}

data class CollectionTileSummary(
    val name: String,
    val coverPaths: List<String>,
    val gameCount: Int,
    val coverGameId: Long?
)

private const val NAME_LOOKUP_CHUNK = 900
private const val TILE_COVER_LIMIT = 4
